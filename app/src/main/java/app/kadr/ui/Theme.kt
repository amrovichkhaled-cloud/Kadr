package app.kadr.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val KadrGood = Color(0xFF4ADE80)
val KadrAccent = Color(0xFFFFC83D)

@Composable
fun KadrTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(primary = Color(0xFF2DD4BF), onPrimary = Color(0xFF00201C)),
        content = content
    )
}
