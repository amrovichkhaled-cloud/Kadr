package app.kadr.guidance

import app.kadr.model.FaceBox
import app.kadr.model.FrameAnalysis
import app.kadr.model.GuidanceKey
import app.kadr.model.GuidanceKey.*
import app.kadr.model.LevelState
import app.kadr.model.ShootMode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * دالة نقية: (الوضع + الميل + تحليل الإطار) -> أهم نصيحة، أو GOOD لو الكادر مثالي، أو null لو لا رأي (مثلاً الموبايل مائل لفوق).
 * تقييم كل وضع:
 *  - تلقائي: قص الوجوه + توسط وجه منفرد (متساهل) + الاستواء + الإضاءة.
 *  - سيلفي: توسط الوجه + المسافة المناسبة + عدم قص الرأس + الإضاءة.
 *  - جماعي: احتواء كل الوجوه بهامش أكبر + توسط المجموعة + الازدحام.
 *  - مسطح/عنصر: الاستواء بالنسبة للسطح فقط (فقاعة) + الإضاءة.
 * ملاحظة: الكشف يعتمد على الوجوه، فاقتطاع الجسم أو الأطراف غير الوجه لا يمكن اكتشافه.
 */
object GuidanceEngine {

    private const val EDGE_MARGIN = 0.02f
    private const val GROUP_EDGE_MARGIN = 0.05f
    private const val TILT_WARN_DEG = 3f
    private const val TOO_CLOSE_WIDTH = 0.80f
    private const val TOO_FAR_WIDTH = 0.12f
    private const val SELFIE_CENTER_TOL = 0.15f
    private const val AUTO_CENTER_TOL = 0.28f
    private const val GROUP_CENTER_TOL = 0.20f
    private const val CROWDED_OVERLAP = 0.25f
    private const val BACKLIGHT_DIFF = 45f
    private const val BACKLIGHT_FACE_MAX = 110f
    private const val LOW_LIGHT_FRAME = 65f
    private const val LOW_LIGHT_FACE = 55f

    fun evaluate(mode: ShootMode, level: LevelState, a: FrameAnalysis): GuidanceKey? {
        val c = ArrayList<GuidanceKey>(4)
        val faceMode = mode != ShootMode.FLAT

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

        if (level.valid && !level.isLevel && abs(level.offsetDeg) > TILT_WARN_DEG) {
            c += when {
                mode != ShootMode.FLAT -> TILT
                level.offsetDeg > 35f -> FLAT_AIM
                else -> FLAT_TILT
            }
        }

        c.minByOrNull { it.priority }?.let { return it }

        val faceOk = !faceMode || mode == ShootMode.AUTO || a.faces.isNotEmpty()
        return if (level.valid && level.isLevel && faceOk) GOOD else null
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

        val main = faces.maxByOrNull { it.area } ?: return
        val mainOffset = abs((main.left + main.right) / 2f - 0.5f)

        when (mode) {
            ShootMode.SELFIE -> {
                if (faces.size == 1) {
                    if (main.width > TOO_CLOSE_WIDTH) out += TOO_CLOSE
                    else if (main.width < TOO_FAR_WIDTH) out += TOO_FAR
                }
                if (mainOffset > SELFIE_CENTER_TOL) out += CENTER
            }
            ShootMode.GROUP -> {
                if (faces.size == 1) {
                    out += FEW_FACES
                } else {
                    val groupCenter = (faces.minOf { it.left } + faces.maxOf { it.right }) / 2f
                    if (abs(groupCenter - 0.5f) > GROUP_CENTER_TOL) out += GROUP_CENTER
                }
            }
            ShootMode.AUTO -> {
                if (faces.size == 1 && mainOffset > AUTO_CENTER_TOL) out += CENTER
            }
            ShootMode.FLAT -> Unit
        }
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
