package app.kadr.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.kadr.R
import app.kadr.model.CameraCaps
import app.kadr.model.CameraOptions
import app.kadr.model.ProState
import app.kadr.model.WbMode
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * لوحة Pro. كل مجموعة (التعريض / توازن الأبيض / التركيز) تبقى تلقائية حتى تلمس عنصر تحكمها،
 * وزر "تلقائي" يرجّعها. مفتاح "ضبط تلقائي ذكي" يعمل مع التعريض التلقائي فقط.
 */
@Composable
fun ProPanel(
    pro: ProState,
    caps: CameraCaps,
    onChange: ((ProState) -> ProState) -> Unit,
    options: CameraOptions,
    onOptions: ((CameraOptions) -> CameraOptions) -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSurface(modifier) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(R.string.pro_title), color = Color.White, style = MaterialTheme.typography.titleMedium)

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.pro_smart), color = Color.White, modifier = Modifier.weight(1f))
                Switch(checked = pro.smartAuto, onCheckedChange = { v -> onChange { it.copy(smartAuto = v) } })
            }

            // التعريض
            SectionHeader(stringResource(R.string.pro_exposure), !pro.exposureManual) {
                onChange { it.copy(exposureManual = false) }
            }
            if (caps.manualExposure && caps.isoMax > caps.isoMin) {
                LabeledSlider(
                    "ISO ${pro.iso}", pro.iso.toFloat(), caps.isoMin.toFloat()..caps.isoMax.toFloat()
                ) { v -> onChange { it.copy(exposureManual = true, iso = v.roundToInt()) } }
                LabeledSlider(
                    stringResource(R.string.pro_shutter) + ": " + shutterLabel(pro.shutterNs),
                    shutterToFraction(pro.shutterNs, caps), 0f..1f
                ) { v -> onChange { it.copy(exposureManual = true, shutterNs = fractionToShutter(v, caps)) } }
            }

            // توازن الأبيض
            Text(stringResource(R.string.pro_wb), color = Color.White, style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WbMode.entries.filter { it == WbMode.AUTO || it.awb in caps.awbModes }.forEach { m ->
                    PillChip(stringResource(m.labelRes), pro.wb == m && !pro.kelvinManual, { onChange { it.copy(wb = m, kelvinManual = false) } })
                }
            }

            if (caps.manualWb) {
                LabeledSlider(
                    stringResource(R.string.pro_kelvin) + ": ${pro.kelvin}K", pro.kelvin.toFloat(), 2500f..9000f
                ) { v -> onChange { it.copy(kelvinManual = true, kelvin = (v / 100f).roundToInt() * 100) } }
            }

            // التركيز
            SectionHeader(stringResource(R.string.pro_focus), !pro.focusManual) {
                onChange { it.copy(focusManual = false) }
            }
            if (caps.minFocusDiopter > 0f) {
                LabeledSlider(
                    "%.1f".format(pro.focusDiopter), pro.focusDiopter, 0f..caps.minFocusDiopter
                ) { v -> onChange { it.copy(focusManual = true, focusDiopter = v) } }
            }

            // أدوات العرض فوق المعاينة
            Text(stringResource(R.string.pro_display), color = Color.White, style = MaterialTheme.typography.labelLarge)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.pro_histogram), color = Color.White, modifier = Modifier.weight(1f))
                Switch(checked = options.histogram, onCheckedChange = { v -> onOptions { it.copy(histogram = v) } })
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.pro_zebra), color = Color.White, modifier = Modifier.weight(1f))
                Switch(checked = options.zebra, onCheckedChange = { v -> onOptions { it.copy(zebra = v) } })
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.pro_golden), color = Color.White, modifier = Modifier.weight(1f))
                Switch(checked = options.golden, onCheckedChange = { v -> onOptions { it.copy(golden = v) } })
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, autoSelected: Boolean, onAuto: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = Color.White, style = MaterialTheme.typography.labelLarge)
        PillChip(stringResource(R.string.pro_auto), autoSelected, onAuto)
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Text(label, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range
        )
    }
}

private fun fractionToShutter(t: Float, c: CameraCaps): Long =
    (c.shutterMinNs * (c.shutterMaxNs.toDouble() / c.shutterMinNs).pow(t.toDouble())).toLong()

private fun shutterToFraction(ns: Long, c: CameraCaps): Float =
    (ln(ns.toDouble() / c.shutterMinNs) / ln(c.shutterMaxNs.toDouble() / c.shutterMinNs))
        .toFloat().coerceIn(0f, 1f)

private fun shutterLabel(ns: Long): String =
    if (ns >= 500_000_000L) "%.1fs".format(ns / 1e9) else "1/${(1e9 / ns).roundToInt()}"
