package app.kadr.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kadr.R
import app.kadr.model.CoachState
import app.kadr.model.GuidanceKey
import app.kadr.model.Principle
import app.kadr.model.Reason
import kotlinx.coroutines.flow.StateFlow

/**
 * واجهة المدرّب فوق المعاينة: جملة التنفيذ القصيرة (أعلى الوسط) + شارات المبادئ والسبب (أسفل البداية).
 * تقرأ المتغيرات عبر derivedStateOf فلا تعاد المكوّنات إلا عند تغيّر ما يخصها فعلاً.
 */
@Composable
fun CoachHud(
    coachFlow: StateFlow<CoachState>,
    guidance: GuidanceKey?,
    selected: Set<Principle>,
    onOpenPanel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = coachFlow.collectAsStateWithLifecycle()
    val tipP by remember(coachFlow) { derivedStateOf { s.value.tipPrinciple } }
    val drawn by remember(coachFlow) { derivedStateOf { s.value.drawn } }
    val okSet by remember(coachFlow) { derivedStateOf { s.value.okSet } }
    val reason by remember(coachFlow) { derivedStateOf { s.value.reason } }
    val angleReason by remember(coachFlow) { derivedStateOf { s.value.angleReason } }
    val auto = Principle.OFF !in selected && Principle.AUTO in selected

    Box(modifier.fillMaxSize()) {
        GuidancePill(guidance, tipP, Modifier.align(Alignment.TopCenter).padding(top = 12.dp, start = 12.dp, end = 12.dp))
        Column(
            Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 10.dp, bottom = 34.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (auto) {
                val text = (reason ?: angleReason)?.let { reasonRes(it) }
                Crossfade(text, animationSpec = tween(300), label = "reason") { r ->
                    if (r != null) {
                        Text(
                            stringResource(r),
                            color = Color.White, style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .widthIn(max = 280.dp)
                                .glass(RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    } else Box(Modifier.height(0.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                when {
                    Principle.OFF in selected -> Badge(Principle.OFF, stringResource(R.string.chip_none), false, onOpenPanel)
                    auto -> {
                        Badge(Principle.AUTO, stringResource(if (drawn.isEmpty()) R.string.badge_auto_idle else R.string.badge_auto), false, onOpenPanel)
                        drawn.forEach { p -> Badge(p, stringResource(p.labelRes), p in okSet, onOpenPanel) }
                    }
                    else -> drawn.forEach { p -> Badge(p, stringResource(p.labelRes), p in okSet, onOpenPanel) }
                }
            }
        }
    }
}

@Composable
private fun Badge(p: Principle, text: String, ok: Boolean, onClick: () -> Unit) {
    val ring by animateColorAsState(if (ok) KadrGood else KadrHairline, label = "badgeRing")
    val tint by animateColorAsState(if (ok) KadrGood else Color.White, label = "badgeTint")
    Row(
        Modifier
            .pressable(onClick = onClick)
            .height(32.dp)
            .clip(CircleShape)
            .background(KadrGlass)
            .border(1.dp, ring, CircleShape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PrincipleGlyph(p, tint, size = 16.dp)
        Text(text, color = tint, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        if (ok) Icon(Icons.Rounded.Check, contentDescription = null, tint = KadrGood, modifier = Modifier.size(14.dp))
    }
}

/** جملة التنفيذ القصيرة: خضراء عند «تمام»، وإلا زجاجية مع سهم الحركة. */
@Composable
fun GuidancePill(key: GuidanceKey?, tipPrinciple: Principle?, modifier: Modifier = Modifier) {
    Crossfade(targetState = key, animationSpec = tween(220), modifier = modifier, label = "guidance") { k ->
        if (k == null) {
            Box(Modifier.height(44.dp))
        } else {
            val good = k == GuidanceKey.GOOD
            val bg = if (good) Color(0xFF166534).copy(alpha = 0.88f) else KadrGlassStrong.copy(alpha = 0.72f)
            Row(
                Modifier
                    .widthIn(max = 340.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(bg)
                    .border(1.dp, if (good) KadrGood.copy(alpha = 0.7f) else KadrHairline, RoundedCornerShape(24.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when {
                    good -> Icon(Icons.Rounded.Check, contentDescription = null, tint = KadrGood, modifier = Modifier.size(22.dp))
                    moveDir(k) != null -> MoveGlyph(k, KadrAccent, size = 24.dp)
                }
                Text(
                    text = guidanceText(k, tipPrinciple),
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        }
    }
}

private fun reasonRes(r: Reason): Int = when (r) {
    Reason.LEADING -> R.string.why_leading
    Reason.PARALLEL -> R.string.why_parallel
    Reason.SYMMETRY -> R.string.why_symmetry
    Reason.FRAME -> R.string.why_frame
    Reason.NEGATIVE -> R.string.why_negative
    Reason.THIRDS_FACE -> R.string.why_thirds_face
    Reason.THIRDS_SUBJECT -> R.string.why_thirds_subject
    Reason.ANGLE_LOW_TALL -> R.string.why_low_tall
    Reason.ANGLE_LOW -> R.string.why_low
    Reason.ANGLE_HIGH -> R.string.why_high
    Reason.ANGLE_DUTCH -> R.string.why_dutch
}

/** يختار الصياغة التنفيذية حسب المبدأ الذي ينتمي إليه التوجيه؛ وإلا النص العام للمفتاح. */
@Composable
private fun guidanceText(k: GuidanceKey, p: Principle?): String {
    fun dir(): String = stringResource(
        when (k) {
            GuidanceKey.MOVE_LEFT -> R.string.dir_left
            GuidanceKey.MOVE_RIGHT -> R.string.dir_right
            GuidanceKey.MOVE_UP -> R.string.dir_up
            else -> R.string.dir_down
        }
    )
    val isMove = k == GuidanceKey.MOVE_LEFT || k == GuidanceKey.MOVE_RIGHT || k == GuidanceKey.MOVE_UP || k == GuidanceKey.MOVE_DOWN
    if (isMove) {
        val t = when (p) {
            Principle.THIRDS -> R.string.coach_thirds
            Principle.SYMMETRY -> R.string.coach_symmetry
            Principle.FRAME -> R.string.coach_frame
            Principle.NEGATIVE -> R.string.coach_negative
            Principle.LEADING -> R.string.coach_leading
            else -> null
        }
        if (t != null) return stringResource(t, dir())
    }
    val res = when {
        k == GuidanceKey.LINES_TILT && p == Principle.PARALLEL -> R.string.coach_lines_tilt
        k == GuidanceKey.MOVE_FARTHER && p == Principle.NEGATIVE -> R.string.coach_negative_far
        k == GuidanceKey.ANGLE_UP && p == Principle.LOW -> R.string.coach_low_up
        k == GuidanceKey.ANGLE_DOWN && p == Principle.HIGH -> R.string.coach_high_down
        k == GuidanceKey.ANGLE_UP && p == Principle.EYE -> R.string.coach_eye_up
        k == GuidanceKey.ANGLE_DOWN && p == Principle.EYE -> R.string.coach_eye_down
        else -> k.textRes
    }
    return stringResource(res)
}
