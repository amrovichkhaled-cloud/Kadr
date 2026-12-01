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

/** مبادئ التكوين وزوايا التصوير. AUTO = اختيار تلقائي، OFF = بدون مبادئ. */
enum class Principle(@StringRes val labelRes: Int) {
    AUTO(R.string.p_auto), OFF(R.string.p_off),
    PARALLEL(R.string.p_parallel), SYMMETRY(R.string.p_symmetry), THIRDS(R.string.p_thirds),
    LEADING(R.string.p_leading), NEGATIVE(R.string.p_negative), FRAME(R.string.p_frame),
    EYE(R.string.a_eye), LOW(R.string.a_low), HIGH(R.string.a_high), DUTCH(R.string.a_dutch);

    val isAngle: Boolean get() = this == EYE || this == LOW || this == HIGH || this == DUTCH
    val isComposition: Boolean get() = !isAngle && this != AUTO && this != OFF

    /** مبدآن لا يجتمعان: الأثلاث (عنصر خارج المنتصف) ضد التماثل (منتصف)، والإطار ضد الفضاء السلبي. */
    private fun clashes(o: Principle) =
        (this == THIRDS && o == SYMMETRY) || (this == SYMMETRY && o == THIRDS) ||
            (this == FRAME && o == NEGATIVE) || (this == NEGATIVE && o == FRAME)

    companion object {
        const val MAX_COMBO = 3

        /** اختيار متعدد: تلقائي/بدون حصريان، زاوية واحدة فقط، التعارضات تُستبدل، وحد أقصى 3. */
        fun toggle(cur: Set<Principle>, p: Principle): Set<Principle> {
            if (p == AUTO || p == OFF) return setOf(p)
            val base = cur.filter { it != AUTO && it != OFF }.toMutableList()
            if (p in base) {
                base.remove(p)
                return if (base.isEmpty()) setOf(AUTO) else base.toSet()
            }
            if (p.isAngle) base.removeAll { it.isAngle }
            base.removeAll { it.clashes(p) }
            while (base.size >= MAX_COMBO) base.removeAt(0)
            base += p
            return base.toSet()
        }
    }
}

enum class ScanFilter(@StringRes val labelRes: Int) {
    BW(R.string.scan_bw), COLOR(R.string.scan_color), NATURAL(R.string.scan_natural)
}

enum class WatermarkStyle(@StringRes val labelRes: Int) {
    KADR(R.string.wm_kadr), DATE(R.string.wm_date), MODE(R.string.wm_mode), ALL(R.string.wm_all)
}

enum class VolumeAction(@StringRes val labelRes: Int) {
    OFF(R.string.vol_off), SHUTTER(R.string.vol_shutter), AUTO_TOGGLE(R.string.vol_auto)
}

data class ProState(
    val smartAuto: Boolean = true,
    val exposureManual: Boolean = false,
    val iso: Int = 200,
    val shutterNs: Long = 16_666_667L,
    val wb: WbMode = WbMode.AUTO,
    val focusManual: Boolean = false,
    val focusDiopter: Float = 0f,
    val kelvinManual: Boolean = false,
    val kelvin: Int = 5500
)

data class CameraOptions(
    val flash: FlashMode = FlashMode.AUTO,          // الافتراضي: تلقائي عند كل فتح للتطبيق
    val macro: Boolean = false,
    val autoCapture: Boolean = false,
    val autoDelayMs: Long = 1000L,
    val haptic: Boolean = true,
    val dirHaptic: Boolean = false,
    val principles: Set<Principle> = setOf(Principle.AUTO),
    val scan: Boolean = false,
    val scanFilter: ScanFilter = ScanFilter.BW,
    val watermark: Boolean = false,
    val wmStyle: WatermarkStyle = WatermarkStyle.KADR,
    val volume: VolumeAction = VolumeAction.OFF,
    val pro: ProState = ProState(),
    val enhance: Boolean = true,      // تحسين الجودة بعد الالتقاط (افتراضي مفعّل)
    val hdr: Boolean = false,         // HDR الأصلي (Extension) لو مدعوم + رفع الظلال برمجياً
    val bestShot: Boolean = false,    // اللقطة الأنقى: 3 إطارات واختيار الأحد
    val histogram: Boolean = false,   // هستوجرام سطوع حي على المعاينة
    val zebra: Boolean = false,       // زيبرا: خطوط على الأماكن المحروقة في الإضاءة
    val golden: Boolean = false       // خطوط النسبة الذهبية فوق المعاينة
)

data class CameraCaps(
    val hasFlash: Boolean = false,
    val manualExposure: Boolean = false,
    val isoMin: Int = 50,
    val isoMax: Int = 3200,
    val shutterMinNs: Long = 125_000L,
    val shutterMaxNs: Long = 250_000_000L,
    val minFocusDiopter: Float = 0f,
    val macroAf: Boolean = false,
    val awbModes: Set<Int> = emptySet(),
    val manualWb: Boolean = false
)

data class DeviceTilt(val rollDeg: Float, val flatDeg: Float, val gx: Float, val gy: Float) {
    companion object { val Upright = DeviceTilt(0f, 90f, 0f, 1f) }
}

/**
 * حالة الاتزان المزدوج.
 * غير المسطح: offsetDeg = Roll (أفقي)، pitchDev = flatDeg-90 (رأسي: موجب = أعلى الهاتف مائل ناحية المستخدم).
 * المسطح: offsetDeg = زاوية الميل الكلية عن السطح الأفقي، و gx/gy مركّبتا الميل على المحورين.
 */
data class LevelState(
    val valid: Boolean = false,
    val isLevel: Boolean = false,
    val offsetDeg: Float = 0f,
    val flatDeg: Float = 90f,
    val pitchDev: Float = 0f,
    val rollOk: Boolean = false,
    val pitchOk: Boolean = false,
    val gx: Float = 0f,
    val gy: Float = 0f
)

data class FaceBox(
    val left: Float, val top: Float, val right: Float, val bottom: Float,
    val eyesClosed: Boolean = false
) {
    val width get() = right - left
    val height get() = bottom - top
    val area get() = width.coerceAtLeast(0f) * height.coerceAtLeast(0f)
}

/** إحصاءات مشهد خفيفة من شبكة سطوع 80×60 (بإحداثيات الشاشة). */
data class SceneStats(
    val lineDevDeg: Float,        // انحراف الخطوط المسيطرة عن الأفقي/الرأسي
    val lineStrength: Float,      // 0..1 قوة انتظام الخطوط على المحاور
    val verticalBias: Float,      // 0..1 غلبة الخطوط الرأسية (مباني)
    val diagShare: Float,         // نسبة الخطوط القطرية (خطوط قائدة)
    val symV: Float, val symVOffset: Float,
    val symH: Float, val symHOffset: Float,
    val subjectX: Float, val subjectY: Float,
    val subjectSpread: Float, val subjectStrength: Float,
    val emptiness: Float,         // نسبة المساحة الفارغة (فضاء سلبي)
    val framed: Boolean           // إطار داخل إطار
)

/** رباعي المستند بإحداثيات مطبّعة بالترتيب: أعلى-يسار، أعلى-يمين، أسفل-يمين، أسفل-يسار. */
data class DocQuad(
    val points: List<Pair<Float, Float>>,
    val areaFrac: Float,
    val touchesEdge: Boolean
)

data class FrameAnalysis(
    val faces: List<FaceBox> = emptyList(),
    val frameLuma: Float = 128f,
    val faceLuma: Float? = null,
    val scene: SceneStats? = null,
    val doc: DocQuad? = null,
    val geo: SceneGeometry? = null,
    val hist: List<Int> = emptyList(),   // هستوجرام سطوع حي: 32 خانة من شبكة 80×60
    val hot: List<Int> = emptyList()      // خلايا محروقة (سطوع ≥ 245) بنفس الشبكة، للزيبرا
) {
    companion object { val EMPTY = FrameAnalysis() }
}

enum class GuidanceKey(@StringRes val textRes: Int, val priority: Int) {
    STEP_BACK(R.string.g_step_back, 1),
    EDGE_LEFT(R.string.g_edge_left, 1),
    EDGE_RIGHT(R.string.g_edge_right, 1),
    EDGE_TOP(R.string.g_edge_top, 1),
    EDGE_BOTTOM(R.string.g_edge_bottom, 1),
    EYES_CLOSED(R.string.g_eyes, 2),
    CROWDED(R.string.g_crowded, 2),
    TOO_CLOSE(R.string.g_too_close, 2),
    DOC_NONE(R.string.g_doc_none, 2),
    DOC_CROPPED(R.string.g_doc_cropped, 2),
    DOC_FAR(R.string.g_doc_far, 2),
    BACKLIGHT(R.string.g_backlight, 3),
    LOW_LIGHT(R.string.g_low_light, 3),
    TILT(R.string.g_tilt, 3),
    PITCH_TOWARD(R.string.g_pitch_toward, 3),
    PITCH_AWAY(R.string.g_pitch_away, 3),
    LINES_TILT(R.string.g_lines_tilt, 3),
    DUTCH_MORE(R.string.g_dutch_more, 3),
    DUTCH_LESS(R.string.g_dutch_less, 3),
    FLAT_AIM(R.string.g_flat_aim, 3),
    FLAT_TOP(R.string.g_flat_top, 3),
    FLAT_BOTTOM(R.string.g_flat_bottom, 3),
    FLAT_LEFT(R.string.g_flat_left, 3),
    FLAT_RIGHT(R.string.g_flat_right, 3),
    ANGLE_UP(R.string.g_angle_up, 4),
    ANGLE_DOWN(R.string.g_angle_down, 4),
    MOVE_LEFT(R.string.g_move_left, 4),
    MOVE_RIGHT(R.string.g_move_right, 4),
    MOVE_UP(R.string.g_move_up, 4),
    MOVE_DOWN(R.string.g_move_down, 4),
    MOVE_CLOSER(R.string.g_move_closer, 4),
    MOVE_FARTHER(R.string.g_move_farther, 4),
    TOO_FAR(R.string.g_too_far, 4),
    FEW_FACES(R.string.g_few_faces, 5),
    NO_FACE(R.string.g_no_face, 5),
    /** "الكادر تمام — صوّر": الحالة الخضراء. */
    GOOD(R.string.g_good, 99)
}
