package app.kadr.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kadr.R
import app.kadr.model.AiCritique
import app.kadr.model.AiCritiqueState
import app.kadr.model.StudioRecipeSuggestion

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiCoachSheet(
    state: AiCritiqueState,
    onApplyRecipe: (StudioRecipeSuggestion) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onSaveCritique: ((AiCritique) -> Unit)? = null,
    critiqueSaved: Boolean = false
) {
    val c = KadrThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KadrEmblemMark(size = 30.dp, animated = true, onDarkSurface = c.isDark)
                ToneTitle(stringResource(R.string.ai_title), c.quality)
            }

            when (state) {
                AiCritiqueState.Idle -> Unit
                AiCritiqueState.Loading -> {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(color = c.quality, strokeWidth = 3.dp)
                        Text(
                            stringResource(R.string.ai_analyzing),
                            color = c.textDim,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                is AiCritiqueState.Streaming -> {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().clip(CircleShape),
                            color = c.quality,
                            trackColor = c.quality.copy(alpha = 0.2f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = c.quality,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                stringResource(R.string.ai_analyzing),
                                color = c.textDim,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
                is AiCritiqueState.Success -> {
                    AiCritiqueBody(
                        critique = state.critique,
                        onApplyRecipe = onApplyRecipe,
                        onSaveCritique = onSaveCritique,
                        critiqueSaved = critiqueSaved
                    )
                }
                is AiCritiqueState.Error -> {
                    Surface(
                        color = c.rec.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, c.rec.copy(alpha = 0.35f))
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(state.message, color = c.textPrimary, style = MaterialTheme.typography.bodyMedium)
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onRetry,
                                    colors = ButtonDefaults.buttonColors(containerColor = c.rec, contentColor = Color.White),
                                    modifier = Modifier.weight(1f).testTag("ai_retry_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text(stringResource(R.string.ai_retry), maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        try {
                                            com.google.firebase.appcheck.FirebaseAppCheck.getInstance().getAppCheckToken(true)
                                        } catch (_: Exception) {}
                                        onRetry()
                                    },
                                    border = BorderStroke(1.dp, c.quality),
                                    modifier = Modifier.weight(1f).testTag("ai_fix_security_button")
                                ) {
                                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = c.quality, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text(stringResource(R.string.ai_fix_security), color = c.quality, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiCritiqueBody(
    critique: AiCritique,
    onApplyRecipe: (StudioRecipeSuggestion) -> Unit,
    onSaveCritique: ((AiCritique) -> Unit)?,
    critiqueSaved: Boolean
) {
    val c = KadrThemeTokens.colors
    val scoreColor = when {
        critique.overallScore >= 8 -> c.good
        critique.overallScore >= 5 -> c.guide
        else -> c.rec
    }

    KadrFeatureCard(
        accent = scoreColor,
        highlighted = true,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(scoreColor.copy(alpha = 0.16f))
                    .border(1.dp, scoreColor.copy(alpha = 0.45f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    stringResource(R.string.ai_score, critique.overallScore),
                    color = scoreColor,
                    style = KadrMonoStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold)
                )
            }
            if (critique.headline.isNotBlank()) {
                Text(critique.headline, color = c.textPrimary, style = MaterialTheme.typography.titleMedium)
            }
        }
    }

    if (critique.strengths.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.ai_strengths), color = c.good, style = MaterialTheme.typography.labelLarge)
            critique.strengths.forEach { item ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.good, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                    Text(item, color = c.textPrimary, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

    if (critique.improvements.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.ai_improvements), color = c.guide, style = MaterialTheme.typography.labelLarge)
            critique.improvements.forEach { item ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = c.guide, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                    Text(item, color = c.textPrimary, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

    if (critique.suggestedPrinciples.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.ai_next_principles), color = c.textDim, style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                critique.suggestedPrinciples.forEach { p ->
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(c.guide.copy(alpha = 0.14f))
                            .border(1.dp, c.guide.copy(alpha = 0.4f), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(p, color = c.guide, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }

    Surface(
        color = c.quality.copy(alpha = 0.10f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, c.quality.copy(alpha = 0.32f))
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.ai_studio_tip), color = c.quality, style = MaterialTheme.typography.labelLarge)
            if (critique.studioHint.isNotBlank()) {
                Text(critique.studioHint, color = c.textPrimary, style = MaterialTheme.typography.bodyMedium)
            }
            Button(
                onClick = { onApplyRecipe(critique.recipe) },
                colors = ButtonDefaults.buttonColors(containerColor = c.quality, contentColor = c.onAccent),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_apply_studio_button")
            ) {
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.ai_apply_studio), fontWeight = FontWeight.Bold)
            }
            if (onSaveCritique != null) {
                OutlinedButton(
                    onClick = { onSaveCritique(critique) },
                    enabled = !critiqueSaved,
                    border = BorderStroke(1.dp, (if (critiqueSaved) c.good else c.capture).copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_save_cloud_button")
                ) {
                    Icon(
                        if (critiqueSaved) Icons.Rounded.CheckCircle else Icons.Rounded.CloudUpload,
                        contentDescription = null,
                        tint = if (critiqueSaved) c.good else c.capture,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        stringResource(if (critiqueSaved) R.string.cloud_critique_saved else R.string.cloud_save_critique),
                        color = if (critiqueSaved) c.good else c.capture,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
