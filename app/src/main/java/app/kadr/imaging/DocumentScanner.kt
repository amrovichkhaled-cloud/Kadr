package app.kadr.imaging

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import app.kadr.analysis.DocumentDetector
import app.kadr.model.DocQuad
import app.kadr.model.ScanFilter
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** مسح ضوئي بدون مكتبات: كشف الحواف ← تصحيح المنظور (Matrix.setPolyToPoly) ← إزالة الظلال وتحسين التباين. */
object DocumentScanner {

    fun scan(src: Bitmap, filter: ScanFilter): Bitmap {
        val scale = 320f / max(src.width, src.height)
        val sw = (src.width * scale).roundToInt().coerceAtLeast(16)
        val sh = (src.height * scale).roundToInt().coerceAtLeast(16)
        val small = Bitmap.createScaledBitmap(src, sw, sh, true)
        val px = IntArray(sw * sh)
        small.getPixels(px, 0, sw, 0, 0, sw, sh)
        if (small !== src) small.recycle()
        val gray = IntArray(px.size) { luma(px[it]) }
        val quad = DocumentDetector.detect(gray, sw, sh)
        val flattened = if (quad != null) warp(src, quad) else src
        return enhance(flattened, filter)
    }

    private fun luma(c: Int): Int = (77 * ((c shr 16) and 0xFF) + 150 * ((c shr 8) and 0xFF) + 29 * (c and 0xFF)) shr 8

    private fun warp(src: Bitmap, q: DocQuad): Bitmap {
        val w = src.width.toFloat()
        val h = src.height.toFloat()
        val p = q.points.map { it.first * w to it.second * h }
        fun dist(a: Pair<Float, Float>, b: Pair<Float, Float>) = hypot(a.first - b.first, a.second - b.second)
        var outW = max(dist(p[0], p[1]), dist(p[3], p[2]))
        var outH = max(dist(p[0], p[3]), dist(p[1], p[2]))
        val k = min(1f, 2600f / max(outW, outH).coerceAtLeast(1f))
        outW *= k
        outH *= k
        val ow = outW.roundToInt().coerceAtLeast(32)
        val oh = outH.roundToInt().coerceAtLeast(32)

        val srcPts = floatArrayOf(
            p[0].first, p[0].second, p[1].first, p[1].second,
            p[2].first, p[2].second, p[3].first, p[3].second
        )
        val dstPts = floatArrayOf(0f, 0f, ow.toFloat(), 0f, ow.toFloat(), oh.toFloat(), 0f, oh.toFloat())
        val m = Matrix()
        if (!m.setPolyToPoly(srcPts, 0, dstPts, 0, 4)) return src
        val out = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }

    /** يقسم كل بكسل على "خلفية الإضاءة" المحلية فتختفي الظلال والرمادية، ثم تباين أو تثبيت أبيض/أسود. */
    private fun enhance(input: Bitmap, f: ScanFilter): Bitmap {
        if (f == ScanFilter.NATURAL) return input
        var b = input
        if (b.width.toLong() * b.height > 8_000_000L) {
            val k = sqrt(8_000_000.0 / (b.width.toDouble() * b.height)).toFloat()
            b = Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true)
        }
        val w = b.width
        val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        val lum = IntArray(px.size) { luma(px[it]) }
        val bg = boxBlur(lum, w, h, max(w, h) / 24)

        for (i in px.indices) {
            val bgv = max(bg[i], 40).toFloat()
            if (f == ScanFilter.BW) {
                val t = ((lum[i] / bgv - 0.78f) / 0.14f).coerceIn(0f, 1f)
                val g = (t * 255f).toInt()
                px[i] = (0xFF shl 24) or (g shl 16) or (g shl 8) or g
            } else {
                val k = 235f / bgv
                val r = channel(((px[i] shr 16) and 0xFF) * k)
                val gr = channel(((px[i] shr 8) and 0xFF) * k)
                val bl = channel((px[i] and 0xFF) * k)
                px[i] = (0xFF shl 24) or (r shl 16) or (gr shl 8) or bl
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun channel(v: Float): Int = (((v - 128f) * 1.12f) + 128f).toInt().coerceIn(0, 255)

    /** متوسط صندوقي سريع عبر الصورة التكاملية (آمن من تجاوز Int لأن المساحة ≤ 8 مليون بكسل). */
    private fun boxBlur(src: IntArray, w: Int, h: Int, r: Int): IntArray {
        val iw = w + 1
        val integ = IntArray(iw * (h + 1))
        for (y in 1..h) {
            var row = 0
            for (x in 1..w) {
                row += src[(y - 1) * w + x - 1]
                integ[y * iw + x] = integ[(y - 1) * iw + x] + row
            }
        }
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = max(0, y - r)
            val y1 = min(h, y + r + 1)
            for (x in 0 until w) {
                val x0 = max(0, x - r)
                val x1 = min(w, x + r + 1)
                val sum = integ[y1 * iw + x1] - integ[y0 * iw + x1] - integ[y1 * iw + x0] + integ[y0 * iw + x0]
                out[y * w + x] = sum / ((x1 - x0) * (y1 - y0))
            }
        }
        return out
    }
}
