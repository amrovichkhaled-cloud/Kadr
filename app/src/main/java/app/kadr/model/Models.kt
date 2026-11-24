package app.kadr.model

import android.hardware.camera2.CaptureRequest
import androidx.annotation.StringRes
import app.kadr.R

enum class ShootMode(@StringRes val labelRes: Int) {
    AUTO(R.string.mode_auto),
    SELFIE(R.string.mode_selfie),
    GROUP(R.string.mode_group),
    FLAT(R.string.mode_flat)
}

enum class FlashMode(@StringRes val labelRes: Int) {
    OFF(R.string.flash_off), TORCH(R.string.flash_torch), AUTO(R.string.flash_auto)
}

enum class WbMode(@StringRes val labelRes: Int, val awb: Int) {
    AUTO(R.string.wb_auto, CaptureRequest.CONTROL_AWB_MODE_AUTO),
    DAYLIGHT(R.string.wb_daylight, CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT),
    CLOUDY(R.string.wb_cloudy, CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT),
    INCANDESCENT(R.string.wb_incandescent, CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT),
    FLUORESCENT(R.string.wb_fluorescent, CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT)
}

/** الوضع الاحترافي. كل عنصر يمكن تثبيته يدوياً بشكل مستقل، والباقي يفضل تلقائي. */
data class ProState(
    val smartAuto: Boolean = true,            // ضبط تعريض ذكي مستمر (يعمل فقط والتعريض تلقائي)
    val exposureManual: Boolean = false,
    val iso: Int = 200,
    val shutterNs: Long = 16_666_667L,        // 1/60
    val wb: WbMode = WbMode.AUTO,
    val focusManual: Boolean = false,
    val focusDiopter: Float = 0f              // 0 = ما لا نهاية
)

data class CameraOptions(
    val flash: FlashMode = FlashMode.OFF,
    val macro: Boolean = false,
    val autoCapture: Boolean = false,
    val autoDelayMs: Long = 1000L,
    val haptic: Boolean = true,
    val pro: ProState = ProState()
)

/** قدرات الكاميرا المربوطة حالياً (تُقرأ من Camera2 characteristics). */
data class CameraCaps(
    val hasFlash: Boolean = false,
    val manualExposure: Boolean = false,
    val isoMin: Int = 50,
    val isoMax: Int = 3200,
    val shutterMinNs: Long = 125_000L,        // 1/8000
    val shutterMaxNs: Long = 250_000_000L,    // 1/4 ثانية
    val minFocusDiopter: Float = 0f,          // 0 = تركيز ثابت
    val macroAf: Boolean = false,
    val awbModes: Set<Int> = emptySet()
)

/**
 * ميل الجهاز المحسوب من متجه الجاذبية (مُرشَّح).
 * rollDeg: ميل يمين/يسار والموبايل قائم (موجب = دوران مع عقارب الساعة).
 * flatDeg: زاوية الجهاز عن الوضع الأفقي (0 = مسطح والشاشة لفوق، 90 = قائم).
 * gx, gy: مركّبتا اتجاه "فوق" على محوري الجهاز (للفقاعة في وضع المسطح).
 */
data class DeviceTilt(val rollDeg: Float, val flatDeg: Float, val gx: Float, val gy: Float) {
    companion object { val Upright = DeviceTilt(0f, 90f, 0f, 1f) }
}

data class LevelState(
    val valid: Boolean = false,
    val isLevel: Boolean = false,
    val offsetDeg: Float = 0f
)

/** إحداثيات مطبّعة (0..1) داخل الجزء المرئي من المعاينة. قد تتعدّى 0..1 لو الوجه مقصوص. */
data class FaceBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val area get() = width.coerceAtLeast(0f) * height.coerceAtLeast(0f)
}

data class FrameAnalysis(
    val faces: List<FaceBox> = emptyList(),
    val frameLuma: Float = 128f,
    val faceLuma: Float? = null
) {
    companion object { val EMPTY = FrameAnalysis() }
}

enum class GuidanceKey(@StringRes val textRes: Int, val priority: Int) {
    STEP_BACK(R.string.g_step_back, 1),
    EDGE_LEFT(R.string.g_edge_left, 1),
    EDGE_RIGHT(R.string.g_edge_right, 1),
    EDGE_TOP(R.string.g_edge_top, 1),
    EDGE_BOTTOM(R.string.g_edge_bottom, 1),
    CROWDED(R.string.g_crowded, 2),
    TOO_CLOSE(R.string.g_too_close, 2),
    BACKLIGHT(R.string.g_backlight, 3),
    LOW_LIGHT(R.string.g_low_light, 3),
    TILT(R.string.g_tilt, 3),
    FLAT_TILT(R.string.g_flat_tilt, 3),
    FLAT_AIM(R.string.g_flat_aim, 3),
    CENTER(R.string.g_center, 4),
    GROUP_CENTER(R.string.g_group_center, 4),
    TOO_FAR(R.string.g_too_far, 4),
    FEW_FACES(R.string.g_few_faces, 5),
    NO_FACE(R.string.g_no_face, 5),
    /** "الكادر تمام — صوّر": الحالة الخضراء. */
    GOOD(R.string.g_good, 99)
}
