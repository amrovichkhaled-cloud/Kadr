package app.kadr.ui

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraFront
import androidx.compose.material.icons.rounded.CameraRear
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.kadr.R

/** الأوضاع التلاتة للزرار الموحّد. اللون = وظيفة الوضع (أزرق تصوير / أحمر فيديو / وردي سيلفي). */
enum class CaptureKind(val tone: Color, val icon: ImageVector, @StringRes val labelRes: Int) {
    REAR_PHOTO(KadrCapture, Icons.Rounded.CameraRear, R.string.kind_rear_photo),
    VIDEO(KadrRec, Icons.Rounded.Videocam, R.string.kind_video),
    FRONT_SELFIE(KadrSelfie, Icons.Rounded.CameraFront, R.string.kind_front_selfie)
}

/**
 * زرار واحد بدل زرار الفيديو + زرار تبديل الكاميرا.
 * بيعرض الوضع الحالي، ولما تدوس عليه بيطلع الخيارين التانيين بس.
 * في وضع الفيديو بيفضل على العدسة الحالية (ومكتوب تحت الأيقونة أمامية/خلفية).
 */
@Composable
fun KindSwitcher(
    kind: CaptureKind,
    isFront: Boolean,
    locked: Boolean,
    onLocked: () -> Unit,
    onSelect: (CaptureKind) -> Unit,
    modifier: Modifier = Modifier
) {
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(locked) { if (locked) open = false }
    val tone = kind.tone
    val ring by animateColorAsState(tone.copy(alpha = 0.85f), label = "kindRing")
    val fill by animateColorAsState(tone.copy(alpha = 0.16f), label = "kindFill")
    val description = stringResource(R.string.cd_kind_switch)
    val gapPx = with(LocalDensity.current) { 12.dp.roundToPx() }
    val marginPx = with(LocalDensity.current) { 12.dp.roundToPx() }

    Box(modifier.size(52.dp)) {
        Box(
            Modifier
                .size(52.dp)
                .pressable(onClick = { if (locked) onLocked() else open = !open })
                .clip(CircleShape)
                .background(fill)
                .border(1.2.dp, ring, CircleShape)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center
        ) {
            Icon(kind.icon, contentDescription = null, tint = tone, modifier = Modifier.size(24.dp))
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 3.dp, y = (-3).dp)
                .size(18.dp)
                .clip(CircleShape)
                .background(KadrSurfaceHigh)
                .border(1.dp, KadrHairline, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.UnfoldMore, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(12.dp))
        }
        if (kind == CaptureKind.VIDEO) {
            Text(
                stringResource(if (isFront) R.string.video_front else R.string.video_back),
                color = tone, style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 10.dp)
                    .background(KadrInk.copy(alpha = 0.88f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            )
        }
        if (open) {
            val others = CaptureKind.entries.filter { it != kind }
            Popup(
                popupPositionProvider = remember(gapPx, marginPx) { AboveCenterProvider(gapPx, marginPx) },
                onDismissRequest = { open = false },
                properties = PopupProperties(focusable = true)
            ) {
                KindMenu(others) { k -> open = false; onSelect(k) }
            }
        }
    }
}

/** القائمة: الخيارين التانيين المختلفين عن الوضع الحالي. */
@Composable
private fun KindMenu(options: List<CaptureKind>, onPick: (CaptureKind) -> Unit) {
    val c = KadrThemeTokens.colors
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 500f)) }
    val dy = with(LocalDensity.current) { 14.dp.toPx() }
    val shape = RoundedCornerShape(28.dp)
    Row(
        Modifier
            .graphicsLayer {
                val t = enter.value
                alpha = t.coerceIn(0f, 1f)
                scaleX = 0.88f + 0.12f * t
                scaleY = 0.88f + 0.12f * t
                translationY = (1f - t) * dy
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            .clip(shape)
            .background(c.surface)
            .border(1.dp, c.hairline, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        options.forEach { k -> KindOption(k, onPick) }
    }
}

@Composable
private fun KindOption(k: CaptureKind, onPick: (CaptureKind) -> Unit) {
    val c = KadrThemeTokens.colors
    val label = stringResource(k.labelRes)
    Column(
        Modifier
            .width(76.dp)
            .pressable(onClick = { onPick(k) })
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(k.tone.copy(alpha = 0.16f))
                .border(1.2.dp, k.tone.copy(alpha = 0.85f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(k.icon, contentDescription = null, tint = k.tone, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label, color = c.textPrimary, style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center, maxLines = 2
        )
    }
}

/** القائمة فوق الزرار بالظبط (متوسّطة أفقياً ومقيّدة جوه الشاشة) — إحداثيات فيزيائية فمفيش تأثير للـ RTL. */
private class AboveCenterProvider(private val gapPx: Int, private val marginPx: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
        val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(marginPx, maxX)
        val y = (anchorBounds.top - popupContentSize.height - gapPx).coerceAtLeast(0)
        return IntOffset(x, y)
    }
}
