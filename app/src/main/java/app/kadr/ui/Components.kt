package app.kadr.ui

import android.net.Uri
import android.util.Size
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.res.painterResource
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kadr.R
import app.kadr.model.AppLang
import app.kadr.model.CameraOptions
import app.kadr.model.ShootMode
import app.kadr.model.VolumeAction
import app.kadr.model.WatermarkStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

val AUTO_DELAYS = listOf(500L, 1000L, 1500L, 2000L)

fun formatSeconds(ms: Long): String =
    if (ms % 1000L == 0L) (ms / 1000L).toString() else (ms / 1000f).toString()

@Composable
fun PillChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: Color = Color.White
) {
    val bg by animateColorAsState(if (selected) tone else Color.White.copy(alpha = 0.10f), label = "chipBg")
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
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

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
                        .testTag("mode_${m.name.lowercase()}")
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
fun ZoomBar(
    zoom: Float,
    minZoom: Float,
    maxZoom: Float,
    onSelect: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val presets = remember(minZoom, maxZoom) {
        buildList {
            if (minZoom <= 0.72f) add(minZoom.coerceAtLeast(0.5f))
            add(1f)
            if (maxZoom >= 2f) add(2f)
            if (maxZoom >= 5f) add(5f)
        }
    }
    if (presets.size <= 1 && maxZoom <= 1.05f) return

    Row(
        modifier
            .glass(RoundedCornerShape(24.dp))
            .padding(horizontal = 5.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val activeIdx = presets.indices.minByOrNull { abs(presets[it] - zoom) } ?: 0
        presets.forEachIndexed { idx, z ->
            val isSel = idx == activeIdx
            val label = if (isSel && abs(z - zoom) > 0.12f) {
                String.format(Locale.US, "%.1fx", zoom)
            } else if (z < 1f) {
                String.format(Locale.US, "%.1fx", z)
            } else {
                "${z.toInt()}x"
            }
            val bg by animateColorAsState(
                if (isSel) Color.White.copy(alpha = 0.22f) else Color.Transparent,
                label = "zoomBg"
            )
            Box(
                Modifier
                    .height(30.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .pressable(onClick = { onSelect(z) })
                    .padding(horizontal = 10.dp)
                    .testTag("zoom_${label}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = if (isSel) KadrCapture else Color.White.copy(alpha = 0.85f),
                    style = KadrMonoStyle.copy(fontSize = 11.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium)
                )
            }
        }
    }
}

@Composable
fun DelayChips(selectedMs: Long, onSelect: (Long) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.glass(RoundedCornerShape(26.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        AUTO_DELAYS.forEach { ms ->
            PillChip(stringResource(R.string.s_seconds, formatSeconds(ms)), ms == selectedMs, { onSelect(ms) }, tone = KadrCapture)
        }
    }
}

@Composable
fun ToolButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: Color = KadrCapture,
    dim: Boolean = false
) {
    val ring by animateColorAsState(if (active) tone else KadrHairline, label = "toolRing")
    val fill by animateColorAsState(if (active) tone.copy(alpha = 0.18f) else KadrGlass, label = "toolFill")
    Column(
        modifier
            .alpha(if (dim) 0.45f else 1f)
            .width(62.dp)
            .pressable(onClick = onClick)
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(fill).border(1.dp, ring, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = if (active) tone else Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            color = if (active) tone else KadrTextDim,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun GlassCircleButton(
    onClick: () -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    tone: Color = KadrGuide,
    size: Int = 48,
    content: @Composable () -> Unit
) {
    val ring by animateColorAsState(if (highlighted) tone.copy(alpha = 0.9f) else KadrHairline, label = "gRing")
    val fill by animateColorAsState(if (highlighted) tone.copy(alpha = 0.16f) else KadrGlass, label = "gFill")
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

@Composable
fun GlassPill(
    icon: ImageVector?,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: Color = KadrCapture,
    dim: Boolean = false,
    monoLabel: Boolean = false
) {
    val tint = if (active) tone else Color.White
    Row(
        modifier
            .alpha(if (dim) 0.5f else 1f)
            .height(42.dp)
            .pressable(onClick = onClick)
            .glass(CircleShape)
            .padding(horizontal = 12.dp)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Text(
            label,
            color = tint,
            style = if (monoLabel) KadrMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold) else MaterialTheme.typography.labelLarge,
            maxLines = 1
        )
    }
}

@Composable
fun BottomControls(
    shownPhoto: Uri?,
    guidanceOn: Boolean,
    ready: Boolean,
    videoMode: Boolean,
    recording: Boolean,
    paused: Boolean,
    autoProgress: () -> Float,
    shutterScale: () -> Float,
    thumbScale: () -> Float,
    onThumbPositioned: (Offset) -> Unit,
    onShutter: () -> Unit,
    onPauseResume: () -> Unit,
    kindSlot: @Composable () -> Unit,
    onToggleGuidance: () -> Unit,
    onOpenPhoto: () -> Unit,
    modifier: Modifier = Modifier,
    onShutterLong: () -> Unit = {}
) {
    Box(modifier.fillMaxWidth().padding(horizontal = 24.dp).height(92.dp)) {
        if (recording) {
            GlassCircleButton(
                onClick = onPauseResume,
                description = stringResource(if (paused) R.string.video_resume else R.string.video_pause),
                highlighted = paused,
                tone = KadrRec,
                modifier = Modifier.align(Alignment.CenterStart).testTag("video_pause_button")
            ) {
                Icon(
                    if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = null,
                    tint = if (paused) KadrRec else Color.White
                )
            }
        } else {
            LastPhotoThumb(
                uri = shownPhoto,
                scale = thumbScale,
                onPositioned = onThumbPositioned,
                onClick = onOpenPhoto,
                modifier = Modifier.align(Alignment.CenterStart).testTag("gallery_thumb_button")
            )
        }

        ShutterButton(
            onClick = onShutter,
            onLongClick = onShutterLong,
            ready = ready,
            videoMode = videoMode,
            recording = recording,
            progress = autoProgress,
            scale = shutterScale,
            modifier = Modifier.align(Alignment.Center).testTag("shutter_button")
        )

        Row(
            Modifier.align(Alignment.CenterEnd),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassCircleButton(
                onClick = onToggleGuidance,
                description = stringResource(if (guidanceOn) R.string.cd_guidance_off else R.string.cd_guidance_on),
                highlighted = guidanceOn,
                tone = KadrGuide,
                modifier = Modifier.testTag("toggle_guidance_button")
            ) {
                Icon(
                    if (guidanceOn) Icons.Rounded.Lightbulb else Icons.Outlined.Lightbulb,
                    contentDescription = null,
                    tint = if (guidanceOn) KadrGuide else Color.White
                )
            }
            kindSlot()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShutterButton(
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    ready: Boolean,
    videoMode: Boolean,
    recording: Boolean,
    progress: () -> Float,
    scale: () -> Float,
    modifier: Modifier = Modifier
) {
    val description = stringResource(if (videoMode) R.string.cd_video else R.string.cd_shutter)
    val ringColor by animateColorAsState(
        when {
            videoMode -> KadrRec
            ready -> KadrGood
            else -> Color.White
        },
        label = "shutterRing"
    )
    val innerColor by animateColorAsState(
        when {
            recording -> KadrRec
            videoMode -> KadrRec
            else -> Color.White
        },
        label = "shutterInner"
    )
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
                .background(if (recording) Color.Transparent else innerColor)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center
        ) {
            if (recording) {
                Icon(Icons.Rounded.Stop, contentDescription = null, tint = KadrRec, modifier = Modifier.size(32.dp))
            }
        }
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
    modifier: Modifier = Modifier,
    tone: Color = Color.White
) {
    Row(
        modifier
            .glass(RoundedCornerShape(26.dp))
            .horizontalScroll(rememberScrollState())
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEach { item -> PillChip(label(item), item == selected, { onSelect(item) }, tone = tone) }
    }
}

@Composable
private fun SwitchRow(@androidx.annotation.StringRes label: Int, checked: Boolean, tone: Color = KadrCapture, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(stringResource(label), Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.bodyMedium)
        KadrSwitch(checked = checked, onChange = onChange, tone = tone)
    }
}

@Composable
fun SettingsDialog(
    o: CameraOptions,
    supportsStab: Boolean,
    onUpdate: ((CameraOptions) -> CameraOptions) -> Unit,
    onSelectLang: (AppLang) -> Unit,
    onDismiss: () -> Unit,
    userName: String? = null,
    userEmail: String? = null,
    onSyncNow: (() -> Unit)? = null,
    onOpenCloud: (() -> Unit)? = null,
    onSignOut: (() -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KadrSurface,
        shape = RoundedCornerShape(28.dp),
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("settings_done_button")) {
                Text(stringResource(R.string.settings_done), color = KadrCapture, style = MaterialTheme.typography.labelLarge)
            }
        },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Image(
                    painter = painterResource(id = R.drawable.img_kadr_emblem),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .border(1.dp, KadrQuality.copy(alpha = 0.5f), RoundedCornerShape(9.dp))
                )
                ToneTitle(stringResource(R.string.settings_title), KadrCapture)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (!userEmail.isNullOrBlank() || !userName.isNullOrBlank()) {
                    Surface(
                        color = KadrSurfaceHigh,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, KadrHairline)
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                stringResource(R.string.auth_account_title),
                                color = KadrQuality,
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                stringResource(R.string.auth_signed_in_as, userEmail ?: userName ?: ""),
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (onSyncNow != null) {
                                    OutlinedButton(
                                        onClick = onSyncNow,
                                        border = BorderStroke(1.dp, KadrQuality.copy(alpha = 0.5f)),
                                        modifier = Modifier.weight(1f).height(44.dp).testTag("settings_sync_button")
                                    ) {
                                        Icon(Icons.Rounded.CloudSync, contentDescription = null, tint = KadrQuality, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.tool_cloud), color = KadrQuality, maxLines = 1)
                                    }
                                }
                                if (onOpenCloud != null) {
                                    OutlinedButton(
                                        onClick = { onDismiss(); onOpenCloud() },
                                        border = BorderStroke(1.dp, KadrCapture.copy(alpha = 0.5f)),
                                        modifier = Modifier.weight(1f).height(44.dp).testTag("settings_cloud_journal_button")
                                    ) {
                                        Icon(Icons.Rounded.CloudQueue, contentDescription = null, tint = KadrCapture, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.cloud_tab_recipes), color = KadrCapture, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            if (onSignOut != null) {
                                OutlinedButton(
                                    onClick = { onDismiss(); onSignOut() },
                                    border = BorderStroke(1.dp, KadrRec.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth().height(44.dp).testTag("settings_sign_out_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = KadrRec, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.auth_sign_out), color = KadrRec, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                Text(stringResource(R.string.lang_title), color = KadrTextDim, style = MaterialTheme.typography.labelMedium)
                OptionChips(
                    items = AppLang.entries,
                    selected = o.lang,
                    label = { stringResource(it.labelRes) },
                    onSelect = onSelectLang,
                    tone = KadrCapture
                )

                SwitchRow(R.string.settings_haptic, o.haptic) { v -> onUpdate { it.copy(haptic = v) } }
                SwitchRow(R.string.settings_dir_haptic, o.dirHaptic) { v -> onUpdate { it.copy(dirHaptic = v) } }
                if (supportsStab) {
                    SwitchRow(R.string.video_stab, o.videoStabilization, KadrRec) { v -> onUpdate { it.copy(videoStabilization = v) } }
                }
                SwitchRow(R.string.settings_watermark, o.watermark) { v -> onUpdate { it.copy(watermark = v) } }
                if (o.watermark) {
                    OptionChips(
                        items = WatermarkStyle.entries,
                        selected = o.wmStyle,
                        label = { stringResource(it.labelRes) },
                        onSelect = { st -> onUpdate { it.copy(wmStyle = st) } },
                        tone = KadrCapture
                    )
                }
                Text(stringResource(R.string.settings_volume), color = KadrTextDim, style = MaterialTheme.typography.labelMedium)
                OptionChips(
                    items = VolumeAction.entries,
                    selected = o.volume,
                    label = { stringResource(it.labelRes) },
                    onSelect = { v -> onUpdate { it.copy(volume = v) } },
                    tone = KadrCapture
                )
            }
        }
    )
}
