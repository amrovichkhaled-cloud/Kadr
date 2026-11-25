package app.kadr.guidance

import app.kadr.model.FrameAnalysis
import app.kadr.model.GuidanceKey
import app.kadr.model.LevelState
import app.kadr.model.Principle
import app.kadr.model.ShootMode
import kotlin.math.abs
import kotlin.math.hypot

/**
 * محرك المبادئ: يقيّم كل مبدأ مختار على حدة (تحقق؟ ما الحركة المطلوبة؟) ويجمعها في نصيحة واحدة.
 * اتجاه الحركة بمنظور المستخدم: لو الهدف يمين نقطة التكوين المطلوبة => حرّك الكاميرا يميناً.
 */
object CompositionEngine {

    /** [evidence] = هل رأى التطبيق فعلاً ما يخص المبدأ في المشهد؟ [ok] = متحقق فعلاً (يتطلب دليلاً). */
    data class Result(val principle: Principle, val ok: Boolean, val key: GuidanceKey?, val evidence: Boolean)

    private const val TOL = 0.09f
    private val THIRDS_POINTS = listOf(
        0.5f to 0.5f, 1f / 3f to 1f / 3f, 2f / 3f to 1f / 3f, 1f / 3f to 2f / 3f, 2f / 3f to 2f / 3f
    )

    /** ميل الكاميرا لأعلى بالدرجات (موجب = تنظر لفوق). الأمامية معكوسة. */
    fun pitchUp(level: LevelState, front: Boolean): Float = if (front) -level.pitchDev else level.pitchDev

    fun angleOk(p: Principle, up: Float): Boolean = when (p) {
        Principle.EYE -> abs(up) <= 12f
        Principle.LOW -> up >= 15f
        Principle.HIGH -> up <= -15f
        else -> true
    }

    /** نطاق pitchDev المقبول للزاوية (لتظليل شريط الميزان الرأسي). */
    fun angleBand(p: Principle, front: Boolean): ClosedFloatingPointRange<Float>? {
        val (lo, hi) = when (p) {
            Principle.EYE -> -12f to 12f
            Principle.LOW -> 15f to 40f
            Principle.HIGH -> -40f to -15f
            else -> return null
        }
        return if (front) -hi..-lo else lo..hi
    }

    fun rollOk(level: LevelState, ctx: GuideCtx): Boolean =
        if (ctx.dutch) abs(level.offsetDeg) in 8f..25f else level.rollOk

    fun pitchOk(level: LevelState, ctx: GuideCtx): Boolean =
        ctx.fixedAngle?.let { angleOk(it, pitchUp(level, ctx.front)) } ?: level.pitchOk

    /** نقطة الموضوع: وجه (أو مركز المجموعة) لو موجود، وإلا مركز ثقل الحواف لو واضح. */
    fun subject(mode: ShootMode, a: FrameAnalysis): Pair<Float, Float>? {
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

    /** نقطة الهدف الأقرب للموضوع حسب الوضع والمبدأ. */
    fun target(p: Principle, mode: ShootMode, subject: Pair<Float, Float>, frameCenter: Pair<Float, Float>?): Pair<Float, Float> = when {
        mode == ShootMode.SELFIE -> 0.5f to 0.40f
        mode == ShootMode.GROUP -> 0.5f to subject.second
        p == Principle.FRAME -> frameCenter ?: (0.5f to 0.5f)
        else -> THIRDS_POINTS.minByOrNull { hypot(it.first - subject.first, it.second - subject.second) }!!
    }

    fun evaluate(p: Principle, mode: ShootMode, level: LevelState, a: FrameAnalysis, ctx: GuideCtx): Result {
        val s = a.scene
        val geo = a.geo
        return when (p) {
            Principle.EYE, Principle.LOW, Principle.HIGH -> {
                val k = angleHint(p, level, ctx.front)
                Result(p, level.valid && k == null, k, level.valid)
            }
            Principle.DUTCH -> Result(p, level.valid && abs(level.offsetDeg) in 8f..25f, null, level.valid)
            Principle.PARALLEL -> {
                val ev = s != null && s.lineStrength > 0.4f && (geo?.lines?.any { it.isAxis } ?: true)
                val bad = ev && abs(s!!.lineDevDeg) > 2.5f
                Result(p, ev && !bad, if (bad) GuidanceKey.LINES_TILT else null, ev)
            }
            Principle.SYMMETRY -> {
                if (s == null) return Result(p, false, null, false)
                val vertical = s.symV >= s.symH
                val score = if (vertical) s.symV else s.symH
                val off = if (vertical) s.symVOffset else s.symHOffset
                val ev = score >= 0.75f
                val k = if (ev && abs(off) >= 0.03f) {
                    if (vertical) (if (off > 0f) GuidanceKey.MOVE_RIGHT else GuidanceKey.MOVE_LEFT)
                    else (if (off > 0f) GuidanceKey.MOVE_DOWN else GuidanceKey.MOVE_UP)
                } else null
                Result(p, ev && k == null, k, ev)
            }
            Principle.THIRDS, Principle.LEADING, Principle.NEGATIVE, Principle.FRAME -> position(p, mode, a, ctx)
            else -> Result(p, false, null, false)
        }
    }

    private fun position(p: Principle, mode: ShootMode, a: FrameAnalysis, ctx: GuideCtx): Result {
        val s = a.scene
        val geo = a.geo
        val evidence = when (p) {
            Principle.LEADING -> (geo?.lines?.count { it.isDiagonal } ?: 0) >= 1
            Principle.FRAME -> geo?.frame != null
            Principle.NEGATIVE -> s != null && s.emptiness > 0.5f
            else -> true
        }
        val subject = subject(mode, a) ?: return Result(p, false, null, evidence && p != Principle.THIRDS)
        val fr = geo?.frame
        if (p == Principle.FRAME && fr != null) {
            val inside = subject.first in (fr.l + 0.03f)..(fr.r - 0.03f) && subject.second in (fr.t + 0.03f)..(fr.b - 0.03f)
            if (inside) return Result(p, true, null, true)
        }
        val t = target(p, mode, subject, fr?.let { it.cx to it.cy })
        val dx = subject.first - t.first
        val dy = subject.second - t.second
        val tolX = if (mode == ShootMode.SELFIE) 0.15f else if (p == Principle.LEADING) 0.12f else TOL
        val tolY = if (mode == ShootMode.SELFIE) 0.14f else if (p == Principle.LEADING) 0.12f else TOL
        if (abs(dx) <= tolX && abs(dy) <= tolY) {
            val tooBig = p == Principle.NEGATIVE && s != null && s.subjectSpread > 0.34f
            return Result(p, evidence && !tooBig, if (tooBig) GuidanceKey.MOVE_FARTHER else null, evidence)
        }
        val key = if (abs(dx) / tolX >= abs(dy) / tolY) {
            if (dx > 0f) GuidanceKey.MOVE_RIGHT else GuidanceKey.MOVE_LEFT
        } else {
            if (dy > 0f) GuidanceKey.MOVE_DOWN else GuidanceKey.MOVE_UP
        }
        return Result(p, false, key, evidence)
    }

    /** نتائج كل المبادئ الفعّالة (المختارة يدوياً، أو المقفولة تلقائياً + الزاوية المثبتة إن وجدت). */
    fun results(mode: ShootMode, level: LevelState, a: FrameAnalysis, ctx: GuideCtx): List<Result> {
        if (mode == ShootMode.FLAT || ctx.isOff) return emptyList()
        val list = if (ctx.isAuto) ctx.comps else ctx.manual
        return list.map { evaluate(it, mode, level, a, ctx) }
    }

    /** أهم تعليمة غير متحققة (الزاوية أولاً ثم التوازي ثم باقي المبادئ حسب ترتيب الاختيار) مع مبدئها. */
    fun hint(mode: ShootMode, level: LevelState, a: FrameAnalysis, ctx: GuideCtx): Pair<GuidanceKey, Principle>? {
        val order = results(mode, level, a, ctx).sortedBy {
            when {
                it.principle.isAngle -> 0
                it.principle == Principle.PARALLEL -> 1
                else -> 2
            }
        }
        for (r in order) {
            val k = r.key ?: continue
            if (r.principle.isAngle && !level.valid) continue
            return k to r.principle
        }
        return null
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
}
