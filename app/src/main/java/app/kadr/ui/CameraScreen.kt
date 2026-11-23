package app.kadr.ui

import android.content.Intent
import android.widget.Toast
import androidx.camera.core.ImageCapture
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.camera.core.CameraSelector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.kadr.KadrViewModel
import app.kadr.R
import app.kadr.camera.takePhoto

@Composable
fun CameraScreen(vm: KadrViewModel = viewModel()) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val mode by vm.mode.collectAsStateWithLifecycle()
    val lens by vm.lens.collectAsStateWithLifecycle()
    val guidanceOn by vm.guidanceOn.collectAsStateWithLifecycle()
    val guidance by vm.guidance.collectAsStateWithLifecycle()
    val isLevel by vm.isLevel.collectAsStateWithLifecycle()
    val hapticOn by vm.hapticOn.collectAsStateWithLifecycle()
    val lastPhoto by vm.lastPhoto.collectAsStateWithLifecycle()

    val imageCapture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
    }

    // اهتزاز خفيف لحظة الوصول للاتزان (اختياري عبر vm.setHaptic)
    LaunchedEffect(isLevel) {
        if (isLevel && guidanceOn && hapticOn) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        CameraPreview(
            lens = lens,
            guidanceOn = guidanceOn,
            imageCapture = imageCapture,
            onAnalysis = vm::onAnalysis,
            modifier = Modifier.fillMaxSize()
        )

        if (guidanceOn) {
            HorizonOverlay(mode = mode, tiltFlow = vm.tilt, levelFlow = vm.level)
        }

        Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ModeBar(selected = mode, onSelect = vm::setMode)
            Spacer(Modifier.height(12.dp))
            if (guidanceOn) GuidancePill(guidance)
        }

        BottomControls(
            lastPhoto = lastPhoto,
            guidanceOn = guidanceOn,
            onShutter = {
                imageCapture.takePhoto(
                    context = context,
                    mirror = lens == CameraSelector.LENS_FACING_FRONT,
                    onSaved = vm::onPhotoSaved,
                    onFailed = { Toast.makeText(context, R.string.capture_failed, Toast.LENGTH_SHORT).show() }
                )
            },
            onFlip = vm::flipCamera,
            onToggleGuidance = vm::toggleGuidance,
            onOpenPhoto = {
                lastPhoto?.let { uri ->
                    val intent = Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "image/*")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    runCatching { context.startActivity(intent) }
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp)
        )
    }
}
