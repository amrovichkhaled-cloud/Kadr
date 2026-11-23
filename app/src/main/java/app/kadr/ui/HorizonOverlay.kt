package app.kadr.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kadr.model.DeviceTilt
import app.kadr.model.LevelState
import app.kadr.model.ShootMode
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.hypot

/**
 * خط أفق هادئ (أو فقاعة في وضع المسطح). يشتغل على Flow الحساس مباشرة، فالتركيب
 * المتكرر محصور في هذا الـ Composable ولا يلمس باقي الشاشة.
 */
@Composable
fun HorizonOverlay(
    mode: ShootMode,
    tiltFlow: StateFlow<DeviceTilt>,
    levelFlow: StateFlow<LevelState>,
    modifier: Modifier = Modifier
) {
    val tilt by tiltFlow.collectAsStateWithLifecycle()
    val level by levelFlow.collectAsStateWithLifecycle()
    val color by animateColorAsState(
        if (level.isLevel) KadrGood else Color.White.copy(alpha = 0.85f), label = "horizonColor"
    )

    Canvas(modifier.fillMaxSize()) {
        if (!level.valid) return@Canvas
        val center = Offset(size.width / 2f, size.height / 2f)
        val stroke = 3.dp.toPx()

        if (mode == ShootMode.FLAT) {
            // فقاعة: الدائرة الثابتة = الهدف، والنقطة تتحرك ناحية الجهة الأعلى
            val r = 56.dp.toPx()
            val bubble = 11.dp.toPx()
            drawCircle(color.copy(alpha = 0.7f), r, center, style = Stroke(2.dp.toPx()))
            drawLine(color.copy(alpha = 0.5f), center - Offset(r * 0.35f, 0f), center + Offset(r * 0.35f, 0f), 1.5.dp.toPx())
            drawLine(color.copy(alpha = 0.5f), center - Offset(0f, r * 0.35f), center + Offset(0f, r * 0.35f), 1.5.dp.toPx())
            var ox = tilt.gx * r / 0.2f      // ~11.5° = أقصى إزاحة
            var oy = -tilt.gy * r / 0.2f
            val len = hypot(ox, oy)
            val maxLen = r - bubble
            if (len > maxLen) { ox *= maxLen / len; oy *= maxLen / len }
            drawCircle(color, bubble, center + Offset(ox, oy))
        } else {
            val half = size.width * 0.26f
            val gap = 14.dp.toPx()
            val tickInner = half + 14.dp.toPx()
            val tickOuter = tickInner + 18.dp.toPx()
            // علامات مرجعية ثابتة على الجانبين
            for (s in listOf(-1f, 1f)) {
                drawLine(
                    Color.White.copy(alpha = 0.45f),
                    Offset(center.x + s * tickInner, center.y), Offset(center.x + s * tickOuter, center.y),
                    stroke, StrokeCap.Round
                )
            }
            // الخط المتحرّك: عكس دوران الجهاز ليبقى موازياً للأفق الحقيقي
            rotate(degrees = -level.offsetDeg, pivot = center) {
                drawLine(color, Offset(center.x - half, center.y), Offset(center.x - gap, center.y), stroke, StrokeCap.Round)
                drawLine(color, Offset(center.x + gap, center.y), Offset(center.x + half, center.y), stroke, StrokeCap.Round)
                drawCircle(color, 3.dp.toPx(), center)
            }
        }
    }
}
