package app.kadr.camera

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * جودة الفيديو المتاحة للاختيار. لو الجهاز مش بيدعم الجودة المختارة،
 * CameraX بينزل تلقائياً لأقل جودة متاحة (FHD ثم HD ثم SD).
 */
enum class VideoQuality(val label: String, val quality: Quality) {
    SD("SD 480p", Quality.SD),
    HD("HD 720p", Quality.HD),
    FHD("FHD 1080p", Quality.FHD),
    UHD("4K 2160p", Quality.UHD)
}

fun createVideoCapture(quality: VideoQuality): VideoCapture<Recorder> {
    val selector = QualitySelector.fromOrderedList(
        listOf(quality.quality, Quality.FHD, Quality.HD, Quality.SD),
        FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
    )
    return VideoCapture.withOutput(Recorder.Builder().setQualitySelector(selector).build())
}

/** يبدأ تسجيل فيديو في Movies/Kadr عبر MediaStore. audioEnabled=false لو إذن الميكروفون مش ممنوح (فيديو صامت). */
fun VideoCapture<Recorder>.startVideo(
    context: Context,
    audioEnabled: Boolean,
    onSaved: (Uri) -> Unit,
    onFailed: () -> Unit
): Recording {
    val name = "KADR_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, name)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Kadr")
    }
    val options = MediaStoreOutputOptions.Builder(
        context.contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    ).setContentValues(values).build()
    // في CameraX 1.3.4: withAudioEnabled() بدون برامتر — بتتنده بس لو إذن الميكروفون ممنوح، وإلا الفيديو صامت
    val pending = output.prepareRecording(context, options)
    val ready = if (audioEnabled) pending.withAudioEnabled() else pending
    return ready.start(ContextCompat.getMainExecutor(context)) { event ->
            if (event is VideoRecordEvent.Finalize) {
                if (!event.hasError()) {
                    val uri = event.outputResults.outputUri
                    if (uri != Uri.EMPTY) onSaved(uri) else onFailed()
                } else onFailed()
            }
        }
}
