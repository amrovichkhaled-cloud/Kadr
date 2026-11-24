package app.kadr.analysis

import app.kadr.model.SceneStats
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** تحليل مشهد خفيف جداً (≈5 آلاف خلية) على شبكة سطوع: خطوط، تماثل، مركز اهتمام، فراغ، إطار داخل إطار. */
object SceneAnalyzer {

    fun analyze(g: IntArray, w: Int, h: Int): SceneStats {
        val mag = FloatArray(w * h)
        var sumMag = 0.0; var c4 = 0.0; var s4 = 0.0
        var vert = 0.0; var horiz = 0.0; var diag = 0.0
        var empty = 0; var interior = 0

        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val i = y * w + x
                val gx = (g[i + 1] - g[i - 1]).toDouble()
                val gy = (g[i + w] - g[i - w]).toDouble()
                val m = sqrt(gx * gx + gy * gy)
                interior++
                if (m < 6.0) { empty++; continue }
                if (m < 12.0) continue
                mag[i] = m.toFloat()
                val th = atan2(gy, gx)
                c4 += m * cos(4.0 * th); s4 += m * sin(4.0 * th); sumMag += m
                if (abs(cos(th)) > 0.92) vert += m else if (abs(sin(th)) > 0.92) horiz += m
                val d = Math.toDegrees(abs(th)) % 90.0
                if (min(d, 90.0 - d) > 20.0) diag += m
            }
        }

        val edgeMean = sumMag / interior.coerceAtLeast(1)
        val hasEdges = edgeMean > 1.5
        val strength = if (hasEdges) (hypot(c4, s4) / sumMag).toFloat() else 0f
        val dev = if (hasEdges) Math.toDegrees(atan2(s4, c4) / 4.0).toFloat() else 0f
        val vb = if (vert + horiz > 1e-6) (vert / (vert + horiz)).toFloat() else 0.5f
        val diagShare = if (hasEdges) (diag / sumMag).toFloat() else 0f

        // مركز الاهتمام: مركز ثقل طاقة الحواف (بدون هامش 5%)
        val bx = (w * 0.05).toInt(); val by = (h * 0.05).toInt()
        var mw = 0.0; var mx = 0.0; var my = 0.0
        for (y in by until h - by) for (x in bx until w - bx) {
            val m = mag[y * w + x].toDouble()
            if (m > 0.0) { mw += m; mx += m * x; my += m * y }
        }
        val cx = if (mw > 0.0) mx / mw / w else 0.5
        val cy = if (mw > 0.0) my / mw / h else 0.5
        var varSum = 0.0; var conc = 0.0
        if (mw > 0.0) {
            for (y in by until h - by) for (x in bx until w - bx) {
                val m = mag[y * w + x].toDouble()
                if (m <= 0.0) continue
                val dx = x.toDouble() / w - cx; val dy = y.toDouble() / h - cy
                val d2 = dx * dx + dy * dy
                varSum += m * d2
                if (d2 < 0.04) conc += m
            }
        }
        val spread = if (mw > 0.0) sqrt(varSum / mw).toFloat() else 0f
        val concentration = if (mw > 0.0) (conc / mw).toFloat() else 0f

        // تماثل (يحتاج نسيج كافٍ حتى لا تظهر المشاهد الفارغة متماثلة)
        val textured = edgeMean >= 3.0
        val sv = if (textured) symmetry(g, w, h, true) else (0f to 0f)
        val sh = if (textured) symmetry(g, w, h, false) else (0f to 0f)

        // إطار داخل إطار: حلقة خارجية أغمق بوضوح من الوسط
        var ringSum = 0L; var ringN = 0; var cenSum = 0L; var cenN = 0
        val rx = (w * 0.12).toInt(); val ry = (h * 0.12).toInt()
        for (y in 0 until h) for (x in 0 until w) {
            val v = g[y * w + x]
            if (x < rx || x >= w - rx || y < ry || y >= h - ry) { ringSum += v; ringN++ }
            else if (x >= w / 4 && x < 3 * w / 4 && y >= h / 4 && y < 3 * h / 4) { cenSum += v; cenN++ }
        }
        val framed = ringN > 0 && cenN > 0 && (cenSum.toFloat() / cenN) > 110f &&
            (ringSum.toFloat() / ringN) < 0.55f * (cenSum.toFloat() / cenN)

        return SceneStats(
            lineDevDeg = dev, lineStrength = strength, verticalBias = vb, diagShare = diagShare,
            symV = sv.first, symVOffset = sv.second, symH = sh.first, symHOffset = sh.second,
            subjectX = cx.toFloat(), subjectY = cy.toFloat(),
            subjectSpread = spread, subjectStrength = concentration,
            emptiness = empty.toFloat() / interior.coerceAtLeast(1), framed = framed
        )
    }

    /** أفضل محور تماثل قرب المنتصف: (الدرجة 0..1، إزاحة المحور عن المركز كنسبة من البُعد). */
    private fun symmetry(g: IntArray, w: Int, h: Int, vertical: Boolean): Pair<Float, Float> {
        val n = if (vertical) w else h
        val m = if (vertical) h else w
        val center = (n - 1) / 2f
        var best = 0f
        var bestOff = 0f
        for (c in (n / 2 - n / 8)..(n / 2 + n / 8)) {
            val kMax = min(min(c, n - 1 - c), n / 3)
            if (kMax < 8) continue
            var sum = 0L
            var cnt = 0
            for (t in 0 until m) {
                var k = 1
                while (k <= kMax) {
                    val a = if (vertical) g[t * w + c - k] else g[(c - k) * w + t]
                    val b = if (vertical) g[t * w + c + k] else g[(c + k) * w + t]
                    sum += abs(a - b)
                    cnt++
                    k += 2
                }
            }
            val s = 1f - (sum.toFloat() / cnt) / 60f
            if (s > best) { best = s; bestOff = (c - center) / n }
        }
        return best.coerceIn(0f, 1f) to bestOff
    }
}
