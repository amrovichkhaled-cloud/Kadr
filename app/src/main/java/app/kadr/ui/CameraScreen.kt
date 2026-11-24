package app.kadr.ui

import android.content.Intent
import android.os.SystemClock
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FilterVintage
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.kadr.KadrViewModel
import app.kadr.R
import app.kadr.camera.applyProControls
import app.kadr.camera.createImageCapture
import app.kadr.camera.takePhoto
import app.kadr.model.CameraCaps
import app.kadr.model.FlashMode
import app.kadr.model.FrameAnalysis
import app.kadr.model.GuidanceKey
import app.kadr.model.ShootMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlin.math.abs

@Composable
fun CameraScreen(vm: KadrViewModel = viewModel()) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val mode by vm.mode.collectAsStateWithLifecycle()
    val lens by vm.lens.collectAsStateWithLifecycle()
    val guidanceOn by vm.guidanceOn.collectAsStateWithLifecycle()
    val guidance by vm.guidance.collectAsStateWithLifecycle()
    val raw by vm.rawGuidance.collectAsStateWithLifecycle()
    val lastPhoto by vm.lastPhoto.collectAsStateWithLifecycle()
    val options by vm.options.collectAsStateWithLifecycle()

    var camera by remember { mutableStateOf<Camera?>(null) }
    var caps by remember { mutableStateOf(CameraCaps()) }
    var macroDedicated by remember { mutableStateOf(false) }
    var showPro by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    var fired by remember { mutableStateOf(false) }
    var autoProgress by remember { mutableFloatStateOf(0f) }

    val imageCapture = remember { createImageCapture() }
    val isFront = lens == CameraSelector.LENS_FACING_FRONT

    fun toast(@StringRes id: Int) = Toast.makeText(context, id, Toast.LENGTH_SHORT).show()

    val capture = {
        if (!capturing) {
            capturing = true
            imageCapture.takePhoto(
                context, isFront,
                onSaved = { vm.onPhotoSaved(it); capturing = false },
                onFailed = { capturing = false; toast(R.string.capture_failed) }
            )
        }
    }
    val captureNow by rememberUpdatedState(capture)

    // الفلاش: كشاف مستمر / تلقائي عند الالتقاط / إيقاف
    LaunchedEffect(camera, caps.hasFlash, options.flash) {
        val cam = camera ?: return@LaunchedEffect
        runCatching { cam.cameraControl.enableTorch(options.flash == FlashMode.TORCH && caps.hasFlash) }
        imageCapture.flashMode =
            if (options.flash == FlashMode.AUTO && caps.hasFlash) ImageCapture.FLASH_MODE_AUTO
            else ImageCapture.FLASH_MODE_OFF
    }

    // Pro + الماكرو (AF قريب) عبر Camera2 interop
    LaunchedEffect(camera, caps, options.pro, options.macro, macroDedicated) {
        camera?.let { applyProControls(it, options.pro, options.macro, macroDedicated, caps) }
    }

    LaunchedEffect(camera, options.macro) {
        if (options.macro && camera != null && !isFront) {
            toast(if (macroDedicated) R.string.macro_dedicated else R.string.macro_fallback)
        }
    }

    SmartAutoEffect(
        active = guidanceOn && options.pro.smartAuto && !options.pro.exposureManual,
        camera = camera, mode = mode, analysis = vm.analysis
    )

    // اهتزاز واحد عند الانتقال للحالة الخضراء (قابل للكتم من الإعدادات)
    LaunchedEffect(guidance) {
        if (guidance == GuidanceKey.GOOD && options.haptic) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    // الالتقاط التلقائي: عدّاد يبدأ والحالة الخضراء ظاهرة، ويُلغى فوراً (تقييم فوري) لو ضاعت.
    // بعد الالتقاط لا يتكرر إلا بعد خروج الكادر من الأخضر ثم عودته.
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
                start = SystemClock.elapsedRealtime()      // توقّف مؤقت أثناء الخلفية
                delay(200)
                continue
            }
            val p = (SystemClock.elapsedRealtime() - start) / total
            if (p >= 1f) break
            autoProgress = p
            delay(32)
        }
        autoProgress = 0f
        fired = true
        captureNow()
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // المعاينة 4:3 كاملة بدون قص = أعلى استفادة من المستشعر وصورة مطابقة لما تراه
        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).align(Alignment.Center)) {
            CameraPreview(
                lens = lens,
                macro = options.macro && !isFront,
                guidanceOn = guidanceOn,
                imageCapture = imageCapture,
                onAnalysis = vm::onAnalysis,
                onBound = { cam, c, dedicated -> camera = cam; caps = c; macroDedicated = dedicated },
                modifier = Modifier.fillMaxSize()
            )
            if (guidanceOn) GuideOverlay(mode, vm.tilt, vm.level)
        }

        Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ModeBar(selected = mode, onSelect = vm::setMode)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    icon = Icons.Rounded.Timer,
                    label = if (options.autoCapture) stringResource(R.string.s_seconds, formatSeconds(options.autoDelayMs))
                    else stringResource(R.string.tool_auto_capture),
                    active = options.autoCapture,
                    onClick = { vm.updateOptions { it.copy(autoCapture = !it.autoCapture) } }
                )
                ToolButton(
                    icon = Icons.Rounded.Tune,
                    label = stringResource(R.string.tool_pro),
                    active = showPro,
                    onClick = { showPro = !showPro }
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
            Spacer(Modifier.height(10.dp))
            if (guidanceOn) GuidancePill(guidance)
        }

        if (showPro) {
            ProPanel(
                pro = options.pro,
                caps = caps,
                onChange = vm::updatePro,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, bottom = 128.dp)
                    .heightIn(max = 340.dp)
            )
        }

        BottomControls(
            lastPhoto = lastPhoto,
            guidanceOn = guidanceOn,
            autoProgress = { autoProgress },
            onShutter = capture,
            onFlip = vm::flipCamera,
            onToggleGuidance = vm::toggleGuidance,
            onOpenPhoto = {
                val intent = lastPhoto?.let {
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
        SettingsDialog(
            haptic = options.haptic,
            onHaptic = { on -> vm.updateOptions { it.copy(haptic = on) } },
            onDismiss = { showSettings = false }
        )
    }
}

/**
 * ضبط التعريض الذكي المستمر: كل نصف ثانية يقارن سطوع الوجه (أو الإطار) بهدف يختلف حسب الوضع،
 * ويحرّك تعويض التعريض (EV) خطوة واحدة فقط لو الفرق كبير؛ فيعالج الإضاءة الخلفية والمشاهد المظلمة دون تذبذب.
 * الفوكس والـ AWB يظلان تلقائيين مستمرين من الكاميرا نفسها. يتعطّل عند تثبيت التعريض يدوياً.
 */
@Composable
private fun SmartAutoEffect(
    active: Boolean,
    camera: Camera?,
    mode: ShootMode,
    analysis: StateFlow<FrameAnalysis>
) {
    LaunchedEffect(active, camera, mode) {
        val cam = camera ?: return@LaunchedEffect
        val range = cam.cameraInfo.exposureState.exposureCompensationRange
        if (range.lower == 0 && range.upper == 0) return@LaunchedEffect
        if (!active) {
            runCatching { cam.cameraControl.setExposureCompensationIndex(0) }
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
