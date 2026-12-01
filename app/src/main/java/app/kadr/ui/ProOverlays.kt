package app.kadr.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * أدوات عرض احترافية فوق المعاينة، كلها من بيانات التحليل نفسها (شبكة سطوع 80×60):
 * هستوجرام حي، زيبرا للأماكن المحروقة، وخطوط النسبة الذهبية. لا تمس الكاميرا ولا الالتقاط.
 */
@Composable
fun HistogramView(hist: List<Int>, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(132.dp, 56.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.55f))
    ) {
        Canvas(Modifier.matchParentSize().clip(RoundedCornerShape(10.dp))) {
            if (hist.isEmpty()) return@Canvas
            val max = (hist.maxOrNull() ?: 0).coerceAtLeast(1).toFloat()
            val n = hist.size
            val bw = size.width / n
            for (i in hist.indices) {
                val h = size.height * 0.92f * (hist[i] / max)
                if (h <= 0f) continue
                drawRect(
                    color = Color.White.copy(alpha = 0.9f),
                    topLeft = Offset(i * bw + 1f, size.height - h),
                    size = androidx.compose.ui.geometry.Size(bw - 2f, h)
                )
            }
        }
    }
}

@Composable
fun ZebraOverlay(hot: List<Int>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (hot.isEmpty()) return@Canvas
        val cw = size.width / 80f
        val ch = size.height / 60f
        val stripe = Color.White.copy(alpha = 0.85f)
        val w = 1.6.dp.toPx()
        for (idx in hot) {
            val gx = idx % 80
            val gy = idx / 80
            val x = gx * cw
            val y = gy * ch
            drawLine(stripe, Offset(x, y + ch), Offset(x + cw, y), w)
            drawLine(stripe, Offset(x, y + ch / 2f), Offset(x + cw / 2f, y), w)
            drawLine(stripe, Offset(x + cw / 2f, y + ch), Offset(x + cw, y + ch / 2f), w)
        }
    }
}

@Composable
fun GoldenOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val phi1 = 0.382f
        val phi2 = 0.618f
        val line = Color.White.copy(alpha = 0.55f)
        val w = 1.dp.toPx()
        drawLine(line, Offset(size.width * phi1, 0f), Offset(size.width * phi1, size.height), w)
        drawLine(line, Offset(size.width * phi2, 0f), Offset(size.width * phi2, size.height), w)
        drawLine(line, Offset(0f, size.height * phi1), Offset(size.width, size.height * phi1), w)
        drawLine(line, Offset(0f, size.height * phi2), Offset(size.width, size.height * phi2), w)
        val r = 3.5.dp.toPx()
        for (fx in listOf(phi1, phi2)) for (fy in listOf(phi1, phi2)) {
            drawCircle(Color.White.copy(alpha = 0.8f), r,
                Offset(size.width * fx, size.height * fy), style = Stroke(1.5.dp.toPx()))
        }
    }
}
