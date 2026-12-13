package app.kadr.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

private val LockedColor = Color(0xFFFFD54F)

@Composable
fun FocusLayer(
    point: Offset?,
    locked: Boolean,
    evIndex: Int,
    evMin: Int,
    evMax: Int,
    evStep: Float,
    onTap: (Offset) -> Unit,
    onLongPress: (Offset) -> Unit,
    onToggleLock: () -> Unit,
    onEv: (Int) -> Unit,
    onPinchZoom: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tap by rememberUpdatedState(onTap)
    val long by rememberUpdatedState(onLongPress)
    val evCb by rememberUpdatedState(onEv)
    val zoomCb by rememberUpdatedState(onPinchZoom)
    val d = LocalDensity.current

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            modifier
                .pointerInput(Unit) {
                    awaitEachGesture {
                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val zoom = event.calculateZoom()
                                if (abs(zoom - 1f) > 0.004f) {
                                    zoomCb(zoom)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { tap(it) }, onLongPress = { long(it) })
                }
        ) {
            val p = point ?: return@BoxWithConstraints
            val ring = with(d) { 72.dp.toPx() }
            val trackH = with(d) { 150.dp.toPx() }
            val color = if (locked) LockedColor else Color.White
            val scale = remember { Animatable(1.35f) }
            LaunchedEffect(p) { scale.snapTo(1.35f); scale.animateTo(1f, spring(dampingRatio = 0.55f)) }

            Canvas(
                Modifier
                    .size(72.dp)
                    .absoluteOffset { IntOffset((p.x - ring / 2).roundToInt(), (p.y - ring / 2).roundToInt()) }
                    .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            ) {
                drawCircle(color, radius = size.minDimension / 2 - 2.dp.toPx(), style = Stroke(2.dp.toPx()))
                drawCircle(color, radius = 3.dp.toPx())
            }

            Box(
                Modifier
                    .absoluteOffset { IntOffset((p.x - with(d) { 14.dp.toPx() }).roundToInt(), (p.y + ring / 2 + 4f).roundToInt()) }
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable { onToggleLock() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                    contentDescription = null, tint = color, modifier = Modifier.size(16.dp)
                )
            }

            if (!locked && evMax > evMin) {
                val maxW = with(d) { maxWidth.toPx() }
                val maxH = with(d) { maxHeight.toPx() }
                val trackW = with(d) { 36.dp.toPx() }
                val gap = with(d) { 8.dp.toPx() }
                val x = if (p.x < maxW * 0.6f) p.x + ring / 2 + gap else p.x - ring / 2 - gap - trackW
                val y = (p.y - trackH / 2).coerceIn(0f, (maxH - trackH).coerceAtLeast(0f))
                var evF by remember(evIndex) { mutableFloatStateOf(evIndex.toFloat()) }
                Box(
                    Modifier
                        .absoluteOffset { IntOffset(x.roundToInt(), y.roundToInt()) }
                        .size(36.dp, 150.dp)
                        .pointerInput(evMin, evMax) {
                            detectVerticalDragGestures { change, dy ->
                                change.consume()
                                evF = (evF - dy / trackH * (evMax - evMin)).coerceIn(evMin.toFloat(), evMax.toFloat())
                                val idx = evF.roundToInt()
                                if (idx != evIndex) evCb(idx)
                            }
                        }
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val cx = size.width / 2
                        val top = 22.dp.toPx()
                        val bottom = size.height - 6.dp.toPx()
                        drawLine(Color.White.copy(alpha = 0.6f), Offset(cx, top), Offset(cx, bottom), 2.dp.toPx())
                        val frac = (evF - evMin) / (evMax - evMin).toFloat()
                        drawCircle(color, 7.dp.toPx(), Offset(cx, bottom - (bottom - top) * frac))
                    }
                    Icon(
                        Icons.Rounded.WbSunny, contentDescription = null, tint = Color.White,
                        modifier = Modifier.align(Alignment.TopCenter).size(16.dp)
                    )
                }
                Text(
                    "%+.1f".format(evIndex * evStep),
                    color = Color.White,
                    style = KadrMonoStyle.copy(fontSize = 11.sp),
                    modifier = Modifier.absoluteOffset { IntOffset((x + trackW / 2 - 14).roundToInt(), (y + trackH).roundToInt()) }
                )
            }
        }
    }
}
