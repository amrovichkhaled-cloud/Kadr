package app.kadr.imaging

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * محرك تحسين حقيقي على البكسلات، يعمل على شرائح صفوف (ذاكرة محدودة) وبدقة الصورة الكاملة:
 * 1) إزالة تشويش ثنائية الجانب 3×3 مُوجَّهة بالإضاءة (تحفظ الحواف، وتشتدّ حسب ISO)
 * 2) Unsharp Mask على الإضاءة مع Coring (يتجاهل الحبيبات) وسقف للهالات
 * 3) منحنى نغمي تكيفي (رفع ظلال + ضغط إضاءة عالية + تباين S) مبني على مدرّج الصورة + حيوية لون
 */
object ImageEnhancer {

    const val MAX_PIXELS = 26_000_000L
    private const val BLOCK = 128
    private const val M = 2

    fun canProcess(w: Int, h: Int) = w.toLong() * h <= MAX_PIXELS

    fun enhance(src: Bitmap, iso: Int, hdrBoost: Boolean): Bitmap {
        val bmp = if (src.isMutable && src.config == Bitmap.Config.ARGB_8888) src
        else src.copy(Bitmap.Config.ARGB_8888, true)
        val w = bmp.width
        val h = bmp.height
        val effIso = if (iso <= 0) 200 else iso

        val gain = buildGainLut(bmp, hdrBoost)           // gain*256 لكل إضاءة
        val lumOut = IntArray(256) { y -> 0 }            // الإضاءة الناتجة لحساب التشبّع
        for (y in 0..255) lumOut[y] = min(255, (y * gain.lut[y]) shr 8)
        val satQ = (gain.sat * 256).toInt()

        // نطاق إزالة التشويش من ISO (ISO منخفض = لا إزالة)
        val denoise = effIso > 100
        val sigma = (3f + effIso / 100f * 1.6f).coerceIn(3f, 28f)
        val rw = IntArray(256) { d -> (64 * exp(-(d * d) / (2f * sigma * sigma))).toInt() }
        val sharpAmt = (0.95f - min(0.45f, effIso / 3500f))
        val core = (2 + min(6, effIso / 400))
        val clip = 26

        val buf = IntArray((BLOCK + 2 * M) * w)
        val dn = IntArray((BLOCK + 2 * M) * w)
        val out = IntArray(BLOCK * w)
        val lum1 = ByteArray((BLOCK + 2 * M) * w)
        val lum2 = ByteArray((BLOCK + 2 * M) * w)
        val carry = IntArray(M * w)

        var y0 = 0
        while (y0 < h) {
            val y1 = min(h, y0 + BLOCK)
            val n = y1 - y0
            val top = if (y0 == 0) 0 else M
            val bot = min(M, h - y1)
            val rows = top + n + bot
            if (top > 0) System.arraycopy(carry, 0, buf, 0, M * w)
            bmp.getPixels(buf, top * w, w, 0, y0, w, n + bot)
            if (y1 < h) System.arraycopy(buf, (top + n - M) * w, carry, 0, M * w)

            for (i in 0 until rows * w) {
                val c = buf[i]
                lum1[i] = (((c shr 16 and 255) * 77 + (c shr 8 and 255) * 150 + (c and 255) * 29) shr 8).toByte()
            }
            // المرحلة 1: إزالة التشويش
            for (r in 0 until rows) {
                val rm = if (r > 0) r - 1 else 0
                val rp = if (r < rows - 1) r + 1 else rows - 1
                for (x in 0 until w) {
                    val i = r * w + x
                    val c = buf[i]
                    if (!denoise) { dn[i] = c; continue }
                    val xm = if (x > 0) x - 1 else 0
                    val xp = if (x < w - 1) x + 1 else w - 1
                    val yc = lum1[i].toInt() and 255
                    var sr = (c shr 16 and 255) * 256
                    var sg = (c shr 8 and 255) * 256
                    var sb = (c and 255) * 256
                    var sw = 256                                   // وزن المركز 4×64
                    var k = 0
                    while (k < 8) {
                        val rr: Int; val xx: Int; val sp: Int
                        when (k) {
                            0 -> { rr = rm; xx = xm; sp = 1 }
                            1 -> { rr = rm; xx = x; sp = 2 }
                            2 -> { rr = rm; xx = xp; sp = 1 }
                            3 -> { rr = r; xx = xm; sp = 2 }
                            4 -> { rr = r; xx = xp; sp = 2 }
                            5 -> { rr = rp; xx = xm; sp = 1 }
                            6 -> { rr = rp; xx = x; sp = 2 }
                            else -> { rr = rp; xx = xp; sp = 1 }
                        }
                        val j = rr * w + xx
                        val wt = rw[abs((lum1[j].toInt() and 255) - yc)] * sp
                        val p = buf[j]
                        sr += (p shr 16 and 255) * wt
                        sg += (p shr 8 and 255) * wt
                        sb += (p and 255) * wt
                        sw += wt
                        k++
                    }
                    dn[i] = (0xFF shl 24) or ((sr / sw) shl 16) or ((sg / sw) shl 8) or (sb / sw)
                }
            }
            for (i in 0 until rows * w) {
                val c = dn[i]
                lum2[i] = (((c shr 16 and 255) * 77 + (c shr 8 and 255) * 150 + (c and 255) * 29) shr 8).toByte()
            }
            // المرحلة 2: حدّة + منحنى نغمي + حيوية
            for (o in 0 until n) {
                val r = top + o
                val rm = if (r > 0) r - 1 else 0
                val rp = if (r < rows - 1) r + 1 else rows - 1
                for (x in 0 until w) {
                    val i = r * w + x
                    val xm = if (x > 0) x - 1 else 0
                    val xp = if (x < w - 1) x + 1 else w - 1
                    val yc = lum2[i].toInt() and 255
                    val blur = ((lum2[rm * w + xm].toInt() and 255) + 2 * (lum2[rm * w + x].toInt() and 255) +
                        (lum2[rm * w + xp].toInt() and 255) + 2 * (lum2[r * w + xm].toInt() and 255) + 4 * yc +
                        2 * (lum2[r * w + xp].toInt() and 255) + (lum2[rp * w + xm].toInt() and 255) +
                        2 * (lum2[rp * w + x].toInt() and 255) + (lum2[rp * w + xp].toInt() and 255)) shr 4
                    val detail = yc - blur
                    val a = abs(detail)
                    val d = if (a <= core) 0 else {
                        val v = (min(a - core, clip) * sharpAmt).toInt()
                        if (detail > 0) v else -v
                    }
                    val c = dn[i]
                    var rr = (c shr 16 and 255) + d
                    var gg = (c shr 8 and 255) + d
                    var bb = (c and 255) + d
                    rr = rr.coerceIn(0, 255); gg = gg.coerceIn(0, 255); bb = bb.coerceIn(0, 255)
                    val yl = ((rr * 77 + gg * 150 + bb * 29) shr 8).coerceIn(0, 255)
                    val gq = gain.lut[yl]
                    val yy = lumOut[yl]
                    rr = (rr * gq) shr 8; gg = (gg * gq) shr 8; bb = (bb * gq) shr 8
                    rr = (yy + (((rr - yy) * satQ) shr 8)).coerceIn(0, 255)
                    gg = (yy + (((gg - yy) * satQ) shr 8)).coerceIn(0, 255)
                    bb = (yy + (((bb - yy) * satQ) shr 8)).coerceIn(0, 255)
                    out[o * w + x] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
                }
            }
            bmp.setPixels(out, 0, w, 0, y0, w, n)
            y0 = y1
        }
        return bmp
    }

    private class Gain(val lut: IntArray, val sat: Float)

    /** يبني LUT الكسب النغمي من إحصاءات مدرّج صورة مصغّرة. */
    private fun buildGainLut(bmp: Bitmap, hdrBoost: Boolean): Gain {
        val sw = 192
        val sh = max(1, 192 * bmp.height / bmp.width)
        val small = Bitmap.createScaledBitmap(bmp, sw, sh, true)
        val px = IntArray(sw * sh)
        small.getPixels(px, 0, sw, 0, 0, sw, sh)
        if (small !== bmp) small.recycle()
        val hist = IntArray(256)
        for (c in px) hist[((c shr 16 and 255) * 77 + (c shr 8 and 255) * 150 + (c and 255) * 29) shr 8]++
        val total = px.size.toFloat()
        var sum = 0f; var acc = 0; var p5 = 0; var p95 = 255
        var gotP5 = false; var gotP95 = false
        var dark = 0; var bright = 0
        for (i in 0..255) {
            sum += i * hist[i]
            acc += hist[i]
            if (!gotP5 && acc >= total * 0.05f) { p5 = i; gotP5 = true }
            if (!gotP95 && acc >= total * 0.95f) { p95 = i; gotP95 = true }
            if (i <= 20) dark += hist[i]
            if (i >= 245) bright += hist[i]
        }
        val mean = sum / total / 255f
        val fDark = dark / total
        val fBright = bright / total
        var sh1 = ((0.40f - mean) * 1.4f + fDark * 1.2f).coerceIn(0.10f, 0.60f)
        var hl = (fBright * 6f + max(0f, p95 / 255f - 0.92f) * 2f).coerceIn(0.05f, 0.45f)
        if (hdrBoost) { sh1 = min(sh1 + 0.08f, 0.68f); hl = min(hl + 0.06f, 0.52f) }
        val k = if ((p95 - p5) / 255f < 0.70f) 0.28f else 0.15f
        val lut = IntArray(256)
        lut[0] = 256
        for (i in 1..255) {
            val y = i / 255f
            val t = 1f - y
            var f = y + sh1 * 2f * y * t * t - hl * 2f * y * y * t      // ظلال/إضاءة عالية
            f = f.coerceIn(0f, 1f)
            f += k * (f * f * (3f - 2f * f) - f)                         // منحنى S
            val g = (f / y).coerceIn(0.6f, 2.2f)
            lut[i] = (g * 256f).toInt()
        }
        return Gain(lut, if (hdrBoost) 1.12f else 1.08f)
    }
}
