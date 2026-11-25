package app.kadr.ui

import android.net.Uri
import android.util.Size
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.kadr.R
import app.kadr.model.CameraOptions
import app.kadr.model.ShootMode
import app.kadr.model.VolumeAction
import app.kadr.model.WatermarkStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val AUTO_DELAYS = listOf(500L, 1000L, 1500L, 2000L)

fun formatSeconds(ms: Long): String =
    if (ms % 1000L == 0L) (ms / 1000L).toString() else (ms / 1000f).toString()

// ====================================================================== شرائح وأزرار

@Composable
fun PillChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val bg by animateColorAsState(if (selected) Color.White else Color.White.copy(alpha = 0.10f), label = "chipBg")
    Box(
        modifier
            .pressable(role = Role.Tab, onClick = onClick)
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (selected) Color.Black else Color.White,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

/** شريط الأوضاع: مؤشر زجاجي ينزلق بنعومة تحت الاختيار. */
@Composable
fun ModeBar(selected: ShootMode, onSelect: (ShootMode) -> Unit, modifier: Modifier = Modifier) {
    val bounds = remember { mutableStateMapOf<Int, Pair<Int, Int>>() }
    val sel = bounds[selected.ordinal]
    val x by animateIntAsState(sel?.first ?: 0, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow), label = "modeX")
    val w by animateIntAsState(sel?.second ?: 0, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow), label = "modeW")
    val density = LocalDensity.current
    Box(modifier.glass(RoundedCornerShape(26.dp)).padding(4.dp)) {
        if (sel != null) {
            Box(
                Modifier
                    .absoluteOffset { IntOffset(x, 0) }
                    .width(with(density) { w.toDp() })
                    .height(38.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White.copy(alpha = 0.20f))
                    .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(22.dp))
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            ShootMode.entries.forEach { m ->
                val on = m == selected
                Box(
                    Modifier
                        .height(38.dp)
                        .onGloballyPositioned { bounds[m.ordinal] = it.positionInParent().x.toInt() to it.size.width }
                        .clip(RoundedCornerShape(22.dp))
                        .pressable(role = Role.Tab, pressedScale = 0.95f, onClick = { onSelect(m) })
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        stringResource(m.labelRes),
                        color = if (on) Color.White else KadrTextDim,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun DelayChips(selectedMs: Long, onSelect: (Long) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.glass(RoundedCornerShape(26.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        AUTO_DELAYS.forEach { ms ->
            PillChip(stringResource(R.string.s_seconds, formatSeconds(ms)), ms == selectedMs, { onSelect(ms) })
        }
    }
}

/** زر أداة: دائرة زجاجية + عنوان صغير. النشِط يُضاء بالكهرماني. dim = غير متاح (يظل قابلاً للضغط لإظهار تنبيه). */
@Composable
fun ToolButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dim: Boolean = false
) {
    val ring by animateColorAsState(if (active) KadrAccent else KadrHairline, label = "toolRing")
    val fill by animateColorAsState(if (active) KadrAccent.copy(alpha = 0.18f) else KadrGlass, label = "toolFill")
    Column(
        modifier
            .alpha(if (dim) 0.45f else 1f)
            .width(60.dp)
            .pressable(onClick = onClick)
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(fill).border(1.dp, ring, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = if (active) KadrAccent else Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label, color = if (active) KadrAccent else KadrTextDim,
            style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

/** زر دائري زجاجي (إعدادات، تبديل الكاميرا، التوجيه). */
@Composable
fun GlassCircleButton(
    onClick: () -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    size: Int = 48,
    content: @Composable () -> Unit
) {
    val ring by animateColorAsState(if (highlighted) KadrAccent.copy(alpha = 0.9f) else KadrHairline, label = "gRing")
    val fill by animateColorAsState(if (highlighted) KadrAccent.copy(alpha = 0.16f) else KadrGlass, label = "gFill")
    Box(
        modifier
            .size(size.dp)
            .pressable(onClick = onClick)
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, ring, CircleShape)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) { content() }
}

/** حبة زجاجية بأيقونة + نص (مثل الفلاش في الشريط العلوي). */
@Composable
fun GlassPill(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, dim: Boolean = false) {
    val tint = if (active) KadrAccent else Color.White
    Row(
        modifier
            .alpha(if (dim) 0.5f else 1f)
            .height(44.dp)
            .pressable(onClick = onClick)
            .glass(CircleShape)
            .padding(horizontal = 14.dp)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text(label, color = tint, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

// ====================================================================== أدنى الشاشة

@Composable
fun BottomControls(
    shownPhoto: Uri?,
    guidanceOn: Boolean,
    ready: Boolean,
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
        ShutterButton(onShutter, onShutterLong, ready, autoProgress, shutterScale, Modifier.align(Alignment.Center))
        Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassCircleButton(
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
            GlassCircleButton(onClick = onFlip, description = stringResource(R.string.cd_flip)) {
                Icon(Icons.Rounded.Cameraswitch, contentDescription = null, tint = Color.White)
            }
        }
    }
}

/** زر التصوير: حلقة تتحول للأخضر عند «الكادر تمام» + نبضة انكماش (scale تُقرأ وقت الرسم فقط) + حلقة تقدّم للالتقاط الذاتي. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShutterButton(
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    ready: Boolean,
    progress: () -> Float,
    scale: () -> Float,
    modifier: Modifier = Modifier
) {
    val description = stringResource(R.string.cd_shutter)
    val ringColor by animateColorAsState(if (ready) KadrGood else Color.White, label = "shutterRing")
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
                .pressable(pressedScale = 0.9f, onLongClick = onLongClick, onClick = onClick)
                .border(4.dp, ringColor, CircleShape)
                .padding(7.dp)
                .clip(CircleShape)
                .background(Color.White)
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
    val shape = RoundedCornerShape(16.dp)
    val description = stringResource(R.string.cd_last_photo)
    Box(
        modifier
            .size(56.dp)
            .onGloballyPositioned { onPositioned(it.boundsInRoot().center) }
            .graphicsLayer { val sc = scale(); scaleX = sc; scaleY = sc }
            .pressable(onClick = onClick)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.10f))
            .border(1.5.dp, Color.White.copy(alpha = 0.65f), shape)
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
            .glass(RoundedCornerShape(26.dp))
            .horizontalScroll(rememberScrollState())
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEach { item -> PillChip(label(item), item == selected, { onSelect(item) }) }
    }
}

// ====================================================================== الإعدادات

@Composable
private fun SwitchRow(@androidx.annotation.StringRes label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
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
        containerColor = Color(0xFF131921),
        shape = RoundedCornerShape(28.dp),
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_done), style = MaterialTheme.typography.labelLarge) } },
        title = { Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
                Text(stringResource(R.string.settings_volume), style = MaterialTheme.typography.bodyMedium)
                OptionChips(
                    items = VolumeAction.entries, selected = o.volume,
                    label = { stringResource(it.labelRes) },
                    onSelect = { v -> onUpdate { it.copy(volume = v) } }
                )
            }
        }
    )
}
