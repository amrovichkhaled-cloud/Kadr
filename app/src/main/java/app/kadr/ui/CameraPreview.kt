package app.kadr.ui

import android.content.Context
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.kadr.analysis.FrameAnalyzer
import app.kadr.camera.createPreview
import app.kadr.camera.findMacroSelector
import app.kadr.camera.ratioSelector
import app.kadr.camera.readCaps
import app.kadr.model.AspectMode
import app.kadr.model.CameraCaps
import app.kadr.model.FrameAnalysis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Composable
fun CameraPreview(
    lens: Int,
    macro: Boolean,
    detectDoc: Boolean,
    guidanceOn: Boolean,
    aspect: AspectMode,
    zoomRatio: Float,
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
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember { FrameAnalyzer(executor) { latestOnAnalysis(it) } }
    val imageAnalysis = remember(aspect) {
        ImageAnalysis.Builder()
            .setResolutionSelector(ratioSelector(aspect))
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
    }

    SideEffect {
        analyzer.mirror = lens == CameraSelector.LENS_FACING_FRONT
        analyzer.detectDoc = detectDoc
    }

    LaunchedEffect(guidanceOn, imageAnalysis) {
        if (guidanceOn) imageAnalysis.setAnalyzer(executor, analyzer) else imageAnalysis.clearAnalyzer()
    }

    LaunchedEffect(Unit) { onPreviewView(previewView) }

    LaunchedEffect(boundCamera, zoomRatio) {
        val cam = boundCamera ?: return@LaunchedEffect
        val zs = cam.cameraInfo.zoomState.value
        val clamped = if (zs != null) zoomRatio.coerceIn(zs.minZoomRatio, zs.maxZoomRatio) else zoomRatio
        runCatching { cam.cameraControl.setZoomRatio(clamped) }
    }

    LaunchedEffect(lens, macro, hdr, videoCapture, aspect, imageCapture) {
        val provider = context.awaitCameraProvider()
        var selector = CameraSelector.Builder().requireLensFacing(lens).build()
        var dedicated = false
        if (macro && lens == CameraSelector.LENS_FACING_BACK) {
            findMacroSelector(provider)?.let { selector = it; dedicated = true }
        }
        if (!provider.hasCamera(selector)) return@LaunchedEffect
        val viewPort = previewView.awaitViewPort()

        fun newPreview(): Preview = createPreview(aspect).also { it.setSurfaceProvider(previewView.surfaceProvider) }

        var camera: Camera? = null
        var ext = false
        if (hdr && !macro && videoCapture == null) {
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
            } catch (_: Exception) {
                camera = null
                ext = false
            }
        }
        if (camera == null) {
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
        boundCamera = cam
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
