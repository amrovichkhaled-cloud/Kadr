package app.kadr.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
 * الدليل البصري حسب الوضع (خفيف وبدون ازدحام):
 *  - تلقائي: شبكة أثلاث باهتة + خط الأفق.
 *  - سيلفي: بيضاوي لمكان الوجه + خط الأفق.
 *  - جماعي: إطار آمن واسع + خط الأفق.
 *  - مسطح/عنصر: إطار مستند + فقاعة ميزان.
 * يقرأ Flow الحساس مباشرة فيبقى إعادة التركيب محصوراً هنا.
 */
@Composable
fun GuideOverlay(
    mode: ShootMode,
    tiltFlow: StateFlow<DeviceTilt>,
    levelFlow: StateFlow<LevelState>,
    modifier: Modifier = Modifier
) {
    val tilt by tiltFlow.collectAsStateWithLifecycle()
    val level by levelFlow.collectAsStateWithLifecycle()
    val color by animateColorAsState(
        if (level.isLevel) KadrGood else Color.White.copy(alpha = 0.85f), label = "guideColor"
    )

    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val guide = Color.White.copy(alpha = 0.35f)
        val thin = 1.dp.toPx()
        val mid = 2.dp.toPx()

        when (mode) {
            ShootMode.AUTO -> {
                val g = Color.White.copy(alpha = 0.16f)
                for (i in 1..2) {
                    drawLine(g, Offset(w * i / 3f, 0f), Offset(w * i / 3f, h), thin)
                    drawLine(g, Offset(0f, h * i / 3f), Offset(w, h * i / 3f), thin)
                }
            }
            ShootMode.SELFIE ->
                drawOval(guide, Offset(w * 0.22f, h * 0.14f), Size(w * 0.56f, h * 0.42f), style = Stroke(mid))
            ShootMode.GROUP ->
                drawRoundRect(guide, Offset(w * 0.05f, h * 0.12f), Size(w * 0.9f, h * 0.76f), CornerRadius(24.dp.toPx()), style = Stroke(mid))
            ShootMode.FLAT ->
                drawRoundRect(guide, Offset(w * 0.10f, h * 0.14f), Size(w * 0.8f, h * 0.72f), CornerRadius(8.dp.toPx()), style = Stroke(mid))
        }

        if (!level.valid) return@Canvas
        val center = Offset(w / 2f, h / 2f)
        val stroke = 3.dp.toPx()

        if (mode == ShootMode.FLAT) {
            val r = 56.dp.toPx()
            val bubble = 11.dp.toPx()
            drawCircle(color.copy(alpha = 0.7f), r, center, style = Stroke(mid))
            drawLine(color.copy(alpha = 0.5f), center - Offset(r * 0.35f, 0f), center + Offset(r * 0.35f, 0f), 1.5.dp.toPx())
            drawLine(color.copy(alpha = 0.5f), center - Offset(0f, r * 0.35f), center + Offset(0f, r * 0.35f), 1.5.dp.toPx())
            var ox = tilt.gx * r / 0.2f
            var oy = -tilt.gy * r / 0.2f
            val len = hypot(ox, oy)
            val maxLen = r - bubble
            if (len > maxLen) { ox *= maxLen / len; oy *= maxLen / len }
            drawCircle(color, bubble, center + Offset(ox, oy))
        } else {
            val half = w * 0.26f
            val gap = 14.dp.toPx()
            val tickInner = half + 14.dp.toPx()
            val tickOuter = tickInner + 18.dp.toPx()
            for (s in listOf(-1f, 1f)) {
                drawLine(
                    Color.White.copy(alpha = 0.45f),
                    Offset(center.x + s * tickInner, center.y), Offset(center.x + s * tickOuter, center.y),
                    stroke, StrokeCap.Round
                )
            }
            rotate(degrees = -level.offsetDeg, pivot = center) {
                drawLine(color, Offset(center.x - half, center.y), Offset(center.x - gap, center.y), stroke, StrokeCap.Round)
                drawLine(color, Offset(center.x + gap, center.y), Offset(center.x + half, center.y), stroke, StrokeCap.Round)
                drawCircle(color, 3.dp.toPx(), center)
            }
        }
    }
}
