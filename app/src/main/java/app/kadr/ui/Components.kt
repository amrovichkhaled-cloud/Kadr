package app.kadr.ui

import android.net.Uri
import android.util.Size
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
import app.kadr.R
import app.kadr.model.GuidanceKey
import app.kadr.model.ShootMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** شريط اختيار الوضع. */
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
            val sel = m == selected
            Box(
                Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(if (sel) Color.White else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(m) }
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            ) {
                Text(
                    stringResource(m.labelRes),
                    color = if (sel) Color.Black else Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

/** شريط التوجيه الوحيد. null = الكادر تمام. */
@Composable
fun GuidancePill(key: GuidanceKey?, modifier: Modifier = Modifier) {
    Crossfade(targetState = key, animationSpec = tween(250), modifier = modifier, label = "guidance") { k ->
        val good = k == null
        Surface(
            shape = CircleShape,
            color = (if (good) Color(0xFF15803D) else Color.Black).copy(alpha = 0.62f)
        ) {
            Text(
                text = stringResource(k?.textRes ?: R.string.g_good),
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

/** أزرار التحكم السفلية: معاينة آخر صورة | زر التصوير | (تشغيل/إيقاف التوجيه + تبديل الكاميرا). */
@Composable
fun BottomControls(
    lastPhoto: Uri?,
    guidanceOn: Boolean,
    onShutter: () -> Unit,
    onFlip: () -> Unit,
    onToggleGuidance: () -> Unit,
    onOpenPhoto: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxWidth().padding(horizontal = 24.dp).height(88.dp)) {
        LastPhotoThumb(lastPhoto, onOpenPhoto, Modifier.align(Alignment.CenterStart))
        ShutterButton(onShutter, Modifier.align(Alignment.Center))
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

@Composable
private fun ShutterButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.cd_shutter)
    Box(
        modifier
            .size(80.dp)
            .border(4.dp, Color.White, CircleShape)
            .padding(7.dp)
            .clip(CircleShape)
            .background(Color.White)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
    )
}

@Composable
private fun LastPhotoThumb(uri: Uri?, onClick: () -> Unit, modifier: Modifier = Modifier) {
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
            .clip(shape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.5.dp, Color.White.copy(alpha = 0.7f), shape)
            .clickable(enabled = uri != null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
    ) {
        bitmap?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}
