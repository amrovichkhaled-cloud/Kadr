package app.kadr.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kadr.model.CoachState
import app.kadr.model.GuidanceKey
import app.kadr.model.LevelState
import app.kadr.model.LineSeg
import app.kadr.model.Principle
import app.kadr.model.SceneGeometry
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * طبقة الدليل البصري (Canvas واحد): ترسم "سبب الاقتراح" في الوضع التلقائي، و"هدف التنفيذ" في اليدوي.
 * القراءة من الـ Flow داخل مرحلة الرسم فقط → لا إعادة تركيب أثناء التحديث؛ والتركيب يتغير فقط عند تغيّر
 * قائمة المبادئ أو المتحقق منها (لتنعيم تحوّل اللون إلى الأخضر).
 * كل الإحداثيات مطبّعة 0..1 على الكادر المرئي، فتنطبق على المعاينة 3:4 كما هي.
 */
@Composable
fun CoachOverlay(
    coachFlow: StateFlow<CoachState>,
    levelFlow: StateFlow<LevelState>,
    arrow: GuidanceKey?,
    good: Boolean,
    modifier: Modifier = Modifier
) {
    val coachS = coachFlow.collectAsStateWithLifecycle()
    val levelS = levelFlow.collectAsStateWithLifecycle()
    val drawn by remember(coachFlow) { derivedStateOf { coachS.value.drawn } }
    val okSet by remember(coachFlow) { derivedStateOf { coachS.value.okSet } }

    // درجة "تحقق" متحركة لكل مبدأ (0→1) تتحول بها الألوان تدريجياً للأخضر
    val okAnim: Map<Principle, State<Float>> = Principle.entries.associateWith { p ->
        animateFloatAsState(if (p in okSet) 1f else 0f, tween(380), label = "ok_${p.name}")
    }

    // تدفّق الخطوط القائدة + نبض السهم: ساعة واحدة تعمل فقط عند الحاجة
    val needsFlow = Principle.LEADING in drawn || arrow != null
    val flowState: State<Float>? = if (needsFlow) {
        rememberInfiniteTransition(label = "coachFlow")
            .animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "flow")
    } else null

    // نبضة خضراء عند اكتمال الشروط (مبادئ + ميزان) لأول مرة
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(good, drawn.isNotEmpty()) {
        if (good && drawn.isNotEmpty()) { pulse.snapTo(0f); pulse.animateTo(1f, tween(700)) }
    }

    Canvas(modifier.fillMaxSize()) {
        val cs = coachS.value
        val lv = levelS.value
        val w = size.width
        val h = size.height
        val dpx = 1.dp.toPx()
        val flow = flowState?.value ?: 0f

        // 1) طبقات الخلفية الناعمة أولاً (تظليل/تعتيم) ثم الخطوط ثم العلامات
        for (p in drawn) when (p) {
            Principle.NEGATIVE -> drawNegative(cs, okAnim[p]?.value ?: 0f, w, h, dpx)
            Principle.FRAME -> drawFrame(cs, okAnim[p]?.value ?: 0f, w, h, dpx)
            Principle.SYMMETRY -> drawSymmetry(cs, okAnim[p]?.value ?: 0f, w, h, dpx)
            else -> Unit
        }
        for (p in drawn) {
            val ok = okAnim[p]?.value ?: 0f
            when (p) {
                Principle.THIRDS -> drawThirds(cs, ok, w, h, dpx)
                Principle.LEADING -> drawLeading(cs, ok, flow, w, h, dpx)
                Principle.PARALLEL -> drawParallel(cs, ok, w, h, dpx)
                Principle.EYE, Principle.LOW, Principle.HIGH -> drawAngleHorizon(p, cs, lv, ok, w, h, dpx)
                Principle.DUTCH -> drawDutch(ok, w, h, dpx)
                else -> Unit
            }
        }

        // 2) سهم الحركة عند الحافة الأقرب لاتجاه الحركة
        moveDir(arrow)?.let { drawMoveArrow(it, flow, w, h, dpx) }

        // 3) نبضة النجاح
        val pv = pulse.value
        if (pv < 1f) {
            val a = (1f - pv)
            val inset = 6.dp.toPx() + pv * 10.dp.toPx()
            drawRoundRect(
                KadrGood.copy(alpha = 0.75f * a), Offset(inset, inset), Size(w - 2 * inset, h - 2 * inset),
                CornerRadius(22.dp.toPx()), style = Stroke((5f * a + 1f) * dpx)
            )
        }
    }
}

// ============================================================================ أدوات

private val Ink = Color.White
private fun base(ok: Float, evidence: Color = KadrAccent) = lerp(evidence, KadrGood, ok)

private fun DrawScope.dashed(c: Color, a: Offset, b: Offset, sw: Float, on: Float, off: Float, phase: Float = 0f) =
    drawLine(c, a, b, sw, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(on, off), phase))

private fun DrawScope.ring(c: Color, at: Offset, r: Float, sw: Float, glow: Boolean = true) {
    if (glow) drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.40f), Color.Transparent), at, r * 2.1f), r * 2.1f, at)
    drawCircle(c, r, at, style = Stroke(sw))
}

// ============================================================================ قاعدة الأثلاث

private fun DrawScope.drawThirds(cs: CoachState, ok: Float, w: Float, h: Float, d: Float) {
    val c = base(ok)
    val grid = Ink.copy(alpha = 0.34f)
    for (i in 1..2) {
        drawLine(grid, Offset(w * i / 3f, 0f), Offset(w * i / 3f, h), 1f * d)
        drawLine(grid, Offset(0f, h * i / 3f), Offset(w, h * i / 3f), 1f * d)
    }
    for (ix in 1..2) for (iy in 1..2) drawCircle(Ink.copy(alpha = 0.55f), 3.5f * d, Offset(w * ix / 3f, h * iy / 3f), style = Stroke(1.5f * d))
    val s = cs.subject; val t = cs.target
    if (t != null) {
        val tp = Offset(t.first * w, t.second * h)
        ring(c, tp, 15f * d, 2.5f * d)
        drawCircle(c, 3f * d, tp)
        if (s != null && ok < 0.5f) {
            val sp = Offset(s.first * w, s.second * h)
            val dist = hypot(tp.x - sp.x, tp.y - sp.y)
            if (dist > 26f * d) {
                val u = Offset((tp.x - sp.x) / dist, (tp.y - sp.y) / dist)
                dashed(c.copy(alpha = 0.85f), sp + u * (12f * d), tp - u * (17f * d), 2f * d, 7f * d, 7f * d)
            }
        }
    }
    if (s != null) {
        val sp = Offset(s.first * w, s.second * h)
        drawCircle(c, 10f * d, sp, style = Stroke(2f * d))
        drawCircle(c, 2.5f * d, sp)
    }
}

// ============================================================================ التماثل

private fun DrawScope.drawSymmetry(cs: CoachState, ok: Float, w: Float, h: Float, d: Float) {
    val c = base(ok)
    val pos = cs.axisPos.coerceIn(0.25f, 0.75f)
    val vertical = cs.axisVertical
    val a = pos * (if (vertical) w else h)
    // كتلتان بتظليل متفاوت قليلاً لإظهار التوازن
    if (vertical) {
        drawRect(Ink.copy(alpha = 0.04f), Offset(0f, 0f), Size(a, h))
        drawRect(Ink.copy(alpha = 0.09f), Offset(a, 0f), Size(w - a, h))
        dashed(c, Offset(a, h * 0.05f), Offset(a, h * 0.95f), 2.2f * d, 10f * d, 7f * d)
        // أزواج علامات متماثلة حول المحور
        for (f in floatArrayOf(0.3f, 0.5f, 0.7f)) {
            val off = w * 0.17f
            drawCircle(c.copy(alpha = 0.9f), 4f * d, Offset(a - off, h * f))
            drawCircle(c.copy(alpha = 0.9f), 4f * d, Offset(a + off, h * f))
            drawLine(c.copy(alpha = 0.35f), Offset(a - off, h * f), Offset(a + off, h * f), 1f * d)
        }
        if (abs(pos - 0.5f) > 0.02f) {                 // مرجع المنتصف + سهم يصل المحور به
            drawLine(Ink.copy(alpha = 0.45f), Offset(w / 2f, h * 0.05f), Offset(w / 2f, h * 0.95f), 1.2f * d)
            drawLine(c, Offset(a, h * 0.5f), Offset(w / 2f, h * 0.5f), 2f * d, StrokeCap.Round)
        }
    } else {
        drawRect(Ink.copy(alpha = 0.04f), Offset(0f, 0f), Size(w, a))
        drawRect(Ink.copy(alpha = 0.09f), Offset(0f, a), Size(w, h - a))
        dashed(c, Offset(w * 0.05f, a), Offset(w * 0.95f, a), 2.2f * d, 10f * d, 7f * d)
        for (f in floatArrayOf(0.3f, 0.5f, 0.7f)) {
            val off = h * 0.12f
            drawCircle(c.copy(alpha = 0.9f), 4f * d, Offset(w * f, a - off))
            drawCircle(c.copy(alpha = 0.9f), 4f * d, Offset(w * f, a + off))
            drawLine(c.copy(alpha = 0.35f), Offset(w * f, a - off), Offset(w * f, a + off), 1f * d)
        }
        if (abs(pos - 0.5f) > 0.02f) {
            drawLine(Ink.copy(alpha = 0.45f), Offset(w * 0.05f, h / 2f), Offset(w * 0.95f, h / 2f), 1.2f * d)
            drawLine(c, Offset(w * 0.5f, a), Offset(w * 0.5f, h / 2f), 2f * d, StrokeCap.Round)
        }
    }
}

// ============================================================================ إطار داخل إطار

private fun DrawScope.drawFrame(cs: CoachState, ok: Float, w: Float, h: Float, d: Float) {
    val c = base(ok)
    val r = cs.frame
    val l: Float; val t: Float; val rr: Float; val b: Float
    if (r != null) { l = r.l * w; t = r.t * h; rr = r.r * w; b = r.b * h }
    else { l = 0.2f * w; t = 0.26f * h; rr = 0.8f * w; b = 0.74f * h }      // هدف إرشادي في اليدوي لو لم يُكتشف إطار
    val corner = 16f * d
    if (r != null) {                                                       // تعتيم خارج الفتحة
        val p = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(androidx.compose.ui.geometry.Rect(0f, 0f, w, h))
            addRoundRect(androidx.compose.ui.geometry.RoundRect(l, t, rr, b, CornerRadius(corner)))
        }
        drawPath(p, Color.Black.copy(alpha = 0.26f))
        drawRoundRect(c.copy(alpha = 0.9f), Offset(l, t), Size(rr - l, b - t), CornerRadius(corner), style = Stroke(2.2f * d))
    } else {
        drawRoundRect(c.copy(alpha = 0.75f), Offset(l, t), Size(rr - l, b - t), CornerRadius(corner),
            style = Stroke(2f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f * d, 8f * d))))
    }
    // أقواس الزوايا (علامة "الإطار")
    val k = 22f * d; val sw = 4f * d
    fun bracket(x: Float, y: Float, sx: Float, sy: Float) {
        drawLine(c, Offset(x, y), Offset(x + sx * k, y), sw, StrokeCap.Round)
        drawLine(c, Offset(x, y), Offset(x, y + sy * k), sw, StrokeCap.Round)
    }
    bracket(l, t, 1f, 1f); bracket(rr, t, -1f, 1f); bracket(l, b, 1f, -1f); bracket(rr, b, -1f, -1f)
    val s = cs.subject
    if (s != null) {
        val sp = Offset(s.first * w, s.second * h)
        drawCircle(c, 9f * d, sp, style = Stroke(2f * d)); drawCircle(c, 2.5f * d, sp)
    }
}

// ============================================================================ الفضاء السلبي

private fun DrawScope.drawNegative(cs: CoachState, ok: Float, w: Float, h: Float, d: Float) {
    val c = base(ok, Ink)
    val e = cs.empty
    if (e != null) {
        val bw = w / SceneGeometry.EMPTY_COLS; val bh = h / SceneGeometry.EMPTY_ROWS
        for (i in e.indices) if (e[i]) {
            val x = (i % SceneGeometry.EMPTY_COLS) * bw; val y = (i / SceneGeometry.EMPTY_COLS) * bh
            drawRoundRect(c.copy(alpha = 0.10f), Offset(x + 1f * d, y + 1f * d), Size(bw - 2f * d, bh - 2f * d), CornerRadius(8f * d))
        }
    }
    val s = cs.subject
    if (s != null) {
        val sp = Offset(s.first * w, s.second * h)
        val ac = base(ok)
        drawCircle(ac, 34f * d, sp, style = Stroke(1.6f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f * d, 7f * d))))
        ring(ac, sp, 12f * d, 2.4f * d)
        drawCircle(ac, 3f * d, sp)
    }
}

// ============================================================================ الخطوط القائدة

private fun DrawScope.drawLeading(cs: CoachState, ok: Float, flow: Float, w: Float, h: Float, d: Float) {
    val c = base(ok)
    val segs = cs.lines.filter { it.isDiagonal }.sortedByDescending { it.strength }.take(4)
    val vp = cs.vanish
    for (s in segs) {
        var a = Offset(s.x1 * w, s.y1 * h); var b = Offset(s.x2 * w, s.y2 * h)
        // رأس السهم عند الطرف الأقرب لنقطة التلاشي، أو الأعمق داخل الكادر لو لا تلاشي
        val toB = if (vp != null) hypot(b.x - vp.first * w, b.y - vp.second * h) < hypot(a.x - vp.first * w, a.y - vp.second * h)
        else edgeDist(s.x2, s.y2) > edgeDist(s.x1, s.y1)
        if (!toB) { val t = a; a = b; b = t }
        drawLine(c.copy(alpha = 0.16f), a, b, 9f * d, StrokeCap.Round)
        val on = 14f * d; val off = 10f * d
        drawLine(c, a, b, 3f * d, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(on, off), -flow * (on + off)))
        arrowHead(a, b, c, 11f * d, 3f * d)
    }
    if (vp != null && vp.first in 0f..1f && vp.second in 0f..1f) ring(c, Offset(vp.first * w, vp.second * h), 9f * d, 2f * d)
    cs.target?.let { t ->
        val tp = Offset(t.first * w, t.second * h)
        drawCircle(c.copy(alpha = 0.8f), 12f * d, tp, style = Stroke(1.8f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f * d, 5f * d))))
    }
    cs.subject?.let { s ->
        val sp = Offset(s.first * w, s.second * h)
        drawCircle(c, 8f * d, sp, style = Stroke(2f * d)); drawCircle(c, 2.4f * d, sp)
    }
}

private fun edgeDist(x: Float, y: Float) = min(min(x, 1f - x), min(y, 1f - y))

private fun DrawScope.arrowHead(from: Offset, tip: Offset, c: Color, len: Float, sw: Float) {
    val dx = tip.x - from.x; val dy = tip.y - from.y
    val n = hypot(dx, dy).coerceAtLeast(1f)
    val ux = dx / n; val uy = dy / n
    val px = -uy; val py = ux
    drawLine(c, tip, Offset(tip.x - ux * len + px * len * 0.6f, tip.y - uy * len + py * len * 0.6f), sw, StrokeCap.Round)
    drawLine(c, tip, Offset(tip.x - ux * len - px * len * 0.6f, tip.y - uy * len - py * len * 0.6f), sw, StrokeCap.Round)
}

// ============================================================================ التوازي

private fun DrawScope.drawParallel(cs: CoachState, ok: Float, w: Float, h: Float, d: Float) {
    val c = base(ok)
    val segs = cs.lines.filter { it.isAxis }.sortedByDescending { it.strength }.take(5)
    for (s in segs) {
        val horiz = abs(s.angleDeg) < 45f
        // المرجع المثالي: خط مستقيم تماماً مع الإطار يمر بمنتصف الخط المكتشف
        if (horiz) dashed(Ink.copy(alpha = 0.42f), Offset(maxOf(0f, s.mx - 0.28f) * w, s.my * h), Offset(minOf(1f, s.mx + 0.28f) * w, s.my * h), 1.4f * d, 7f * d, 6f * d)
        else dashed(Ink.copy(alpha = 0.42f), Offset(s.mx * w, maxOf(0f, s.my - 0.22f) * h), Offset(s.mx * w, minOf(1f, s.my + 0.22f) * h), 1.4f * d, 7f * d, 6f * d)
        val a = Offset(s.x1 * w, s.y1 * h); val b = Offset(s.x2 * w, s.y2 * h)
        drawLine(c.copy(alpha = 0.16f), a, b, 8f * d, StrokeCap.Round)
        drawLine(c, a, b, 2.8f * d, StrokeCap.Round)
    }
}

// ============================================================================ الزوايا

/** مدى الرؤية الرأسي التقريبي (درجات) لتحويل ميل الكاميرا لموضع أفق على الشاشة. */
private const val VFOV = 55f

private fun horizonY(upDeg: Float) = 0.5f + upDeg / VFOV

private fun DrawScope.drawAngleHorizon(p: Principle, cs: CoachState, lv: LevelState, ok: Float, w: Float, h: Float, d: Float) {
    val c = base(ok, Ink)
    val ac = base(ok)
    // منطقة الأفق المطلوبة: أين يجب أن يقع خط الأفق ليتحقق نوع الزاوية
    val (yTop, yBot) = when (p) {
        Principle.LOW -> horizonY(15f) to 1.5f
        Principle.HIGH -> -0.5f to horizonY(-15f)
        else -> horizonY(-12f) to horizonY(12f)
    }
    val top = yTop.coerceIn(0f, 1f) * h; val bot = yBot.coerceIn(0f, 1f) * h
    if (bot > top) drawRect(ac.copy(alpha = 0.10f), Offset(0f, top), Size(w, bot - top))
    for (y in listOf(yTop, yBot)) if (y in 0.02f..0.98f) dashed(ac.copy(alpha = 0.75f), Offset(w * 0.06f, y * h), Offset(w * 0.94f, y * h), 1.6f * d, 9f * d, 7f * d)

    // خط الأفق الحي (يتبع ميل ودوران الهاتف)
    val yH = horizonY(cs.angleUp)
    val roll = if (lv.valid) lv.offsetDeg else 0f
    if (yH in -0.05f..1.05f) {
        rotate(-roll, Offset(w / 2f, yH * h)) {
            drawLine(c.copy(alpha = 0.9f), Offset(-w * 0.1f, yH * h), Offset(w * 1.1f, yH * h), 2.2f * d, StrokeCap.Round)
            drawCircle(c, 4f * d, Offset(w / 2f, yH * h))
        }
    } else {                                                              // الأفق خارج الكادر: مؤشر عند الحافة
        val up = yH < 0f
        val y = if (up) 14f * d else h - 14f * d
        drawLine(c, Offset(w / 2f - 14f * d, y + if (up) 6f * d else -6f * d), Offset(w / 2f, y), 2.4f * d, StrokeCap.Round)
        drawLine(c, Offset(w / 2f + 14f * d, y + if (up) 6f * d else -6f * d), Offset(w / 2f, y), 2.4f * d, StrokeCap.Round)
    }
}

private fun DrawScope.drawDutch(ok: Float, w: Float, h: Float, d: Float) {
    val c = base(ok)
    val ctr = Offset(w / 2f, h / 2f)
    for (s in floatArrayOf(-15f, 15f)) rotate(s, ctr) {            // نطاق الميل المقبول 8°–25° (ظلال إرشادية)
        dashed(c.copy(alpha = 0.55f), Offset(w * 0.5f - w * 0.34f, h / 2f), Offset(w * 0.5f - w * 0.16f, h / 2f), 2f * d, 8f * d, 6f * d)
        dashed(c.copy(alpha = 0.55f), Offset(w * 0.5f + w * 0.16f, h / 2f), Offset(w * 0.5f + w * 0.34f, h / 2f), 2f * d, 8f * d, 6f * d)
    }
}

// ============================================================================ سهم الحركة

private fun DrawScope.drawMoveArrow(dir: Pair<Float, Float>, flow: Float, w: Float, h: Float, d: Float) {
    val nudge = (if (flow < 0.5f) flow else 1f - flow) * 2f * 9f * d      // حركة ذهاب وإياب خفيفة
    val c = Offset(w / 2f + dir.first * (w * 0.36f), h / 2f + dir.second * (h * 0.34f))
    val r = 30f * d
    drawCircle(KadrGlass, r, c); drawCircle(KadrHairline, r, c, style = Stroke(1f * d))
    val tip = c + Offset(dir.first * (11f * d + nudge), dir.second * (11f * d + nudge))
    val tail = c - Offset(dir.first * 9f * d, dir.second * 9f * d)
    drawLine(KadrAccent, tail, tip, 4.5f * d, StrokeCap.Round)
    arrowHead(tail, tip, KadrAccent, 10f * d, 4.5f * d)
}
