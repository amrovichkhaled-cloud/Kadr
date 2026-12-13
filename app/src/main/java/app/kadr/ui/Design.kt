package app.kadr.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * ضغط انسيابي موحّد لكل الأزرار: انكماش نابضي خفيف + نقرة لمسية ناعمة.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.pressable(
    role: Role = Role.Button,
    haptic: Boolean = true,
    pressedScale: Float = 0.93f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) pressedScale else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "press"
    )
    val view = LocalView.current
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .combinedClickable(
            interactionSource = src,
            indication = null,
            role = role,
            onLongClick = onLongClick,
            onClick = {
                if (haptic) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
        )
}

/** سطح زجاجي فوق المعاينة: خلفية داكنة شفافة + حد شعري. */
fun Modifier.glass(shape: Shape = CircleShape, strong: Boolean = false): Modifier =
    this.clip(shape)
        .background(if (strong) KadrGlassStrong else KadrGlass)
        .border(1.dp, KadrHairline, shape)

/** لوح سفلي موحّد (Pro / الشبح / المبادئ / الأدوات). */
@Composable
fun GlassSurface(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier,
        shape = RoundedCornerShape(28.dp),
        color = KadrGlassStrong,
        border = BorderStroke(1.dp, KadrHairline),
        content = content
    )
}

/** عنوان لوح/قسم بنقطة لون الوظيفة (بنفسجي للـ Pro، عنبري للموجّه، تيل للاستوديو…). */
@Composable
fun ToneTitle(text: String, tone: Color, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(tone))
        Text(text, color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false))
        if (trailing != null) trailing()
    }
}

/** مفتاح تشغيل بلون الوظيفة. */
@Composable
fun KadrSwitch(checked: Boolean, onChange: (Boolean) -> Unit, tone: Color = KadrCapture, modifier: Modifier = Modifier) {
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = tone,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White.copy(alpha = 0.78f),
            uncheckedTrackColor = Color.White.copy(alpha = 0.12f),
            uncheckedBorderColor = Color.White.copy(alpha = 0.22f)
        )
    )
}

/** شريط تمرير بلون الوظيفة. */
@Composable
fun KadrSlider(
    value: Float,
    onChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    tone: Color = KadrPro,
    modifier: Modifier = Modifier
) {
    Slider(
        value = value,
        onValueChange = onChange,
        valueRange = range,
        modifier = modifier,
        colors = SliderDefaults.colors(
            thumbColor = tone,
            activeTrackColor = tone,
            inactiveTrackColor = tone.copy(alpha = 0.22f)
        )
    )
}
