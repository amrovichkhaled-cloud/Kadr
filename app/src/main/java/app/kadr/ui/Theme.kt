package app.kadr.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kadr.R

// ====================================================================== هوية الألوان الدلالية
val KadrGood = Color(0xFF55D98C)     // أخضر: «الكادر تمام» / نجاح / مستند مكتشف / تحقق المبدأ
val KadrGuide = Color(0xFFF6B94F)    // عنبري: الموجّه البصري، المبادئ، الشبح
val KadrCapture = Color(0xFF72B4FF)  // سماوي: التصوير الخلفي وأدوات الالتقاط
val KadrSelfie = Color(0xFFF58FC4)   // وردي: السيلفي الأمامي
val KadrRec = Color(0xFFFF5D66)      // أحمر: التسجيل (الفيديو) فقط
val KadrPro = Color(0xFFA891FF)      // بنفسجي: الوضع الاحترافي (Pro) والهيستوجرام/زيبرا
val KadrQuality = Color(0xFF3FD5C4)  // تيل: الاستوديو، HDR، التحسين، والناقد الذكي

// أسماء متوافقة للمكونات الحالية
val KadrAccent = KadrGuide
val KadrTeal = KadrQuality

// ====================================================================== الأسطح والنصوص
val KadrBg = Color(0xFF080B10)
val KadrInk = Color(0xFF0A0D12)
val KadrSurface = Color(0xFF131923)
val KadrSurfaceHigh = Color(0xFF1B2330)
val KadrGlass = Color(0xFF0A0D12).copy(alpha = 0.58f)
val KadrGlassStrong = Color(0xFF10151D).copy(alpha = 0.94f)
val KadrHairline = Color.White.copy(alpha = 0.11f)
val KadrTextDim = Color.White.copy(alpha = 0.72f)
val KadrTextFaint = Color.White.copy(alpha = 0.46f)

val KadrSansFamily = FontFamily(
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_arabic, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Bold)
)

val KadrMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

/** أسلوب أرقام ثابتة العرض للقراءات الحية (الميل، المؤقت، ISO، الغالق، EV). */
val KadrMonoStyle = TextStyle(
    fontFamily = KadrMonoFamily,
    fontFeatureSettings = "tnum",
    letterSpacing = 0.sp
)

private fun kadrTypography(): Typography {
    fun t(size: Int, w: FontWeight, lh: Int) = TextStyle(
        fontFamily = KadrSansFamily,
        fontSize = size.sp,
        fontWeight = w,
        lineHeight = lh.sp,
        letterSpacing = 0.sp // يحافظ على اتصال الحروف العربية
    )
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
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = KadrQuality, onPrimary = Color(0xFF00201C),
            secondary = KadrCapture, onSecondary = Color(0xFF06121F),
            tertiary = KadrPro, onTertiary = Color(0xFF140D2E),
            background = KadrBg, onBackground = Color.White,
            surface = KadrSurface, onSurface = Color.White,
            surfaceVariant = KadrSurfaceHigh, onSurfaceVariant = KadrTextDim,
            error = KadrRec
        ),
        typography = kadrTypography(),
        shapes = Shapes(
            small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(32.dp)
        ),
        content = content
    )
}
