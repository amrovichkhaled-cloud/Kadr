package app.kadr.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kadr.R
import app.kadr.model.DeviceTilt
import app.kadr.model.DocQuad
import app.kadr.model.CoachState
import app.kadr.model.LevelState
import app.kadr.model.ShootMode
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.asin
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * الدليل البصري حسب الوضع (خفيف وبدون ازدحام) + مؤشرات الاتزان المزدوج + مخطط المستند. (سهم الحركة ورسوم المبادئ في CoachOverlay)
 *  - تلقائي: شبكة أثلاث + خط أفق.  - سيلفي: بيضاوي للوجه.  - جماعي: إطار آمن واسع.
 *  - مسطح: إطار مستند + فقاعة ميزان ثنائية المحور.
 * يقرأ Flow الحساس مباشرة فيبقى إعادة التركيب محصوراً هنا، والرسم كله داخل Canvas واحد.
 */
@Composable
fun GuideOverlay(
    mode: ShootMode,
    tiltFlow: StateFlow<DeviceTilt>,
    levelFlow: StateFlow<LevelState>,
    docFlow: StateFlow<DocQuad?>,
    coachFlow: StateFlow<CoachState>,
    showDoc: Boolean,
    showGrid: Boolean,
    modifier: Modifier = Modifier
) {
    val tilt by tiltFlow.collectAsStateWithLifecycle()
    val level by levelFlow.collectAsStateWithLifecycle()
    val doc by docFlow.collectAsStateWithLifecycle()
    val coachS = coachFlow.collectAsStateWithLifecycle()
    // الاستقامة تُحتسب مع المبدأ المختار: مع «مائلة» يكون الميل المطلوب هو الأخضر، ومع زاوية مثبتة يكون النطاق الرأسي هو المعيار
    val rollGood by remember(coachFlow) { derivedStateOf { coachS.value.let { if (it.enabled) it.rollGood else level.rollOk } } }
    val pitchGood by remember(coachFlow) { derivedStateOf { coachS.value.let { if (it.enabled) it.pitchGood else level.pitchOk } } }
    val bothGood = if (mode == ShootMode.FLAT) level.isLevel else rollGood && pitchGood
    val color by animateColorAsState(
        if (bothGood) KadrGood else Color.White.copy(alpha = 0.85f), label = "guideColor"
    )
    val pitchColor by animateColorAsState(
        if (pitchGood) KadrGood else Color.White.copy(alpha = 0.85f), label = "pitchColor"
    )

    Box(modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val guide = Color.White.copy(alpha = 0.35f)
            val thin = 1.dp.toPx()
            val mid = 2.dp.toPx()

            when (mode) {
                ShootMode.AUTO -> if (showGrid) {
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

            // مخطط المستند المكتشف
            val quad = doc
            if (showDoc && quad != null && quad.points.size == 4) {
                val path = Path()
                quad.points.forEachIndexed { i, pt ->
                    val x = pt.first * w
                    val y = pt.second * h
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, KadrGood.copy(alpha = 0.14f), style = Fill)
                drawPath(path, KadrGood, style = Stroke(3.dp.toPx()))
            }

            if (level.valid) {
                val center = Offset(w / 2f, h / 2f)
                val stroke = 3.dp.toPx()

                if (mode == ShootMode.FLAT) {
                    // فقاعة ميزان: الدائرة = الهدف، والنقطة تتحرك ناحية الجهة الأعلى على المحورين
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
                    // الأفقي: خط أفق متحرك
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
                    // الرأسي: شريط على الحافة، العلامة تصعد لو الكاميرا تنظر لأعلى
                    val trackX = w - 16.dp.toPx()
                    val trackHalf = 56.dp.toPx()
                    val band = coachS.value.angleBand
                    val range = if (band != null) 35f else 15f          // مع زاوية مثبتة/مقترحة يتسع الشريط ويُظلَّل النطاق المطلوب
                    drawLine(Color.White.copy(alpha = 0.3f), Offset(trackX, center.y - trackHalf), Offset(trackX, center.y + trackHalf), 2.dp.toPx(), StrokeCap.Round)
                    if (band != null) {
                        val yHi = center.y - (band.endInclusive / range).coerceIn(-1f, 1f) * trackHalf
                        val yLo = center.y - (band.start / range).coerceIn(-1f, 1f) * trackHalf
                        drawLine(
                            KadrGood.copy(alpha = if (pitchGood) 0.95f else 0.5f), Offset(trackX, yHi), Offset(trackX, yLo),
                            6.dp.toPx(), StrokeCap.Round
                        )
                    }
                    drawLine(Color.White.copy(alpha = 0.6f), Offset(trackX - 7.dp.toPx(), center.y), Offset(trackX + 7.dp.toPx(), center.y), 2.dp.toPx(), StrokeCap.Round)
                    val markY = center.y - (level.pitchDev / range).coerceIn(-1f, 1f) * trackHalf
                    drawCircle(pitchColor, 5.dp.toPx(), Offset(trackX, markY))
                }
            }

        }

        if (level.valid) {
            val text = if (mode == ShootMode.FLAT) {
                val ax = Math.toDegrees(asin(tilt.gx.toDouble().coerceIn(-1.0, 1.0))).toFloat()
                val ay = Math.toDegrees(asin(tilt.gy.toDouble().coerceIn(-1.0, 1.0))).toFloat()
                stringResource(R.string.level_readout_flat, abs(ax), abs(ay))
            } else {
                stringResource(R.string.level_readout, abs(level.offsetDeg), abs(level.pitchDev))
            }
            Text(
                text,
                color = if (level.isLevel) KadrGood else Color.White.copy(alpha = 0.8f),
                fontSize = 11.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)
            )
        }
    }
}
