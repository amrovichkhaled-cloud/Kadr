package app.kadr.camera

import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.ColorSpaceTransform
import android.hardware.camera2.params.RggbChannelVector
import android.util.Range
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.MeteringPointFactory
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import app.kadr.model.AspectMode
import app.kadr.model.CameraCaps
import app.kadr.model.ProState
import app.kadr.model.WbMode
import java.util.concurrent.TimeUnit
import kotlin.math.ln
import kotlin.math.pow

fun ratioSelector(aspect: AspectMode = AspectMode.RATIO_4_3): ResolutionSelector =
    ResolutionSelector.Builder()
        .setAspectRatioStrategy(
            when (aspect) {
                AspectMode.RATIO_16_9 -> AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
                else -> AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
            }
        )
        .build()

fun createImageCapture(aspect: AspectMode = AspectMode.RATIO_4_3): ImageCapture = ImageCapture.Builder()
    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
    .setJpegQuality(98)
    .setResolutionSelector(
        ResolutionSelector.Builder()
            .setAspectRatioStrategy(
                when (aspect) {
                    AspectMode.RATIO_16_9 -> AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
                    else -> AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                }
            )
            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
            .build()
    )
    .build()

fun readCaps(camera: Camera): CameraCaps {
    val info = Camera2CameraInfo.from(camera.cameraInfo)
    val iso = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
    val exp = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
    val afModes = info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
    val awb = info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)
    val capab = info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
    val fpsRanges = info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
    val stabModes = info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
    val manualWb = capab?.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING) == true &&
        awb?.contains(CaptureRequest.CONTROL_AWB_MODE_OFF) == true
    val shutterMin = (exp?.lower ?: 125_000L).coerceAtLeast(125_000L)
    val shutterMax = (exp?.upper ?: 100_000_000L).coerceAtMost(250_000_000L).coerceAtLeast(shutterMin * 2)
    val zoomState = camera.cameraInfo.zoomState.value
    val supports60 = fpsRanges?.any { it.upper >= 60 } == true
    val supportsStab = stabModes?.any {
        it != CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
    } == true

    return CameraCaps(
        hasFlash = camera.cameraInfo.hasFlashUnit(),
        manualExposure = iso != null && exp != null,
        isoMin = iso?.lower ?: 100,
        isoMax = iso?.upper ?: 800,
        shutterMinNs = shutterMin,
        shutterMaxNs = shutterMax,
        minFocusDiopter = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f,
        macroAf = afModes?.contains(CaptureRequest.CONTROL_AF_MODE_MACRO) == true,
        awbModes = awb?.toSet() ?: emptySet(),
        manualWb = manualWb,
        minZoom = zoomState?.minZoomRatio ?: 1f,
        maxZoom = zoomState?.maxZoomRatio ?: 1f,
        supports60Fps = supports60,
        supportsStabilization = supportsStab
    )
}

fun applyProControls(
    camera: Camera,
    pro: ProState,
    macro: Boolean,
    macroDedicated: Boolean,
    caps: CameraCaps,
    aeLock: Boolean = false,
    videoMode: Boolean = false,
    fps60: Boolean = false,
    stabilization: Boolean = true
) {
    runCatching {
        val b = CaptureRequestOptions.Builder()
        if (pro.exposureManual && caps.manualExposure) {
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            b.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, pro.iso.coerceIn(caps.isoMin, caps.isoMax))
            b.setCaptureRequestOption(
                CaptureRequest.SENSOR_EXPOSURE_TIME, pro.shutterNs.coerceIn(caps.shutterMinNs, caps.shutterMaxNs)
            )
        }
        val ccm = AwbProbe.ccm
        val base = AwbProbe.gains
        if (pro.kelvinManual && caps.manualWb && ccm != null && base != null) {
            val rel = kelvinRelative(pro.kelvin)
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
            b.setCaptureRequestOption(CaptureRequest.COLOR_CORRECTION_MODE, CaptureRequest.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX)
            b.setCaptureRequestOption(CaptureRequest.COLOR_CORRECTION_TRANSFORM, ccm)
            b.setCaptureRequestOption(
                CaptureRequest.COLOR_CORRECTION_GAINS,
                RggbChannelVector(base.red * rel.first, base.greenEven, base.greenOdd, base.blue * rel.second)
            )
        } else if (pro.wb != WbMode.AUTO && pro.wb.awb in caps.awbModes) {
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, pro.wb.awb)
        }
        if (aeLock) {
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, true)
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, true)
        }
        if (pro.focusManual && caps.minFocusDiopter > 0f) {
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            b.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, pro.focusDiopter.coerceIn(0f, caps.minFocusDiopter))
        } else if (macro && !macroDedicated && caps.macroAf) {
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_MACRO)
        }
        if (videoMode) {
            if (fps60 && caps.supports60Fps) {
                b.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(60, 60))
            }
            if (caps.supportsStabilization) {
                b.setCaptureRequestOption(
                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                    if (stabilization) CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
                    else CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
                )
            }
        }
        Camera2CameraControl.from(camera.cameraControl).setCaptureRequestOptions(b.build())
    }
}

fun findMacroSelector(provider: ProcessCameraProvider): CameraSelector? = runCatching {
    fun back(i: CameraInfo) = Camera2CameraInfo.from(i)
        .getCameraCharacteristic(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
    fun minFocus(i: CameraInfo) = Camera2CameraInfo.from(i)
        .getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f

    val backs = provider.availableCameraInfos.filter { back(it) }
    if (backs.size < 2) return@runCatching null
    val main = backs.first()
    val best = backs.maxByOrNull { minFocus(it) } ?: return@runCatching null
    val bestId = Camera2CameraInfo.from(best).cameraId
    if (bestId == Camera2CameraInfo.from(main).cameraId) return@runCatching null
    if (minFocus(best) <= 0f || minFocus(best) < minFocus(main) * 1.5f) return@runCatching null

    CameraSelector.Builder()
        .requireLensFacing(CameraSelector.LENS_FACING_BACK)
        .addCameraFilter { list -> list.filter { Camera2CameraInfo.from(it).cameraId == bestId } }
        .build()
}.getOrNull()

object AwbProbe {
    @Volatile var gains: RggbChannelVector? = null
    @Volatile var ccm: ColorSpaceTransform? = null
    val callback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
            if (result.get(CaptureResult.CONTROL_AWB_MODE) == CaptureRequest.CONTROL_AWB_MODE_OFF) return
            val g = result.get(CaptureResult.COLOR_CORRECTION_GAINS)
            val m = result.get(CaptureResult.COLOR_CORRECTION_TRANSFORM)
            if (g != null && m != null) { gains = g; ccm = m }
        }
    }
}

fun createPreview(aspect: AspectMode = AspectMode.RATIO_4_3): Preview {
    val b = Preview.Builder().setResolutionSelector(ratioSelector(aspect))
    Camera2Interop.Extender(b).setSessionCaptureCallback(AwbProbe.callback)
    return b.build()
}

private fun kelvinRgb(k: Int): Triple<Double, Double, Double> {
    val t = k.coerceIn(1500, 12000) / 100.0
    val r = if (t <= 66) 255.0 else 329.698727446 * (t - 60).pow(-0.1332047592)
    val g = if (t <= 66) 99.4708025861 * ln(t) - 161.1195681661 else 288.1221695283 * (t - 60).pow(-0.0755148492)
    val b = if (t >= 66) 255.0 else if (t <= 19) 1.0 else 138.5177312231 * ln(t - 10) - 305.0447927307
    return Triple(r.coerceIn(1.0, 255.0), g.coerceIn(1.0, 255.0), b.coerceIn(1.0, 255.0))
}

private fun kelvinRelative(k: Int): Pair<Float, Float> {
    val (r, g, b) = kelvinRgb(k)
    val (r0, g0, b0) = kelvinRgb(5500)
    return Pair(((g / r) / (g0 / r0)).toFloat().coerceIn(0.5f, 2f), ((g / b) / (g0 / b0)).toFloat().coerceIn(0.5f, 2f))
}

fun focusAt(camera: Camera, factory: MeteringPointFactory, x: Float, y: Float, lock: Boolean) {
    runCatching {
        val p = factory.createPoint(x, y)
        val b = FocusMeteringAction.Builder(
            p, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB
        )
        if (lock) b.disableAutoCancel() else b.setAutoCancelDuration(5, TimeUnit.SECONDS)
        camera.cameraControl.startFocusAndMetering(b.build())
    }
}
