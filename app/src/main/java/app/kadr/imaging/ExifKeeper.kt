package app.kadr.imaging

import android.content.Context
import android.net.Uri
import androidx.exifinterface.media.ExifInterface

/** يحفظ بيانات EXIF الأصلية قبل إعادة كتابة الصورة ويعيدها بعدها (التعريض، الكاميرا، GPS، التاريخ...). */
class ExifKeeper private constructor(private val tags: Map<String, String>) {

    val iso: Int get() = tags[ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY]?.toIntOrNull() ?: 0

    fun restore(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                val e = ExifInterface(pfd.fileDescriptor)
                tags.forEach { (k, v) -> e.setAttribute(k, v) }
                e.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                e.saveAttributes()
            }
        }
    }

    companion object {
        private val KEYS = listOf(
            ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_SUBSEC_TIME, ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
            ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_SOFTWARE,
            ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
            ExifInterface.TAG_EXPOSURE_BIAS_VALUE, ExifInterface.TAG_EXPOSURE_MODE, ExifInterface.TAG_EXPOSURE_PROGRAM,
            ExifInterface.TAG_METERING_MODE, ExifInterface.TAG_FLASH, ExifInterface.TAG_WHITE_BALANCE,
            ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
            ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP
        )

        fun read(context: Context, uri: Uri): ExifKeeper? = runCatching {
            context.contentResolver.openInputStream(uri)?.use { s ->
                val e = ExifInterface(s)
                val m = HashMap<String, String>()
                KEYS.forEach { k -> e.getAttribute(k)?.let { v -> m[k] = v } }
                ExifKeeper(m)
            }
        }.getOrNull()
    }
}
