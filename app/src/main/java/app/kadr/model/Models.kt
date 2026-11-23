package app.kadr.model

import androidx.annotation.StringRes
import app.kadr.R

enum class ShootMode(@StringRes val labelRes: Int) {
    AUTO(R.string.mode_auto),
    SELFIE(R.string.mode_selfie),
    GROUP(R.string.mode_group),
    FLAT(R.string.mode_flat)
}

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
    val valid: Boolean = false,      // هل القياس منطقي في الوضع الحالي؟
    val isLevel: Boolean = false,    // متزن (مع hysteresis)
    val offsetDeg: Float = 0f        // الانحراف الموقّع لرسم الخط
)

/** إحداثيات مطبّعة (0..1) داخل الجزء المرئي من المعاينة. قد تتعدّى 0..1 لو الوجه مقصوص. */
data class FaceBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val area get() = width.coerceAtLeast(0f) * height.coerceAtLeast(0f)
}

data class FrameAnalysis(
    val faces: List<FaceBox> = emptyList(),
    val frameLuma: Float = 128f,     // متوسط السطوع 0..255
    val faceLuma: Float? = null      // متوسط سطوع الوجوه (لو في وجوه)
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
    TOO_FAR(R.string.g_too_far, 4),
    NO_FACE(R.string.g_no_face, 5)
}
