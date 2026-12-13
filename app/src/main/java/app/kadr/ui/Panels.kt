package app.kadr.ui

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FilterVintage
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.kadr.R
import app.kadr.model.AspectMode
import app.kadr.model.CameraOptions
import app.kadr.model.Principle
import app.kadr.model.ShootMode

/** اللوح السفلي المفتوح حالياً (لوح واحد فقط في كل وقت). */
enum class Panel { NONE, PRO, GHOST, PRINCIPLE, TOOLS }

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
    val c = KadrThemeTokens.colors
    GlassSurface(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ToneTitle(stringResource(R.string.ghost_title), c.guide)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillChip(stringResource(R.string.ghost_pick), false, onPick, tone = c.guide)
                if (hasLast) PillChip(stringResource(R.string.ghost_last), false, onUseLast, tone = c.guide)
                if (hasGhost) PillChip(stringResource(R.string.ghost_clear), false, onClear, tone = c.guide)
            }
            if (hasGhost) {
                Text(stringResource(R.string.ghost_opacity), color = c.textDim, style = MaterialTheme.typography.bodySmall)
                KadrSlider(
                    value = alpha.coerceIn(0.1f, 0.8f),
                    onChange = onAlpha,
                    range = 0.1f..0.8f,
                    tone = c.guide
                )
            }
        }
    }
}

@Composable
fun MoreToolsPanel(
    options: CameraOptions,
    mode: ShootMode,
    isFront: Boolean,
    hasGhost: Boolean,
    onToggleHdr: () -> Unit,
    onToggleBestShot: () -> Unit,
    onToggleMacro: () -> Unit,
    onToggleScan: () -> Unit,
    onOpenGhost: () -> Unit,
    onOpenStudio: () -> Unit,
    onSelectAspect: (AspectMode) -> Unit,
    modifier: Modifier = Modifier,
    onOpenCloud: (() -> Unit)? = null
) {
    val c = KadrThemeTokens.colors
    GlassSurface(modifier) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ToneTitle(stringResource(R.string.tools_sheet_title), c.capture)

            // الجودة والمعالجة
            Text(stringResource(R.string.tools_cat_quality), color = c.quality, style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                ToolButton(
                    icon = Icons.Rounded.HdrOn,
                    label = stringResource(R.string.tool_hdr),
                    active = options.hdr,
                    tone = c.quality,
                    alwaysDark = false,
                    onClick = onToggleHdr,
                    modifier = Modifier.testTag("more_hdr")
                )
                ToolButton(
                    icon = Icons.Rounded.BurstMode,
                    label = stringResource(R.string.tool_best),
                    active = options.bestShot,
                    tone = c.capture,
                    alwaysDark = false,
                    onClick = onToggleBestShot,
                    modifier = Modifier.testTag("more_best")
                )
                ToolButton(
                    icon = Icons.Rounded.HighQuality,
                    label = stringResource(R.string.tool_studio),
                    active = false,
                    tone = c.quality,
                    alwaysDark = false,
                    onClick = onOpenStudio,
                    modifier = Modifier.testTag("more_studio")
                )
                if (onOpenCloud != null) {
                    ToolButton(
                        icon = Icons.Rounded.CloudQueue,
                        label = stringResource(R.string.tool_cloud),
                        active = false,
                        tone = c.quality,
                        alwaysDark = false,
                        onClick = onOpenCloud,
                        modifier = Modifier.testTag("more_cloud")
                    )
                }
            }

            // المساعدات
            Text(stringResource(R.string.tools_cat_assist), color = c.guide, style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                ToolButton(
                    icon = Icons.Rounded.FilterVintage,
                    label = stringResource(R.string.tool_macro),
                    active = options.macro,
                    dim = isFront,
                    tone = c.capture,
                    alwaysDark = false,
                    onClick = onToggleMacro,
                    modifier = Modifier.testTag("more_macro")
                )
                ToolButton(
                    icon = Icons.Rounded.Layers,
                    label = stringResource(R.string.tool_ghost),
                    active = hasGhost,
                    tone = c.guide,
                    alwaysDark = false,
                    onClick = onOpenGhost,
                    modifier = Modifier.testTag("more_ghost")
                )
                if (mode == ShootMode.FLAT) {
                    ToolButton(
                        icon = Icons.Rounded.Description,
                        label = stringResource(R.string.tool_scan),
                        active = options.scan,
                        tone = c.capture,
                        alwaysDark = false,
                        onClick = onToggleScan,
                        modifier = Modifier.testTag("more_scan")
                    )
                }
            }

            // نسبة العرض
            Text(stringResource(R.string.cd_aspect), color = c.textDim, style = MaterialTheme.typography.labelMedium)
            OptionChips(
                items = AspectMode.entries,
                selected = options.aspect,
                label = { it.label },
                onSelect = onSelectAspect,
                tone = c.capture
            )
        }
    }
}

@Composable
fun PrinciplePanel(selected: Set<Principle>, onToggle: (Principle) -> Unit, modifier: Modifier = Modifier) {
    val c = KadrThemeTokens.colors
    val manualCount = selected.count { it != Principle.AUTO && it != Principle.OFF }
    var showGuide by remember { mutableStateOf(false) }

    GlassSurface(modifier) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ToneTitle(stringResource(R.string.principle_title), c.guide)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (manualCount > 0) {
                        Text(
                            stringResource(R.string.principle_count, manualCount, Principle.MAX_COMBO),
                            color = c.guide,
                            style = KadrMonoStyle
                        )
                    }
                    Row(
                        Modifier
                            .pressable(onClick = { showGuide = true })
                            .clip(RoundedCornerShape(16.dp))
                            .background(c.guide.copy(alpha = 0.14f))
                            .border(1.dp, c.guide.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = null, tint = c.guide, modifier = Modifier.size(14.dp))
                        Text(stringResource(R.string.principle_guide_btn), color = c.guide, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Text(stringResource(R.string.principle_hint), color = c.textDim, style = MaterialTheme.typography.bodySmall)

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

    if (showGuide) {
        PrincipleGuideDialog(onDismiss = { showGuide = false })
    }
}

@Composable
private fun PrincipleGuideDialog(onDismiss: () -> Unit) {
    val c = KadrThemeTokens.colors
    val entries = listOf(
        Principle.THIRDS to R.string.guide_thirds_desc,
        Principle.SYMMETRY to R.string.guide_symmetry_desc,
        Principle.PARALLEL to R.string.guide_parallel_desc,
        Principle.LEADING to R.string.guide_leading_desc,
        Principle.NEGATIVE to R.string.guide_negative_desc,
        Principle.FRAME to R.string.guide_frame_desc,
        Principle.EYE to R.string.guide_angles_desc
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        shape = RoundedCornerShape(28.dp),
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_done), color = c.guide)
            }
        },
        title = { ToneTitle(stringResource(R.string.principle_guide_title), c.guide) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                entries.forEach { (p, descRes) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(c.surfaceHigh)
                            .border(1.dp, c.hairline, RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PrincipleGlyph(p, c.guide, size = 28.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                stringResource(if (p == Principle.EYE) R.string.principle_sec_angle else p.labelRes),
                                color = c.textPrimary,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(stringResource(descRes), color = c.textDim, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    )
}

@Composable
private fun SectionLabel(res: Int) =
    Text(stringResource(res), color = KadrThemeTokens.colors.textDim, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))

@Composable
private fun Tile(p: Principle, on: Boolean, onToggle: (Principle) -> Unit, modifier: Modifier = Modifier) {
    val c = KadrThemeTokens.colors
    val ring by animateColorAsState(if (on) c.guide else c.hairline, label = "tileRing")
    val fill by animateColorAsState(if (on) c.guide.copy(alpha = 0.16f) else c.surfaceHigh, label = "tileFill")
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
        PrincipleGlyph(p, if (on) c.guide else c.textPrimary)
        Spacer(Modifier.height(5.dp))
        Text(
            stringResource(p.labelRes),
            color = if (on) c.guide else c.textPrimary,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}
