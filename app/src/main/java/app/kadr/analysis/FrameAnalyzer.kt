package app.kadr.analysis

import android.graphics.Rect
import android.os.SystemClock
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import app.kadr.model.FaceBox
import app.kadr.model.FrameAnalysis
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.nio.ByteBuffer
import java.util.concurrent.Executor

/**
 * يحلّل كل إطار: كشف الوجوه (ML Kit) + سطوع الإطار/الوجوه من قناة Y.
 * كل الإحداثيات تتحوّل لمطبّعة (0..1) نسبةً للجزء المرئي في المعاينة (cropRect من ViewPort)،
 * ومقلوبة أفقياً مع الكاميرا الأمامية لتطابق ما يراه المستخدم.
 * نتيجة ML Kit تُعالَج على [executor] (مش على الـ Main thread).
 */
class FrameAnalyzer(
    private val executor: Executor,
    private val onResult: (FrameAnalysis) -> Unit
) : ImageAnalysis.Analyzer {

    @Volatile var mirror = false
    @Volatile var detectDoc = false      // كشف حواف المستند الحي (وضع المسح فقط)
    private var lastRun = 0L

    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.1f)
            .build()
    )

    @androidx.annotation.OptIn(ExperimentalGetImage::class)
    override fun analyze(image: ImageProxy) {
        val media = image.image
        val now = SystemClock.elapsedRealtime()
        if (media == null || now - lastRun < MIN_INTERVAL_MS) { image.close(); return }  // ~15 إطار/ث تكفي
        lastRun = now

        val rotation = image.imageInfo.rotationDegrees
        detector.process(InputImage.fromMediaImage(media, rotation))
            .addOnSuccessListener(executor) { faces ->
                runCatching { measure(image, rotation, faces) }.onSuccess(onResult)
            }
            .addOnCompleteListener(executor) { image.close() }
    }

    fun close() = detector.close()

    // ---------------------------------------------------------------------------------

    private fun measure(image: ImageProxy, rotation: Int, faces: List<Face>): FrameAnalysis {
        val rawW = image.width
        val rawH = image.height
        val full = Rect(0, 0, rawW, rawH)
        val rawCrop = image.cropRect.takeIf { !it.isEmpty } ?: full
        val crop = uprightCrop(rawCrop, rawW, rawH, rotation)
        val cw = crop.width().coerceAtLeast(1).toFloat()
        val ch = crop.height().coerceAtLeast(1).toFloat()

        val boxes = faces.mapNotNull { f ->
            val b = f.boundingBox
            var l = (b.left - crop.left) / cw
            var r = (b.right - crop.left) / cw
            val t = (b.top - crop.top) / ch
            val bt = (b.bottom - crop.top) / ch
            if (mirror) { val nl = 1f - r; r = 1f - l; l = nl }
            val cx = (l + r) / 2f
            val cy = (t + bt) / 2f
            if (cx !in 0f..1f || cy !in 0f..1f) null else FaceBox(l, t, r, bt, eyesClosed(f, r - l))
        }

        val plane = image.planes[0]
        val sampler = LumaSampler(plane.buffer, plane.rowStride, plane.pixelStride, rawW, rawH, rotation)
        // شبكة سطوع 80x60 بإحداثيات الشاشة (مقلوبة مع الأمامية)، كل خلية متوسط 4 عينات
        val grid = IntArray(GW * GH)
        val qx = cw / GW / 4f
        val qy = ch / GH / 4f
        for (gy in 0 until GH) {
            val cyc = crop.top + ch * (gy + 0.5f) / GH
            val y0 = (cyc - qy).toInt()
            val y1 = (cyc + qy).toInt()
            for (gx in 0 until GW) {
                val src = if (mirror) GW - 1 - gx else gx
                val cxc = crop.left + cw * (src + 0.5f) / GW
                val x0 = (cxc - qx).toInt()
                val x1 = (cxc + qx).toInt()
                grid[gy * GW + gx] = (sampler.at(x0, y0) + sampler.at(x1, y0) + sampler.at(x0, y1) + sampler.at(x1, y1)) shr 2
            }
        }
        val frameLuma = grid.sum().toFloat() / grid.size
        // هستوجرام حي (32 خانة) + خلايا محروقة للزيبرا، من نفس شبكة السطوع
        val hist = IntArray(32)
        val hot = ArrayList<Int>()
        for (i in grid.indices) {
            val v = grid[i]
            hist[(v * 32 / 256).coerceIn(0, 31)]++
            if (v >= 245 && hot.size < 400) hot += i
        }

        var sum = 0f; var n = 0
        for (f in faces) {
            val b = f.boundingBox
            val dx = (b.width() * 0.2f).toInt()
            val dy = (b.height() * 0.2f).toInt()
            val l = maxOf(b.left + dx, crop.left)
            val t = maxOf(b.top + dy, crop.top)
            val r = minOf(b.right - dx, crop.right)
            val bt = minOf(b.bottom - dy, crop.bottom)
            val m = sampler.mean(l, t, r, bt, 6)
            if (m >= 0f) { sum += m; n++ }
        }
        val scene = SceneAnalyzer.analyze(grid, GW, GH)
        val doc = if (detectDoc) DocumentDetector.detect(grid, GW, GH) else null
        val geo = GeometryAnalyzer.analyze(grid, GW, GH, scene.framed)
        return FrameAnalysis(boxes, frameLuma, if (n > 0) sum / n else null, scene, doc, geo,
            hist = hist.toList(), hot = hot)
    }

    /** عين واحدة على الأقل مقفولة (إغماض أو غمزة). يتجاهل الوجوه الصغيرة جداً لعدم دقة الاحتمالات. */
    private fun eyesClosed(f: Face, widthNorm: Float): Boolean {
        if (widthNorm < 0.08f) return false
        val l = f.leftEyeOpenProbability
        val r = f.rightEyeOpenProbability
        return (l != null && l < EYE_CLOSED) || (r != null && r < EYE_CLOSED)
    }

    /** يحوّل مستطيل القص من إحداثيات البافر الخام لإحداثيات الصورة المعدولة (بعد التدوير). */
    private fun uprightCrop(c: Rect, w: Int, h: Int, rot: Int): Rect = when (rot) {
        90 -> Rect(h - c.bottom, c.left, h - c.top, c.right)
        180 -> Rect(w - c.right, h - c.bottom, w - c.left, h - c.top)
        270 -> Rect(c.top, w - c.right, c.bottom, w - c.left)
        else -> c
    }

    /** يقرأ قناة Y بإحداثيات "الصورة المعدولة" ويحوّلها لبافر خام حسب التدوير. */
    private class LumaSampler(
        val buf: ByteBuffer, val rowStride: Int, val pixelStride: Int,
        val w: Int, val h: Int, val rotation: Int
    ) {
        fun at(ux: Int, uy: Int): Int {
            val x: Int
            val y: Int
            when (rotation) {
                90 -> { x = uy; y = h - ux }
                180 -> { x = w - ux; y = h - uy }
                270 -> { x = w - uy; y = ux }
                else -> { x = ux; y = uy }
            }
            val idx = y.coerceIn(0, h - 1) * rowStride + x.coerceIn(0, w - 1) * pixelStride
            return if (idx in 0 until buf.limit()) buf.get(idx).toInt() and 0xFF else 0
        }

        /** متوسط سطوع على شبكة n×n داخل المستطيل. يرجّع -1 لو المستطيل فاضي. */
        fun mean(l: Int, t: Int, r: Int, b: Int, n: Int): Float {
            if (r <= l || b <= t) return -1f
            var sum = 0L
            for (i in 0 until n) {
                val uy = t + (b - t) * (2 * i + 1) / (2 * n)
                for (j in 0 until n) {
                    val ux = l + (r - l) * (2 * j + 1) / (2 * n)
                    sum += at(ux, uy)
                }
            }
            return sum.toFloat() / (n * n)
        }
    }

    private companion object {
        const val MIN_INTERVAL_MS = 66L
        const val GW = 80
        const val GH = 60
        const val EYE_CLOSED = 0.35f
    }
}
