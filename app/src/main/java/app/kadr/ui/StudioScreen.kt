package app.kadr.ui

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kadr.KadrViewModel
import app.kadr.R
import app.kadr.cloud.CloudViewModel
import app.kadr.imaging.OutFormat
import app.kadr.imaging.Probe
import app.kadr.imaging.ProCore
import app.kadr.imaging.ProEnhancer
import app.kadr.imaging.QualityLevel
import app.kadr.model.AppLang
import app.kadr.model.StudioPreset
import app.kadr.model.StudioRecipeSuggestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

/** استوديو الجودة الاحترافي: معالجة محلية 16-bit + مقارنة سحب تفاعلية + قوالب ذكية. */
@Composable
fun StudioScreen(
    vm: KadrViewModel,
    initialUri: Uri?,
    onClose: () -> Unit,
    cloudVm: CloudViewModel? = null,
    onOpenCloud: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lastPhoto by vm.lastPhoto.collectAsStateWithLifecycle()
    val busy by vm.studioBusy.collectAsStateWithLifecycle()
    val progress by vm.studioProgress.collectAsStateWithLifecycle()
    val status by vm.studioStatus.collectAsStateWithLifecycle()
    val aiState by vm.aiState.collectAsStateWithLifecycle()
    val options by vm.options.collectAsStateWithLifecycle()
    val sysLang = LocalConfiguration.current.locales[0]?.language

    val isEnglish = when (options.lang) {
        AppLang.EN -> true
        AppLang.AR -> false
        AppLang.AUTO -> sysLang != "ar"
    }

    var uris by remember { mutableStateOf(initialUri?.let { listOf(it) } ?: emptyList()) }
    var probe by remember { mutableStateOf<Probe?>(null) }
    var level by remember { mutableStateOf(QualityLevel.UHD) }
    var fmt by remember { mutableStateOf(OutFormat.JPEG98) }
    var merge by remember { mutableStateOf(true) }

    var fWb by remember { mutableStateOf(true) }
    var fDefringe by remember { mutableStateOf(true) }
    var fHarmony by remember { mutableStateOf(true) }
    var fClarity by remember { mutableStateOf(true) }
    var fLift by remember { mutableStateOf(true) }
    var fRolloff by remember { mutableStateOf(true) }
    var selectedPreset by remember { mutableStateOf<StudioPreset?>(StudioPreset.BALANCED) }

    var before by remember { mutableStateOf<Bitmap?>(null) }
    var after by remember { mutableStateOf<Bitmap?>(null) }
    var showAiSheet by remember { mutableStateOf(false) }
    var showSaveRecipeDialog by remember { mutableStateOf(false) }
    var recipeName by remember { mutableStateOf("") }
    var critiqueSaved by remember(aiState) { mutableStateOf(false) }

    fun applyRecipe(r: StudioRecipeSuggestion) {
        fWb = r.wb
        fDefringe = r.defringe
        fHarmony = r.harmony
        fClarity = r.clarity
        fLift = r.lift
        fRolloff = r.rolloff
        selectedPreset = null
    }

    LaunchedEffect(Unit) {
        vm.consumePendingRecipe()?.let { recipe ->
            applyRecipe(recipe)
            Toast.makeText(context, R.string.studio_ai_applied, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(cloudVm) {
        cloudVm?.events?.collect { msgRes ->
            Toast.makeText(context, msgRes, Toast.LENGTH_SHORT).show()
        }
    }

    DisposableEffect(Unit) {
        onDispose { vm.clearStudioStatus() }
    }

    val opts = remember(fWb, fDefringe, fHarmony, fClarity, fLift, fRolloff) {
        ProCore.Opts(fWb, fDefringe, fHarmony, fClarity, fLift, fRolloff)
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(6)) { list ->
        if (list.isNotEmpty()) {
            uris = list
            vm.clearStudioStatus()
        }
    }

    LaunchedEffect(uris) {
        probe = uris.firstOrNull()?.let { u -> withContext(Dispatchers.IO) { ProEnhancer.probe(context, u) } }
    }
    LaunchedEffect(uris, opts) {
        val u = uris.firstOrNull()
        if (u == null) {
            before = null
            after = null
            return@LaunchedEffect
        }
        delay(220)
        if (busy) return@LaunchedEffect
        val r = withContext(Dispatchers.Default) { ProEnhancer.preview(context, u, opts) }
        if (r != null) {
            before = r.first
            after = r.second
        }
    }

    val plans = remember(probe, fmt) {
        probe?.let { p -> QualityLevel.entries.associateWith { ProEnhancer.plan(p, it, fmt) } }
    }

    val c = KadrThemeTokens.colors
    Scaffold(
        containerColor = c.bg,
        topBar = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = { if (!busy) onClose() },
                        enabled = !busy,
                        modifier = Modifier.size(48.dp).testTag("studio_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.studio_close),
                            tint = c.textPrimary
                        )
                    }
                    ToneTitle(stringResource(R.string.studio_title), c.quality)
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onOpenCloud != null) {
                        IconButton(
                            onClick = { if (!busy) onOpenCloud() },
                            enabled = !busy,
                            modifier = Modifier.size(48.dp).testTag("studio_cloud_button")
                        ) {
                            Icon(
                                Icons.Rounded.CloudQueue,
                                contentDescription = stringResource(R.string.tool_cloud),
                                tint = c.quality
                            )
                        }
                    }
                    if (uris.isNotEmpty()) {
                        GlassPill(
                            icon = Icons.Rounded.AutoAwesome,
                            label = stringResource(R.string.studio_ai_suggest),
                            active = true,
                            tone = c.quality,
                            alwaysDark = false,
                            onClick = {
                                if (!busy) {
                                    showAiSheet = true
                                    vm.analyzeWithAi(uris.first(), isEnglish)
                                }
                            },
                            modifier = Modifier.testTag("studio_ai_button")
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ---- اختيار المصدر ----
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (lastPhoto != null) {
                    OutlinedButton(
                        onClick = {
                            uris = listOf(lastPhoto!!)
                            vm.clearStudioStatus()
                        },
                        enabled = !busy,
                        border = BorderStroke(1.dp, c.quality.copy(alpha = 0.5f)),
                        modifier = Modifier.testTag("studio_last_photo_button")
                    ) {
                        Text(stringResource(R.string.studio_last), color = c.quality)
                    }
                }
                Button(
                    onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = c.quality, contentColor = c.onAccent),
                    modifier = Modifier.testTag("studio_pick_button")
                ) {
                    Text(stringResource(R.string.studio_upload), fontWeight = FontWeight.Bold)
                }
            }

            if (uris.isEmpty()) {
                KadrFeatureCard(accent = c.quality, highlighted = true) {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(c.quality.copy(alpha = 0.15f))
                                .border(1.dp, c.quality.copy(alpha = 0.4f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.AutoFixHigh,
                                contentDescription = null,
                                tint = c.quality,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Text(
                            stringResource(R.string.studio_empty_title),
                            color = c.textPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            stringResource(R.string.studio_empty_sub),
                            color = c.textDim,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                Text(stringResource(R.string.studio_selected, uris.size), color = c.textDim, style = MaterialTheme.typography.bodySmall)
                if (uris.size > 1) {
                    SwitchLine(R.string.studio_merge, merge) { merge = it }
                }
            }

            // ---- مقارنة السحب التفاعلية قبل/بعد ----
            val b = before
            val a = after
            if (b != null && a != null) {
                SplitBeforeAfterComparison(before = b, after = a)
                Text(stringResource(R.string.studio_tap_compare), color = c.textDim, style = MaterialTheme.typography.labelSmall)
            }

            // ---- قوالب سريعة ----
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.studio_preset_label), color = c.textPrimary, style = MaterialTheme.typography.titleMedium)
                    if (cloudVm != null) {
                        TextButton(
                            onClick = { showSaveRecipeDialog = true },
                            enabled = !busy,
                            modifier = Modifier.testTag("studio_save_recipe_button")
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = c.quality, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(stringResource(R.string.cloud_save_recipe), color = c.quality, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioPreset.entries.forEach { preset ->
                        PillChip(
                            text = stringResource(preset.labelRes),
                            selected = selectedPreset == preset,
                            tone = c.quality,
                            onClick = {
                                selectedPreset = preset
                                fWb = preset.wb
                                fDefringe = preset.defringe
                                fHarmony = preset.harmony
                                fClarity = preset.clarity
                                fLift = preset.lift
                                fRolloff = preset.rolloff
                            },
                            modifier = Modifier.testTag("studio_preset_${preset.name.lowercase()}")
                        )
                    }
                }
            }

            // ---- مستويات الدقة + المساحة التقريبية ----
            Text(stringResource(R.string.studio_levels), color = c.textPrimary, style = MaterialTheme.typography.titleMedium)
            QualityLevel.entries.forEach { lv ->
                val plan = plans?.get(lv)
                val sel = lv == level
                KadrFeatureCard(
                    accent = c.quality,
                    highlighted = sel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(enabled = !busy) { level = lv }
                        .testTag("studio_level_${lv.name.lowercase()}")
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = sel,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(selectedColor = c.quality, unselectedColor = c.textDim)
                        )
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(stringResource(lv.labelRes), color = c.textPrimary, style = MaterialTheme.typography.bodyMedium)
                            if (plan != null) {
                                val dims = stringResource(R.string.studio_dims, plan.outW, plan.outH)
                                Text(
                                    if (plan.capped) "$dims · ${stringResource(R.string.studio_capped)}" else dims,
                                    color = c.textDim,
                                    style = KadrMonoStyle.copy(fontSize = 11.sp)
                                )
                            }
                        }
                        if (plan != null) {
                            Text(
                                stringResource(R.string.studio_size, String.format(Locale.US, "%.1f", plan.bytes / 1048576.0)),
                                color = if (sel) c.quality else c.textPrimary,
                                style = KadrMonoStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
            Text(stringResource(R.string.studio_est_note), color = c.textDim, style = MaterialTheme.typography.labelSmall)

            // ---- الصيغة ----
            Text(stringResource(R.string.studio_format), color = c.textPrimary, style = MaterialTheme.typography.titleMedium)
            OptionChips(
                items = OutFormat.entries,
                selected = fmt,
                label = { stringResource(it.labelRes) },
                onSelect = { fmt = it },
                tone = c.quality
            )

            // ---- التحسينات الفردية ----
            Text(stringResource(R.string.studio_features), color = c.textPrimary, style = MaterialTheme.typography.titleMedium)
            KadrFeatureCard(accent = c.quality, highlighted = false) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SwitchLine(R.string.feat_wb, fWb) { fWb = it; selectedPreset = null }
                    SwitchLine(R.string.feat_defringe, fDefringe) { fDefringe = it; selectedPreset = null }
                    SwitchLine(R.string.feat_harmony, fHarmony) { fHarmony = it; selectedPreset = null }
                    SwitchLine(R.string.feat_clarity, fClarity) { fClarity = it; selectedPreset = null }
                    SwitchLine(R.string.feat_lift, fLift) { fLift = it; selectedPreset = null }
                    SwitchLine(R.string.feat_rolloff, fRolloff) { fRolloff = it; selectedPreset = null }
                }
            }

            // ---- التنفيذ ----
            if (busy) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().clip(CircleShape),
                    color = c.quality,
                    trackColor = c.quality.copy(alpha = 0.2f)
                )
                Text(
                    stringResource(R.string.studio_working, (progress * 100).toInt()),
                    color = c.textDim,
                    style = KadrMonoStyle.copy(fontSize = 13.sp)
                )
            }
            status?.let { st ->
                Text(
                    stringResource(st),
                    color = if (st == R.string.studio_done) c.good else c.rec,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Button(
                onClick = {
                    if (uris.isEmpty()) {
                        Toast.makeText(context, R.string.studio_no_image, Toast.LENGTH_SHORT).show()
                    } else {
                        vm.runStudioProcess(uris, level, fmt, opts, merge)
                    }
                },
                enabled = !busy,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("studio_start_button"),
                colors = ButtonDefaults.buttonColors(containerColor = c.quality, contentColor = c.onAccent)
            ) {
                Text(stringResource(R.string.studio_start), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showSaveRecipeDialog && cloudVm != null) {
        AlertDialog(
            onDismissRequest = { showSaveRecipeDialog = false },
            containerColor = c.surface,
            shape = RoundedCornerShape(24.dp),
            title = { ToneTitle(stringResource(R.string.cloud_save_recipe), c.quality) },
            text = {
                OutlinedTextField(
                    value = recipeName,
                    onValueChange = { recipeName = it.take(60) },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.cloud_recipe_name_hint), color = c.textDim) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = c.textPrimary,
                        unfocusedTextColor = c.textPrimary,
                        focusedBorderColor = c.quality,
                        unfocusedBorderColor = c.hairline
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("studio_recipe_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = recipeName.trim()
                        if (clean.isNotEmpty()) {
                            cloudVm.saveRecipe(clean, opts)
                            recipeName = ""
                            showSaveRecipeDialog = false
                        }
                    },
                    enabled = recipeName.trim().isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = c.quality, contentColor = c.onAccent),
                    modifier = Modifier.testTag("studio_recipe_confirm_button")
                ) {
                    Text(stringResource(R.string.cloud_recipe_save_btn), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveRecipeDialog = false }) {
                    Text(stringResource(R.string.gallery_cancel), color = c.textPrimary)
                }
            }
        )
    }

    if (showAiSheet) {
        AiCoachSheet(
            state = aiState,
            onApplyRecipe = { recipe ->
                applyRecipe(recipe)
                showAiSheet = false
                Toast.makeText(context, R.string.studio_ai_applied, Toast.LENGTH_SHORT).show()
            },
            onRetry = { uris.firstOrNull()?.let { vm.analyzeWithAi(it, isEnglish) } },
            onDismiss = {
                showAiSheet = false
                vm.resetAiState()
            },
            onSaveCritique = if (cloudVm != null) { critique ->
                val title = uris.firstOrNull()?.lastPathSegment ?: "Studio"
                cloudVm.saveCritique(title, critique)
                critiqueSaved = true
            } else null,
            critiqueSaved = critiqueSaved
        )
    }
}

@Composable
private fun SplitBeforeAfterComparison(before: Bitmap, after: Bitmap) {
    val c = KadrThemeTokens.colors
    var split by remember { mutableFloatStateOf(0.5f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current

    // تجميد اتجاه الفاصل هندسياً (يمين/يسار) مع الحفاظ على التسميات المترجمة
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(290.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF05080F))
                .border(1.dp, c.hairline, RoundedCornerShape(22.dp))
                .pointerInput(Unit) {
                    detectTransformGestures { _, panDelta, zoomDelta, _ ->
                        val nextZoom = (zoom * zoomDelta).coerceIn(1f, 4f)
                        zoom = nextZoom
                        pan = if (nextZoom <= 1.05f) Offset.Zero else pan + panDelta
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        split = (split + dragAmount / w).coerceIn(0.05f, 0.95f)
                    }
                }
                .testTag("studio_split_compare")
        ) {
            val widthPx = with(density) { maxWidth.toPx() }
            val splitX = (widthPx * split).roundToInt()

            Image(
                before.asImageBitmap(),
                contentDescription = stringResource(R.string.studio_before),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = pan.x
                        translationY = pan.y
                    }
            )

            Image(
                after.asImageBitmap(),
                contentDescription = stringResource(R.string.studio_after),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        clipRect(left = size.width * split) {
                            this@drawWithContent.drawContent()
                        }
                    }
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = pan.x
                        translationY = pan.y
                    }
            )

            // خط الفاصل الرأسي والمقبض
            Box(
                Modifier
                    .offset { IntOffset(splitX - with(density) { 1.dp.roundToPx() }, 0) }
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(KadrQuality)
            )
            Box(
                Modifier
                    .offset { IntOffset(splitX - with(density) { 18.dp.roundToPx() }, 0) }
                    .align(Alignment.CenterStart)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(KadrQuality)
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Compare, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
            }

            // شارات قبل / بعد
            Text(
                stringResource(R.string.studio_before),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
            Text(
                stringResource(R.string.studio_after),
                color = KadrQuality,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun SwitchLine(@StringRes label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = KadrThemeTokens.colors
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(stringResource(label), Modifier.weight(1f), color = c.textPrimary, style = MaterialTheme.typography.bodyMedium)
        KadrSwitch(checked = checked, onChange = onChange, tone = c.quality)
    }
}
