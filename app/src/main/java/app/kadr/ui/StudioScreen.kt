package app.kadr.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.kadr.R
import app.kadr.imaging.OutFormat
import app.kadr.imaging.Probe
import app.kadr.imaging.ProCore
import app.kadr.imaging.ProEnhancer
import app.kadr.imaging.QualityLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** استوديو: معالجة صورة (آخر لقطة أو من المعرض) أو دمج عدة لقطات، ثم رفع الدقة مع عرض المساحة التقريبية. */
@Composable
fun StudioDialog(lastPhoto: Uri?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var uris by remember { mutableStateOf<List<Uri>>(emptyList()) }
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

    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var status by remember { mutableStateOf<Int?>(null) }
    var before by remember { mutableStateOf<Bitmap?>(null) }
    var after by remember { mutableStateOf<Bitmap?>(null) }
    var showAfter by remember { mutableStateOf(true) }

    val opts = remember(fWb, fDefringe, fHarmony, fClarity, fLift, fRolloff) {
        ProCore.Opts(fWb, fDefringe, fHarmony, fClarity, fLift, fRolloff)
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(6)) { list ->
        if (list.isNotEmpty()) { uris = list; status = null }
    }

    LaunchedEffect(uris) {
        probe = uris.firstOrNull()?.let { u -> withContext(Dispatchers.IO) { ProEnhancer.probe(context, u) } }
    }
    LaunchedEffect(uris, opts) {
        val u = uris.firstOrNull()
        if (u == null) { before = null; after = null; return@LaunchedEffect }
        delay(250)
        if (busy) return@LaunchedEffect
        val r = withContext(Dispatchers.Default) { ProEnhancer.preview(context, u, opts) }
        if (r != null) { before = r.first; after = r.second }
    }

    val plans = remember(probe, fmt) {
        probe?.let { p -> QualityLevel.entries.associateWith { ProEnhancer.plan(p, it, fmt) } }
    }

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF0B1016)) {
            Column(
                Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.studio_title), style = MaterialTheme.typography.titleLarge, color = Color.White)
                    TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.studio_close)) }
                }

                // ---- المصدر ----
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (lastPhoto != null) {
                        OutlinedButton(onClick = { uris = listOf(lastPhoto); status = null }, enabled = !busy) {
                            Text(stringResource(R.string.studio_last))
                        }
                    }
                    Button(
                        onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = KadrAccent, contentColor = Color.Black)
                    ) { Text(stringResource(R.string.studio_upload)) }
                }
                if (uris.isEmpty()) {
                    Text(stringResource(R.string.studio_pick_hint), color = KadrTextDim, style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(stringResource(R.string.studio_selected, uris.size), color = KadrTextDim, style = MaterialTheme.typography.bodySmall)
                    if (uris.size > 1) SwitchLine(R.string.studio_merge, merge) { merge = it }
                }

                // ---- المعاينة قبل/بعد ----
                val shown = if (showAfter) after else before
                if (shown != null) {
                    Box(
                        Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(16.dp)).background(Color.Black)
                            .border(1.dp, KadrHairline, RoundedCornerShape(16.dp))
                            .clickable { showAfter = !showAfter },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(shown.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                        Text(
                            stringResource(if (showAfter) R.string.studio_after else R.string.studio_before),
                            color = Color.White, style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(stringResource(R.string.studio_tap_compare), color = KadrTextDim, style = MaterialTheme.typography.labelSmall)
                }

                // ---- مستويات الدقة + المساحة التقريبية ----
                Text(stringResource(R.string.studio_levels), color = Color.White, style = MaterialTheme.typography.titleMedium)
                QualityLevel.entries.forEach { lv ->
                    val plan = plans?.get(lv)
                    val sel = lv == level
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(if (sel) KadrAccent.copy(alpha = 0.14f) else KadrGlass)
                            .border(1.dp, if (sel) KadrAccent else KadrHairline, RoundedCornerShape(14.dp))
                            .clickable(enabled = !busy) { level = lv }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = sel, onClick = null)
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(stringResource(lv.labelRes), color = Color.White, style = MaterialTheme.typography.bodyMedium)
                            if (plan != null) {
                                val dims = stringResource(R.string.studio_dims, plan.outW, plan.outH)
                                Text(
                                    if (plan.capped) dims + " · " + stringResource(R.string.studio_capped) else dims,
                                    color = KadrTextDim, style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                        if (plan != null) {
                            Text(
                                stringResource(R.string.studio_size, String.format(Locale.US, "%.1f", plan.bytes / 1048576.0)),
                                color = if (sel) KadrAccent else Color.White, style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
                Text(stringResource(R.string.studio_est_note), color = KadrTextDim, style = MaterialTheme.typography.labelSmall)

                // ---- الصيغة ----
                Text(stringResource(R.string.studio_format), color = Color.White, style = MaterialTheme.typography.titleMedium)
                OptionChips(
                    items = OutFormat.entries, selected = fmt,
                    label = { stringResource(it.labelRes) },
                    onSelect = { fmt = it }
                )

                // ---- التحسينات ----
                Text(stringResource(R.string.studio_features), color = Color.White, style = MaterialTheme.typography.titleMedium)
                SwitchLine(R.string.feat_wb, fWb) { fWb = it }
                SwitchLine(R.string.feat_defringe, fDefringe) { fDefringe = it }
                SwitchLine(R.string.feat_harmony, fHarmony) { fHarmony = it }
                SwitchLine(R.string.feat_clarity, fClarity) { fClarity = it }
                SwitchLine(R.string.feat_lift, fLift) { fLift = it }
                SwitchLine(R.string.feat_rolloff, fRolloff) { fRolloff = it }

                // ---- التنفيذ ----
                if (busy) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = KadrAccent)
                    Text(stringResource(R.string.studio_working, (progress * 100).toInt()), color = KadrTextDim)
                }
                status?.let { Text(stringResource(it), color = if (it == R.string.studio_done) KadrGood else Color(0xFFFF8A80)) }
                Button(
                    onClick = {
                        if (uris.isEmpty()) { status = R.string.studio_no_image; return@Button }
                        val picked = uris
                        val lv = level; val f = fmt; val o = opts; val doMerge = merge
                        scope.launch {
                            busy = true; status = null; progress = 0f
                            val ok = withContext(Dispatchers.Default) {
                                runCatching {
                                    val groups = if (doMerge || picked.size == 1) listOf(picked) else picked.map { listOf(it) }
                                    var done = 0
                                    groups.forEachIndexed { gi, g ->
                                        val u = ProEnhancer.run(context, g, lv, f, o) { p -> progress = (gi + p) / groups.size }
                                        if (u != null) done++
                                    }
                                    done
                                }.getOrDefault(0)
                            }
                            busy = false
                            status = if (ok > 0) R.string.studio_done else R.string.studio_failed
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = KadrAccent, contentColor = Color.Black)
                ) { Text(stringResource(R.string.studio_start), style = MaterialTheme.typography.titleSmall) }
            }
        }
    }
}

@Composable
private fun SwitchLine(@StringRes label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(label), Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
