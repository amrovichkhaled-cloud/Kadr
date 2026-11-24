package app.kadr.analysis

import app.kadr.model.DocQuad
import kotlin.math.abs

/**
 * كشف حواف المستند بدون مكتبات: عتبة Otsu ← أكبر مكوّن مترابط (الورقة الفاتحة أولاً، ثم الداكنة)
 * ← الزوايا الأربع بالقيم القصوى لـ x+y و x−y. يعمل على شبكة صغيرة للحي، وعلى 320px بعد الالتقاط.
 */
object DocumentDetector {

    fun detect(g: IntArray, w: Int, h: Int): DocQuad? {
        val n = w * h
        if (n == 0 || g.size < n) return null
        val t = otsu(g, n)
        val queue = IntArray(n)

        for (bright in booleanArrayOf(true, false)) {
            val visited = BooleanArray(n)
            var tail = 0
            var bestStart = 0
            var bestSize = 0
            for (seed in 0 until n) {
                if (visited[seed] || ((g[seed] > t) != bright)) continue
                val start = tail
                visited[seed] = true
                queue[tail++] = seed
                var head = start
                while (head < tail) {
                    val p = queue[head++]
                    val x = p % w
                    val y = p / w
                    if (x > 0) { val q = p - 1; if (!visited[q] && (g[q] > t) == bright) { visited[q] = true; queue[tail++] = q } }
                    if (x < w - 1) { val q = p + 1; if (!visited[q] && (g[q] > t) == bright) { visited[q] = true; queue[tail++] = q } }
                    if (y > 0) { val q = p - w; if (!visited[q] && (g[q] > t) == bright) { visited[q] = true; queue[tail++] = q } }
                    if (y < h - 1) { val q = p + w; if (!visited[q] && (g[q] > t) == bright) { visited[q] = true; queue[tail++] = q } }
                }
                if (tail - start > bestSize) { bestSize = tail - start; bestStart = start }
            }

            val frac = bestSize / n.toFloat()
            if (frac < 0.10f || frac > 0.93f) continue

            var tl = queue[bestStart]; var br = tl; var tr = tl; var bl = tl
            var minS = Int.MAX_VALUE; var maxS = Int.MIN_VALUE; var minD = Int.MAX_VALUE; var maxD = Int.MIN_VALUE
            for (idx in bestStart until bestStart + bestSize) {
                val p = queue[idx]
                val x = p % w
                val y = p / w
                val s = x + y
                val d = x - y
                if (s < minS) { minS = s; tl = p }
                if (s > maxS) { maxS = s; br = p }
                if (d > maxD) { maxD = d; tr = p }
                if (d < minD) { minD = d; bl = p }
            }
            val pts = listOf(tl, tr, br, bl).map { p ->
                ((p % w) + 0.5f) / w to ((p / w) + 0.5f) / h
            }
            val area = polygonArea(pts)
            if (area < 0.10f) continue
            val touches = listOf(tl, tr, br, bl).any { p ->
                val x = p % w
                val y = p / w
                x <= 1 || y <= 1 || x >= w - 2 || y >= h - 2
            }
            return DocQuad(pts, area, touches)
        }
        return null
    }

    private fun polygonArea(p: List<Pair<Float, Float>>): Float {
        var s = 0f
        for (i in p.indices) {
            val a = p[i]
            val b = p[(i + 1) % p.size]
            s += a.first * b.second - b.first * a.second
        }
        return abs(s) / 2f
    }

    private fun otsu(g: IntArray, n: Int): Int {
        val hist = IntArray(256)
        for (i in 0 until n) hist[g[i].coerceIn(0, 255)]++
        var sum = 0L
        for (i in 0..255) sum += i.toLong() * hist[i]
        var sumB = 0L
        var wB = 0
        var best = 0.0
        var thr = 128
        for (i in 0..255) {
            wB += hist[i]
            if (wB == 0) continue
            val wF = n - wB
            if (wF == 0) break
            sumB += i.toLong() * hist[i]
            val mB = sumB.toDouble() / wB
            val mF = (sum - sumB).toDouble() / wF
            val between = wB.toDouble() * wF * (mB - mF) * (mB - mF)
            if (between > best) { best = between; thr = i }
        }
        return thr
    }
}
