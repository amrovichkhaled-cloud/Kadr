package app.kadr.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kadr.R

// ====================================================================== ألوان طبقة المعاينة الحية (ثابتة التباين فوق الكاميرا)
val KadrGood = Color(0xFF34D399)     // أخضر: الكادر متوازن وجاهز
val KadrGuide = Color(0xFFFBBF49)    // عنبري ذهبي: الموجّه، المبادئ، الشبح
val KadrCapture = Color(0xFF60A5FA)  // أزرق بصري: أدوات الالتقاط والكاميرا
val KadrSelfie = Color(0xFFF472B6)   // وردي بورتريه: السيلفي الأمامي
val KadrRec = Color(0xFFFB5A67)      // مرجاني: تسجيل الفيديو والتنبيهات
val KadrPro = Color(0xFFA78BFA)      // بنفسجي: الوضع الاحترافي اليدوي
val KadrQuality = Color(0xFF2EE6C5)  // فيروزي بصري: هوية كادر، الاستوديو، الذكاء الاصطناعي

val KadrAccent = KadrGuide
val KadrTeal = KadrQuality

// قيم مساعدة لطبقة المعاينة الحية (Viewfinder HUD)
val KadrBg = Color(0xFF060A11)
val KadrInk = Color(0xFF0A101B)
val KadrSurface = Color(0xFF0F1622)
val KadrSurfaceHigh = Color(0xFF182233)
val KadrGlass = Color(0xFF070B12).copy(alpha = 0.64f)
val KadrGlassStrong = Color(0xFF0C1320).copy(alpha = 0.94f)
val KadrHairline = Color.White.copy(alpha = 0.13f)
val KadrTextDim = Color(0xFFCBD5E1).copy(alpha = 0.80f)
val KadrTextFaint = Color(0xFF94A3B8).copy(alpha = 0.56f)

@Immutable
data class KadrPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceTint: Color,
    val glass: Color,
    val glassStrong: Color,
    val hairline: Color,
    val shadowTint: Color,
    val textPrimary: Color,
    val textDim: Color,
    val textFaint: Color,
    val good: Color,
    val guide: Color,
    val capture: Color,
    val selfie: Color,
    val rec: Color,
    val pro: Color,
    val quality: Color,
    val onAccent: Color,
    val hudGlass: Color,
    val hudGlassStrong: Color,
    val hudHairline: Color
)

val NightKadrPalette = KadrPalette(
    isDark = true,
    bg = Color(0xFF060A11),
    surface = Color(0xFF0F1622),
    surfaceHigh = Color(0xFF182233),
    surfaceTint = Color(0xFF1E2B40),
    glass = Color(0xFF0A101B).copy(alpha = 0.72f),
    glassStrong = Color(0xFF0E1522).copy(alpha = 0.94f),
    hairline = Color.White.copy(alpha = 0.12f),
    shadowTint = Color.Black.copy(alpha = 0.45f),
    textPrimary = Color(0xFFF8FAFC),
    textDim = Color(0xFFCBD5E1).copy(alpha = 0.82f),
    textFaint = Color(0xFF94A3B8).copy(alpha = 0.60f),
    good = Color(0xFF34D399),
    guide = Color(0xFFFBBF49),
    capture = Color(0xFF60A5FA),
    selfie = Color(0xFFF472B6),
    rec = Color(0xFFFB5A67),
    pro = Color(0xFFA78BFA),
    quality = Color(0xFF2EE6C5),
    onAccent = Color(0xFF041311),
    hudGlass = Color(0xFF070B12).copy(alpha = 0.64f),
    hudGlassStrong = Color(0xFF0B111B).copy(alpha = 0.92f),
    hudHairline = Color.White.copy(alpha = 0.16f)
)

val DayKadrPalette = KadrPalette(
    isDark = false,
    bg = Color(0xFFF4F6FA),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFE9EEF7),
    surfaceTint = Color(0xFFDDE5F2),
    glass = Color(0xFFFFFFFF).copy(alpha = 0.86f),
    glassStrong = Color(0xFFFFFFFF).copy(alpha = 0.97f),
    hairline = Color(0xFF0F172A).copy(alpha = 0.10f),
    shadowTint = Color(0xFF0F172A).copy(alpha = 0.08f),
    textPrimary = Color(0xFF0B1220),
    textDim = Color(0xFF475569),
    textFaint = Color(0xFF64748B),
    good = Color(0xFF16A34A),
    guide = Color(0xFFD97706),
    capture = Color(0xFF2563EB),
    selfie = Color(0xFFDB2777),
    rec = Color(0xFFDC2626),
    pro = Color(0xFF7C3AED),
    quality = Color(0xFF0D9488),
    onAccent = Color(0xFFFFFFFF),
    hudGlass = Color(0xFF070B12).copy(alpha = 0.64f),
    hudGlassStrong = Color(0xFF0B111B).copy(alpha = 0.92f),
    hudHairline = Color.White.copy(alpha = 0.16f)
)

val LocalKadrPalette = staticCompositionLocalOf { NightKadrPalette }

object KadrThemeTokens {
    val colors: KadrPalette
        @Composable
        get() = LocalKadrPalette.current
}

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
fun KadrTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val target = if (darkTheme) NightKadrPalette else DayKadrPalette
    val animSpec = tween<Color>(durationMillis = 300)

    val bg by animateColorAsState(target.bg, animSpec, label = "t_bg")
    val surface by animateColorAsState(target.surface, animSpec, label = "t_surf")
    val surfaceHigh by animateColorAsState(target.surfaceHigh, animSpec, label = "t_surfHigh")
    val surfaceTint by animateColorAsState(target.surfaceTint, animSpec, label = "t_surfTint")
    val glass by animateColorAsState(target.glass, animSpec, label = "t_glass")
    val glassStrong by animateColorAsState(target.glassStrong, animSpec, label = "t_glassStrong")
    val hairline by animateColorAsState(target.hairline, animSpec, label = "t_hairline")
    val textPrimary by animateColorAsState(target.textPrimary, animSpec, label = "t_textPrimary")
    val textDim by animateColorAsState(target.textDim, animSpec, label = "t_textDim")
    val textFaint by animateColorAsState(target.textFaint, animSpec, label = "t_textFaint")
    val quality by animateColorAsState(target.quality, animSpec, label = "t_quality")
    val guide by animateColorAsState(target.guide, animSpec, label = "t_guide")
    val capture by animateColorAsState(target.capture, animSpec, label = "t_capture")
    val good by animateColorAsState(target.good, animSpec, label = "t_good")
    val pro by animateColorAsState(target.pro, animSpec, label = "t_pro")
    val rec by animateColorAsState(target.rec, animSpec, label = "t_rec")
    val selfie by animateColorAsState(target.selfie, animSpec, label = "t_selfie")

    val animatedPalette = target.copy(
        bg = bg,
        surface = surface,
        surfaceHigh = surfaceHigh,
        surfaceTint = surfaceTint,
        glass = glass,
        glassStrong = glassStrong,
        hairline = hairline,
        textPrimary = textPrimary,
        textDim = textDim,
        textFaint = textFaint,
        good = good,
        guide = guide,
        capture = capture,
        selfie = selfie,
        rec = rec,
        pro = pro,
        quality = quality
    )

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = quality,
            onPrimary = target.onAccent,
            secondary = capture,
            onSecondary = Color(0xFF06121F),
            tertiary = pro,
            onTertiary = Color(0xFF140D2E),
            background = bg,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = surfaceHigh,
            onSurfaceVariant = textDim,
            error = rec
        )
    } else {
        lightColorScheme(
            primary = quality,
            onPrimary = target.onAccent,
            secondary = capture,
            onSecondary = Color.White,
            tertiary = pro,
            onTertiary = Color.White,
            background = bg,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = surfaceHigh,
            onSurfaceVariant = textDim,
            error = rec
        )
    }

    CompositionLocalProvider(LocalKadrPalette provides animatedPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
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
}
