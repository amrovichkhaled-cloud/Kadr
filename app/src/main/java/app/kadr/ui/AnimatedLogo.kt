package app.kadr.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection

/**
 * لوجو "Kadr" بحروف متحركة في أعلى الشاشة.
 *
 * كل حرف يموج لوحده (تكبير خفيف + ارتفاع خفيف + وضوح)،
 * بإزاحة زمنية بين الحروف، في حركة مستمرة وهادئة.
 * مجرد واجهة عرض فقط: لا يلمس الكاميرا ولا الالتقاط ولا أي منطق آخر،
 * ولا يعترض اللمس، وحجمه نفس حجم نص "Kadr" القديم تقريباً
 * فلا يغيّر تخطيط الشريط العلوي.
 */
@Composable
fun AnimatedKadrLogo(modifier: Modifier = Modifier) {
    // الحروف لاتينية، فالاتجاه لازم يكون LTR حتى لو الواجهة كلها RTL،
    // وإلا ترتيب الحروف في الـ Row بينعكس.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier.semantics { contentDescription = "Kadr" },
            verticalAlignment = Alignment.CenterVertically
        ) {
            "Kadr".forEachIndexed { index, letter ->
                AnimatedLogoLetter(letter, delayMillis = index * 180)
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
            translationY = -6f * wave
        }
    )
}
