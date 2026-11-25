package app.kadr.imaging

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * قلب المعالجة (Kotlin صِرف بلا اعتماد على أندرويد) — يعمل على مصفوفات ARGB على شكل شرائح صفوف:
 *  1) توازن أبيض (Gray-World + White-Patch) مع حماية البشرة
 *  2) إزالة الهالات اللونية (Defringe) على الحواف عالية التباين
 *  3) تناغم الألوان + حماية البشرة، رفع الظلال العميقة، تخفيف الإضاءة العالية وحارس التشبّع
 *  4) رفع الدقة Lanczos-3 (فاصل أفقي/رأسي) + 5) وضوح متعدد المستويات (Fine + Medium) بلا هالات
 *  6) دمج إطارات متقاربة لتقليل الضجيج مع محاذاة ورفض الحركة
 */
object ProCore {

    class Analysis(val rGain: Float, val bGain: Float, val lift: Float, val skinFrac: Float)

    class Opts(
        val wb: Boolean = true,
        val defringe: Boolean = true,
        val harmony: Boolean = true,
        val clarity: Boolean = true,
        val lift: Boolean = true,
        val rolloff: Boolean = true
    ) {
        val anyTone: Boolean get() = wb || harmony || lift || rolloff
        val anySource: Boolean get() = defringe || anyTone
    }

    private fun lum(r: Int, g: Int, b: Int): Int = (r * 77 + g * 150 + b * 29) shr 8

    fun isSkin(r: Int, g: Int, b: Int): Boolean =
        r > 80 && r > g && g > b && (r - b) in 15..120 && (r - g) in 5..70 && (g - b) >= 3

    // ------------------------------------------------------------------ تحليل عام
    fun analyze(px: IntArray, n: Int): Analysis {
        var sr = 0.0; var sg = 0.0; var sb = 0.0; var cnt = 0
        val hist = IntArray(256)
        var skin = 0
        for (i in 0 until n) {
            val c = px[i]
            val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255
            hist[lum(r, g, b)]++
            if (isSkin(r, g, b)) skin++
            val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
            if (mx in 12..243 && mx - mn < 90) { sr += r; sg += g; sb += b; cnt++ }
        }
        var gwR = 1f; var gwB = 1f
        if (cnt > n / 20 && sr > 1.0 && sb > 1.0) {
            gwR = (sg / sr).toFloat(); gwB = (sg / sb).toFloat()
        }
        // White-Patch: أسطع 2% (غير محترقة)
        var acc = 0; var thr = 255
        while (thr > 0 && acc < n * 0.02f) { acc += hist[thr]; thr-- }
        var wr = 0.0; var wg = 0.0; var wb = 0.0; var wc = 0
        for (i in 0 until n) {
            val c = px[i]
            val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255
            if (lum(r, g, b) >= thr && max(r, max(g, b)) <= 250) { wr += r; wg += g; wb += b; wc++ }
        }
        var wpR = 1f; var wpB = 1f
        if (wc > n / 200 && wr > 1.0 && wb > 1.0) { wpR = (wg / wr).toFloat(); wpB = (wg / wb).toFloat() }

        val skinFrac = skin.toFloat() / max(1, n)
        val strength = if (skinFrac > 0.08f) 0.5f else 0.75f      // لا نقتل دفء البشرة والإضاءة الداخلية
        val rG = (1f + ((gwR * 0.6f + wpR * 0.4f) - 1f) * strength).coerceIn(0.8f, 1.25f)
        val bG = (1f + ((gwB * 0.6f + wpB * 0.4f) - 1f) * strength).coerceIn(0.8f, 1.25f)

        var dark = 0
        for (i in 0..20) dark += hist[i]
        val lift = (0.03f + dark.toFloat() / max(1, n) * 0.10f).coerceIn(0.02f, 0.08f)
        return Analysis(rG, bG, lift, skinFrac)
    }

    // ------------------------------------------------------------------ مرحلة المصدر: Defringe + لون ونغمة
    /**
     * buf: صفوف [0, rows) بعرض w، والصفوف المطلوب إخراجها هي [top, top+n). النتيجة في out (n×w).
     * الجيران خارج الشريحة يُكرَّرون (replicate) فيطابق حدود الصورة.
     */
    fun processSource(buf: IntArray, w: Int, rows: Int, top: Int, n: Int, out: IntArray, a: Analysis, o: Opts) {
        for (o2 in 0 until n) {
            val r0 = top + o2
            val rm = if (r0 > 0) r0 - 1 else 0
            val rp = if (r0 < rows - 1) r0 + 1 else rows - 1
            for (x in 0 until w) {
                val xm = if (x > 0) x - 1 else 0
                val xp = if (x < w - 1) x + 1 else w - 1
                val c = buf[r0 * w + x]
                var r = (c shr 16 and 255).toFloat()
                var g = (c shr 8 and 255).toFloat()
                var b = (c and 255).toFloat()

                if (o.defringe) {
                    val ci = lum(r.toInt(), g.toInt(), b.toInt())
                    var e = 0
                    var pn = 0
                    for (k in 0 until 4) {
                        val j = when (k) {
                            0 -> rm * w + x
                            1 -> rp * w + x
                            2 -> r0 * w + xm
                            else -> r0 * w + xp
                        }
                        val p = buf[j]
                        val pr = p shr 16 and 255; val pg = p shr 8 and 255; val pb = p and 255
                        e = max(e, abs(lum(pr, pg, pb) - ci))
                        pn += (pr + pb) / 2 - pg
                    }
                    if (e >= 22 && !isSkin(r.toInt(), g.toInt(), b.toInt())) {
                        val pPix = ((r + b) / 2f - g)
                        val delta = pPix - pn / 4f
                        if (abs(delta) > 10f) {
                            val k = 0.8f * min(1f, e / 60f)
                            val ng = g + delta * k
                            val nl = 0.299f * r + 0.587f * ng + 0.114f * b
                            val ol = 0.299f * r + 0.587f * g + 0.114f * b
                            val s = if (nl > 1f) ol / nl else 1f      // نحافظ على الإضاءة فتبقى الحافة حادة
                            r = (r * s).coerceIn(0f, 255f); g = (ng * s).coerceIn(0f, 255f); b = (b * s).coerceIn(0f, 255f)
                        }
                    }
                }
                if (o.anyTone) {
                    if (o.wb) { r *= a.rGain; b *= a.bGain }
                    var y = 0.299f * r + 0.587f * g + 0.114f * b
                    var yn = y / 255f
                    if (o.lift && yn < 0.22f) {
                        val t = 1f - yn / 0.22f
                        val add = a.lift * 255f * t * t
                        r += add; g += add; b += add
                        y += add; yn = y / 255f
                    }
                    if (o.rolloff && yn > 0.78f) {
                        val k = 0.78f
                        val f = k + (1f - k) * (1f - exp(-(yn - k) / (1f - k)))
                        val yt = yn + (f - yn) * 0.6f
                        val gn = yt / yn
                        r *= gn; g *= gn; b *= gn
                        y *= gn
                        val t = ((yn - 0.7f) / 0.3f).coerceIn(0f, 1f)
                        val k2 = 1f - 0.28f * t                    // حارس التشبّع في الإضاءة العالية
                        r = y + (r - y) * k2; g = y + (g - y) * k2; b = y + (b - y) * k2
                    }
                    if (o.harmony) {
                        val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
                        val s = if (mx > 1f) (mx - mn) / mx else 0f
                        var f = 1f
                        if (isSkin(r.toInt().coerceIn(0, 255), g.toInt().coerceIn(0, 255), b.toInt().coerceIn(0, 255))) {
                            if (s > 0.62f) f = 0.93f                // لا تشبّع زائد على البشرة
                        } else {
                            f = 1f + 0.16f * (1f - s)               // حيوية: تدعم الباهت فقط
                            if (b > r && b > g) f *= 1.04f
                            else if (g > r && g > b && s > 0.7f) f *= 0.95f
                        }
                        val yy = 0.299f * r + 0.587f * g + 0.114f * b
                        r = yy + (r - yy) * f; g = yy + (g - yy) * f; b = yy + (b - yy) * f
                    }
                    // سقف للتلوّن المتطرف
                    val mx2 = max(r, max(g, b)); val mn2 = min(r, min(g, b))
                    if (mx2 - mn2 > 225f) {
                        val yy = 0.299f * r + 0.587f * g + 0.114f * b
                        val s = 225f / (mx2 - mn2)
                        r = yy + (r - yy) * s; g = yy + (g - yy) * s; b = yy + (b - yy) * s
                    }
                    r = softClip(r); g = softClip(g); b = softClip(b)
                }
                out[o2 * w + x] = (0xFF shl 24) or (r.toInt().coerceIn(0, 255) shl 16) or
                    (g.toInt().coerceIn(0, 255) shl 8) or b.toInt().coerceIn(0, 255)
            }
        }
    }

    private fun softClip(v: Float): Float = when {
        v <= 0f -> 0f
        v <= 235f -> v
        else -> 235f + 20f * (1f - exp(-(v - 235f) / 20f))
    }

    // ------------------------------------------------------------------ رفع الدقة Lanczos-3
    private class Axis(srcN: Int, dstN: Int) {
        val first = IntArray(dstN)
        val w = IntArray(dstN * 6)

        init {
            val scale = srcN.toDouble() / dstN
            val tmp = DoubleArray(6)
            for (i in 0 until dstN) {
                val center = (i + 0.5) * scale - 0.5
                val f = floor(center).toInt() - 2
                first[i] = f
                var sum = 0.0
                for (j in 0 until 6) { tmp[j] = lanczos(center - (f + j)); sum += tmp[j] }
                var isum = 0
                var big = 0
                for (j in 0 until 6) {
                    val v = Math.round(tmp[j] / sum * 4096.0).toInt()
                    w[i * 6 + j] = v; isum += v
                    if (abs(v) > abs(w[i * 6 + big])) big = j
                }
                w[i * 6 + big] += 4096 - isum
            }
        }

        private fun lanczos(x: Double): Double {
            val ax = abs(x)
            if (ax < 1e-9) return 1.0
            if (ax >= 3.0) return 0.0
            val px = PI * x
            return 3.0 * sin(px) * sin(px / 3.0) / (px * px)
        }
    }

    private fun clamp8(v: Int): Int {
        val t = (v + 2048) shr 12
        return if (t < 0) 0 else if (t > 255) 255 else t
    }

    /**
     * يرفع الصورة من (srcW×srcH) إلى (dstW×dstH) بدون الاحتفاظ بالصورة كاملة في الذاكرة.
     * readRow(y, arr): يملأ صف مصدر. writeRows(y0, n, arr): يستلم n صفاً ناتجاً.
     */
    fun upscale(
        srcW: Int, srcH: Int, dstW: Int, dstH: Int,
        readRow: (Int, IntArray) -> Unit,
        writeRows: (Int, Int, IntArray) -> Unit,
        progress: (Float) -> Unit
    ) {
        val ax = Axis(srcW, dstW)
        val ay = Axis(srcH, dstH)
        val cache = arrayOfNulls<IntArray>(srcH)
        val line = IntArray(srcW)
        val blk = 32
        val outBuf = IntArray(blk * dstW)
        val rowsArr = arrayOfNulls<IntArray>(6)
        var oy = 0
        while (oy < dstH) {
            val n = min(blk, dstH - oy)
            for (k in 0 until n) {
                val y = oy + k
                val f = ay.first[y]
                for (j in 0 until 6) {
                    val sy = (f + j).coerceIn(0, srcH - 1)
                    var hr = cache[sy]
                    if (hr == null) {
                        readRow(sy, line)
                        hr = IntArray(dstW)
                        for (x in 0 until dstW) {
                            val fx = ax.first[x]
                            var r = 0; var g = 0; var b = 0
                            for (t in 0 until 6) {
                                val p = line[(fx + t).coerceIn(0, srcW - 1)]
                                val wt = ax.w[x * 6 + t]
                                r += (p shr 16 and 255) * wt
                                g += (p shr 8 and 255) * wt
                                b += (p and 255) * wt
                            }
                            hr[x] = (0xFF shl 24) or (clamp8(r) shl 16) or (clamp8(g) shl 8) or clamp8(b)
                        }
                        cache[sy] = hr
                    }
                    rowsArr[j] = hr
                }
                val w0 = ay.w[y * 6]; val w1 = ay.w[y * 6 + 1]; val w2 = ay.w[y * 6 + 2]
                val w3 = ay.w[y * 6 + 3]; val w4 = ay.w[y * 6 + 4]; val w5 = ay.w[y * 6 + 5]
                val r0 = rowsArr[0]!!; val r1 = rowsArr[1]!!; val r2 = rowsArr[2]!!
                val r3 = rowsArr[3]!!; val r4 = rowsArr[4]!!; val r5 = rowsArr[5]!!
                val base = k * dstW
                for (x in 0 until dstW) {
                    val p0 = r0[x]; val p1 = r1[x]; val p2 = r2[x]; val p3 = r3[x]; val p4 = r4[x]; val p5 = r5[x]
                    val r = (p0 shr 16 and 255) * w0 + (p1 shr 16 and 255) * w1 + (p2 shr 16 and 255) * w2 +
                        (p3 shr 16 and 255) * w3 + (p4 shr 16 and 255) * w4 + (p5 shr 16 and 255) * w5
                    val g = (p0 shr 8 and 255) * w0 + (p1 shr 8 and 255) * w1 + (p2 shr 8 and 255) * w2 +
                        (p3 shr 8 and 255) * w3 + (p4 shr 8 and 255) * w4 + (p5 shr 8 and 255) * w5
                    val b = (p0 and 255) * w0 + (p1 and 255) * w1 + (p2 and 255) * w2 +
                        (p3 and 255) * w3 + (p4 and 255) * w4 + (p5 and 255) * w5
                    outBuf[base + x] = (0xFF shl 24) or (clamp8(r) shl 16) or (clamp8(g) shl 8) or clamp8(b)
                }
            }
            writeRows(oy, n, outBuf)
            // تحرير الصفوف التي لن تُستخدم بعد الآن
            val nextY = min(oy + n, dstH - 1)
            val keepFrom = (ay.first[nextY]).coerceIn(0, srcH)
            var s = 0
            while (s < keepFrom) { cache[s] = null; s++ }
            oy += n
            progress(oy.toFloat() / dstH)
        }
    }

    // ------------------------------------------------------------------ وضوح متعدد المستويات
    class ClarityWorker(private val w: Int, maxRows: Int, private val radius: Int) {
        private val l = IntArray(w * maxRows)
        private val b1 = IntArray(w * maxRows)
        private val b2 = IntArray(w * maxRows)
        private val tmp = IntArray(w * maxRows)
        private val hbuf = IntArray(w * maxRows)
        private val col = IntArray(w)
        private val r2 = max(2, radius / 2)
        val margin: Int = 2 * r2

        /** boost: تعويض إضافي بعد الرفع (الصور المكبّرة أنعم فتحتاج حدّة أعلى). */
        fun run(buf: IntArray, rows: Int, top: Int, n: Int, out: IntArray, boost: Float) {
            val cnt = rows * w
            for (i in 0 until cnt) {
                val c = buf[i]
                l[i] = lum(c shr 16 and 255, c shr 8 and 255, c and 255)
            }
            box(l, b1, 1, rows)
            box(l, tmp, r2, rows)
            box(tmp, b2, r2, rows)
            val a1 = 0.85f * boost
            val a2 = 0.60f
            for (o in 0 until n) {
                for (x in 0 until w) {
                    val i = (top + o) * w + x
                    val ll = l[i]
                    val d1 = (ll - b1[i]).toFloat()
                    val d2 = (b1[i] - b2[i]).toFloat()
                    val ad1 = abs(d1)
                    val e = ad1 + abs(d2)
                    val flat = ((e - 2f) / 8f).coerceIn(0f, 1f)             // يحمي المساحات الملساء
                    val fine = if (ad1 <= 2f) 0f else (if (d1 > 0f) 1f else -1f) * min(ad1 - 2f, 30f)
                    val med = d2 * 20f / (20f + abs(d2))                      // ضغط ناعم يمنع الهالات
                    val tw = (1.15f - abs(ll - 128) / 150f).coerceIn(0.45f, 1f)
                    val delta = ((a1 * fine * flat + a2 * med) * tw).coerceIn(-40f, 40f)
                    val c = buf[i]
                    val r = ((c shr 16 and 255) + delta).toInt().coerceIn(0, 255)
                    val g = ((c shr 8 and 255) + delta).toInt().coerceIn(0, 255)
                    val b = ((c and 255) + delta).toInt().coerceIn(0, 255)
                    out[o * w + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }

        /** تمويه صندوقي O(1) لكل بكسل (نافذة 2r+1 مع تكرار الحواف). */
        private fun box(src: IntArray, dst: IntArray, r: Int, rows: Int) {
            val win = 2 * r + 1
            for (y in 0 until rows) {
                val o = y * w
                var sum = 0
                for (k in -r..r) sum += src[o + k.coerceIn(0, w - 1)]
                for (x in 0 until w) {
                    hbuf[o + x] = sum / win
                    sum += src[o + min(x + r + 1, w - 1)] - src[o + max(x - r, 0)]
                }
            }
            // رأسي
            java.util.Arrays.fill(col, 0)
            for (k in -r..r) {
                val o = k.coerceIn(0, rows - 1) * w
                for (x in 0 until w) col[x] += hbuf[o + x]
            }
            for (y in 0 until rows) {
                val oAdd = min(y + r + 1, rows - 1) * w
                val oSub = max(y - r, 0) * w
                val oy = y * w
                for (x in 0 until w) {
                    val v = col[x] / win
                    col[x] += hbuf[oAdd + x] - hbuf[oSub + x]
                    dst[oy + x] = v
                }
            }
        }
    }

    // ------------------------------------------------------------------ دمج الإطارات (تقليل الضجيج)
    class FrameMerger(private val w: Int, private val h: Int, ref: IntArray) {
        private val sr = ShortArray(w * h)
        private val sg = ShortArray(w * h)
        private val sb = ShortArray(w * h)
        private val cnt = ByteArray(w * h)
        private val ref = ref

        init {
            for (i in 0 until w * h) {
                val c = ref[i]
                sr[i] = (c shr 16 and 255).toShort(); sg[i] = (c shr 8 and 255).toShort(); sb[i] = (c and 255).toShort()
                cnt[i] = 1
            }
        }

        /** يضيف إطاراً بعد إزاحته (dx,dy) ليطابق المرجع؛ البكسل المختلف كثيراً (حركة) يُرفض. */
        fun add(frame: IntArray, dx: Int, dy: Int) {
            for (y in 0 until h) {
                val fy = y + dy
                if (fy < 0 || fy >= h) continue
                for (x in 0 until w) {
                    val fx = x + dx
                    if (fx < 0 || fx >= w) continue
                    val i = y * w + x
                    val c = frame[fy * w + fx]
                    val fr = c shr 16 and 255; val fg = c shr 8 and 255; val fb = c and 255
                    val rc = ref[i]
                    val d = max(abs(fr - (rc shr 16 and 255)), max(abs(fg - (rc shr 8 and 255)), abs(fb - (rc and 255))))
                    if (d <= 28 && cnt[i] < 100) {
                        sr[i] = (sr[i] + fr).toShort(); sg[i] = (sg[i] + fg).toShort(); sb[i] = (sb[i] + fb).toShort()
                        cnt[i] = (cnt[i] + 1).toByte()
                    }
                }
            }
        }

        fun result(out: IntArray) {
            for (i in 0 until w * h) {
                val n = cnt[i].toInt()
                out[i] = (0xFF shl 24) or (((sr[i] + n / 2) / n) shl 16) or (((sg[i] + n / 2) / n) shl 8) or ((sb[i] + n / 2) / n)
            }
        }
    }

    /** إزاحة (dx,dy) بحيث frame[x+dx, y+dy] ≈ ref[x,y]: بحث خشن على 1/4 ثم دقيق بالبكسل. */
    fun estimateShift(ref: IntArray, frame: IntArray, w: Int, h: Int): IntArray {
        val sw = w / 4; val sh = h / 4
        if (sw < 16 || sh < 16) return intArrayOf(0, 0)
        val a = small(ref, w, sw, sh)
        val b = small(frame, w, sw, sh)
        var bx = 0; var by = 0; var best = Long.MAX_VALUE
        for (dy in -8..8) for (dx in -8..8) {
            val s = sad(a, b, sw, sh, dx, dy, 2)
            if (s < best) { best = s; bx = dx; by = dy }
        }
        val la = lumaFull(ref, w * h); val lb = lumaFull(frame, w * h)
        val cx = bx * 4; val cy = by * 4
        var fx = cx; var fy = cy; best = Long.MAX_VALUE
        for (dy in cy - 4..cy + 4) for (dx in cx - 4..cx + 4) {
            val s = sad(la, lb, w, h, dx, dy, 6)
            if (s < best) { best = s; fx = dx; fy = dy }
        }
        return intArrayOf(fx, fy)
    }

    private fun lumaFull(p: IntArray, n: Int): IntArray {
        val o = IntArray(n)
        for (i in 0 until n) { val c = p[i]; o[i] = lum(c shr 16 and 255, c shr 8 and 255, c and 255) }
        return o
    }

    private fun small(p: IntArray, w: Int, sw: Int, sh: Int): IntArray {
        val o = IntArray(sw * sh)
        for (y in 0 until sh) for (x in 0 until sw) {
            var s = 0
            for (j in 0 until 4) for (i in 0 until 4) {
                val c = p[(y * 4 + j) * w + x * 4 + i]
                s += lum(c shr 16 and 255, c shr 8 and 255, c and 255)
            }
            o[y * sw + x] = s shr 4
        }
        return o
    }

    private fun sad(a: IntArray, b: IntArray, w: Int, h: Int, dx: Int, dy: Int, step: Int): Long {
        var s = 0L; var c = 0
        var y = max(0, -dy)
        val yEnd = min(h, h - dy)
        while (y < yEnd) {
            var x = max(0, -dx)
            val xEnd = min(w, w - dx)
            while (x < xEnd) {
                s += abs(a[y * w + x] - b[(y + dy) * w + x + dx]); c++
                x += step
            }
            y += step
        }
        return if (c < 64) Long.MAX_VALUE else s * 1000 / c
    }
}
