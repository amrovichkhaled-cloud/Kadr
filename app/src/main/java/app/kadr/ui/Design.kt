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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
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

/** سطح زجاجي فوق المعاينة الحية: شفافية داكنة تحافظ على وضوح العناصر فوق الصورة. */
fun Modifier.glass(shape: Shape = CircleShape, strong: Boolean = false): Modifier =
    this.clip(shape)
        .background(if (strong) KadrGlassStrong else KadrGlass)
        .border(1.dp, KadrHairline, shape)

/** بطاقة زجاجية متكيفة مع الوضع الليلي والنهاري. */
fun Modifier.adaptiveGlass(shape: Shape = RoundedCornerShape(24.dp), strong: Boolean = false): Modifier = composed {
    val c = KadrThemeTokens.colors
    this
        .shadow(if (c.isDark) 0.dp else 10.dp, shape, ambientColor = c.shadowTint, spotColor = c.shadowTint)
        .clip(shape)
        .background(if (strong) c.glassStrong else c.glass)
        .border(1.dp, c.hairline, shape)
}

/** لوح سفلي موحّد يتكيف تلقائياً مع الوضع النهاري والليلي (Pro / الشبح / المبادئ / الأدوات / الترحيب). */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    alwaysDark: Boolean = false,
    content: @Composable () -> Unit
) {
    val c = KadrThemeTokens.colors
    val shape = RoundedCornerShape(28.dp)
    val bgColor = if (alwaysDark) KadrGlassStrong else c.glassStrong
    val borderColor = if (alwaysDark) KadrHairline else c.hairline
    val elevation = if (!alwaysDark && !c.isDark) 8.dp else 0.dp
    Surface(
        modifier = modifier,
        shape = shape,
        color = bgColor,
        tonalElevation = elevation,
        shadowElevation = elevation,
        border = BorderStroke(1.dp, borderColor),
        content = content
    )
}

/** بطاقة حديثة بحدود ناعمة ولمعة لونية خفيفة في الزاوية (متكيفة نهار/ليل). */
@Composable
fun KadrFeatureCard(
    modifier: Modifier = Modifier,
    accent: Color = KadrThemeTokens.colors.quality,
    highlighted: Boolean = false,
    content: @Composable () -> Unit
) {
    val c = KadrThemeTokens.colors
    val shape = RoundedCornerShape(24.dp)
    val bgBrush = if (highlighted) {
        Brush.linearGradient(listOf(accent.copy(alpha = if (c.isDark) 0.16f else 0.11f), c.surface))
    } else {
        Brush.linearGradient(listOf(c.surface, c.surface))
    }
    val borderColor = if (highlighted) accent.copy(alpha = 0.55f) else c.hairline
    Box(
        modifier
            .shadow(if (c.isDark) 0.dp else 6.dp, shape, ambientColor = c.shadowTint, spotColor = c.shadowTint)
            .clip(shape)
            .background(bgBrush)
            .border(1.dp, borderColor, shape)
    ) {
        content()
    }
}

/** عنوان لوح/قسم بنقطة لون الوظيفة متكيف نهار/ليل. */
@Composable
fun ToneTitle(
    text: String,
    tone: Color,
    modifier: Modifier = Modifier,
    forceLightText: Boolean = false,
    trailing: (@Composable () -> Unit)? = null
) {
    val textColor = if (forceLightText) Color.White else KadrThemeTokens.colors.textPrimary
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(tone))
        Text(
            text,
            color = textColor,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (trailing != null) trailing()
    }
}

/** مفتاح تشغيل بلون الوظيفة متكيف نهار/ليل. */
@Composable
fun KadrSwitch(
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    tone: Color = KadrThemeTokens.colors.capture,
    modifier: Modifier = Modifier
) {
    val c = KadrThemeTokens.colors
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = tone,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = if (c.isDark) Color.White.copy(alpha = 0.78f) else c.textDim,
            uncheckedTrackColor = if (c.isDark) Color.White.copy(alpha = 0.12f) else c.hairline,
            uncheckedBorderColor = if (c.isDark) Color.White.copy(alpha = 0.22f) else c.textFaint.copy(alpha = 0.4f)
        )
    )
}

/** شريط تمرير بلون الوظيفة. */
@Composable
fun KadrSlider(
    value: Float,
    onChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    tone: Color = KadrThemeTokens.colors.pro,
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
