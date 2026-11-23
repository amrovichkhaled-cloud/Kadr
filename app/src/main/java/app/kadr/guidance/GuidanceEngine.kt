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

/** دالة نقية: (الوضع + الميل + تحليل الإطار) -> أهم نصيحة حالياً (أو null لو الكادر تمام). */
object GuidanceEngine {

    // عتبات قابلة للضبط حسب التجربة
    private const val EDGE_MARGIN = 0.02f
    private const val TILT_WARN_DEG = 3f
    private const val TOO_CLOSE_WIDTH = 0.80f
    private const val TOO_FAR_WIDTH = 0.12f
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

        // الإضاءة
        val faceLuma = a.faceLuma
        if (faceMode && faceLuma != null && a.frameLuma - faceLuma > BACKLIGHT_DIFF && faceLuma < BACKLIGHT_FACE_MAX) {
            c += BACKLIGHT
        } else if (a.frameLuma < LOW_LIGHT_FRAME || (faceLuma != null && faceLuma < LOW_LIGHT_FACE)) {
            c += LOW_LIGHT
        }

        // الميل
        if (level.valid && !level.isLevel && abs(level.offsetDeg) > TILT_WARN_DEG) {
            c += when {
                mode != ShootMode.FLAT -> TILT
                level.offsetDeg > 35f -> FLAT_AIM
                else -> FLAT_TILT
            }
        }
        return c.minByOrNull { it.priority }   // التعادل: الأسبق في القائمة
    }

    private fun faceRules(mode: ShootMode, faces: List<FaceBox>, out: MutableList<GuidanceKey>) {
        val left = faces.any { it.left < EDGE_MARGIN }
        val right = faces.any { it.right > 1f - EDGE_MARGIN }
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

        if (mode == ShootMode.SELFIE && faces.size == 1) {
            val w = faces[0].width
            if (w > TOO_CLOSE_WIDTH) out += TOO_CLOSE else if (w < TOO_FAR_WIDTH) out += TOO_FAR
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
