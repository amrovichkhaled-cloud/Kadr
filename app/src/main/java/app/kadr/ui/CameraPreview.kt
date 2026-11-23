package app.kadr.ui

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.kadr.analysis.FrameAnalyzer
import app.kadr.model.FrameAnalysis
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * معاينة CameraX ملء الشاشة. Preview + ImageCapture + ImageAnalysis في UseCaseGroup واحد بنفس الـ ViewPort،
 * فالمجال المرئي واحد والإحداثيات المحلّلة تطابق ما يراه المستخدم.
 */
@Composable
fun CameraPreview(
    lens: Int,
    guidanceOn: Boolean,
    imageCapture: ImageCapture,
    onAnalysis: (FrameAnalysis) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnAnalysis by rememberUpdatedState(onAnalysis)

    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember { FrameAnalyzer(executor) { latestOnAnalysis(it) } }
    val imageAnalysis = remember {
        ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
    }

    SideEffect { analyzer.mirror = lens == CameraSelector.LENS_FACING_FRONT }

    // لما التوجيه يتقفل نوقف التحليل بالكامل (توفير بطارية)
    LaunchedEffect(guidanceOn) {
        if (guidanceOn) imageAnalysis.setAnalyzer(executor, analyzer) else imageAnalysis.clearAnalyzer()
    }

    LaunchedEffect(lens) {
        val provider = context.awaitCameraProvider()
        val selector = CameraSelector.Builder().requireLensFacing(lens).build()
        if (!provider.hasCamera(selector)) return@LaunchedEffect
        val viewPort = previewView.awaitViewPort()

        val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
        val group = UseCaseGroup.Builder()
            .setViewPort(viewPort)
            .addUseCase(preview)
            .addUseCase(imageCapture)
            .addUseCase(imageAnalysis)
            .build()

        provider.unbindAll()
        provider.bindToLifecycle(lifecycleOwner, selector, group)   // CameraX يتولى فتح/إغلاق الكاميرا مع الـ Lifecycle
    }

    DisposableEffect(Unit) {
        onDispose {
            imageAnalysis.clearAnalyzer()
            executor.execute { analyzer.close() }
            executor.shutdown()
        }
    }

    AndroidView(factory = { previewView }, modifier = modifier)
}

private suspend fun Context.awaitCameraProvider(): ProcessCameraProvider =
    suspendCancellableCoroutine { cont ->
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try { cont.resume(future.get()) } catch (e: Exception) { cont.resumeWithException(e) }
        }, ContextCompat.getMainExecutor(this))
    }

/** الـ viewPort بيكون null لحد ما الـ PreviewView يتقاس ويتربط بالشاشة. */
private suspend fun PreviewView.awaitViewPort(): ViewPort {
    var vp: ViewPort? = viewPort
    while (vp == null) {
        delay(16)
        vp = viewPort
    }
    return vp
}
