package app.kadr.imaging

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.StringRes
import androidx.exifinterface.media.ExifInterface
import app.kadr.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** مستويات الدقة: الأصلي، ×2، 4K (ضلع طويل 3840)، فائق (7680 ≈ 8K) — كلها مقيّدة بأمان الذاكرة. */
enum class QualityLevel(@StringRes val labelRes: Int, val longSide: Int, val mult: Float) {
    ORIGINAL(R.string.q_original, 0, 1f),
    X2(R.string.q_x2, 0, 2f),
    UHD(R.string.q_4k, 3840, 0f),
    ULTRA(R.string.q_ultra, 7680, 0f)
}

enum class OutFormat(
    @StringRes val labelRes: Int, val mime: String, val ext: String,
    val quality: Int, val sizeFactor: Float, val format: Bitmap.CompressFormat
) {
    JPEG90(R.string.f_jpeg90, "image/jpeg", "jpg", 90, 0.7f, Bitmap.CompressFormat.JPEG),
    JPEG98(R.string.f_jpeg98, "image/jpeg", "jpg", 98, 1.5f, Bitmap.CompressFormat.JPEG),
    PNG(R.string.f_png, "image/png", "png", 100, 0f, Bitmap.CompressFormat.PNG)
}

data class Probe(val w: Int, val h: Int, val bytes: Long)
data class Plan(val outW: Int, val outH: Int, val scale: Float, val capped: Boolean, val bytes: Long)

object ProEnhancer {

    private const val SOURCE_MAX_PX = 26_000_000L
    private const val BLOCK = 128

    // ---------------------------------------------------------------- فحص وتخطيط (للتقدير الفوري)
    fun probe(context: Context, uri: Uri): Probe? = runCatching {
        val cr = context.contentResolver
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        if (o.outWidth <= 0 || o.outHeight <= 0) return@runCatching null
        val ori = cr.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL
        val swap = ori == ExifInterface.ORIENTATION_ROTATE_90 || ori == ExifInterface.ORIENTATION_ROTATE_270 ||
            ori == ExifInterface.ORIENTATION_TRANSPOSE || ori == ExifInterface.ORIENTATION_TRANSVERSE
        val bytes = cr.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        Probe(if (swap) o.outHeight else o.outWidth, if (swap) o.outWidth else o.outHeight, max(0L, bytes))
    }.getOrNull()

    /** أقصى عدد بكسلات آمن للصورة الناتجة حسب الذاكرة المتاحة الآن. */
    fun maxOutPixels(): Long {
        val rt = Runtime.getRuntime()
        val avail = rt.maxMemory() - (rt.totalMemory() - rt.freeMemory())
        return (avail * 0.40 / 4.0).toLong().coerceIn(8_000_000L, 60_000_000L)
    }

    fun plan(p: Probe, level: QualityLevel, fmt: OutFormat): Plan {
        val srcLong = max(p.w, p.h).toFloat()
        var target = when (level) {
            QualityLevel.ORIGINAL -> srcLong
            QualityLevel.X2 -> srcLong * level.mult
            else -> max(srcLong, level.longSide.toFloat())
        }
        var scale = target / srcLong
        var capped = false
        val cap = maxOutPixels().toDouble()
        val px = p.w.toDouble() * p.h * scale * scale
        if (px > cap) {
            scale = sqrt(cap / (p.w.toDouble() * p.h)).toFloat()
            capped = scale < target / srcLong - 0.01f
            if (scale < 1f) scale = 1f
        }
        target = srcLong * scale
        val outW = (p.w * scale).roundToInt()
        val outH = (p.h * scale).roundToInt()
        return Plan(outW, outH, scale, capped, estimateBytes(p, outW, outH, scale, fmt))
    }

    /** تقدير تقريبي: كثافة ملف المصدر (بايت/بكسل) × عامل الجودة، وتقل مع التكبير لأن البكسلات المضافة ملساء. */
    fun estimateBytes(p: Probe, outW: Int, outH: Int, scale: Float, fmt: OutFormat): Long {
        val outPx = outW.toDouble() * outH
        val smooth = 1.0 + 0.30 * (scale - 1.0).coerceAtLeast(0.0)
        return if (fmt == OutFormat.PNG) {
            (outPx * 5.0 / (1.0 + 0.15 * (scale - 1.0).coerceAtLeast(0.0))).toLong()
        } else {
            val srcBpp = if (p.bytes > 0) (p.bytes.toDouble() / (p.w.toDouble() * p.h)).coerceIn(0.25, 3.0) else 1.1
            (outPx * srcBpp * fmt.sizeFactor / smooth).toLong()
        }
    }

    // ---------------------------------------------------------------- معاينة قبل/بعد
    fun preview(context: Context, uri: Uri, o: ProCore.Opts): Pair<Bitmap, Bitmap>? = runCatching {
        val src = loadMutable(context, uri, 1080) ?: return@runCatching null
        val before = src.copy(Bitmap.Config.ARGB_8888, false)
        val a = analyzeBitmap(src)
        if (o.anySource) sourceStage(src, a, o) { }
        if (o.clarity) clarityStage(src, 1f) { }
        Pair(before, src)
    }.getOrNull()

    // ---------------------------------------------------------------- التنفيذ الكامل
    /**
     * يعالج [uris] (أكثر من واحد = دمج إطارات) ويحفظ النتيجة في Pictures/Kadr. يرجع Uri أو null.
     * يجب استدعاؤه من خيط خلفي.
     */
    fun run(
        context: Context, uris: List<Uri>, level: QualityLevel, fmt: OutFormat,
        o: ProCore.Opts, progress: (Float) -> Unit
    ): Uri? {
        val first = uris.first()
        val probe = probe(context, first) ?: return null
        val pl = plan(probe, level, fmt)
        val srcLong = max(probe.w, probe.h)
        val targetLong = max(pl.outW, pl.outH)
        var maxSide = if (targetLong > srcLong) min(srcLong, 4096) else min(srcLong, targetLong)
        if (probe.w.toLong() * probe.h > SOURCE_MAX_PX && targetLong <= srcLong) {
            maxSide = min(maxSide, sqrt(SOURCE_MAX_PX.toDouble() * max(probe.w, probe.h) / min(probe.w, probe.h)).toInt())
        }
        if (uris.size > 1) maxSide = min(maxSide, 3200)

        progress(0.02f)
        var bmp = loadMutable(context, first, maxSide) ?: return null
        val meta = ExifKeeper.read(context, first)

        // 1) دمج الإطارات
        if (uris.size > 1) {
            bmp = mergeFrames(context, bmp, uris.drop(1), maxSide) { progress(0.05f + 0.15f * it) }
        }
        progress(0.20f)

        // 2) مرحلة المصدر: Defringe + لون + نغمة
        if (o.anySource) {
            val a = analyzeBitmap(bmp)
            sourceStage(bmp, a, o) { progress(0.20f + 0.15f * it) }
        }
        progress(0.35f)

        // 3) رفع الدقة
        val ratio = targetLong.toFloat() / max(bmp.width, bmp.height)
        var scaleDone = 1f
        if (ratio > 1.02f) {
            val ow = (bmp.width * ratio).roundToInt()
            val oh = (bmp.height * ratio).roundToInt()
            val src = bmp
            val dst = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
            ProCore.upscale(
                src.width, src.height, ow, oh,
                readRow = { y, arr -> src.getPixels(arr, 0, src.width, 0, y, src.width, 1) },
                writeRows = { y0, n, arr -> dst.setPixels(arr, 0, ow, 0, y0, ow, n) },
                progress = { progress(0.35f + 0.40f * it) }
            )
            src.recycle()
            bmp = dst
            scaleDone = ratio
        }
        progress(0.75f)

        // 4) وضوح متعدد المستويات وإعادة بناء التفاصيل
        if (o.clarity) {
            clarityStage(bmp, 1f + 0.12f * min(3f, scaleDone - 1f)) { progress(0.75f + 0.15f * it) }
        }
        progress(0.90f)

        // 5) الحفظ
        val out = save(context, bmp, fmt)
        bmp.recycle()
        if (out != null && fmt != OutFormat.PNG) meta?.restore(context, out)
        progress(1f)
        return out
    }

    // ---------------------------------------------------------------- مراحل داخلية
    private fun loadMutable(context: Context, uri: Uri, maxSide: Int): Bitmap? {
        val b = PhotoPostProcessor.loadUpright(context, uri, maxSide) ?: return null
        if (b.isMutable && b.config == Bitmap.Config.ARGB_8888) return b
        val c = b.copy(Bitmap.Config.ARGB_8888, true)
        b.recycle()
        return c
    }

    private fun analyzeBitmap(bmp: Bitmap): ProCore.Analysis {
        val sw = 192
        val sh = max(1, 192 * bmp.height / bmp.width)
        val small = Bitmap.createScaledBitmap(bmp, sw, sh, true)
        val px = IntArray(sw * sh)
        small.getPixels(px, 0, sw, 0, 0, sw, sh)
        if (small !== bmp) small.recycle()
        return ProCore.analyze(px, px.size)
    }

    private fun sourceStage(bmp: Bitmap, a: ProCore.Analysis, o: ProCore.Opts, progress: (Float) -> Unit) {
        val w = bmp.width
        val h = bmp.height
        val buf = IntArray((BLOCK + 2) * w)
        val out = IntArray(BLOCK * w)
        var y0 = 0
        while (y0 < h) {
            val y1 = min(h, y0 + BLOCK)
            val n = y1 - y0
            val ys = max(0, y0 - 1)
            val ye = min(h, y1 + 1)
            bmp.getPixels(buf, 0, w, 0, ys, w, ye - ys)
            ProCore.processSource(buf, w, ye - ys, y0 - ys, n, out, a, o)
            bmp.setPixels(out, 0, w, 0, y0, w, n)
            y0 = y1
            progress(y0.toFloat() / h)
        }
    }

    private fun clarityStage(bmp: Bitmap, boost: Float, progress: (Float) -> Unit) {
        val w = bmp.width
        val h = bmp.height
        val radius = (max(w, h) / 480).coerceIn(4, 16)
        val block = 96
        val worker = ProCore.ClarityWorker(w, block + 2 * (max(2, radius / 2) * 2), radius)
        val m = worker.margin
        val buf = IntArray((block + 2 * m) * w)
        val out = IntArray(block * w)
        var y0 = 0
        while (y0 < h) {
            val y1 = min(h, y0 + block)
            val n = y1 - y0
            val ys = max(0, y0 - m)
            val ye = min(h, y1 + m)
            bmp.getPixels(buf, 0, w, 0, ys, w, ye - ys)
            worker.run(buf, ye - ys, y0 - ys, n, out, boost)
            bmp.setPixels(out, 0, w, 0, y0, w, n)
            y0 = y1
            progress(y0.toFloat() / h)
        }
    }

    private fun mergeFrames(
        context: Context, ref: Bitmap, others: List<Uri>, maxSide: Int, progress: (Float) -> Unit
    ): Bitmap {
        val w = ref.width
        val h = ref.height
        val refPx = IntArray(w * h)
        ref.getPixels(refPx, 0, w, 0, 0, w, h)
        val merger = ProCore.FrameMerger(w, h, refPx)
        val px = IntArray(w * h)
        others.forEachIndexed { i, u ->
            val f = runCatching { loadMutable(context, u, maxSide) }.getOrNull()
            if (f != null) {
                if (f.width == w && f.height == h) {
                    f.getPixels(px, 0, w, 0, 0, w, h)
                    val s = ProCore.estimateShift(refPx, px, w, h)
                    merger.add(px, s[0], s[1])
                }
                f.recycle()
            }
            progress((i + 1f) / others.size)
        }
        merger.result(refPx)
        ref.setPixels(refPx, 0, w, 0, 0, w, h)
        return ref
    }

    private fun save(context: Context, bmp: Bitmap, fmt: OutFormat): Uri? {
        val name = "KADR_PRO_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, fmt.mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Kadr")
        }
        val cr = context.contentResolver
        val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        val ok = runCatching {
            cr.openOutputStream(uri)?.use { bmp.compress(fmt.format, fmt.quality, it) } ?: false
        }.getOrDefault(false)
        if (!ok) { cr.delete(uri, null, null); return null }
        return uri
    }
}
