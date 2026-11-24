package app.kadr.camera

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import app.kadr.model.CameraCaps
import app.kadr.model.ProState
import app.kadr.model.WbMode

/** 4:3 للمعاينة والتحليل: أكبر مساحة من المستشعر، وتطابق صورة الالتقاط بدون قص. */
fun ratio43Selector(): ResolutionSelector = ResolutionSelector.Builder()
    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
    .build()

/** التقاط بأعلى دقة متاحة للكاميرا (غالباً 12MP+ أي أعلى بكثير من FHD) وأعلى جودة JPEG وتقليل تشويش. */
fun createImageCapture(): ImageCapture = ImageCapture.Builder()
    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
    .setResolutionSelector(
        ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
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
    val shutterMin = (exp?.lower ?: 125_000L).coerceAtLeast(125_000L)
    val shutterMax = (exp?.upper ?: 100_000_000L).coerceAtMost(250_000_000L).coerceAtLeast(shutterMin * 2)
    return CameraCaps(
        hasFlash = camera.cameraInfo.hasFlashUnit(),
        manualExposure = iso != null && exp != null,
        isoMin = iso?.lower ?: 100,
        isoMax = iso?.upper ?: 800,
        shutterMinNs = shutterMin,
        shutterMaxNs = shutterMax,
        minFocusDiopter = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f,
        macroAf = afModes?.contains(CaptureRequest.CONTROL_AF_MODE_MACRO) == true,
        awbModes = awb?.toSet() ?: emptySet()
    )
}

/** يطبّق القيم اليدوية عبر Camera2 interop. الباقي يبقى تلقائياً. الاستدعاء يستبدل أي خيارات سابقة بالكامل. */
fun applyProControls(camera: Camera, pro: ProState, macro: Boolean, macroDedicated: Boolean, caps: CameraCaps) {
    runCatching {
        val b = CaptureRequestOptions.Builder()
        if (pro.exposureManual && caps.manualExposure) {
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            b.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, pro.iso.coerceIn(caps.isoMin, caps.isoMax))
            b.setCaptureRequestOption(
                CaptureRequest.SENSOR_EXPOSURE_TIME, pro.shutterNs.coerceIn(caps.shutterMinNs, caps.shutterMaxNs)
            )
        }
        if (pro.wb != WbMode.AUTO && pro.wb.awb in caps.awbModes) {
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, pro.wb.awb)
        }
        if (pro.focusManual && caps.minFocusDiopter > 0f) {
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            b.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, pro.focusDiopter.coerceIn(0f, caps.minFocusDiopter))
        } else if (macro && !macroDedicated && caps.macroAf) {
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_MACRO)
        }
        Camera2CameraControl.from(camera.cameraControl).setCaptureRequestOptions(b.build())
    }
}

/**
 * يدوّر على كاميرات الخلف المكشوفة لـ CameraX عن كاميرا أقرب تركيز (عدسة ماكرو/ألترا وايد بتركيز قريب).
 * يرجّع null لو مفيش كاميرا أفضل بوضوح، فيستخدم التطبيق الكاميرا الرئيسية بأقرب تركيز.
 */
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
