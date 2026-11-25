package app.kadr.ui

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material.icons.rounded.FilterVintage
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.kadr.KadrViewModel
import app.kadr.R
import app.kadr.camera.applyProControls
import app.kadr.camera.createImageCapture
import app.kadr.camera.focusAt
import app.kadr.camera.takeBurstBest
import app.kadr.camera.takePhoto
import app.kadr.imaging.PhotoPostProcessor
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
import kotlin.math.abs

@Composable
fun CameraScreen(vm: KadrViewModel = viewModel()) {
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
    val compInfo by vm.compositionInfo.collectAsStateWithLifecycle()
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
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var extActive by remember { mutableStateOf(false) }
    var focusPt by remember { mutableStateOf<Offset?>(null) }
    var aeLocked by remember { mutableStateOf(false) }
    var userEv by remember { mutableStateOf(false) }
    var evIndex by remember { mutableStateOf(0) }
    var evTick by remember { mutableStateOf(0) }

    var shownPhoto by remember { mutableStateOf<Uri?>(null) }
    var flyBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var ghostBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var thumbCenter by remember { mutableStateOf(Offset.Zero) }

    // أنيميشن: وميض الغالق، نبضة زر الالتقاط، طيران الصورة نحو المعرض، نبضة الصورة المصغّرة
    val shutterFlash = remember { Animatable(0f) }
    val shutterScale = remember { Animatable(1f) }
    val thumbPulse = remember { Animatable(1f) }
    val fly = remember { Animatable(0f) }

    val imageCapture = remember { createImageCapture() }
    val isFront = lens == CameraSelector.LENS_FACING_FRONT
    val scanActive = mode == ShootMode.FLAT && options.scan

    fun toast(@StringRes id: Int) = Toast.makeText(context, id, Toast.LENGTH_SHORT).show()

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
                if (!vm.awaitSteady()) toast(R.string.hold_steady)   // حارس الثبات: حتى 400ms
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

    LaunchedEffect(Unit) { vm.toasts.collect { toast(it) } }
    LaunchedEffect(Unit) { vm.shutterRequests.collect { captureNow(false) } }

    // الفلاش: تلقائي افتراضياً / كشاف مستمر / إيقاف
    LaunchedEffect(camera, caps.hasFlash, options.flash) {
        val cam = camera ?: return@LaunchedEffect
        runCatching { cam.cameraControl.enableTorch(options.flash == FlashMode.TORCH && caps.hasFlash) }
        imageCapture.flashMode =
            if (options.flash == FlashMode.AUTO && caps.hasFlash) ImageCapture.FLASH_MODE_AUTO
            else ImageCapture.FLASH_MODE_OFF
    }

    // Pro + الماكرو (AF قريب) عبر Camera2 interop
    LaunchedEffect(camera, caps, options.pro, options.macro, macroDedicated, aeLocked) {
        camera?.let { applyProControls(it, options.pro, options.macro, macroDedicated, caps, aeLocked) }
    }

    // إعادة الربط (عدسة/ماكرو/HDR) تُلغي القفل ونقطة التركيز
    LaunchedEffect(camera) { focusPt = null; aeLocked = false; userEv = false }

    // المؤشر يختفي بعد 4 ثوانٍ ما لم يكن مقفولاً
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

    // اهتزاز واحد عند الانتقال للأخضر، واهتزاز ناعم اختياري عند ظهور إرشاد اتجاه
    LaunchedEffect(guidance) {
        val g = guidance
        if (g == GuidanceKey.GOOD && options.haptic) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else if (options.dirHaptic && isDirection(g)) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    // الالتقاط التلقائي: يبدأ والأخضر ظاهر، ويُلغى فوراً (تقييم فوري) لو ضاع الأخضر أو رُصد إغماض.
    // قبل الضغط الفعلي نتأكد مرة أخيرة من ثبات الكادر. لا يتكرر إلا بعد خروج الكادر من الأخضر ثم عودته.
    val ready = options.autoCapture && guidanceOn &&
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

    // اللقطة المرجعية (Ghost)
    LaunchedEffect(ghostUri) {
        val u = ghostUri
        ghostBitmap = if (u == null) null else withContext(Dispatchers.IO) {
            runCatching { PhotoPostProcessor.loadUpright(context, u, 1400)?.asImageBitmap() }.getOrNull()
        }
    }

    // طيران الصورة الملتقطة نحو أيقونة المعرض ثم تحديث الصورة المصغّرة بنبضة
    LaunchedEffect(lastPhoto) {
        val uri = lastPhoto ?: return@LaunchedEffect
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
            .background(Color.Black)
            .onSizeChanged { rootSize = it }
    ) {
        // المعاينة 4:3 كاملة بدون قص = أعلى استفادة من المستشعر وصورة مطابقة لما تراه
        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).align(Alignment.Center)) {
            CameraPreview(
                lens = lens,
                macro = options.macro && !isFront,
                detectDoc = scanActive && guidanceOn,
                guidanceOn = guidanceOn,
                imageCapture = imageCapture,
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
                Image(it, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().alpha(ghostAlpha))
            }
            val expState = camera?.cameraInfo?.exposureState
            val evRange = expState?.exposureCompensationRange
            FocusLayer(
                point = focusPt, locked = aeLocked, evIndex = evIndex,
                evMin = evRange?.lower ?: 0, evMax = evRange?.upper ?: 0,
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
                modifier = Modifier.fillMaxSize()
            )
            if (guidanceOn) {
                GuideOverlay(
                    mode = mode, tiltFlow = vm.tilt, levelFlow = vm.level, docFlow = vm.docQuad,
                    arrow = guidance, showDoc = scanActive
                )
                PrincipleChip(
                    info = compInfo, pinned = options.principle,
                    onClick = { panel = if (panel == Panel.PRINCIPLE) Panel.NONE else Panel.PRINCIPLE },
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                )
            }
            // وميض الغالق (يُقرأ وقت الرسم فقط)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = shutterFlash.value }.background(Color.White))
        }

        Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ModeBar(selected = mode, onSelect = vm::setMode)
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ToolButton(
                    icon = when (options.flash) {
                        FlashMode.OFF -> Icons.Rounded.FlashOff
                        FlashMode.TORCH -> Icons.Rounded.FlashOn
                        FlashMode.AUTO -> Icons.Rounded.FlashAuto
                    },
                    label = stringResource(options.flash.labelRes),
                    active = options.flash != FlashMode.OFF,
                    dim = !caps.hasFlash,
                    onClick = {
                        if (!caps.hasFlash) toast(R.string.flash_unavailable)
                        else vm.updateOptions { it.copy(flash = FlashMode.entries[(it.flash.ordinal + 1) % FlashMode.entries.size]) }
                    }
                )
                ToolButton(
                    icon = Icons.Rounded.FilterVintage,
                    label = stringResource(R.string.tool_macro),
                    active = options.macro,
                    onClick = {
                        if (isFront) toast(R.string.macro_front)
                        else vm.updateOptions { it.copy(macro = !it.macro) }
                    }
                )
                ToolButton(
                    icon = Icons.Rounded.AutoFixHigh,
                    label = stringResource(R.string.tool_enhance),
                    active = options.enhance,
                    onClick = { vm.updateOptions { it.copy(enhance = !it.enhance) } }
                )
                ToolButton(
                    icon = Icons.Rounded.HdrOn,
                    label = stringResource(R.string.tool_hdr),
                    active = options.hdr,
                    onClick = { vm.updateOptions { it.copy(hdr = !it.hdr) } }
                )
                ToolButton(
                    icon = Icons.Rounded.BurstMode,
                    label = stringResource(R.string.tool_best),
                    active = options.bestShot,
                    onClick = { vm.updateOptions { it.copy(bestShot = !it.bestShot) } }
                )
                ToolButton(
                    icon = Icons.Rounded.Timer,
                    label = if (options.autoCapture) stringResource(R.string.s_seconds, formatSeconds(options.autoDelayMs))
                    else stringResource(R.string.tool_auto_capture),
                    active = options.autoCapture,
                    onClick = { vm.updateOptions { it.copy(autoCapture = !it.autoCapture) } }
                )
                if (mode == ShootMode.FLAT) {
                    ToolButton(
                        icon = Icons.Rounded.Description,
                        label = stringResource(R.string.tool_scan),
                        active = options.scan,
                        onClick = { vm.updateOptions { it.copy(scan = !it.scan) } }
                    )
                }
                ToolButton(
                    icon = Icons.Rounded.Layers,
                    label = stringResource(R.string.tool_ghost),
                    active = ghostUri != null,
                    onClick = { panel = if (panel == Panel.GHOST) Panel.NONE else Panel.GHOST }
                )
                ToolButton(
                    icon = Icons.Rounded.Tune,
                    label = stringResource(R.string.tool_pro),
                    active = panel == Panel.PRO,
                    onClick = { panel = if (panel == Panel.PRO) Panel.NONE else Panel.PRO }
                )
                ToolButton(
                    icon = Icons.Rounded.Settings,
                    label = stringResource(R.string.tool_settings),
                    active = false,
                    onClick = { showSettings = true }
                )
            }
            if (options.autoCapture) {
                Spacer(Modifier.height(8.dp))
                DelayChips(options.autoDelayMs, onSelect = { ms -> vm.updateOptions { it.copy(autoDelayMs = ms) } })
            }
            if (scanActive) {
                Spacer(Modifier.height(8.dp))
                OptionChips(
                    items = ScanFilter.entries, selected = options.scanFilter,
                    label = { stringResource(it.labelRes) },
                    onSelect = { f -> vm.updateOptions { it.copy(scanFilter = f) } }
                )
            }
            Spacer(Modifier.height(10.dp))
            if (guidanceOn) GuidancePill(guidance)
        }

        val panelModifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, bottom = 128.dp)
            .heightIn(max = 340.dp)
        when (panel) {
            Panel.PRO -> ProPanel(pro = options.pro, caps = caps, onChange = vm::updatePro, modifier = panelModifier)
            Panel.GHOST -> GhostPanel(
                hasGhost = ghostUri != null, hasLast = lastPhoto != null,
                alpha = ghostAlpha, onAlpha = vm::setGhostAlpha,
                onPick = { pickGhost.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onUseLast = { vm.setGhost(lastPhoto) },
                onClear = { vm.setGhost(null) },
                modifier = panelModifier
            )
            Panel.PRINCIPLE -> PrinciplePanel(
                selected = options.principle,
                onSelect = { p -> vm.updateOptions { it.copy(principle = p) } },
                modifier = panelModifier
            )
            Panel.NONE -> Unit
        }

        // الصورة الملتقطة تنكمش وتنزلق نحو أيقونة المعرض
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

        BottomControls(
            shownPhoto = shownPhoto,
            guidanceOn = guidanceOn,
            autoProgress = { autoProgress },
            shutterScale = { shutterScale.value },
            thumbScale = { thumbPulse.value },
            onThumbPositioned = { thumbCenter = it },
            onShutter = { capture(false) },
            onShutterLong = { capture(true) },
            onFlip = vm::flipCamera,
            onToggleGuidance = vm::toggleGuidance,
            onOpenPhoto = {
                val intent = (shownPhoto ?: lastPhoto)?.let {
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(it, "image/*")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } ?: Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)
                runCatching { context.startActivity(intent) }
            },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp)
        )
    }

    if (showSettings) {
        SettingsDialog(o = options, onUpdate = vm::updateOptions, onDismiss = { showSettings = false })
    }
}

private fun isDirection(k: GuidanceKey?): Boolean =
    k == GuidanceKey.MOVE_LEFT || k == GuidanceKey.MOVE_RIGHT ||
        k == GuidanceKey.MOVE_UP || k == GuidanceKey.MOVE_DOWN

/**
 * ضبط التعريض الذكي المستمر: كل نصف ثانية يقارن سطوع الوجه (أو الإطار) بهدف يختلف حسب الوضع،
 * ويحرّك تعويض التعريض (EV) خطوة واحدة فقط لو الفرق كبير؛ فيعالج الإضاءة الخلفية والمشاهد المظلمة دون تذبذب.
 * الفوكس والـ AWB يظلان تلقائيين مستمرين من الكاميرا نفسها. يتعطّل عند تثبيت التعريض يدوياً.
 */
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
