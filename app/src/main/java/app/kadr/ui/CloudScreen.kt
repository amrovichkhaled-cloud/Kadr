package app.kadr.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kadr.KadrViewModel
import app.kadr.R
import app.kadr.cloud.CloudUiState
import app.kadr.cloud.CloudViewModel
import app.kadr.cloud.SavedCritique
import app.kadr.cloud.SavedRecipe
import app.kadr.model.StudioRecipeSuggestion
import com.google.firebase.auth.FirebaseAuth

private enum class CloudTab { CRITIQUES, RECIPES }

@Composable
fun CloudScreen(
    vm: KadrViewModel,
    cloudVm: CloudViewModel,
    onApplyRecipeInStudio: (StudioRecipeSuggestion) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val critiquesState by cloudVm.critiquesState.collectAsStateWithLifecycle()
    val recipesState by cloudVm.recipesState.collectAsStateWithLifecycle()
    val lastError by cloudVm.lastError.collectAsStateWithLifecycle()
    val options by vm.options.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(CloudTab.CRITIQUES) }

    LaunchedEffect(cloudVm) {
        cloudVm.events.collect { msgRes ->
            Toast.makeText(context, msgRes, Toast.LENGTH_SHORT).show()
        }
    }

    val c = KadrThemeTokens.colors
    Scaffold(
        containerColor = c.bg,
        topBar = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.size(48.dp).testTag("cloud_back_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.gallery_back),
                                tint = c.textPrimary
                            )
                        }
                        ToneTitle(stringResource(R.string.cloud_title), c.quality)
                    }

                    GlassPill(
                        icon = Icons.Rounded.CloudDone,
                        label = stringResource(R.string.tool_cloud),
                        active = true,
                        tone = c.quality,
                        alwaysDark = false,
                        onClick = {
                            val name = FirebaseAuth.getInstance().currentUser?.displayName.orEmpty()
                            cloudVm.syncPreferences(name, options, notifyUser = true)
                        },
                        modifier = Modifier.testTag("cloud_sync_button")
                    )
                }

                OptionChips(
                    items = CloudTab.entries,
                    selected = tab,
                    label = {
                        when (it) {
                            CloudTab.CRITIQUES -> stringResource(R.string.cloud_tab_critiques)
                            CloudTab.RECIPES -> stringResource(R.string.cloud_tab_recipes)
                        }
                    },
                    onSelect = { tab = it },
                    tone = c.quality,
                    modifier = Modifier.testTag("cloud_tabs")
                )
            }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        ) {
            lastError?.let { err ->
                Surface(
                    color = c.rec.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, c.rec.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(err, color = c.textPrimary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = cloudVm::clearError) {
                            Text(stringResource(R.string.settings_done), color = c.rec)
                        }
                    }
                }
            }

            when (tab) {
                CloudTab.CRITIQUES -> CritiquesList(
                    state = critiquesState,
                    onApply = onApplyRecipeInStudio,
                    onDelete = cloudVm::deleteCritique
                )
                CloudTab.RECIPES -> RecipesList(
                    state = recipesState,
                    onApply = onApplyRecipeInStudio,
                    onDelete = cloudVm::deleteRecipe
                )
            }
        }
    }
}

@Composable
private fun CritiquesList(
    state: CloudUiState<List<SavedCritique>>,
    onApply: (StudioRecipeSuggestion) -> Unit,
    onDelete: (String) -> Unit
) {
    val c = KadrThemeTokens.colors
    when (state) {
        CloudUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = c.quality)
        }
        is CloudUiState.Error -> CloudErrorCard(state.message)
        is CloudUiState.Success -> {
            if (state.data.isEmpty()) {
                CloudEmptyCard(
                    icon = Icons.Rounded.AutoAwesome,
                    message = stringResource(R.string.cloud_empty_critiques)
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.data, key = { it.id }) { item ->
                        SavedCritiqueCard(
                            item = item,
                            onApply = { onApply(item.toRecipeSuggestion()) },
                            onDelete = { onDelete(item.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecipesList(
    state: CloudUiState<List<SavedRecipe>>,
    onApply: (StudioRecipeSuggestion) -> Unit,
    onDelete: (String) -> Unit
) {
    val c = KadrThemeTokens.colors
    when (state) {
        CloudUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = c.quality)
        }
        is CloudUiState.Error -> CloudErrorCard(state.message)
        is CloudUiState.Success -> {
            if (state.data.isEmpty()) {
                CloudEmptyCard(
                    icon = Icons.Rounded.Tune,
                    message = stringResource(R.string.cloud_empty_recipes)
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.data, key = { it.id }) { item ->
                        SavedRecipeCard(
                            item = item,
                            onApply = { onApply(item.toRecipeSuggestion()) },
                            onDelete = { onDelete(item.id) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedCritiqueCard(
    item: SavedCritique,
    onApply: () -> Unit,
    onDelete: () -> Unit
) {
    val c = KadrThemeTokens.colors
    val scoreColor = when {
        item.overallScore >= 8 -> c.good
        item.overallScore >= 5 -> c.guide
        else -> c.rec
    }
    KadrFeatureCard(
        accent = scoreColor,
        highlighted = false,
        modifier = Modifier.fillMaxWidth().testTag("cloud_critique_${item.id}")
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(scoreColor.copy(alpha = 0.16f))
                            .border(1.dp, scoreColor.copy(alpha = 0.45f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            "${item.overallScore}/10",
                            color = scoreColor,
                            style = KadrMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        )
                    }
                    Text(
                        item.photoTitle,
                        color = c.textDim,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp).testTag("cloud_delete_critique_${item.id}")
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.gallery_delete),
                        tint = c.rec
                    )
                }
            }

            if (item.headline.isNotBlank()) {
                Text(item.headline, color = c.textPrimary, style = MaterialTheme.typography.titleMedium)
            }
            if (item.studioHint.isNotBlank()) {
                Text(item.studioHint, color = c.textDim, style = MaterialTheme.typography.bodySmall)
            }
            if (item.suggestedPrinciples.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item.suggestedPrinciples.forEach { p ->
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(c.guide.copy(alpha = 0.14f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(p, color = c.guide, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            Button(
                onClick = onApply,
                colors = ButtonDefaults.buttonColors(containerColor = c.quality, contentColor = c.onAccent),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.cloud_apply_recipe), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedRecipeCard(
    item: SavedRecipe,
    onApply: () -> Unit,
    onDelete: () -> Unit
) {
    val c = KadrThemeTokens.colors
    val activeLabels = buildList {
        if (item.wb) add(stringResource(R.string.feat_wb))
        if (item.defringe) add(stringResource(R.string.feat_defringe))
        if (item.harmony) add(stringResource(R.string.feat_harmony))
        if (item.clarity) add(stringResource(R.string.feat_clarity))
        if (item.lift) add(stringResource(R.string.feat_lift))
        if (item.rolloff) add(stringResource(R.string.feat_rolloff))
    }

    KadrFeatureCard(
        accent = c.quality,
        highlighted = false,
        modifier = Modifier.fillMaxWidth().testTag("cloud_recipe_${item.id}")
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ToneTitle(item.name, c.quality, Modifier.weight(1f))
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp).testTag("cloud_delete_recipe_${item.id}")
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.gallery_delete),
                        tint = c.rec
                    )
                }
            }

            if (activeLabels.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    activeLabels.forEach { label ->
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(c.quality.copy(alpha = 0.14f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(label, color = c.quality, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            Button(
                onClick = onApply,
                colors = ButtonDefaults.buttonColors(containerColor = c.quality, contentColor = c.onAccent),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.cloud_apply_recipe), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun CloudEmptyCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String
) {
    val c = KadrThemeTokens.colors
    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
        KadrFeatureCard(accent = c.quality, highlighted = true) {
            Column(
                Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(c.quality.copy(alpha = 0.15f))
                        .border(1.dp, c.quality.copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = c.quality, modifier = Modifier.size(28.dp))
                }
                Text(
                    message,
                    color = c.textDim,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun CloudErrorCard(message: String) {
    val c = KadrThemeTokens.colors
    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
        Surface(
            color = c.rec.copy(alpha = 0.12f),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, c.rec.copy(alpha = 0.35f))
        ) {
            Column(
                Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.CloudQueue, contentDescription = null, tint = c.rec, modifier = Modifier.size(36.dp))
                Text(
                    message,
                    color = c.textPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
