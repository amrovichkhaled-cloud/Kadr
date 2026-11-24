package app.kadr.guidance

import app.kadr.model.FrameAnalysis
import app.kadr.model.GuidanceKey
import app.kadr.model.LevelState
import app.kadr.model.Principle
import app.kadr.model.ShootMode
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * محرك مبادئ التكوين: يختار المبدأ الأنسب (أو يلتزم بالمثبَّت) ويحوّل خطأ التكوين إلى اتجاه حركة واضح.
 * اتجاه الحركة بمنظور المستخدم: لو الهدف يمين نقطة التكوين المطلوبة => حرّك الكاميرا يميناً (فيتحرك المشهد لليسار).
 */
object CompositionEngine {

    data class Info(val principle: Principle?, val angle: Principle?, val suggested: Principle?)

    private const val TOL = 0.09f

    /** ميل الكاميرا لأعلى بالدرجات (موجب = تنظر لفوق). الأمامية معكوسة. */
    fun pitchUp(level: LevelState, front: Boolean): Float = if (front) -level.pitchDev else level.pitchDev

    fun angleOk(p: Principle, up: Float): Boolean = when (p) {
        Principle.EYE -> abs(up) <= 12f
        Principle.LOW -> up >= 15f
        Principle.HIGH -> up <= -15f
        else -> true
    }

    fun angle(mode: ShootMode, level: LevelState, front: Boolean): Principle? {
        if (!level.valid) return null
        if (mode == ShootMode.FLAT) return if (level.flatDeg < 25f) Principle.HIGH else null
        val up = pitchUp(level, front)
        return when {
            abs(level.offsetDeg) in 8f..30f -> Principle.DUTCH
            up > 15f -> Principle.LOW
            up < -15f -> Principle.HIGH
            else -> Principle.EYE
        }
    }

    /** المبدأ الفعّال: المثبَّت من المستخدم أو المختار تلقائياً من تحليل المشهد. */
    fun active(mode: ShootMode, a: FrameAnalysis, ctx: GuideCtx): Principle? {
        if (mode == ShootMode.FLAT) return null
        when (ctx.principle) {
            Principle.OFF -> return null
            Principle.AUTO -> Unit
            else -> return ctx.principle
        }
        if (a.faces.isNotEmpty()) return Principle.THIRDS
        val s = a.scene ?: return Principle.THIRDS
        return when {
            max(s.symV, s.symH) > 0.82f -> Principle.SYMMETRY
            s.lineStrength > 0.5f -> Principle.PARALLEL
            s.diagShare > 0.45f -> Principle.LEADING
            s.framed -> Principle.FRAME
            s.emptiness > 0.6f && s.subjectStrength > 0.35f -> Principle.NEGATIVE
            else -> Principle.THIRDS
        }
    }

    fun describe(mode: ShootMode, level: LevelState, a: FrameAnalysis, ctx: GuideCtx): Info {
        val s = a.scene
        val suggested = when {
            mode == ShootMode.FLAT -> Principle.HIGH
            mode == ShootMode.SELFIE -> Principle.HIGH
            s != null && s.verticalBias > 0.65f && s.lineStrength > 0.5f -> Principle.LOW
            else -> Principle.EYE
        }
        return Info(active(mode, a, ctx), angle(mode, level, ctx.front), suggested)
    }

    fun hint(mode: ShootMode, level: LevelState, a: FrameAnalysis, ctx: GuideCtx): GuidanceKey? {
        val p = active(mode, a, ctx) ?: return null
        val s = a.scene
        when (p) {
            Principle.EYE, Principle.LOW, Principle.HIGH -> return angleHint(p, level, ctx.front)
            Principle.PARALLEL ->
                return if (s != null && s.lineStrength > 0.4f && abs(s.lineDevDeg) > 2.5f) GuidanceKey.LINES_TILT else null
            Principle.SYMMETRY -> return s?.let { symmetryHint(it.symV, it.symVOffset, it.symH, it.symHOffset) }
            else -> Unit
        }
        val subject = subject(mode, a) ?: return null
        val sx = subject.first
        val sy = subject.second

        val targets: List<Pair<Float, Float>> = when {
            mode == ShootMode.SELFIE -> listOf(0.5f to 0.40f)
            mode == ShootMode.GROUP -> listOf(0.5f to sy)
            p == Principle.FRAME -> listOf(0.5f to 0.5f)
            else -> listOf(
                0.5f to 0.5f, 1f / 3f to 1f / 3f, 2f / 3f to 1f / 3f, 1f / 3f to 2f / 3f, 2f / 3f to 2f / 3f
            )
        }
        val t = targets.minByOrNull { hypot(it.first - sx, it.second - sy) } ?: return null
        val dx = sx - t.first
        val dy = sy - t.second
        val tolX = if (mode == ShootMode.SELFIE) 0.15f else TOL
        val tolY = if (mode == ShootMode.SELFIE) 0.14f else TOL

        if (abs(dx) <= tolX && abs(dy) <= tolY) {
            return if (p == Principle.NEGATIVE && s != null && s.subjectSpread > 0.34f) GuidanceKey.MOVE_FARTHER else null
        }
        return if (abs(dx) / tolX >= abs(dy) / tolY) {
            if (dx > 0f) GuidanceKey.MOVE_RIGHT else GuidanceKey.MOVE_LEFT
        } else {
            if (dy > 0f) GuidanceKey.MOVE_DOWN else GuidanceKey.MOVE_UP
        }
    }

    private fun angleHint(p: Principle, level: LevelState, front: Boolean): GuidanceKey? {
        if (!level.valid) return null
        val up = pitchUp(level, front)
        return when (p) {
            Principle.EYE -> if (up > 12f) GuidanceKey.ANGLE_DOWN else if (up < -12f) GuidanceKey.ANGLE_UP else null
            Principle.LOW -> if (up < 15f) GuidanceKey.ANGLE_UP else null
            Principle.HIGH -> if (up > -15f) GuidanceKey.ANGLE_DOWN else null
            else -> null
        }
    }

    private fun symmetryHint(symV: Float, offV: Float, symH: Float, offH: Float): GuidanceKey? {
        val vertical = symV >= symH
        val score = if (vertical) symV else symH
        if (score < 0.75f) return null
        val off = if (vertical) offV else offH
        if (abs(off) < 0.03f) return null
        return if (vertical) {
            if (off > 0f) GuidanceKey.MOVE_RIGHT else GuidanceKey.MOVE_LEFT
        } else {
            if (off > 0f) GuidanceKey.MOVE_DOWN else GuidanceKey.MOVE_UP
        }
    }

    /** نقطة الموضوع: وجه (أو مركز المجموعة) لو موجود، وإلا مركز ثقل الحواف لو واضح. */
    private fun subject(mode: ShootMode, a: FrameAnalysis): Pair<Float, Float>? {
        val faces = a.faces
        if (faces.isNotEmpty()) {
            if (mode == ShootMode.GROUP) {
                val sx = (faces.minOf { it.left } + faces.maxOf { it.right }) / 2f
                val sy = faces.map { (it.top + it.bottom) / 2f }.average().toFloat()
                return sx to sy
            }
            val main = faces.maxByOrNull { it.area } ?: return null
            return (main.left + main.right) / 2f to (main.top + main.bottom) / 2f
        }
        val s = a.scene ?: return null
        return if (s.subjectStrength >= 0.35f) s.subjectX to s.subjectY else null
    }
}
