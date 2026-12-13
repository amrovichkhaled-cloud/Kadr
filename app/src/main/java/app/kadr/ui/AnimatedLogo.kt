package app.kadr.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.kadr.R

/**
 * هوية Kadr المتحركة في الشريط العلوي: الشعار الاحترافي عالي الدقة بجانب كلمة "Kadr" الموجية.
 */
@Composable
fun AnimatedKadrLogo(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "logoGlow")
    val glow by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logoBorderGlow"
    )

    // الحروف لاتينية، فالاتجاه لازم يكون LTR حتى لو الواجهة كلها RTL.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier.semantics { contentDescription = "Kadr" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_kadr_emblem),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, KadrQuality.copy(alpha = glow), RoundedCornerShape(8.dp))
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                "Kadr".forEachIndexed { index, letter ->
                    AnimatedLogoLetter(letter, delayMillis = index * 180)
                }
            }
        }
    }
}

@Composable
private fun AnimatedLogoLetter(letter: Char, delayMillis: Int) {
    val transition = rememberInfiniteTransition(label = "logoLetter-$letter")
    val wave by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, delayMillis = delayMillis, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logoWave"
    )
    val scale = 0.92f + 0.10f * wave
    val alpha = 0.70f + 0.30f * wave
    Text(
        letter.toString(),
        color = Color.White.copy(alpha = alpha),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationY = -5f * wave
        }
    )
}
