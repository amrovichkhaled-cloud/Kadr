package app.kadr.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.kadr.R
import app.kadr.model.Principle

/** اللوح السفلي المفتوح حالياً (لوح واحد فقط في كل وقت). */
enum class Panel { NONE, PRO, GHOST, PRINCIPLE }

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
    Surface(modifier, shape = RoundedCornerShape(20.dp), color = Color.Black.copy(alpha = 0.76f)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.ghost_title), color = Color.White, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillChip(stringResource(R.string.ghost_pick), false, onPick)
                if (hasLast) PillChip(stringResource(R.string.ghost_last), false, onUseLast)
                if (hasGhost) PillChip(stringResource(R.string.ghost_clear), false, onClear)
            }
            if (hasGhost) {
                Text(stringResource(R.string.ghost_opacity), color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
                Slider(value = alpha.coerceIn(0.1f, 0.8f), onValueChange = onAlpha, valueRange = 0.1f..0.8f)
            }
        }
    }
}

@Composable
fun PrinciplePanel(selected: Principle, onSelect: (Principle) -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(20.dp), color = Color.Black.copy(alpha = 0.76f)) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(R.string.principle_title), color = Color.White, style = MaterialTheme.typography.titleMedium)
            Principle.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { p -> PillChip(stringResource(p.labelRes), p == selected, { onSelect(p) }) }
                }
            }
        }
    }
}
