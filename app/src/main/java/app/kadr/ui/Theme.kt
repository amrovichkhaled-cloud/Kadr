package app.kadr.ui

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---- هوية الألوان ----
val KadrGood = Color(0xFF4ADE80)        // تحقق / أخضر
val KadrAccent = Color(0xFFFFC83D)      // كهرماني: دليل/تفعيل
val KadrTeal = Color(0xFF2DD4BF)
val KadrInk = Color(0xFF0A0E13)
val KadrGlass = Color(0xFF0A0E13).copy(alpha = 0.50f)         // زجاج فوق المعاينة
val KadrGlassStrong = Color(0xFF0E131A).copy(alpha = 0.90f)   // لوحات
val KadrHairline = Color.White.copy(alpha = 0.12f)
val KadrTextDim = Color.White.copy(alpha = 0.72f)

/**
 * خط التطبيق: لو أضفت ملفات خط في res/font بالأسماء kadr_sans_regular / kadr_sans_medium / kadr_sans_bold
 * (يُنصح بـ IBM Plex Sans Arabic أو Tajawal أو Cairo — كلها OFL) تُستخدم تلقائياً، وإلا يُستخدم خط النظام.
 * ملاحظة: letterSpacing = 0 دائماً — أي تباعد بين الأحرف يكسر اتصال الحروف العربية.
 */
private fun loadFamily(ctx: Context): FontFamily {
    fun id(n: String) = ctx.resources.getIdentifier(n, "font", ctx.packageName)
    val r = id("kadr_sans_regular"); val m = id("kadr_sans_medium"); val b = id("kadr_sans_bold")
    if (r == 0) return FontFamily.SansSerif
    val list = buildList {
        add(Font(r, FontWeight.Normal))
        add(Font(if (m != 0) m else r, FontWeight.Medium))
        add(Font(if (b != 0) b else r, FontWeight.SemiBold))
        add(Font(if (b != 0) b else r, FontWeight.Bold))
    }
    return FontFamily(list)
}

private fun kadrTypography(f: FontFamily): Typography {
    fun t(size: Int, w: FontWeight, lh: Int) = TextStyle(fontFamily = f, fontSize = size.sp, fontWeight = w, lineHeight = lh.sp, letterSpacing = 0.sp)
    return Typography(
        headlineSmall = t(24, FontWeight.Bold, 32),
        titleLarge = t(20, FontWeight.Bold, 28),
        titleMedium = t(17, FontWeight.SemiBold, 24),
        titleSmall = t(15, FontWeight.SemiBold, 22),
        bodyLarge = t(16, FontWeight.Normal, 24),
        bodyMedium = t(14, FontWeight.Normal, 21),
        bodySmall = t(12, FontWeight.Normal, 18),
        labelLarge = t(14, FontWeight.Medium, 20),
        labelMedium = t(12, FontWeight.Medium, 16),
        labelSmall = t(10, FontWeight.Medium, 14)
    )
}

@Composable
fun KadrTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val family = remember { loadFamily(ctx) }
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = KadrTeal, onPrimary = Color(0xFF00201C),
            surface = KadrInk, onSurface = Color.White,
            surfaceVariant = Color(0xFF1B222C), onSurfaceVariant = KadrTextDim,
            background = Color.Black, onBackground = Color.White
        ),
        typography = remember(family) { kadrTypography(family) },
        shapes = Shapes(
            small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(26.dp),
            extraLarge = RoundedCornerShape(30.dp)
        ),
        content = content
    )
}
