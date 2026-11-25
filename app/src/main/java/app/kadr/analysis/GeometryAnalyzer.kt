package app.kadr.analysis

import app.kadr.model.LineSeg
import app.kadr.model.RectN
import app.kadr.model.SceneGeometry
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * يستخرج "الدليل البصري" من شبكة السطوع 80×60: قطع خطوط (Hough خفيف على اتجاه التدرّج)،
 * حدود الإطار المحيط، وخريطة المناطق الفارغة. الخلايا غير مربعة (الكادر 3:4) فنصحّح بنسبة [CELL_ASPECT].
 * التكلفة ≈ 5 آلاف بكسل × 30 زاوية = أقل من 1ms على أي هاتف.
 */
object GeometryAnalyzer {

    private const val CELL_ASPECT = 16f / 9f      // ارتفاع الخلية ÷ عرضها الفعلي
    private const val TB = 30                     // 30 سلة زاوية × 6°
    private const val RB = 2.0f                   // حجم سلة rho بخلايا العرض
    private const val MAX_LINES = 8

    fun analyze(g: IntArray, w: Int, h: Int, framed: Boolean): SceneGeometry {
        val n = w * h
        val mag = FloatArray(n)
        val th = FloatArray(n)
        var maxMag = 0f
        val lowCount = IntArray(SceneGeometry.EMPTY_COLS * SceneGeometry.EMPTY_ROWS)

        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val gx = (g[i + 1] - g[i - 1]).toFloat()
            val gy = (g[i + w] - g[i - w]).toFloat() / CELL_ASPECT
            val m = sqrt(gx * gx + gy * gy)
            mag[i] = m
            th[i] = atan2(gy, gx)
            if (m > maxMag) maxMag = m
            if (m < 6f) {
                val bx = (x * SceneGeometry.EMPTY_COLS / w).coerceAtMost(SceneGeometry.EMPTY_COLS - 1)
                val by = (y * SceneGeometry.EMPTY_ROWS / h).coerceAtMost(SceneGeometry.EMPTY_ROWS - 1)
                lowCount[by * SceneGeometry.EMPTY_COLS + bx]++
            }
        }

        // ---- خلايا فارغة ----
        val bw = w / SceneGeometry.EMPTY_COLS
        val bh = h / SceneGeometry.EMPTY_ROWS
        val empty = BooleanArray(lowCount.size) { lowCount[it] >= (bw * bh * 0.88f) }

        // ---- خطوط ----
        val lines = if (maxMag < 20f) emptyList() else houghLines(mag, th, w, h, max(16f, maxMag * 0.22f))

        // ---- إطار ----
        val frame = if (framed) findFrame(g, w, h) else null

        return SceneGeometry(lines, frame, empty)
    }

    private fun houghLines(mag: FloatArray, th: FloatArray, w: Int, h: Int, thr: Float): List<LineSeg> {
        val ex = IntArray(2048); val ey = IntArray(2048); val eb = IntArray(2048); val em = FloatArray(2048)
        var cnt = 0
        val acc = Array(TB) { FloatArray(RHO_BINS) }
        val binRad = (PI / TB).toFloat()
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val m = mag[y * w + x]
            if (m < thr) continue
            if (cnt == ex.size) break
            var t = th[y * w + x]
            if (t < 0f) t += PI.toFloat()
            if (t >= PI.toFloat()) t -= PI.toFloat()
            val b = ((t / binRad).toInt()).coerceIn(0, TB - 1)
            val tc = (b + 0.5f) * binRad
            val rho = x * cos(tc) + y * CELL_ASPECT * sin(tc)
            val ri = ((rho + RHO_OFF) / RB).toInt().coerceIn(0, RHO_BINS - 1)
            ex[cnt] = x; ey[cnt] = y; eb[cnt] = b; em[cnt] = m; cnt++
            acc[b][ri] += m
            val bn = (b + 1) % TB
            acc[bn][ri] += m * 0.4f
            val bp = (b + TB - 1) % TB
            acc[bp][ri] += m * 0.4f
        }
        if (cnt < 16) return emptyList()

        // أفضل القمم مع كبت الجيران
        data class Peak(val b: Int, val r: Int, val v: Float)
        val cands = ArrayList<Peak>()
        val minVote = thr * 14f
        for (b in 0 until TB) for (r in 0 until RHO_BINS) {
            val v = acc[b][r]
            if (v >= minVote) cands += Peak(b, r, v)
        }
        cands.sortByDescending { it.v }
        val peaks = ArrayList<Peak>()
        for (c in cands) {
            if (peaks.size >= MAX_LINES) break
            val near = peaks.any { p ->
                val db = min(abs(p.b - c.b), TB - abs(p.b - c.b))
                db <= 1 && abs(p.r - c.r) <= 2
            }
            if (!near) peaks += c
        }

        val out = ArrayList<LineSeg>()
        val diagPhys = hypot(w.toFloat(), h * CELL_ASPECT)
        for (p in peaks) {
            val tc = (p.b + 0.5f) * binRad
            val nx = cos(tc); val ny = sin(tc)
            val dx = -ny; val dy = nx
            val rhoP = p.r * RB - RHO_OFF + RB / 2f
            var tMin = Float.MAX_VALUE; var tMax = -Float.MAX_VALUE; var sup = 0; var sumM = 0f
            for (k in 0 until cnt) {
                val db = min(abs(eb[k] - p.b), TB - abs(eb[k] - p.b))
                if (db > 1) continue
                val X = ex[k].toFloat(); val Y = ey[k] * CELL_ASPECT
                val rho = X * nx + Y * ny
                if (abs(rho - rhoP) > 2.6f) continue
                val t = X * dx + Y * dy
                if (t < tMin) tMin = t
                if (t > tMax) tMax = t
                sup++; sumM += em[k]
            }
            val len = tMax - tMin
            if (sup < 10 || len < diagPhys * 0.16f) continue
            if (sup / len < 0.35f) continue
            val x1 = (rhoP * nx + tMin * dx) / w
            val y1 = (rhoP * ny + tMin * dy) / (h * CELL_ASPECT)
            val x2 = (rhoP * nx + tMax * dx) / w
            val y2 = (rhoP * ny + tMax * dy) / (h * CELL_ASPECT)
            if (x1 !in -0.05f..1.05f && x2 !in -0.05f..1.05f) continue
            var ang = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
            if (ang > 90f) ang -= 180f
            if (ang <= -90f) ang += 180f
            val s = min(1f, len / (diagPhys * 0.5f)) * min(1f, 0.55f + sumM / sup / (thr * 4f))
            out += LineSeg(x1.coerceIn(0f, 1f), y1.coerceIn(0f, 1f), x2.coerceIn(0f, 1f), y2.coerceIn(0f, 1f), s, ang)
        }
        return out
    }

    /** حدود الفتحة المضيئة المحاطة بإطار أغمق: مسح من المركز لخمسة صفوف وخمسة أعمدة ثم وسيط. */
    private fun findFrame(g: IntArray, w: Int, h: Int): RectN? {
        var cs = 0L; var cn = 0
        for (y in h / 4 until 3 * h / 4) for (x in w / 4 until 3 * w / 4) { cs += g[y * w + x]; cn++ }
        val thr = (cs.toFloat() / cn) * 0.62f
        val fr = floatArrayOf(0.36f, 0.43f, 0.5f, 0.57f, 0.64f)
        val ls = ArrayList<Float>(); val rs = ArrayList<Float>(); val ts = ArrayList<Float>(); val bs = ArrayList<Float>()
        for (f in fr) {
            val y = (h * f).toInt().coerceIn(0, h - 1)
            var l = w / 2; while (l > 0 && !(g[y * w + l] < thr && g[y * w + l - 1] < thr)) l--
            var r = w / 2; while (r < w - 1 && !(g[y * w + r] < thr && g[y * w + r + 1] < thr)) r++
            if (g[y * w + w / 2] >= thr) { ls += l / w.toFloat(); rs += r / w.toFloat() }
            val x = (w * f).toInt().coerceIn(0, w - 1)
            var t = h / 2; while (t > 0 && !(g[t * w + x] < thr && g[(t - 1) * w + x] < thr)) t--
            var b = h / 2; while (b < h - 1 && !(g[b * w + x] < thr && g[(b + 1) * w + x] < thr)) b++
            if (g[(h / 2) * w + x] >= thr) { ts += t / h.toFloat(); bs += b / h.toFloat() }
        }
        if (ls.size < 3 || ts.size < 3) return null
        fun med(l: MutableList<Float>): Float { l.sort(); return l[l.size / 2] }
        val r = RectN(med(ls), med(ts), med(rs), med(bs))
        val ar = r.area
        return if (ar in 0.10f..0.72f && r.l > 0.03f && r.t > 0.03f && r.r < 0.97f && r.b < 0.97f) r else null
    }

    private const val RHO_OFF = 140f
    private const val RHO_BINS = 140
}
