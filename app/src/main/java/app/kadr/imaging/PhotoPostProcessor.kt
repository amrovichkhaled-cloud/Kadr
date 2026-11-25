package app.kadr.imaging

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import app.kadr.model.ScanFilter
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

/** معالجة ما بعد الالتقاط: علامة مائية اختيارية و/أو مسح مستند. أي فشل يُرجِع الصورة الأصلية بدون أن تضيع. */
object PhotoPostProcessor {

    /** يفتح الصورة مصغّرة بقدر الحاجة ومعدولة حسب EXIF (الاتجاه والمرآة). */
    fun loadUpright(context: Context, uri: Uri, maxSide: Int): Bitmap? {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inMutable = true }
        val raw = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val orientation = cr.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL
        return orient(raw, orientation)
    }

    fun process(
        context: Context, uri: Uri, watermark: String?, scan: ScanFilter?,
        enhance: Boolean = false, hdr: Boolean = false
    ): Uri {
        if (watermark == null && scan == null && !enhance) return uri
        return runCatching {
            val meta = if (scan == null) ExifKeeper.read(context, uri) else null
            var bmp = loadUpright(context, uri, if (scan != null) 3000 else 12000) ?: return uri
            var enhanced = false
            if (scan != null) bmp = DocumentScanner.scan(bmp, scan)
            else if (enhance && ImageEnhancer.canProcess(bmp.width, bmp.height)) {
                bmp = ImageEnhancer.enhance(bmp, meta?.iso ?: 0, hdr)
                enhanced = true
            }
            if (scan == null && !enhanced && watermark == null) return uri   // صورة ضخمة جداً: تُترك كما هي
            if (watermark != null) bmp = drawWatermark(bmp, watermark)
            val bytes = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 98, it) }.toByteArray()
            bmp.recycle()
            if (scan != null) {
                insertNew(context, bytes) ?: uri
            } else {
                context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
                meta?.restore(context, uri)      // إعادة بيانات EXIF كاملة (الاتجاه صار طبيعي لأن البكسلات معدولة)
                uri
            }
        }.getOrDefault(uri)
    }

    private fun orient(src: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            else -> return src
        }
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        if (out !== src) src.recycle()
        return out
    }

    private fun drawWatermark(src: Bitmap, text: String): Bitmap {
        val bmp = if (src.isMutable) src else src.copy(Bitmap.Config.ARGB_8888, true)
        val size = max(bmp.width, bmp.height) * 0.022f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = 225
            textSize = size
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(size * 0.2f, 0f, 0f, Color.BLACK)
        }
        val margin = size * 1.1f
        Canvas(bmp).drawText(text, bmp.width - margin - paint.measureText(text), bmp.height - margin, paint)
        return bmp
    }

    private fun insertNew(context: Context, bytes: ByteArray): Uri? {
        val name = "KADR_SCAN_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Kadr")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        val written = context.contentResolver.openOutputStream(uri)?.use { it.write(bytes); true } ?: false
        return if (written) uri else null
    }
}
