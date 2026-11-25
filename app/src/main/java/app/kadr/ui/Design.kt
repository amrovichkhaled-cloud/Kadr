package app.kadr.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * ضغط انسيابي موحّد لكل الأزرار: انكماش نابضي خفيف + نقرة لمسية ناعمة، بدون موجة Material فوق المعاينة.
 * (scale يُقرأ داخل graphicsLayer فلا يعاد التركيب أثناء الضغط)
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
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium), label = "press"
    )
    val view = LocalView.current
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .combinedClickable(
            interactionSource = src, indication = null, role = role,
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

/** لوح سفلي موحّد (Pro / الشبح / المبادئ). */
@Composable
fun GlassSurface(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier,
        shape = RoundedCornerShape(26.dp),
        color = KadrGlassStrong,
        border = androidx.compose.foundation.BorderStroke(1.dp, KadrHairline),
        content = content
    )
}
