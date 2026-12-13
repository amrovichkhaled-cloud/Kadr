package app.kadr.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import app.kadr.model.ExifDetails
import app.kadr.model.GalleryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object GalleryRepository {

    suspend fun loadKadrMedia(context: Context): List<GalleryItem> = withContext(Dispatchers.IO) {
        val items = ArrayList<GalleryItem>()
        val cr = context.contentResolver

        val imgProj = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT
        )
        runCatching {
            cr.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                imgProj,
                "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?",
                arrayOf("%Pictures/Kadr%"),
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val wCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val hCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    items += GalleryItem(
                        id = id,
                        uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id),
                        isVideo = false,
                        displayName = c.getString(nameCol) ?: "KADR",
                        dateAddedSec = c.getLong(dateCol),
                        sizeBytes = c.getLong(sizeCol),
                        width = c.getInt(wCol),
                        height = c.getInt(hCol)
                    )
                }
            }
        }

        val vidProj = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.DURATION
        )
        runCatching {
            cr.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                vidProj,
                "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?",
                arrayOf("%Movies/Kadr%"),
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val dateCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val wCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    items += GalleryItem(
                        id = id,
                        uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id),
                        isVideo = true,
                        displayName = c.getString(nameCol) ?: "KADR_VIDEO",
                        dateAddedSec = c.getLong(dateCol),
                        sizeBytes = c.getLong(sizeCol),
                        width = c.getInt(wCol),
                        height = c.getInt(hCol),
                        durationMs = c.getLong(durCol)
                    )
                }
            }
        }

        items.sortedByDescending { it.dateAddedSec }
    }

    suspend fun readExif(context: Context, item: GalleryItem): ExifDetails = withContext(Dispatchers.IO) {
        val dims = if (item.width > 0 && item.height > 0) "${item.width} × ${item.height}" else null
        val fallbackDate = SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.getDefault())
            .format(Date(item.dateAddedSec * 1000L))

        if (item.isVideo) {
            return@withContext ExifDetails(dateTaken = fallbackDate, dimensions = dims)
        }

        runCatching {
            context.contentResolver.openInputStream(item.uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim().orEmpty()
                val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
                val cameraModel = listOf(make, model).filter { it.isNotBlank() }.distinct().joinToString(" ").ifBlank { null }

                @Suppress("DEPRECATION")
                val iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
                    ?: exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)

                val expRaw = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0)
                val shutter = when {
                    expRaw <= 0.0 -> null
                    expRaw >= 0.5 -> String.format(Locale.US, "%.1fs", expRaw)
                    else -> "1/${(1.0 / expRaw).roundToInt()}s"
                }

                val fNum = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0)
                val aperture = if (fNum > 0.0) String.format(Locale.US, "f/%.1f", fNum) else null

                val focalRaw = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, 0.0)
                val focal = if (focalRaw > 0.0) String.format(Locale.US, "%.1fmm", focalRaw) else null

                val dateStr = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: fallbackDate
                ExifDetails(
                    cameraModel = cameraModel,
                    iso = iso,
                    shutter = shutter,
                    aperture = aperture,
                    focalLength = focal,
                    dateTaken = dateStr,
                    dimensions = dims
                )
            }
        }.getOrNull() ?: ExifDetails(dateTaken = fallbackDate, dimensions = dims)
    }

    suspend fun deleteItem(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)
    }
}
