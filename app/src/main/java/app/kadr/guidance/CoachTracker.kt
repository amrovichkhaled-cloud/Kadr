package app.kadr.guidance

import app.kadr.model.CoachState
import app.kadr.model.FrameAnalysis
import app.kadr.model.LevelState
import app.kadr.model.LineSeg
import app.kadr.model.Principle
import app.kadr.model.RectN
import app.kadr.model.Reason
import app.kadr.model.SceneGeometry
import app.kadr.model.ShootMode
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max

/**
 * ذاكرة المدرّب الزمنية: تنعّم هندسة المشهد (خطوط/إطار/موضوع/تماثل/فراغ) لتبقى الرسوم ثابتة بلا ارتجاف،
 * وتطبّق (عتبة ثقة عالية + Hysteresis + مدة تثبيت) على الاقتراح التلقائي فلا يقترح عشوائياً ولا يبدّل كل لحظة.
 * حالة داخلية؛ تُستدعى من مسار واحد فقط (ViewModel).
 */
class CoachTracker {

    private class Track(var seg: LineSeg, var age: Int = 1, var miss: Int = 0)

    private val tracks = ArrayList<Track>()
    private var frame: RectN? = null
    private var frameMiss = 0
    private var subj: Pair<Float, Float>? = null
    private var subjMiss = 0
    private var axisVertical = true
    private var axisPos = 0.5f
    private var symScore = 0f
    private var lineDev = 0f
    private var vanish: Pair<Float, Float>? = null
    private val emptyAcc = FloatArray(SceneGeometry.EMPTY_COLS * SceneGeometry.EMPTY_ROWS)
    private var target: Pair<Float, Float>? = null

    private val conf = FloatArray(Principle.entries.size)
    private var lock: Principle? = null
    private var lockSince = 0L
    private var candidate: Principle? = null
    private var candSince = 0L
    private var belowSince = 0L

    private var angleStable: Principle? = null
    private var angleCand: Principle? = null
    private var angleSince = 0L
    private var last = 0L

    fun reset() {
        tracks.clear(); frame = null; subj = null; vanish = null; target = null
        conf.fill(0f); lock = null; candidate = null; angleStable = null; angleCand = null
        emptyAcc.fill(0f); last = 0L
    }

    fun update(mode: ShootMode, level: LevelState, a: FrameAnalysis, ctx: GuideCtx, now: Long): CoachState {
        if (mode == ShootMode.FLAT || ctx.isOff) { reset(); return CoachState(enabled = false, auto = ctx.isAuto, front = ctx.front) }

        val dt = (if (last == 0L) 80L else now - last).coerceIn(16L, 400L)
        last = now
        val ag = 1f - exp(-dt / 220f)        // تنعيم الهندسة
        val ac = 1f - exp(-dt / 320f)        // تنعيم الثقة

        smoothLines(a.geo?.lines.orEmpty(), ag)
        smoothFrame(a.geo?.frame, ag)
        smoothSubject(CompositionEngine.subject(mode, a), ag)
        val s = a.scene
        if (s != null) {
            val vert = s.symV >= s.symH
            if (vert != axisVertical && max(s.symV, s.symH) > symScore) { axisVertical = vert }
            val sc = if (axisVertical) s.symV else s.symH
            val off = 0.5f + if (axisVertical) s.symVOffset else s.symHOffset
            symScore += (sc - symScore) * ag
            axisPos += (off - axisPos) * ag
            lineDev += (s.lineDevDeg - lineDev) * ag
        }
        a.geo?.empty?.let { e -> for (i in emptyAcc.indices) emptyAcc[i] += ((if (e[i]) 1f else 0f) - emptyAcc[i]) * ag }

        val visible = tracks.filter { it.age >= 3 && it.miss <= 2 }.map { it.seg }
        val diag = visible.filter { it.isDiagonal && it.strength >= 0.3f }
        updateVanish(diag, ag)

        // ---- ثقة كل مبدأ (خام) ثم تنعيم ----
        val raw = rawConfidence(mode, a, visible, diag)
        for (p in Principle.entries) { val i = p.ordinal; conf[i] += (raw[i] - conf[i]) * ac }

        if (ctx.isAuto) updateLock(now) else { lock = null; candidate = null }
        val up = CompositionEngine.pitchUp(level, ctx.front)
        val tall = s != null && s.verticalBias > 0.65f && s.lineStrength > 0.5f
        val (autoAngle, angleReason) =
            if (ctx.isAuto) pickAutoAngle(level, up, tall, visible, now) else Pair<Principle?, Reason?>(null, null)

        val c2 = ctx.copy(autoLock = lock)
        val results = CompositionEngine.results(mode, level, a, c2)
        val okSet = results.filter { it.ok }.map { it.principle }.toMutableSet()
        autoAngle?.let { p -> if (CompositionEngine.angleOk(p, up) && level.valid) okSet += p }

        val drawn = if (ctx.isAuto) listOfNotNull(lock, autoAngle) else ctx.manual
        val angleP = ctx.fixedAngle ?: autoAngle?.takeIf { it != Principle.DUTCH }
        val tipP = CompositionEngine.hint(mode, level, a, c2)?.second

        // الهدف: أقرب نقطة، ولا يقفز بين نقطتين متقاربتين المسافة (Hysteresis)
        var tgt: Pair<Float, Float>? = null
        val posP = drawn.firstOrNull { it == Principle.THIRDS || it == Principle.LEADING || it == Principle.NEGATIVE || it == Principle.FRAME }
        val sj = subj
        if (posP != null && sj != null) {
            val cand = CompositionEngine.target(posP, mode, sj, frame?.let { it.cx to it.cy })
            val cur = target
            tgt = if (cur == null || hypot(cand.first - sj.first, cand.second - sj.second) + 0.06f <
                hypot(cur.first - sj.first, cur.second - sj.second)) cand else cur
        }
        target = tgt

        return CoachState(
            enabled = true, auto = ctx.isAuto, drawn = drawn, autoLock = lock,
            confidence = lock?.let { conf[it.ordinal] } ?: 0f, reason = lockReason(a), angleReason = angleReason,
            lines = visible, frame = frame,
            empty = BooleanArray(emptyAcc.size) { emptyAcc[it] > 0.6f },
            subject = subj, target = tgt, axisVertical = axisVertical, axisPos = axisPos, symScore = symScore,
            vanish = vanish, lineDevDeg = lineDev, angleUp = up,
            angleBand = angleP?.let { CompositionEngine.angleBand(it, ctx.front) },
            okSet = okSet, rollGood = CompositionEngine.rollOk(level, c2), pitchGood = CompositionEngine.pitchOk(level, c2),
            tipPrinciple = tipP, front = ctx.front
        )
    }

    // ------------------------------------------------------------------------------ تنعيم

    private fun smoothLines(raw: List<LineSeg>, a: Float) {
        val used = BooleanArray(tracks.size)
        val fresh = ArrayList<Track>()
        for (r in raw) {
            var bi = -1; var bd = 0.10f
            for (i in tracks.indices) {
                if (used[i]) continue
                val t = tracks[i].seg
                if (abs(t.angleDeg - r.angleDeg) > 9f && abs(abs(t.angleDeg - r.angleDeg) - 180f) > 9f) continue
                val d = hypot(t.mx - r.mx, t.my - r.my)
                if (d < bd) { bd = d; bi = i }
            }
            if (bi >= 0) {
                used[bi] = true
                val t = tracks[bi]; val o = t.seg
                val flip = (o.x2 - o.x1) * (r.x2 - r.x1) + (o.y2 - o.y1) * (r.y2 - r.y1) < 0f
                val rx1 = if (flip) r.x2 else r.x1; val ry1 = if (flip) r.y2 else r.y1
                val rx2 = if (flip) r.x1 else r.x2; val ry2 = if (flip) r.y1 else r.y2
                t.seg = LineSeg(
                    o.x1 + (rx1 - o.x1) * a, o.y1 + (ry1 - o.y1) * a, o.x2 + (rx2 - o.x2) * a, o.y2 + (ry2 - o.y2) * a,
                    o.strength + (r.strength - o.strength) * a, r.angleDeg
                )
                t.age++; t.miss = 0
            } else fresh += Track(r)
        }
        for (i in tracks.indices) if (!used[i]) tracks[i].miss++
        tracks.removeAll { it.miss > 5 }
        tracks += fresh
        while (tracks.size > 10) tracks.removeAt(0)
    }

    private fun smoothFrame(r: RectN?, a: Float) {
        if (r == null) { if (++frameMiss > 6) frame = null; return }
        frameMiss = 0
        val f = frame
        frame = if (f == null) r else RectN(
            f.l + (r.l - f.l) * a, f.t + (r.t - f.t) * a, f.r + (r.r - f.r) * a, f.b + (r.b - f.b) * a
        )
    }

    private fun smoothSubject(p: Pair<Float, Float>?, a: Float) {
        if (p == null) { if (++subjMiss > 8) subj = null; return }
        subjMiss = 0
        val s = subj
        subj = if (s == null) p else (s.first + (p.first - s.first) * a) to (s.second + (p.second - s.second) * a)
    }

    private fun updateVanish(diag: List<LineSeg>, a: Float) {
        var sx = 0f; var sy = 0f; var sw = 0f
        for (i in diag.indices) for (j in i + 1 until diag.size) {
            val p = diag[i]; val q = diag[j]
            if (abs(p.angleDeg - q.angleDeg) < 12f) continue
            val d1x = p.x2 - p.x1; val d1y = p.y2 - p.y1
            val d2x = q.x2 - q.x1; val d2y = q.y2 - q.y1
            val den = d1x * d2y - d1y * d2x
            if (abs(den) < 1e-5f) continue
            val t = ((q.x1 - p.x1) * d2y - (q.y1 - p.y1) * d2x) / den
            val x = p.x1 + t * d1x; val y = p.y1 + t * d1y
            if (x !in -0.3f..1.3f || y !in -0.3f..1.3f) continue
            val w = p.strength * q.strength
            sx += x * w; sy += y * w; sw += w
        }
        if (sw <= 0f) { vanish = null; return }
        val n = (sx / sw) to (sy / sw)
        val v = vanish
        vanish = if (v == null) n else (v.first + (n.first - v.first) * a) to (v.second + (n.second - v.second) * a)
    }

    // ------------------------------------------------------------------------------ الثقة والتثبيت

    private fun clamp01(x: Float) = x.coerceIn(0f, 1f)

    private fun rawConfidence(mode: ShootMode, a: FrameAnalysis, visible: List<LineSeg>, diag: List<LineSeg>): FloatArray {
        val r = FloatArray(Principle.entries.size)
        val s = a.scene ?: return r
        r[Principle.SYMMETRY.ordinal] = clamp01((max(s.symV, s.symH) - 0.76f) / 0.16f)

        val axis = visible.count { it.isAxis && it.strength >= 0.3f }
        val pc = clamp01((s.lineStrength - 0.42f) / 0.3f)
        r[Principle.PARALLEL.ordinal] = if (axis >= 2) pc else pc * 0.3f

        val lc = clamp01((s.diagShare - 0.3f) / 0.3f)
        r[Principle.LEADING.ordinal] = when {
            diag.size >= 2 && vanish != null -> lc
            diag.size >= 2 -> lc * 0.75f
            else -> lc * 0.3f
        }
        r[Principle.FRAME.ordinal] = if (s.framed && frame != null) 0.9f else 0f

        val subjNonEmpty = subj?.let { (x, y) ->
            val bx = (x * SceneGeometry.EMPTY_COLS).toInt().coerceIn(0, SceneGeometry.EMPTY_COLS - 1)
            val by = (y * SceneGeometry.EMPTY_ROWS).toInt().coerceIn(0, SceneGeometry.EMPTY_ROWS - 1)
            emptyAcc[by * SceneGeometry.EMPTY_COLS + bx] < 0.5f
        } ?: false
        val nc = clamp01((s.emptiness - 0.5f) / 0.25f)
        val sc = clamp01((s.subjectStrength - 0.3f) / 0.2f)
        r[Principle.NEGATIVE.ordinal] = if (subjNonEmpty) minOf(nc, sc) else 0f

        r[Principle.THIRDS.ordinal] = when {
            a.faces.isNotEmpty() -> 0.85f
            s.emptiness < 0.5f -> clamp01((s.subjectStrength - 0.4f) / 0.4f) * 0.7f   // سقفها أدنى من عتبة الدخول عمداً
            else -> 0f
        }
        return r
    }

    private fun updateLock(now: Long) {
        val comps = Principle.entries.filter { it.isComposition }
        val best = comps.maxByOrNull { conf[it.ordinal] }
        val cur = lock
        if (cur == null) {
            if (best != null && conf[best.ordinal] >= ENTER) {
                if (candidate != best) { candidate = best; candSince = now }
                if (now - candSince >= ENTER_HOLD_MS) { lock = best; lockSince = now; candidate = null; belowSince = 0L }
            } else candidate = null
            return
        }
        val cc = conf[cur.ordinal]
        // سقوط: تحت عتبة الخروج لفترة
        if (cc < EXIT) {
            if (belowSince == 0L) belowSince = now
            if (now - belowSince >= DROP_HOLD_MS) { lock = null; belowSince = 0L; candidate = null }
            return
        }
        belowSince = 0L
        // تبديل: منافس أقوى بهامش واضح ولفترة، وبعد حد أدنى لبقاء المبدأ الحالي
        if (best != null && best != cur && conf[best.ordinal] >= ENTER && conf[best.ordinal] >= cc + SWITCH_MARGIN &&
            now - lockSince >= MIN_HOLD_MS) {
            if (candidate != best) { candidate = best; candSince = now }
            if (now - candSince >= SWITCH_HOLD_MS) { lock = best; lockSince = now; candidate = null }
        } else candidate = null
    }

    private fun lockReason(a: FrameAnalysis): Reason? = when (lock) {
        Principle.LEADING -> Reason.LEADING
        Principle.PARALLEL -> Reason.PARALLEL
        Principle.SYMMETRY -> Reason.SYMMETRY
        Principle.FRAME -> Reason.FRAME
        Principle.NEGATIVE -> Reason.NEGATIVE
        Principle.THIRDS -> if (a.faces.isNotEmpty()) Reason.THIRDS_FACE else Reason.THIRDS_SUBJECT
        else -> null
    }

    /** زاوية الوضع التلقائي: الفئة الحالية مثبّتة 0.8ث، وتُعرض فقط لو لها دليل (ميل واضح أو مشهد رأسي شاهق). */
    private fun pickAutoAngle(level: LevelState, up: Float, tall: Boolean, visible: List<LineSeg>, now: Long): Pair<Principle?, Reason?> {
        if (!level.valid) { angleStable = null; angleCand = null; return Pair(null, null) }
        val cat = when {
            abs(level.offsetDeg) in 8f..30f -> Principle.DUTCH
            up > 15f -> Principle.LOW
            up < -15f -> Principle.HIGH
            else -> Principle.EYE
        }
        if (cat != angleCand) { angleCand = cat; angleSince = now }
        if (now - angleSince >= 800L) angleStable = cat
        val st = angleStable
        val vertical = visible.count { it.angleDeg.let { d -> abs(d) > 78f } && it.strength >= 0.3f } >= 2
        return when {
            st == Principle.DUTCH -> Pair(Principle.DUTCH, Reason.ANGLE_DUTCH)
            st == Principle.LOW -> Pair(Principle.LOW, if (tall && vertical) Reason.ANGLE_LOW_TALL else Reason.ANGLE_LOW)
            st == Principle.HIGH -> Pair(Principle.HIGH, Reason.ANGLE_HIGH)
            tall && vertical -> Pair(Principle.LOW, Reason.ANGLE_LOW_TALL)   // اقتراح: المشهد رأسي شاهق والزاوية الحالية عادية
            else -> Pair(null, null)
        }
    }

    private companion object {
        const val ENTER = 0.72f
        const val EXIT = 0.5f
        const val ENTER_HOLD_MS = 900L
        const val SWITCH_HOLD_MS = 1200L
        const val SWITCH_MARGIN = 0.18f
        const val MIN_HOLD_MS = 2500L
        const val DROP_HOLD_MS = 800L
    }
}
