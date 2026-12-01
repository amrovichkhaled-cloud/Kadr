package app.kadr.ui

import android.content.Context
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ====================================================================== هوية الألوان
// كل لون له وظيفة واحدة ثابتة في التطبيق كله. الواجهة نفسها داكنة وهادية،
// واللون بيظهر بس عند التفعيل أو للدلالة على حالة، فمبيشتّتش عن المعاينة.

/** أخضر: «الكادر تمام» / نجاح / مستند مكتشف / تحقق مبدأ التكوين. */
val KadrGood = Color(0xFF55D98C)

/** عنبري هادئ: الموجّه البصري (المبادئ، الشبح، سهم الحركة، «لسه محتاج تعديل»). */
val KadrGuide = Color(0xFFF6B94F)

/** أزرق سماوي: التصوير الخلفي وأدوات الالتقاط (الفلاش، الذاتي، الماكرو، الأنقى، المسح). */
val KadrCapture = Color(0xFF72B4FF)

/** وردي ناعم: السيلفي الأمامي. */
val KadrSelfie = Color(0xFFF58FC4)

/** أحمر: التسجيل (الفيديو) فقط. */
val KadrRec = Color(0xFFFF5D66)

/** بنفسجي: الوضع الاحترافي (Pro) وأدواته (هيستوجرام، زيبرا، النسبة الذهبية). */
val KadrPro = Color(0xFFA891FF)

/** تيل: جودة الصورة (HDR، التحسين، الاستوديو). */
val KadrQuality = Color(0xFF3FD5C4)

// أسماء قديمة محفوظة عشان باقي الملفات تفضل شغّالة بدون أي تغيير في المنطق
val KadrAccent = KadrGuide
val KadrTeal = KadrQuality

// ====================================================================== الأسطح والنصوص
val KadrBg = Color(0xFF080B10)                                   // شاشات كاملة (الاستوديو / الإذن)
val KadrInk = Color(0xFF0A0D12)
val KadrSurface = Color(0xFF131923)                              // لوحات وحوارات
val KadrSurfaceHigh = Color(0xFF1B2330)                          // حقول وعناصر مرفوعة
val KadrGlass = Color(0xFF0A0D12).copy(alpha = 0.55f)            // زجاج فوق المعاينة
val KadrGlassStrong = Color(0xFF10151D).copy(alpha = 0.93f)      // لوحات فوق المعاينة
val KadrHairline = Color.White.copy(alpha = 0.10f)
val KadrTextDim = Color.White.copy(alpha = 0.70f)
val KadrTextFaint = Color.White.copy(alpha = 0.46f)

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
            primary = KadrQuality, onPrimary = Color(0xFF00201C),
            secondary = KadrCapture, onSecondary = Color(0xFF06121F),
            surface = KadrSurface, onSurface = Color.White,
            surfaceVariant = KadrSurfaceHigh, onSurfaceVariant = KadrTextDim,
            background = Color.Black, onBackground = Color.White,
            error = KadrRec
        ),
        typography = remember(family) { kadrTypography(family) },
        shapes = Shapes(
            small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(32.dp)
        ),
        content = content
    )
}
