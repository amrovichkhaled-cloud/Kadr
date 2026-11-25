package app.kadr.guidance

import app.kadr.model.FaceBox
import app.kadr.model.FrameAnalysis
import app.kadr.model.GuidanceKey
import app.kadr.model.GuidanceKey.*
import app.kadr.model.LevelState
import app.kadr.model.Principle
import app.kadr.model.ShootMode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class GuideCtx(
    val principles: Set<Principle> = setOf(Principle.AUTO),
    val scan: Boolean = false,       // مسح مستندات فعّال (يُؤخذ فقط في وضع المسطح)
    val front: Boolean = false,
    /** المبدأ الذي ثبّته التتبّع الزمني في الوضع التلقائي (null = لا اقتراح). */
    val autoLock: Principle? = null
) {
    val isOff: Boolean get() = Principle.OFF in principles
    val isAuto: Boolean get() = !isOff && Principle.AUTO in principles
    val manual: List<Principle> get() = principles.filter { it != Principle.AUTO && it != Principle.OFF }
    val pinnedAngle: Principle? get() = manual.firstOrNull { it.isAngle }
    val dutch: Boolean get() = pinnedAngle == Principle.DUTCH
    val fixedAngle: Principle? get() = pinnedAngle?.takeIf { it != Principle.DUTCH }
    val comps: List<Principle> get() = if (isAuto) listOfNotNull(autoLock) else manual.filter { it.isComposition }
}

/**
 * دالة نقية: (الوضع + الاتزان المزدوج + تحليل الإطار + السياق) -> أهم نصيحة، أو GOOD لو الكادر مثالي،
 * أو null لو لا رأي. GOOD يتطلب: اتزان أفقي ورأسي، لا قص/إغماض/ازدحام/إضاءة سيئة، وتكوين مُرضٍ.
 * ملاحظة: الكشف يعتمد على الوجوه، فاقتطاع الجسم أو الأطراف غير الوجه لا يمكن اكتشافه.
 */
object GuidanceEngine {

    private const val EDGE_MARGIN = 0.02f
    private const val GROUP_EDGE_MARGIN = 0.05f
    private const val TILT_WARN_DEG = 2.5f
    private const val SCAN_FLAT_WARN_DEG = 8f
    private const val SCAN_FLAT_OK_DEG = 6f
    private const val TOO_CLOSE_WIDTH = 0.80f
    private const val TOO_FAR_WIDTH = 0.12f
    private const val CROWDED_OVERLAP = 0.25f
    private const val BACKLIGHT_DIFF = 45f
    private const val BACKLIGHT_FACE_MAX = 110f
    private const val LOW_LIGHT_FRAME = 65f
    private const val LOW_LIGHT_FACE = 55f

    fun evaluate(mode: ShootMode, level: LevelState, a: FrameAnalysis, ctx: GuideCtx): GuidanceKey? {
        val c = ArrayList<GuidanceKey>(6)
        val faceMode = mode != ShootMode.FLAT
        val scanMode = mode == ShootMode.FLAT && ctx.scan
        val dutch = faceMode && ctx.dutch
        val anglePinned = faceMode && ctx.fixedAngle != null

        if (faceMode) {
            if (a.faces.isNotEmpty()) faceRules(mode, a.faces, c)
            else if (mode != ShootMode.AUTO) c += NO_FACE
        }

        val faceLuma = a.faceLuma
        if (faceMode && faceLuma != null && a.frameLuma - faceLuma > BACKLIGHT_DIFF && faceLuma < BACKLIGHT_FACE_MAX) {
            c += BACKLIGHT
        } else if (a.frameLuma < LOW_LIGHT_FRAME || (faceLuma != null && faceLuma < LOW_LIGHT_FACE)) {
            c += LOW_LIGHT
        }

        // الاتزان المزدوج
        if (level.valid) {
            if (mode == ShootMode.FLAT) {
                val warn = if (scanMode) SCAN_FLAT_WARN_DEG else TILT_WARN_DEG
                if (!level.isLevel && level.offsetDeg > warn) c += flatKey(level)
            } else {
                val roll = abs(level.offsetDeg)
                if (dutch) {
                    if (roll < 8f) c += DUTCH_MORE else if (roll > 25f) c += DUTCH_LESS
                } else if (!level.rollOk && roll > TILT_WARN_DEG) {
                    c += TILT
                }
                if (!anglePinned && !level.pitchOk && abs(level.pitchDev) > TILT_WARN_DEG) {
                    c += if (level.pitchDev > 0f) PITCH_AWAY else PITCH_TOWARD
                }
            }
        }

        if (scanMode) {
            val d = a.doc
            if (d == null) c += DOC_NONE
            else if (d.touchesEdge) c += DOC_CROPPED
            else if (d.areaFrac < 0.35f) c += DOC_FAR
        }

        if (faceMode) CompositionEngine.hint(mode, level, a, ctx)?.let { c += it.first }

        c.minByOrNull { it.priority }?.let { return it }

        val faceOk = !faceMode || mode == ShootMode.AUTO || a.faces.isNotEmpty()
        val levelOk = when {
            !level.valid -> false
            mode == ShootMode.FLAT -> if (scanMode) level.offsetDeg < SCAN_FLAT_OK_DEG else level.isLevel
            else -> {
                CompositionEngine.rollOk(level, ctx) && CompositionEngine.pitchOk(level, ctx)
            }
        }
        val docOk = !scanMode || a.doc != null
        return if (levelOk && faceOk && docOk) GOOD else null
    }

    /** ميزان المسطح الثنائي: يوجّه لخفض الجهة المرتفعة على المحور الأكبر ميلاً. */
    private fun flatKey(level: LevelState): GuidanceKey = when {
        level.offsetDeg > 35f -> FLAT_AIM
        abs(level.gy) >= abs(level.gx) -> if (level.gy > 0f) FLAT_TOP else FLAT_BOTTOM
        else -> if (level.gx > 0f) FLAT_RIGHT else FLAT_LEFT
    }

    private fun faceRules(mode: ShootMode, faces: List<FaceBox>, out: MutableList<GuidanceKey>) {
        val side = if (mode == ShootMode.GROUP) GROUP_EDGE_MARGIN else EDGE_MARGIN
        val left = faces.any { it.left < side }
        val right = faces.any { it.right > 1f - side }
        val top = faces.any { it.top < EDGE_MARGIN }
        val bottom = faces.any { it.bottom > 1f - EDGE_MARGIN }
        val sides = listOf(left, right, top, bottom).count { it }

        when {
            sides >= 2 -> out += STEP_BACK
            left -> out += EDGE_LEFT
            right -> out += EDGE_RIGHT
            top -> out += EDGE_TOP
            bottom -> out += EDGE_BOTTOM
        }

        if (faces.size >= 2 && hasCrowding(faces)) out += CROWDED

        // إغماض/غمزة: يلغي العدّاد فوراً ويعيده بعد ثبات الكادر من جديد
        if ((mode == ShootMode.SELFIE || mode == ShootMode.GROUP) && faces.any { it.eyesClosed }) out += EYES_CLOSED

        val main = faces.maxByOrNull { it.area } ?: return
        if (mode == ShootMode.SELFIE && faces.size == 1) {
            if (main.width > TOO_CLOSE_WIDTH) out += TOO_CLOSE
            else if (main.width < TOO_FAR_WIDTH) out += TOO_FAR
        }
        if (mode == ShootMode.GROUP && faces.size == 1) out += FEW_FACES
    }

    private fun hasCrowding(faces: List<FaceBox>): Boolean {
        for (i in faces.indices) for (j in i + 1 until faces.size) {
            if (overlapRatio(faces[i], faces[j]) > CROWDED_OVERLAP) return true
        }
        return false
    }

    private fun overlapRatio(a: FaceBox, b: FaceBox): Float {
        val w = min(a.right, b.right) - max(a.left, b.left)
        val h = min(a.bottom, b.bottom) - max(a.top, b.top)
        if (w <= 0f || h <= 0f) return 0f
        val smaller = min(a.area, b.area)
        return if (smaller <= 0f) 0f else (w * h) / smaller
    }
}
