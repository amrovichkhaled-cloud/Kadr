package app.kadr.imaging

import android.graphics.BitmapFactory
import java.io.File
import kotlin.math.max

/** يقيس حدة صورة بتباين لابلاس (Laplacian Variance) على نسخة مصغّرة (تقلّل أثر التشويش). أعلى = أحد. */
object SharpnessMeter {
    fun score(file: File): Double {
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, b)
        if (b.outWidth <= 0) return 0.0
        var sample = 1
        while (max(b.outWidth, b.outHeight) / (sample * 2) >= 1024) sample *= 2
        val bmp = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return 0.0
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        bmp.recycle()
        val g = IntArray(w * h) { i -> ((px[i] shr 16 and 255) * 77 + (px[i] shr 8 and 255) * 150 + (px[i] and 255) * 29) shr 8 }
        var s = 0.0; var s2 = 0.0; var n = 0
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val l = (g[i - 1] + g[i + 1] + g[i - w] + g[i + w] - 4 * g[i]).toDouble()
            s += l; s2 += l * l; n++
        }
        if (n == 0) return 0.0
        val mean = s / n
        return s2 / n - mean * mean
    }
}
