package app.kadr.camera

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.core.content.ContextCompat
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
