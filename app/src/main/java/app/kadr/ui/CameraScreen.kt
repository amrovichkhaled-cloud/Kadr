package app.kadr.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Size
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kadr.KadrViewModel
import app.kadr.R
import app.kadr.camera.VideoQuality
import app.kadr.cloud.CloudViewModel
import app.kadr.cloud.signOut
import com.google.firebase.auth.FirebaseAuth
import app.kadr.camera.applyProControls
import app.kadr.camera.createImageCapture
import app.kadr.camera.createVideoCapture
import app.kadr.camera.focusAt
import app.kadr.camera.startVideo
import app.kadr.camera.takeBurstBest
import app.kadr.camera.takePhoto
import app.kadr.imaging.PhotoPostProcessor
import app.kadr.model.AspectMode
import app.kadr.model.CameraCaps
import app.kadr.model.FlashMode
import app.kadr.model.FrameAnalysis
import app.kadr.model.GuidanceKey
import app.kadr.model.Principle
import app.kadr.model.ScanFilter
import app.kadr.model.ShootMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

@Composable
fun CameraScreen(
    vm: KadrViewModel,
    onOpenGallery: () -> Unit,
    onOpenStudio: () -> Unit,
    cloudVm: CloudViewModel? = null,
    onOpenCloud: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val mode by vm.mode.collectAsStateWithLifecycle()
    val lens by vm.lens.collectAsStateWithLifecycle()
    val guidanceOn by vm.guidanceOn.collectAsStateWithLifecycle()
    val guidance by vm.guidance.collectAsStateWithLifecycle()
    val raw by vm.rawGuidance.collectAsStateWithLifecycle()
    val lastPhoto by vm.lastPhoto.collectAsStateWithLifecycle()
    val options by vm.options.collectAsStateWithLifecycle()
    val analysis by vm.analysis.collectAsStateWithLifecycle()
    val view = LocalView.current
    val dm = LocalDensity.current
    val ghostUri by vm.ghostUri.collectAsStateWithLifecycle()
    val ghostAlpha by vm.ghostAlpha.collectAsStateWithLifecycle()

    var camera by remember { mutableStateOf<Camera?>(null) }
    var caps by remember { mutableStateOf(CameraCaps()) }
    var macroDedicated by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(Panel.NONE) }
    var showSettings by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    var fired by remember { mutableStateOf(false) }
    var autoProgress by remember { mutableFloatStateOf(0f) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var extActive by remember { mutableStateOf(false) }
    var focusPt by remember { mutableStateOf<Offset?>(null) }
    var aeLocked by remember { mutableStateOf(false) }
    var userEv by remember { mutableStateOf(false) }
    var evIndex by remember { mutableIntStateOf(0) }
    var evTick by remember { mutableIntStateOf(0) }

    var shownPhoto by remember { mutableStateOf<Uri?>(lastPhoto) }
    var flyBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var ghostBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var thumbCenter by remember { mutableStateOf(Offset.Zero) }
    var dockPx by remember { mutableIntStateOf(0) }

    val shutterFlash = remember { Animatable(0f) }
    val shutterScale = remember { Animatable(1f) }
    val thumbPulse = remember { Animatable(1f) }
    val fly = remember { Animatable(0f) }

    val imageCapture = remember(options.aspect) { createImageCapture(options.aspect) }

    // وضع الفيديو
    var videoMode by remember { mutableStateOf(false) }
    var videoQuality by remember { mutableStateOf(VideoQuality.FHD) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var recPaused by remember { mutableStateOf(false) }
    var recSeconds by remember { mutableIntStateOf(0) }
    var audioAmp by remember { mutableFloatStateOf(0f) }
    val videoCapture = remember(videoMode, videoQuality) {
        if (videoMode) createVideoCapture(videoQuality) else null
    }
    val audioEnabled = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    val isFront = lens == CameraSelector.LENS_FACING_FRONT
    val scanActive = mode == ShootMode.FLAT && options.scan

    val animatedAspect by animateFloatAsState(
        targetValue = options.aspect.ratio,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 400f),
        label = "aspect"
    )
    val quietAlpha by animateFloatAsState(if (recording != null) 0.45f else 1f, label = "quiet")

    fun toast(@StringRes id: Int) = Toast.makeText(context, id, Toast.LENGTH_SHORT).show()
    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

    val kind = when {
        videoMode -> CaptureKind.VIDEO
        isFront -> CaptureKind.FRONT_SELFIE
        else -> CaptureKind.REAR_PHOTO
    }
    val selectKind: (CaptureKind) -> Unit = { k ->
        if (recording != null) toast(R.string.video_stop_first)
        else when (k) {
            CaptureKind.REAR_PHOTO -> { videoMode = false; zoomRatio = 1f; if (isFront) vm.flipCamera() }
            CaptureKind.FRONT_SELFIE -> { videoMode = false; zoomRatio = 1f; if (!isFront) vm.flipCamera() }
            CaptureKind.VIDEO -> videoMode = true
        }
    }

    val pickGhost = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.setGhost(uri)
    }

    val capture: (Boolean) -> Unit = { forceBurst ->
        if (!capturing) {
            capturing = true
            scope.launch {
                launch {
                    shutterScale.animateTo(0.86f, tween(70))
                    shutterScale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 500f))
                }
                shutterFlash.snapTo(0.5f)
                shutterFlash.animateTo(0f, tween(240))
            }
            scope.launch {
                if (!vm.awaitSteady()) toast(R.string.hold_steady)
                val done = { uri: Uri -> vm.onPhotoSaved(uri); capturing = false }
                if (forceBurst || options.bestShot) {
                    imageCapture.takeBurstBest(
                        context, isFront, 3,
                        onSaved = done,
                        onFailed = { capturing = false; toast(R.string.best_shot_failed) }
                    )
                } else {
                    imageCapture.takePhoto(
                        context, isFront,
                        onSaved = done,
                        onFailed = { capturing = false; toast(R.string.capture_failed) }
                    )
                }
            }
        }
    }
    val captureNow by rememberUpdatedState(capture)

    val toggleVideo: () -> Unit = {
        if (recording != null) {
            recording?.stop()
        } else {
            videoCapture?.let { vc ->
                recSeconds = 0
                recPaused = false
                audioAmp = 0f
                recording = vc.startVideo(
                    context = context,
                    audioEnabled = audioEnabled,
                    onStatusAudioAmplitude = { amp ->
                        audioAmp = (amp.toFloat() / 32767f).coerceIn(0f, 1f)
                    },
                    onSaved = { uri ->
                        recording = null
                        recPaused = false
                        recSeconds = 0
                        audioAmp = 0f
                        shownPhoto = uri
                        vm.refreshGallery()
                        toast(R.string.video_saved)
                    },
                    onFailed = {
                        recording = null
                        recPaused = false
                        recSeconds = 0
                        audioAmp = 0f
                        toast(R.string.video_failed)
                    }
                )
            }
        }
    }

    val togglePauseResume: () -> Unit = {
        val rec = recording
        if (rec != null) {
            if (recPaused) {
                rec.resume()
                recPaused = false
            } else {
                rec.pause()
                recPaused = true
            }
        }
    }

    LaunchedEffect(recording, recPaused) {
        if (recording == null || recPaused) return@LaunchedEffect
        while (true) {
            delay(1000)
            recSeconds++
        }
    }
    LaunchedEffect(videoMode) { if (!videoMode && recording != null) recording?.stop() }

    LaunchedEffect(Unit) { vm.toasts.collect { toast(it) } }
    LaunchedEffect(cloudVm) { cloudVm?.events?.collect { toast(it) } }
    LaunchedEffect(Unit) { vm.shutterRequests.collect { captureNow(false) } }

    LaunchedEffect(camera, caps.hasFlash, options.flash) {
        val cam = camera ?: return@LaunchedEffect
        runCatching { cam.cameraControl.enableTorch(options.flash == FlashMode.TORCH && caps.hasFlash) }
        imageCapture.flashMode =
            if (options.flash == FlashMode.AUTO && caps.hasFlash) ImageCapture.FLASH_MODE_AUTO
            else ImageCapture.FLASH_MODE_OFF
    }

    LaunchedEffect(
        camera, caps, options.pro, options.macro, macroDedicated,
        aeLocked, videoMode, options.videoFps60, options.videoStabilization
    ) {
        camera?.let {
            applyProControls(
                camera = it,
                pro = options.pro,
                macro = options.macro,
                macroDedicated = macroDedicated,
                caps = caps,
                aeLock = aeLocked,
                videoMode = videoMode,
                fps60 = options.videoFps60,
                stabilization = options.videoStabilization
            )
        }
    }

    LaunchedEffect(camera) {
        focusPt = null; aeLocked = false; userEv = false
        zoomRatio = 1f.coerceIn(caps.minZoom, caps.maxZoom.coerceAtLeast(1f))
    }

    LaunchedEffect(focusPt, aeLocked, evTick) {
        if (focusPt != null && !aeLocked) { delay(4000); focusPt = null }
    }

    LaunchedEffect(camera, options.macro) {
        if (options.macro && camera != null && !isFront) {
            toast(if (macroDedicated) R.string.macro_dedicated else R.string.macro_fallback)
        }
    }

    SmartAutoEffect(
        active = guidanceOn && !extActive && options.pro.smartAuto && !options.pro.exposureManual && !userEv && !aeLocked,
        holdEv = userEv || aeLocked,
        camera = camera, mode = mode, analysis = vm.analysis
    )

    LaunchedEffect(guidance) {
        val g = guidance
        if (g == GuidanceKey.GOOD && options.haptic) {
            if (vm.coach.value.drawn.isNotEmpty()) {
                view.performHapticFeedback(
                    if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
                )
            } else haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else if (options.dirHaptic && isDirection(g)) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val ready = !videoMode && options.autoCapture && guidanceOn &&
        guidance == GuidanceKey.GOOD && raw == GuidanceKey.GOOD
    LaunchedEffect(ready, options.autoDelayMs) {
        autoProgress = 0f
        if (!ready) { fired = false; return@LaunchedEffect }
        if (fired) return@LaunchedEffect
        val total = options.autoDelayMs.toFloat()
        var start = SystemClock.elapsedRealtime()
        while (true) {
            if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                start = SystemClock.elapsedRealtime()
                delay(200)
                continue
            }
            val p = (SystemClock.elapsedRealtime() - start) / total
            if (p >= 1f) {
                if (vm.rawGuidance.value == GuidanceKey.GOOD) break
                start = SystemClock.elapsedRealtime()
                autoProgress = 0f
                delay(100)
                continue
            }
            autoProgress = p
            delay(32)
        }
        autoProgress = 0f
        fired = true
        captureNow(false)
    }

    LaunchedEffect(ghostUri) {
        val u = ghostUri
        ghostBitmap = if (u == null) null else withContext(Dispatchers.IO) {
            runCatching { PhotoPostProcessor.loadUpright(context, u, 1400)?.asImageBitmap() }.getOrNull()
        }
    }

    LaunchedEffect(lastPhoto) {
        val uri = lastPhoto ?: return@LaunchedEffect
        if (shownPhoto == uri) return@LaunchedEffect
        flyBitmap = null
        val bmp = withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.loadThumbnail(uri, Size(480, 640), null).asImageBitmap() }.getOrNull()
        }
        if (bmp != null && rootSize.width > 0 && thumbCenter != Offset.Zero) {
            flyBitmap = bmp
            fly.snapTo(0f)
            fly.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
            flyBitmap = null
        }
        shownPhoto = uri
        thumbPulse.snapTo(1.16f)
        thumbPulse.animateTo(1f, spring(dampingRatio = 0.45f))
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF04070D))
            .onSizeChanged { rootSize = it }
    ) {
        // المعاينة بإطار ديناميكي
        Box(
            Modifier
                .statusBarsPadding()
                .padding(top = 58.dp)
                .fillMaxWidth()
                .aspectRatio(animatedAspect)
                .align(Alignment.TopCenter)
                .clip(RoundedCornerShape(26.dp))
        ) {
            CameraPreview(
                lens = lens,
                macro = options.macro && !isFront,
                detectDoc = scanActive && guidanceOn,
                guidanceOn = guidanceOn,
                aspect = options.aspect,
                zoomRatio = zoomRatio,
                imageCapture = imageCapture,
                videoCapture = videoCapture,
                onAnalysis = vm::onAnalysis,
                onBound = { cam, c, dedicated, ext ->
                    camera = cam; caps = c; macroDedicated = dedicated; extActive = ext
                    if (options.hdr) toast(if (ext) R.string.hdr_ext_on else R.string.hdr_software)
                },
                hdr = options.hdr && !options.macro,
                onPreviewView = { previewView = it },
                modifier = Modifier.fillMaxSize()
            )
            ghostBitmap?.let {
                Image(
                    it, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().alpha(ghostAlpha)
                )
            }
            if (recording != null) {
                Row(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 12.dp, top = 12.dp)
                        .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(if (recPaused) KadrGuide else KadrRec))
                    Text(
                        "${stringResource(if (recPaused) R.string.video_paused else R.string.video_rec)} ${String.format(Locale.US, "%02d:%02d", recSeconds / 60, recSeconds % 60)}",
                        color = Color.White,
                        style = KadrMonoStyle.copy(fontSize = 12.sp)
                    )
                    if (audioEnabled && !recPaused) {
                        AudioLevelBars(audioAmp)
                    } else if (!audioEnabled) {
                        Text(stringResource(R.string.video_audio_muted), color = KadrTextDim, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            val expState = camera?.cameraInfo?.exposureState
            val evRange = expState?.exposureCompensationRange
            FocusLayer(
                point = focusPt,
                locked = aeLocked,
                evIndex = evIndex,
                evMin = evRange?.lower ?: 0,
                evMax = evRange?.upper ?: 0,
                evStep = expState?.exposureCompensationStep?.toFloat() ?: 1f,
                onTap = { p ->
                    val cam = camera; val pv = previewView
                    if (cam != null && pv != null) {
                        aeLocked = false
                        focusPt = p
                        evIndex = cam.cameraInfo.exposureState.exposureCompensationIndex
                        focusAt(cam, pv.meteringPointFactory, p.x, p.y, false)
                    }
                },
                onLongPress = { p ->
                    val cam = camera; val pv = previewView
                    if (cam != null && pv != null) {
                        focusPt = p; aeLocked = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        focusAt(cam, pv.meteringPointFactory, p.x, p.y, true)
                        toast(R.string.ae_af_locked)
                    }
                },
                onToggleLock = {
                    val cam = camera; val pv = previewView; val p = focusPt
                    if (cam != null && pv != null && p != null) {
                        if (aeLocked) {
                            aeLocked = false
                            focusAt(cam, pv.meteringPointFactory, p.x, p.y, false)
                            toast(R.string.ae_af_unlocked)
                        } else {
                            aeLocked = true
                            focusAt(cam, pv.meteringPointFactory, p.x, p.y, true)
                            toast(R.string.ae_af_locked)
                        }
                    }
                },
                onEv = { idx ->
                    camera?.let { runCatching { it.cameraControl.setExposureCompensationIndex(idx) } }
                    userEv = true; evIndex = idx; evTick++
                },
                onPinchZoom = { mult ->
                    zoomRatio = (zoomRatio * mult).coerceIn(caps.minZoom, caps.maxZoom.coerceAtLeast(1f))
                },
                modifier = Modifier.fillMaxSize()
            )
            if (guidanceOn) {
                if (mode != ShootMode.FLAT) {
                    CoachOverlay(
                        coachFlow = vm.coach, levelFlow = vm.level, arrow = guidance,
                        good = guidance == GuidanceKey.GOOD
                    )
                }
                GuideOverlay(
                    mode = mode, tiltFlow = vm.tilt, levelFlow = vm.level, docFlow = vm.docQuad,
                    coachFlow = vm.coach, showDoc = scanActive,
                    showGrid = Principle.THIRDS !in options.principles || options.principles.contains(Principle.AUTO)
                )
                if (mode != ShootMode.FLAT) {
                    CoachHud(
                        coachFlow = vm.coach, guidance = guidance, selected = options.principles,
                        onOpenPanel = { panel = if (panel == Panel.PRINCIPLE) Panel.NONE else Panel.PRINCIPLE }
                    )
                } else {
                    GuidancePill(guidance, null, Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
                }
            }
            if (options.zebra) ZebraOverlay(hot = analysis.hot, modifier = Modifier.fillMaxSize())
            if (options.golden) GoldenOverlay(modifier = Modifier.fillMaxSize())
            if (options.histogram) HistogramView(
                hist = analysis.hist,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp)
            )
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = shutterFlash.value }.background(Color.White))
        }

        if (panel != Panel.NONE) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures { panel = Panel.NONE } }
            )
        }

        // ---- الشريط العلوي: فلاش · نسبة العرض · هوية · إعدادات ----
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .height(44.dp)
                .alpha(quietAlpha),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassPill(
                    icon = when (options.flash) {
                        FlashMode.OFF -> Icons.Rounded.FlashOff
                        FlashMode.TORCH -> Icons.Rounded.FlashOn
                        FlashMode.AUTO -> Icons.Rounded.FlashAuto
                    },
                    label = stringResource(options.flash.labelRes),
                    active = options.flash != FlashMode.OFF,
                    tone = KadrCapture,
                    dim = !caps.hasFlash,
                    onClick = {
                        if (!caps.hasFlash) toast(R.string.flash_unavailable)
                        else vm.updateOptions { it.copy(flash = FlashMode.entries[(it.flash.ordinal + 1) % FlashMode.entries.size]) }
                    },
                    modifier = Modifier.testTag("flash_pill")
                )
                if (recording == null) {
                    GlassPill(
                        icon = null,
                        label = options.aspect.label,
                        active = options.aspect != AspectMode.RATIO_4_3,
                        tone = KadrCapture,
                        monoLabel = true,
                        onClick = {
                            vm.updateOptions {
                                it.copy(aspect = AspectMode.entries[(it.aspect.ordinal + 1) % AspectMode.entries.size])
                            }
                        },
                        modifier = Modifier.testTag("aspect_pill")
                    )
                }
            }

            AnimatedKadrLogo()

            GlassCircleButton(
                onClick = { showSettings = true },
                description = stringResource(R.string.tool_settings),
                tone = KadrCapture,
                size = 44,
                modifier = Modifier.testTag("settings_button")
            ) { Icon(Icons.Rounded.Settings, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp)) }
        }

        // ---- الألواح فوق الدوك بحركة دخول وخروج ناعمة ----
        var lastPanel by remember { mutableStateOf(Panel.PRINCIPLE) }
        LaunchedEffect(panel) { if (panel != Panel.NONE) lastPanel = panel }

        AnimatedVisibility(
            visible = panel != Panel.NONE,
            enter = fadeIn(tween(180)) + slideInVertically(spring(dampingRatio = 0.84f, stiffness = 420f)) { it / 4 },
            exit = fadeOut(tween(140)) + slideOutVertically(tween(150)) { it / 5 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, bottom = with(dm) { dockPx.toDp() } + 8.dp)
                .heightIn(max = 400.dp)
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            when (lastPanel) {
                Panel.PRO -> ProPanel(
                    pro = options.pro, caps = caps, onChange = vm::updatePro,
                    options = options, onOptions = vm::updateOptions, modifier = Modifier.fillMaxWidth()
                )
                Panel.GHOST -> GhostPanel(
                    hasGhost = ghostUri != null, hasLast = lastPhoto != null,
                    alpha = ghostAlpha, onAlpha = vm::setGhostAlpha,
                    onPick = { pickGhost.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onUseLast = { vm.setGhost(lastPhoto) },
                    onClear = { vm.setGhost(null) },
                    modifier = Modifier.fillMaxWidth()
                )
                Panel.PRINCIPLE -> PrinciplePanel(
                    selected = options.principles,
                    onToggle = vm::togglePrinciple,
                    modifier = Modifier.fillMaxWidth()
                )
                Panel.TOOLS -> MoreToolsPanel(
                    options = options,
                    mode = mode,
                    isFront = isFront,
                    hasGhost = ghostUri != null,
                    onToggleHdr = { vm.updateOptions { it.copy(hdr = !it.hdr) } },
                    onToggleBestShot = { vm.updateOptions { it.copy(bestShot = !it.bestShot) } },
                    onToggleMacro = {
                        if (isFront) toast(R.string.macro_front)
                        else vm.updateOptions { it.copy(macro = !it.macro) }
                    },
                    onToggleScan = { vm.updateOptions { it.copy(scan = !it.scan) } },
                    onOpenGhost = { panel = Panel.GHOST },
                    onOpenStudio = { panel = Panel.NONE; onOpenStudio() },
                    onSelectAspect = { a -> vm.updateOptions { it.copy(aspect = a) } },
                    modifier = Modifier.fillMaxWidth(),
                    onOpenCloud = if (onOpenCloud != null) { { panel = Panel.NONE; onOpenCloud() } } else null
                )
                Panel.NONE -> Unit
            }
        }

        // الصورة الطائرة نحو المعرض
        flyBitmap?.let { bmp ->
            val startW = rootSize.width * 0.6f
            val endW = 56f * (rootSize.width / 360f).coerceAtLeast(1f)
            Image(
                bmp, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.6f)
                    .aspectRatio(3f / 4f)
                    .graphicsLayer {
                        val p = fly.value
                        translationX = (thumbCenter.x - rootSize.width / 2f) * p
                        translationY = (thumbCenter.y - rootSize.height / 2f) * p
                        val s = 1f + (endW / startW - 1f) * p
                        scaleX = s
                        scaleY = s
                        alpha = 1f - 0.35f * p
                    }
                    .clip(RoundedCornerShape(12.dp))
            )
        }

        // ---- الدوك السفلي المنظم ----
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f), Color.Black)))
                .navigationBarsPadding()
                .padding(top = 16.dp, bottom = 12.dp)
                .onSizeChanged { dockPx = it.height },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (recording == null) {
                ZoomBar(
                    zoom = zoomRatio,
                    minZoom = caps.minZoom,
                    maxZoom = caps.maxZoom,
                    onSelect = { z -> zoomRatio = z }
                )
            }
            if (options.autoCapture && recording == null) {
                DelayChips(options.autoDelayMs, onSelect = { ms -> vm.updateOptions { it.copy(autoDelayMs = ms) } })
            }
            if (scanActive && recording == null) {
                OptionChips(
                    items = ScanFilter.entries, selected = options.scanFilter,
                    label = { stringResource(it.labelRes) },
                    onSelect = { f -> vm.updateOptions { it.copy(scanFilter = f) } },
                    tone = KadrCapture,
                    alwaysDark = true
                )
            }
            if (videoMode && recording == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OptionChips(
                        items = listOf(false, true), selected = isFront,
                        label = { front -> stringResource(if (front) R.string.video_front else R.string.video_back) },
                        onSelect = { front -> if (front != isFront) vm.flipCamera() },
                        tone = KadrRec,
                        alwaysDark = true
                    )
                    if (caps.supports60Fps) {
                        OptionChips(
                            items = listOf(false, true), selected = options.videoFps60,
                            label = { f60 -> stringResource(if (f60) R.string.video_fps_60 else R.string.video_fps_30) },
                            onSelect = { f60 -> vm.updateOptions { it.copy(videoFps60 = f60) } },
                            tone = KadrRec,
                            alwaysDark = true
                        )
                    }
                }
                OptionChips(
                    items = VideoQuality.entries, selected = videoQuality,
                    label = { it.label },
                    onSelect = { q -> videoQuality = q },
                    tone = KadrRec,
                    alwaysDark = true
                )
            }

            if (recording == null) {
                ModeBar(selected = mode, onSelect = vm::setMode)

                // شريط الأدوات الرئيسي المختصر (5 أزرار منظمة بدون إرهاق التمرير)
                val moreActive = panel == Panel.TOOLS || options.hdr || options.bestShot || options.macro || ghostUri != null
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    if (mode != ShootMode.FLAT) {
                        ToolButton(
                            icon = Icons.Rounded.GridOn,
                            label = stringResource(R.string.tool_principles),
                            active = panel == Panel.PRINCIPLE || options.principles != setOf(Principle.AUTO),
                            tone = KadrGuide,
                            onClick = { panel = if (panel == Panel.PRINCIPLE) Panel.NONE else Panel.PRINCIPLE },
                            modifier = Modifier.testTag("tool_principles")
                        )
                    } else {
                        ToolButton(
                            icon = Icons.Rounded.Description,
                            label = stringResource(R.string.tool_scan),
                            active = options.scan,
                            tone = KadrCapture,
                            onClick = { vm.updateOptions { it.copy(scan = !it.scan) } },
                            modifier = Modifier.testTag("tool_scan")
                        )
                    }
                    ToolButton(
                        icon = Icons.Rounded.Timer,
                        label = if (options.autoCapture) stringResource(R.string.s_seconds, formatSeconds(options.autoDelayMs))
                        else stringResource(R.string.tool_auto_capture),
                        active = options.autoCapture,
                        tone = KadrCapture,
                        onClick = { vm.updateOptions { it.copy(autoCapture = !it.autoCapture) } },
                        modifier = Modifier.testTag("tool_auto")
                    )
                    ToolButton(
                        icon = Icons.Rounded.AutoFixHigh,
                        label = stringResource(R.string.tool_enhance),
                        active = options.enhance,
                        tone = KadrQuality,
                        onClick = { vm.updateOptions { it.copy(enhance = !it.enhance) } },
                        modifier = Modifier.testTag("tool_enhance")
                    )
                    ToolButton(
                        icon = Icons.Rounded.Tune,
                        label = stringResource(R.string.tool_pro),
                        active = panel == Panel.PRO,
                        tone = KadrPro,
                        onClick = { panel = if (panel == Panel.PRO) Panel.NONE else Panel.PRO },
                        modifier = Modifier.testTag("tool_pro")
                    )
                    ToolButton(
                        icon = Icons.Rounded.MoreHoriz,
                        label = stringResource(R.string.tool_more),
                        active = moreActive,
                        tone = KadrCapture,
                        onClick = { panel = if (panel == Panel.TOOLS) Panel.NONE else Panel.TOOLS },
                        modifier = Modifier.testTag("tool_more")
                    )
                }
            }

            BottomControls(
                shownPhoto = shownPhoto ?: lastPhoto,
                guidanceOn = guidanceOn,
                ready = guidanceOn && guidance == GuidanceKey.GOOD,
                videoMode = videoMode,
                recording = recording != null,
                paused = recPaused,
                autoProgress = { autoProgress },
                shutterScale = { shutterScale.value },
                thumbScale = { thumbPulse.value },
                onThumbPositioned = { thumbCenter = it },
                onShutter = { if (videoMode) toggleVideo() else capture(false) },
                onShutterLong = { if (videoMode) toggleVideo() else capture(true) },
                onPauseResume = togglePauseResume,
                kindSlot = {
                    KindSwitcher(
                        kind = kind,
                        isFront = isFront,
                        locked = recording != null,
                        onLocked = { toast(R.string.video_stop_first) },
                        onSelect = selectKind
                    )
                },
                onToggleGuidance = vm::toggleGuidance,
                onOpenPhoto = onOpenGallery
            )
        }
    }

    if (showSettings) {
        val currentUser = FirebaseAuth.getInstance().currentUser
        val credentialManager = remember(context) { CredentialManager.create(context) }
        SettingsDialog(
            o = options,
            supportsStab = caps.supportsStabilization,
            onUpdate = vm::updateOptions,
            onSelectLang = { lang -> vm.setLanguage(lang) },
            onSelectTheme = { theme -> vm.setTheme(theme) },
            onDismiss = { showSettings = false },
            userName = currentUser?.displayName,
            userEmail = currentUser?.email,
            onSyncNow = if (cloudVm != null) {
                { cloudVm.syncPreferences(currentUser?.displayName.orEmpty(), options, notifyUser = true) }
            } else null,
            onOpenCloud = onOpenCloud,
            onSignOut = { signOut(credentialManager = credentialManager, scope = scope) },
            onCheckUpdate = { vm.checkDirectUpdate(context) { status -> toast(status) } }
        )
    }
}

@Composable
private fun AudioLevelBars(level: Float) {
    val activeCount = (level * 5f).toInt().coerceIn(0, 5)
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        for (i in 1..5) {
            val lit = i <= activeCount
            Box(
                Modifier
                    .width(3.dp)
                    .height((5 + i * 2).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (lit) KadrGood else Color.White.copy(alpha = 0.25f))
            )
        }
    }
}

private fun isDirection(k: GuidanceKey?): Boolean =
    k == GuidanceKey.MOVE_LEFT || k == GuidanceKey.MOVE_RIGHT ||
        k == GuidanceKey.MOVE_UP || k == GuidanceKey.MOVE_DOWN

@Composable
private fun SmartAutoEffect(
    active: Boolean,
    holdEv: Boolean,
    camera: Camera?,
    mode: ShootMode,
    analysis: StateFlow<FrameAnalysis>
) {
    LaunchedEffect(active, holdEv, camera, mode) {
        val cam = camera ?: return@LaunchedEffect
        val range = cam.cameraInfo.exposureState.exposureCompensationRange
        if (range.lower == 0 && range.upper == 0) return@LaunchedEffect
        if (!active) {
            if (!holdEv) runCatching { cam.cameraControl.setExposureCompensationIndex(0) }
            return@LaunchedEffect
        }
        val target = when (mode) {
            ShootMode.SELFIE -> 125f
            ShootMode.FLAT -> 130f
            else -> 118f
        }
        while (isActive) {
            delay(500)
            val a = analysis.value
            val current = if (mode == ShootMode.FLAT) a.frameLuma else (a.faceLuma ?: a.frameLuma)
            val err = target - current
            if (abs(err) > 14f) {
                val idx = cam.cameraInfo.exposureState.exposureCompensationIndex
                val next = (idx + if (err > 0f) 1 else -1).coerceIn(range.lower, range.upper)
                if (next != idx) runCatching { cam.cameraControl.setExposureCompensationIndex(next) }
            }
        }
    }
}
