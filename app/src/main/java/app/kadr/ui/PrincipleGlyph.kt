package app.kadr.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kadr.model.GuidanceKey
import app.kadr.model.Principle

/** أيقونة مصغّرة مرسومة لكل مبدأ (شبكة 24×24) — تُستخدم في الشارات واللوحة. */
@Composable
fun PrincipleGlyph(p: Principle, tint: Color, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    Canvas(modifier.size(size)) {
        val u = this.size.width / 24f
        val sw = 1.8f * u
        val st = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun o(x: Float, y: Float) = Offset(x * u, y * u)
        when (p) {
            Principle.AUTO -> sparkle(o(12f, 12f), 9f * u, tint)
            Principle.OFF -> {
                drawCircle(tint, 8.5f * u, o(12f, 12f), style = st)
                drawLine(tint, o(6f, 18f), o(18f, 6f), sw, StrokeCap.Round)
            }
            Principle.THIRDS -> {
                drawLine(tint, o(9f, 4f), o(9f, 20f), sw * .8f, StrokeCap.Round)
                drawLine(tint, o(15f, 4f), o(15f, 20f), sw * .8f, StrokeCap.Round)
                drawLine(tint, o(4f, 9f), o(20f, 9f), sw * .8f, StrokeCap.Round)
                drawLine(tint, o(4f, 15f), o(20f, 15f), sw * .8f, StrokeCap.Round)
                drawCircle(tint, 2.3f * u, o(15f, 9f))
            }
            Principle.SYMMETRY -> {
                drawLine(tint, o(12f, 3f), o(12f, 21f), sw, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(2.2f * u, 2.2f * u)))
                val l = Path().apply { moveTo(9.5f * u, 7f * u); lineTo(4f * u, 12f * u); lineTo(9.5f * u, 17f * u); close() }
                val r = Path().apply { moveTo(14.5f * u, 7f * u); lineTo(20f * u, 12f * u); lineTo(14.5f * u, 17f * u); close() }
                drawPath(l, tint, style = st); drawPath(r, tint, style = st)
            }
            Principle.LEADING -> {
                drawLine(tint, o(3f, 21f), o(12f, 6f), sw, StrokeCap.Round)
                drawLine(tint, o(21f, 21f), o(12f, 6f), sw, StrokeCap.Round)
                drawLine(tint, o(9f, 21f), o(12f, 6f), sw * .7f, StrokeCap.Round)
                drawCircle(tint, 2f * u, o(12f, 4.5f))
            }
            Principle.NEGATIVE -> {
                drawRoundRect(tint, o(3f, 4f), Size(18f * u, 16f * u), CornerRadius(3f * u), style = st)
                drawCircle(tint, 2.6f * u, o(16.5f, 15f))
            }
            Principle.FRAME -> {
                drawRoundRect(tint, o(3f, 3f), Size(18f * u, 18f * u), CornerRadius(3f * u), style = st)
                drawRoundRect(tint, o(8f, 8f), Size(8f * u, 8f * u), CornerRadius(1.5f * u), style = st)
            }
            Principle.PARALLEL -> {
                drawLine(tint, o(6f, 20f), o(14f, 4f), sw, StrokeCap.Round)
                drawLine(tint, o(12f, 20f), o(20f, 4f), sw, StrokeCap.Round)
            }
            Principle.EYE -> {
                val eye = Path().apply {
                    moveTo(2.5f * u, 12f * u)
                    quadraticBezierTo(12f * u, 3f * u, 21.5f * u, 12f * u)
                    quadraticBezierTo(12f * u, 21f * u, 2.5f * u, 12f * u)
                }
                drawPath(eye, tint, style = st)
                drawCircle(tint, 3f * u, o(12f, 12f))
            }
            Principle.LOW -> {
                drawLine(tint, o(3f, 18f), o(21f, 18f), sw, StrokeCap.Round)
                chevron(o(12f, 8f), 5.5f * u, up = true, tint, sw)
                drawLine(tint, o(12f, 8f), o(12f, 15f), sw, StrokeCap.Round)
            }
            Principle.HIGH -> {
                drawLine(tint, o(3f, 6f), o(21f, 6f), sw, StrokeCap.Round)
                chevron(o(12f, 16f), 5.5f * u, up = false, tint, sw)
                drawLine(tint, o(12f, 9f), o(12f, 16f), sw, StrokeCap.Round)
            }
            Principle.DUTCH -> rotate(-18f, o(12f, 12f)) {
                drawLine(tint, o(2f, 12f), o(22f, 12f), sw, StrokeCap.Round)
                drawRoundRect(tint, o(7f, 7f), Size(10f * u, 10f * u), CornerRadius(2f * u), style = st)
            }
        }
    }
}

private fun DrawScope.sparkle(c: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y - r); quadraticBezierTo(c.x, c.y, c.x + r, c.y)
        quadraticBezierTo(c.x, c.y, c.x, c.y + r); quadraticBezierTo(c.x, c.y, c.x - r, c.y)
        quadraticBezierTo(c.x, c.y, c.x, c.y - r)
    }
    drawPath(p, color)
}

private fun DrawScope.chevron(tip: Offset, s: Float, up: Boolean, color: Color, sw: Float) {
    val d = if (up) 1f else -1f
    drawLine(color, tip, Offset(tip.x - s, tip.y + d * s), sw, StrokeCap.Round)
    drawLine(color, tip, Offset(tip.x + s, tip.y + d * s), sw, StrokeCap.Round)
}

/** سهم حركة مرسوم (فيزيائي: لا ينعكس في RTL). */
@Composable
fun MoveGlyph(key: GuidanceKey?, tint: Color, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    val d = moveDir(key) ?: return
    Canvas(modifier.size(size)) {
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val len = this.size.width * 0.34f
        val sw = this.size.width * 0.11f
        val tip = c + Offset(d.first * len, d.second * len)
        val tail = c - Offset(d.first * len, d.second * len)
        drawLine(tint, tail, tip, sw, StrokeCap.Round)
        val h = len * 0.7f
        val px = -d.second; val py = d.first
        drawLine(tint, tip, tip + Offset((-d.first + px) * h * 0.75f, (-d.second + py) * h * 0.75f), sw, StrokeCap.Round)
        drawLine(tint, tip, tip + Offset((-d.first - px) * h * 0.75f, (-d.second - py) * h * 0.75f), sw, StrokeCap.Round)
    }
}

/** اتجاه حركة الكاميرا (فيزيائي) لمفتاح التوجيه، أو null. */
fun moveDir(k: GuidanceKey?): Pair<Float, Float>? = when (k) {
    GuidanceKey.MOVE_LEFT -> -1f to 0f
    GuidanceKey.MOVE_RIGHT -> 1f to 0f
    GuidanceKey.MOVE_UP, GuidanceKey.ANGLE_UP, GuidanceKey.EDGE_TOP -> 0f to -1f
    GuidanceKey.MOVE_DOWN, GuidanceKey.ANGLE_DOWN, GuidanceKey.EDGE_BOTTOM -> 0f to 1f
    else -> null
}
