package app.kadr.ui

import android.content.Context
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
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
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import app.kadr.camera.createPreview
import app.kadr.camera.findMacroSelector
import kotlinx.coroutines.CancellationException
import app.kadr.camera.ratio43Selector
import app.kadr.camera.readCaps
import app.kadr.model.CameraCaps
import app.kadr.model.FrameAnalysis
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * معاينة CameraX. Preview + ImageCapture + ImageAnalysis في UseCaseGroup واحد بنفس الـ ViewPort (كلها 4:3)،
 * فالمجال المرئي واحد، والصورة الملتقطة = ما تراه، وإحداثيات التحليل تطابق الشاشة.
 * onBound: يُستدعى بعد كل ربط (تغيير العدسة/الماكرو) بالكاميرا وقدراتها وهل استُخدمت عدسة ماكرو مستقلة.
 */
@Composable
fun CameraPreview(
    lens: Int,
    macro: Boolean,
    detectDoc: Boolean,
    guidanceOn: Boolean,
    imageCapture: ImageCapture,
    videoCapture: VideoCapture<Recorder>? = null,
    onAnalysis: (FrameAnalysis) -> Unit,
    onBound: (Camera, CameraCaps, Boolean, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    hdr: Boolean = false,
    onPreviewView: (PreviewView) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnAnalysis by rememberUpdatedState(onAnalysis)
    val latestOnBound by rememberUpdatedState(onBound)

    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember { FrameAnalyzer(executor) { latestOnAnalysis(it) } }
    val imageAnalysis = remember {
        ImageAnalysis.Builder()
            .setResolutionSelector(ratio43Selector())
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
    }

    SideEffect {
        analyzer.mirror = lens == CameraSelector.LENS_FACING_FRONT
        analyzer.detectDoc = detectDoc
    }

    LaunchedEffect(guidanceOn) {
        if (guidanceOn) imageAnalysis.setAnalyzer(executor, analyzer) else imageAnalysis.clearAnalyzer()
    }

    LaunchedEffect(Unit) { onPreviewView(previewView) }

    LaunchedEffect(lens, macro, hdr, videoCapture) {
        val provider = context.awaitCameraProvider()
        var selector = CameraSelector.Builder().requireLensFacing(lens).build()
        var dedicated = false
        if (macro && lens == CameraSelector.LENS_FACING_BACK) {
            findMacroSelector(provider)?.let { selector = it; dedicated = true }
        }
        if (!provider.hasCamera(selector)) return@LaunchedEffect
        val viewPort = previewView.awaitViewPort()

        fun newPreview(): Preview = createPreview().also { it.setSurfaceProvider(previewView.surfaceProvider) }

        var camera: Camera? = null
        var ext = false
        if (hdr && !macro && videoCapture == null) {   // HDR الأصلي (CameraX Extensions) لو مدعوم؛ لا يدعم ImageAnalysis فيتوقف التوجيه مؤقتاً
            try {
                val em = context.awaitExtensions(provider)
                if (em.isExtensionAvailable(selector, ExtensionMode.HDR)) {
                    val extSel = em.getExtensionEnabledCameraSelector(selector, ExtensionMode.HDR)
                    val g = UseCaseGroup.Builder().setViewPort(viewPort)
                        .addUseCase(newPreview()).addUseCase(imageCapture).build()
                    provider.unbindAll()
                    camera = provider.bindToLifecycle(lifecycleOwner, extSel, g)
                    ext = true
                    latestOnAnalysis(FrameAnalysis.EMPTY)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                camera = null; ext = false
            }
        }
        if (camera == null) {
            // في وضع الفيديو: Preview + VideoCapture + ImageAnalysis (بدل ImageCapture) عشان عدد الـ UseCases ما يزيدش عن المدعوم
            val groupBuilder = UseCaseGroup.Builder()
                .setViewPort(viewPort)
                .addUseCase(newPreview())
            if (videoCapture != null) groupBuilder.addUseCase(videoCapture) else groupBuilder.addUseCase(imageCapture)
            groupBuilder.addUseCase(imageAnalysis)
            val group = groupBuilder.build()
            provider.unbindAll()
            camera = provider.bindToLifecycle(lifecycleOwner, selector, group)
        }
        val cam: Camera = camera ?: return@LaunchedEffect
        val caps = runCatching { readCaps(cam) }
            .getOrElse { CameraCaps(hasFlash = cam.cameraInfo.hasFlashUnit()) }
        latestOnBound(cam, caps, dedicated, ext)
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

private suspend fun PreviewView.awaitViewPort(): ViewPort {
    var vp: ViewPort? = viewPort
    while (vp == null) {
        delay(16)
        vp = viewPort
    }
    return vp
}

private suspend fun Context.awaitExtensions(provider: ProcessCameraProvider): ExtensionsManager =
    suspendCancellableCoroutine { cont ->
        val future = ExtensionsManager.getInstanceAsync(this, provider)
        future.addListener({
            try { cont.resume(future.get()) } catch (e: Exception) { cont.resumeWithException(e) }
        }, ContextCompat.getMainExecutor(this))
    }
