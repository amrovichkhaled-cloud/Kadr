package app.kadr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.kadr.R
import app.kadr.camera.VideoQuality
import app.kadr.model.Principle

/** اللوح السفلي المفتوح حالياً (لوح واحد فقط في كل وقت). */
enum class Panel { NONE, PRO, GHOST, PRINCIPLE, VIDEO }

@Composable
fun GhostPanel(
    hasGhost: Boolean,
    hasLast: Boolean,
    alpha: Float,
    onAlpha: (Float) -> Unit,
    onPick: () -> Unit,
    onUseLast: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSurface(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.ghost_title), color = Color.White, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillChip(stringResource(R.string.ghost_pick), false, onPick)
                if (hasLast) PillChip(stringResource(R.string.ghost_last), false, onUseLast)
                if (hasGhost) PillChip(stringResource(R.string.ghost_clear), false, onClear)
            }
            if (hasGhost) {
                Text(stringResource(R.string.ghost_opacity), color = KadrTextDim, style = MaterialTheme.typography.bodySmall)
                Slider(value = alpha.coerceIn(0.1f, 0.8f), onValueChange = onAlpha, valueRange = 0.1f..0.8f)
            }
        }
    }
}

/**
 * لوح المبادئ: تلقائي (اكتشاف ذكي مثبَّت) / بدون / أو اختيار يدوي لمبدأ واحد أو دمج حتى 3 مبادئ متوافقة
 * (مبادئ تكوين + زاوية واحدة). التعارضات تُستبدل تلقائياً.
 */
@Composable
fun PrinciplePanel(selected: Set<Principle>, onToggle: (Principle) -> Unit, modifier: Modifier = Modifier) {
    val manualCount = selected.count { it != Principle.AUTO && it != Principle.OFF }
    GlassSurface(modifier) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.principle_title), color = Color.White, style = MaterialTheme.typography.titleMedium)
                if (manualCount > 0) Text(
                    stringResource(R.string.principle_count, manualCount, Principle.MAX_COMBO),
                    color = KadrAccent, style = MaterialTheme.typography.labelMedium
                )
            }
            Text(stringResource(R.string.principle_hint), color = KadrTextDim, style = MaterialTheme.typography.bodySmall)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile(Principle.AUTO, Principle.AUTO in selected, onToggle, Modifier.weight(1f))
                Tile(Principle.OFF, Principle.OFF in selected, onToggle, Modifier.weight(1f))
            }
            SectionLabel(R.string.principle_sec_comp)
            Principle.entries.filter { it.isComposition }.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { p -> Tile(p, p in selected, onToggle, Modifier.weight(1f)) }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            SectionLabel(R.string.principle_sec_angle)
            Principle.entries.filter { it.isAngle }.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { p -> Tile(p, p in selected, onToggle, Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** لوح الفيديو: تبديل صورة/فيديو، اختيار الجودة، وتبديل أمامية/خلفية. اللمس بره اللوح بيقفله (طبقة CameraScreen). */
@Composable
fun VideoPanel(
    videoMode: Boolean,
    onMode: (Boolean) -> Unit,
    quality: VideoQuality,
    onQuality: (VideoQuality) -> Unit,
    isFront: Boolean,
    onFront: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSurface(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.video_title), color = Color.White, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillChip(stringResource(R.string.video_photo), !videoMode, { onMode(false) })
                PillChip(stringResource(R.string.video_video), videoMode, { onMode(true) })
            }
            if (videoMode) {
                Text(stringResource(R.string.video_quality), color = KadrTextDim, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoQuality.entries.forEach { q -> PillChip(q.label, q == quality, { onQuality(q) }) }
                }
                Text(stringResource(R.string.video_lens), color = KadrTextDim, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillChip(stringResource(R.string.video_back), !isFront, { onFront(false) })
                    PillChip(stringResource(R.string.video_front), isFront, { onFront(true) })
                }
            }
            Text(stringResource(R.string.video_hint), color = KadrTextDim, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun SectionLabel(res: Int) =
    Text(stringResource(res), color = KadrTextDim, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))

@Composable
private fun Tile(p: Principle, on: Boolean, onToggle: (Principle) -> Unit, modifier: Modifier = Modifier) {
    val ring by animateColorAsState(if (on) KadrAccent else KadrHairline, label = "tileRing")
    val fill by animateColorAsState(if (on) KadrAccent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f), label = "tileFill")
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .pressable(role = Role.Checkbox, onClick = { onToggle(p) })
            .clip(shape)
            .background(fill)
            .border(1.dp, ring, shape)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PrincipleGlyph(p, if (on) KadrAccent else Color.White)
        Spacer(Modifier.height(5.dp))
        Text(
            stringResource(p.labelRes),
            color = if (on) KadrAccent else Color.White,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center, maxLines = 2
        )
    }
}
