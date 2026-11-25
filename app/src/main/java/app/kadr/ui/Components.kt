package app.kadr.ui

import android.net.Uri
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import app.kadr.guidance.CompositionEngine
import app.kadr.model.CameraOptions
import app.kadr.model.Principle
import app.kadr.model.VolumeAction
import app.kadr.model.WatermarkStyle
import android.util.Size
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kadr.R
import app.kadr.model.GuidanceKey
import app.kadr.model.ShootMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val AUTO_DELAYS = listOf(500L, 1000L, 1500L, 2000L)

fun formatSeconds(ms: Long): String =
    if (ms % 1000L == 0L) (ms / 1000L).toString() else (ms / 1000f).toString()

@Composable
fun PillChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(if (selected) Color.White else Color.White.copy(alpha = 0.12f))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text,
            color = if (selected) Color.Black else Color.White,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
fun ModeBar(selected: ShootMode, onSelect: (ShootMode) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(26.dp))
            .background(Color.Black.copy(alpha = 0.38f))
            .horizontalScroll(rememberScrollState())
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ShootMode.entries.forEach { m ->
            PillChip(stringResource(m.labelRes), m == selected, { onSelect(m) })
        }
    }
}

@Composable
fun DelayChips(selectedMs: Long, onSelect: (Long) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(26.dp))
            .background(Color.Black.copy(alpha = 0.38f))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AUTO_DELAYS.forEach { ms ->
            PillChip(stringResource(R.string.s_seconds, formatSeconds(ms)), ms == selectedMs, { onSelect(ms) })
        }
    }
}

/** زر أداة صغير: أيقونة + عنوان قصير يوضح الحالة. dim = غير متاح (يظل قابلاً للضغط لإظهار تنبيه). */
@Composable
fun ToolButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dim: Boolean = false
) {
    Column(
        modifier
            .alpha(if (dim) 0.45f else 1f)
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.38f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = if (active) KadrAccent else Color.White, modifier = Modifier.size(22.dp))
        Text(label, color = Color.White, fontSize = 10.sp, maxLines = 1)
    }
}

/** شريط التوجيه الوحيد. GOOD = أخضر، null = لا يظهر شيء. */
@Composable
fun GuidancePill(key: GuidanceKey?, modifier: Modifier = Modifier) {
    Crossfade(targetState = key, animationSpec = tween(250), modifier = modifier, label = "guidance") { k ->
        if (k == null) {
            Box(Modifier.height(40.dp))
        } else {
            val good = k == GuidanceKey.GOOD
            Surface(
                shape = CircleShape,
                color = (if (good) Color(0xFF15803D) else Color.Black).copy(alpha = 0.66f)
            ) {
                Text(
                    text = stringResource(k.textRes),
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        }
    }
}

@Composable
fun BottomControls(
    shownPhoto: Uri?,
    guidanceOn: Boolean,
    autoProgress: () -> Float,
    shutterScale: () -> Float,
    thumbScale: () -> Float,
    onThumbPositioned: (Offset) -> Unit,
    onShutter: () -> Unit,
    onFlip: () -> Unit,
    onToggleGuidance: () -> Unit,
    onOpenPhoto: () -> Unit,
    modifier: Modifier = Modifier,
    onShutterLong: () -> Unit = {}
) {
    Box(modifier.fillMaxWidth().padding(horizontal = 24.dp).height(92.dp)) {
        LastPhotoThumb(shownPhoto, thumbScale, onThumbPositioned, onOpenPhoto, Modifier.align(Alignment.CenterStart))
        ShutterButton(onShutter, onShutterLong, autoProgress, shutterScale, Modifier.align(Alignment.Center))
        Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoundIconButton(
                onClick = onToggleGuidance,
                description = stringResource(if (guidanceOn) R.string.cd_guidance_off else R.string.cd_guidance_on),
                highlighted = guidanceOn
            ) {
                Icon(
                    if (guidanceOn) Icons.Rounded.Lightbulb else Icons.Outlined.Lightbulb,
                    contentDescription = null,
                    tint = if (guidanceOn) KadrAccent else Color.White
                )
            }
            RoundIconButton(onClick = onFlip, description = stringResource(R.string.cd_flip)) {
                Icon(Icons.Rounded.Cameraswitch, contentDescription = null, tint = Color.White)
            }
        }
    }
}

@Composable
private fun RoundIconButton(
    onClick: () -> Unit,
    description: String,
    highlighted: Boolean = false,
    content: @Composable () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (highlighted) Color.White.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.38f))
            .semantics { contentDescription = description }
    ) { content() }
}

/** زر التصوير: نبضة انكماش عند الالتقاط (scale تُقرأ وقت الرسم فقط) + حلقة تقدّم خضراء للالتقاط الذاتي. */
@Composable
private fun ShutterButton(
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    progress: () -> Float,
    scale: () -> Float,
    modifier: Modifier = Modifier
) {
    val description = stringResource(R.string.cd_shutter)
    Box(
        modifier
            .size(92.dp)
            .graphicsLayer { val sc = scale(); scaleX = sc; scaleY = sc }
            .drawBehind {
                val p = progress()
                if (p > 0f) {
                    val sw = 6.dp.toPx()
                    drawArc(
                        color = KadrGood,
                        startAngle = -90f,
                        sweepAngle = 360f * p.coerceAtMost(1f),
                        useCenter = false,
                        topLeft = Offset(sw / 2f, sw / 2f),
                        size = androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw),
                        style = Stroke(sw, cap = StrokeCap.Round)
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(80.dp)
                .border(4.dp, Color.White, CircleShape)
                .padding(7.dp)
                .clip(CircleShape)
                .background(Color.White)
                .combinedClickable(role = Role.Button, onLongClick = onLongClick, onClick = onClick)
                .semantics { contentDescription = description }
        )
    }
}

@Composable
private fun LastPhotoThumb(
    uri: Uri?,
    scale: () -> Float,
    onPositioned: (Offset) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var bitmap by remember(uri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(uri) {
        bitmap = uri?.let {
            withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.loadThumbnail(it, Size(192, 192), null).asImageBitmap() }.getOrNull()
            }
        }
    }
    val shape = RoundedCornerShape(14.dp)
    val description = stringResource(R.string.cd_last_photo)
    Box(
        modifier
            .size(56.dp)
            .onGloballyPositioned { onPositioned(it.boundsInRoot().center) }
            .graphicsLayer { val sc = scale(); scaleX = sc; scaleY = sc }
            .clip(shape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.5.dp, Color.White.copy(alpha = 0.7f), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
    ) {
        bitmap?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

@Composable
fun <T> OptionChips(
    items: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .clip(RoundedCornerShape(26.dp))
            .background(Color.Black.copy(alpha = 0.38f))
            .horizontalScroll(rememberScrollState())
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEach { item -> PillChip(label(item), item == selected, { onSelect(item) }) }
    }
}

/** شارة خفيفة باسم المبدأ المكتشف/المثبَّت والزاوية الحالية والمقترحة. تفتح لوحة اختيار المبدأ. */
@Composable
fun PrincipleChip(
    info: CompositionEngine.Info,
    pinned: Principle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val parts = mutableListOf<String>()
    info.principle?.let { parts += stringResource(it.labelRes) }
    info.angle?.let { parts += stringResource(it.labelRes) }
    var text = parts.joinToString(" · ")
    val sug = info.suggested
    if (sug != null && info.angle != null && sug != info.angle) {
        text += "  →  " + stringResource(R.string.chip_suggest, stringResource(sug.labelRes))
    }
    if (pinned == Principle.OFF) text = stringResource(R.string.chip_none)
    if (pinned != Principle.AUTO && pinned != Principle.OFF) text = "📌 $text"

    if (text.isNotBlank()) {
        Box(
            modifier
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(text, color = Color.White, fontSize = 12.sp, maxLines = 1)
        }
    }
}

@Composable
private fun SwitchRow(@androidx.annotation.StringRes label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(stringResource(label), Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun SettingsDialog(
    o: CameraOptions,
    onUpdate: ((CameraOptions) -> CameraOptions) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_done)) } },
        title = { Text(stringResource(R.string.settings_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SwitchRow(R.string.settings_haptic, o.haptic) { v -> onUpdate { it.copy(haptic = v) } }
                SwitchRow(R.string.settings_dir_haptic, o.dirHaptic) { v -> onUpdate { it.copy(dirHaptic = v) } }
                SwitchRow(R.string.settings_watermark, o.watermark) { v -> onUpdate { it.copy(watermark = v) } }
                if (o.watermark) {
                    OptionChips(
                        items = WatermarkStyle.entries, selected = o.wmStyle,
                        label = { stringResource(it.labelRes) },
                        onSelect = { st -> onUpdate { it.copy(wmStyle = st) } }
                    )
                }
                Text(stringResource(R.string.settings_volume))
                OptionChips(
                    items = VolumeAction.entries, selected = o.volume,
                    label = { stringResource(it.labelRes) },
                    onSelect = { v -> onUpdate { it.copy(volume = v) } }
                )
            }
        }
    )
}
