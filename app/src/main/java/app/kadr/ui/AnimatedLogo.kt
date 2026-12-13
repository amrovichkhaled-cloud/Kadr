package app.kadr.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * شعار كادر المتحرك في منتصف أعلى التطبيق:
 * أنيميشن حلقي متصل وسلس ومريح للعين بدون أي نصوص، يعبر عن حرف الـ K وعدسة وإطار التصوير.
 */
@Composable
fun AnimatedKadrLogo(
    modifier: Modifier = Modifier,
    onDarkSurface: Boolean = true
) {
    KadrEmblemMark(
        size = 38.dp,
        animated = true,
        onDarkSurface = onDarkSurface,
        modifier = modifier.semantics { contentDescription = "Kadr" }
    )
}

/**
 * أيقونة Kadr الهندسية المتحركة بحرف K مع زوايا الإطار والفتحة الضوئية.
 * تستخدم حركة دائرية وموجية متصلة (C-infinity smooth) بدون ارتداد مفاجئ.
 */
@Composable
fun KadrEmblemMark(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    animated: Boolean = true,
    onDarkSurface: Boolean = KadrThemeTokens.colors.isDark
) {
    val c = KadrThemeTokens.colors
    val infinite = rememberInfiniteTransition(label = "kadrEmblemLoop")

    // دورة زاوية مستمرة 0 -> 360 بدون قفزات
    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbitAngle"
    )

    // طور سلس 0 -> 2π لحساب sin/cos (تنفس بصري ناعم بلا أي توقف)
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "smoothPhase"
    )

    val breath = if (animated) 0.5f + 0.5f * sin(phase) else 0.5f
    val shimmer = if (animated) 0.5f + 0.5f * cos(phase) else 0.5f
    val rot = if (animated) orbitAngle else 0f

    val cyan = if (onDarkSurface) Color(0xFF2EE6C5) else c.quality
    val amber = if (onDarkSurface) Color(0xFFFBBF49) else c.guide
    val stemTop = if (onDarkSurface) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val stemBottom = if (onDarkSurface) Color(0xFFCBD5E1) else Color(0xFF334155)
    val ringTrack = if (onDarkSurface) Color.White.copy(alpha = 0.12f) else Color(0xFF0F172A).copy(alpha = 0.08f)

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val w = this.size.width
            val h = this.size.height
            val u = w / 100f
            val center = Offset(w / 2f, h / 2f)

            // 1) هالة عدسة خفيفة ناعمة في الخلفية
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        cyan.copy(alpha = 0.14f + 0.08f * breath),
                        amber.copy(alpha = 0.06f * shimmer),
                        Color.Transparent
                    ),
                    center = center,
                    radius = w * 0.52f
                ),
                radius = w * 0.52f,
                center = center
            )

            // 2) حلقة عدسة دقيقة بمسار قوسي دوّار متصل
            val ringRadius = 42f * u
            drawCircle(
                color = ringTrack,
                radius = ringRadius,
                center = center,
                style = Stroke(width = 2.2f * u)
            )
            rotate(degrees = rot, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            cyan.copy(alpha = 0.85f),
                            amber.copy(alpha = 0.90f),
                            Color.Transparent
                        ),
                        center = center
                    ),
                    startAngle = 0f,
                    sweepAngle = 155f,
                    useCenter = false,
                    topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                    size = Size(ringRadius * 2f, ringRadius * 2f),
                    style = Stroke(width = 2.8f * u, cap = StrokeCap.Round)
                )
                drawArc(
                    color = cyan.copy(alpha = 0.45f),
                    startAngle = 185f,
                    sweepAngle = 70f,
                    useCenter = false,
                    topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                    size = Size(ringRadius * 2f, ringRadius * 2f),
                    style = Stroke(width = 2.0f * u, cap = StrokeCap.Round)
                )
            }

            // 3) زوايا إطار الكاميرا الأربعة تتنفس بسلاسة للداخل والخارج
            val inset = (16f + 2.5f * (1f - breath)) * u
            val leg = 13.5f * u
            val bracketStroke = 3.8f * u
            drawCornerBracket(Offset(inset, inset), 1f, 1f, leg, bracketStroke, stemTop.copy(alpha = 0.92f))
            drawCornerBracket(Offset(w - inset, inset), -1f, 1f, leg, bracketStroke, amber)
            drawCornerBracket(Offset(inset, h - inset), 1f, -1f, leg, bracketStroke, cyan)
            drawCornerBracket(Offset(w - inset, h - inset), -1f, -1f, leg, bracketStroke, amber.copy(alpha = 0.9f))

            // 4) حرف K الهندسي: العمود الفضي + شفرتا العدسة + نقطة التركيز
            val kScale = 0.97f + 0.03f * breath
            val stemW = 11.5f * u * kScale
            val stemH = 44f * u * kScale
            val stemX = 27f * u
            val stemY = center.y - stemH / 2f

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(stemTop, stemBottom),
                    startY = stemY,
                    endY = stemY + stemH
                ),
                topLeft = Offset(stemX, stemY),
                size = Size(stemW, stemH),
                cornerRadius = CornerRadius(3.5f * u, 3.5f * u)
            )

            // الذراع العلوي المنحني (شفرة علوية)
            val upperArm = Path().apply {
                val sx = stemX + stemW + 2.5f * u
                val sy = center.y + 3f * u
                val tipX = 72f * u
                val tipY = stemY + 1f * u
                moveTo(sx, sy)
                quadraticBezierTo(49f * u, center.y - 16f * u, tipX, tipY)
                quadraticBezierTo(60f * u, center.y - 2f * u, sx, sy + 7.5f * u)
                close()
            }
            drawPath(
                path = upperArm,
                brush = Brush.linearGradient(
                    colors = listOf(cyan, amber),
                    start = Offset(38f * u, center.y + 5f * u),
                    end = Offset(72f * u, stemY)
                )
            )

            // الذراع السفلي المنحني (شفرة سفلية)
            val lowerArm = Path().apply {
                val sx = stemX + stemW + 7.5f * u
                val sy = center.y + 1.5f * u
                val tipX = 72f * u
                val tipY = stemY + stemH - 1f * u
                moveTo(sx, sy)
                quadraticBezierTo(62f * u, center.y + 7f * u, tipX, tipY)
                quadraticBezierTo(51f * u, center.y + 18f * u, sx - 4f * u, sy + 7.5f * u)
                close()
            }
            drawPath(
                path = lowerArm,
                brush = Brush.linearGradient(
                    colors = listOf(cyan, amber),
                    start = Offset(42f * u, center.y),
                    end = Offset(72f * u, stemY + stemH)
                )
            )

            // نقطة التركيز الذهبية المتوهجة داخل فتحة حرف K
            val dotCenter = Offset(66f * u, center.y)
            val dotRadius = (3.4f + 0.9f * shimmer) * u
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(amber.copy(alpha = 0.55f), Color.Transparent),
                    center = dotCenter,
                    radius = dotRadius * 3.0f
                ),
                radius = dotRadius * 3.0f,
                center = dotCenter
            )
            drawCircle(
                color = amber,
                radius = dotRadius,
                center = dotCenter
            )
        }
    }
}

private fun DrawScope.drawCornerBracket(
    corner: Offset,
    sx: Float,
    sy: Float,
    len: Float,
    strokeWidth: Float,
    color: Color
) {
    val path = Path().apply {
        moveTo(corner.x + sx * len, corner.y)
        lineTo(corner.x, corner.y)
        lineTo(corner.x, corner.y + sy * len)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}
