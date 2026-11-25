package app.kadr.camera

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.core.content.ContextCompat
import app.kadr.imaging.SharpnessMeter
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** يحفظ الصورة في Pictures/Kadr عبر MediaStore (بدون إذن تخزين على API 29+). */
fun ImageCapture.takePhoto(
    context: Context,
    mirror: Boolean,
    onSaved: (Uri) -> Unit,
    onFailed: () -> Unit
) {
    val name = "KADR_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Kadr")
    }
    val options = ImageCapture.OutputFileOptions
        .Builder(context.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        .setMetadata(ImageCapture.Metadata().apply { isReversedHorizontal = mirror })  // سيلفي مطابق للمعاينة
        .build()

    takePicture(options, ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageSavedCallback {
        override fun onImageSaved(result: ImageCapture.OutputFileResults) {
            val uri = result.savedUri
            if (uri != null) onSaved(uri) else onFailed()
        }
        override fun onError(exception: ImageCaptureException) { onFailed() }
    })
}

/**
 * اللقطة الأنقى: يلتقط [count] إطارات متتالية في ملفات مؤقتة، يقيس حدة كل واحد (Laplacian Variance)،
 * وينسخ الأحدّ فقط (بكل EXIF) إلى Pictures/Kadr ويمسح الباقي.
 */
fun ImageCapture.takeBurstBest(
    context: Context,
    mirror: Boolean,
    count: Int,
    onSaved: (Uri) -> Unit,
    onFailed: () -> Unit
) {
    val dir = File(context.cacheDir, "burst").apply { mkdirs() }
    val files = ArrayList<File>()
    val main = ContextCompat.getMainExecutor(context)

    fun finish() {
        Thread {
            val best = files.maxByOrNull { SharpnessMeter.score(it) }
            val uri = best?.let { saveCopy(context, it) }
            files.forEach { it.delete() }
            main.execute { if (uri != null) onSaved(uri) else onFailed() }
        }.start()
    }

    fun shoot(i: Int) {
        if (i >= count) { finish(); return }
        val f = File(dir, "b$i.jpg")
        val opts = ImageCapture.OutputFileOptions.Builder(f)
            .setMetadata(ImageCapture.Metadata().apply { isReversedHorizontal = mirror })
            .build()
        takePicture(opts, main, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(result: ImageCapture.OutputFileResults) { files.add(f); shoot(i + 1) }
            override fun onError(exception: ImageCaptureException) {
                if (files.isEmpty()) onFailed() else finish()
            }
        })
    }
    shoot(0)
}

private fun saveCopy(context: Context, src: File): Uri? = runCatching {
    val name = "KADR_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Kadr")
    }
    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching null
    val ok = context.contentResolver.openOutputStream(uri)?.use { out -> src.inputStream().use { it.copyTo(out) }; true } ?: false
    if (ok) uri else { context.contentResolver.delete(uri, null, null); null }
}.getOrNull()
