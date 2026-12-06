package com.example.jizhang.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.example.jizhang.ui.common.ProvideAppleAccessibility

// 素雅茶笺 · 浅色：晨雾纸底 + 瓷白卡片 + 深茶主色
private val GardenLightColorScheme = lightColorScheme(
    primary = TeaLeaf,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE1F0E7),
    onPrimaryContainer = Color(0xFF143523),

    secondary = Celadon,
    onSecondary = Color.White,
    secondaryContainer = MossVein,
    onSecondaryContainer = MossInk,

    tertiary = HoneyAmber,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF6EAD4),
    onTertiaryContainer = Color(0xFF4A3310),

    background = DewPaper,
    onBackground = MossInk,

    surface = Porcelain,
    onSurface = MossInk,
    surfaceVariant = MossVein,
    onSurfaceVariant = QuietSage,
    surfaceTint = Color.Transparent,

    outline = Color(0xFFC5D2CA),
    outlineVariant = Color(0xFFE3EAE5),

    error = ClayCoral,
    errorContainer = Color(0xFFF9E4E1),
    onError = Color.White,
    onErrorContainer = Color(0xFF66241E)
)

// 素雅茶笺 · 深色：林夜底 + 月下新芽
private val GardenDarkColorScheme = darkColorScheme(
    primary = Moonleaf,
    onPrimary = Color(0xFF0C1F14),
    primaryContainer = Color(0xFF1D432E),
    onPrimaryContainer = Color(0xFFC8EBD3),

    secondary = Color(0xFF7CB6AA),
    onSecondary = Color(0xFF0C1F14),
    secondaryContainer = Understory,
    onSecondaryContainer = DewLabel,

    tertiary = Color(0xFFE5B567),
    onTertiary = Color(0xFF2A1C08),
    tertiaryContainer = Color(0xFF463313),
    onTertiaryContainer = Color(0xFFF8E7C8),

    background = ForestNight,
    onBackground = DewLabel,

    surface = Canopy,
    onSurface = DewLabel,
    surfaceVariant = Understory,
    onSurfaceVariant = QuietMoon,
    surfaceTint = Color.Transparent,

    outline = Color(0xFF465F51),
    outlineVariant = Color(0xFF26382E),

    error = ClayCoralBright,
    errorContainer = Color(0xFF562A25),
    onError = Color.White,
    onErrorContainer = Color(0xFFF8DDD8)
)

/**
 * 素雅茶笺扩展语义色板（深浅主题自动适配，确保 WCAG AA 对比度与深色柔和质感）
 */
@Immutable
data class TeaExtendedColors(
    val income: Color,
    val expense: Color,
    val warning: Color,
    val exclude: Color,
    val budgetSafe: Color,
    val budgetWarning: Color,
    val budgetOver: Color,
    val iconMint: Color,
    val iconWarm: Color,
    val iconSky: Color,
    val iconCoral: Color,
    val iconLavender: Color,
    val iconCream: Color,
    val auraGlow: Color,
    val auraPrimary: Color,
    val auraAccent: Color,
    val auraTeal: Color,
    val isDark: Boolean
)

val LightTeaExtendedColors = TeaExtendedColors(
    income = TeaLeaf,
    expense = ClayCoral,
    warning = HoneyAmber,
    exclude = QuietSage,
    budgetSafe = TeaLeaf,
    budgetWarning = HoneyAmber,
    budgetOver = ClayCoral,
    iconMint = Color(0xFFECF6F0),
    iconWarm = Color(0xFFFAF3E8),
    iconSky = Color(0xFFEDF5FB),
    iconCoral = Color(0xFFFDF0EE),
    iconLavender = Color(0xFFF3EFF9),
    iconCream = Color(0xFFF7F4EE),
    auraGlow = Color(0x28266A46),
    auraPrimary = Color(0xD934875B),
    auraAccent = Color(0xB8C98A32),
    auraTeal = Color(0x8C3C7A72),
    isDark = false
)

val DarkTeaExtendedColors = TeaExtendedColors(
    income = Moonleaf,
    expense = ClayCoralBright,
    warning = HoneyAmberBright,
    exclude = QuietMoon,
    budgetSafe = Moonleaf,
    budgetWarning = HoneyAmberBright,
    budgetOver = ClayCoralBright,
    iconMint = DarkIconMint,
    iconWarm = DarkIconWarm,
    iconSky = DarkIconSky,
    iconCoral = DarkIconCoral,
    iconLavender = DarkIconLavender,
    iconCream = DarkIconCream,
    auraGlow = Color(0x387CC292),
    auraPrimary = Color(0xEB7CC292),
    auraAccent = Color(0xCCE5B567),
    auraTeal = Color(0xA67CB6AA),
    isDark = true
)

val LocalTeaColors = staticCompositionLocalOf { LightTeaExtendedColors }

/**
 * 将历史浅色图标粉彩底色平滑映射到当前主题（浅色保持原味，深色转为低明度柔底）
 */
@Composable
fun adaptIconTint(lightTint: Color): Color {
    val tea = LocalTeaColors.current
    if (!tea.isDark) return lightTint
    return when (lightTint) {
        Color(0xFFECF6F0), Color(0xFFEAF3EE), Color(0xFFEBF6EE), Color(0xFFE6F3EC) -> tea.iconMint
        Color(0xFFFAF3E8), Color(0xFFFAF3E6) -> tea.iconWarm
        Color(0xFFEDF5FB), Color(0xFFEDF6F5), Color(0xFFEDF4F7) -> tea.iconSky
        Color(0xFFFDF0EE) -> tea.iconCoral
        Color(0xFFF3EFF9), Color(0xFFF3F0FA) -> tea.iconLavender
        Color(0xFFF7F4EE), Color(0xFFF3F6F4) -> tea.iconCream
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
}

// 温润圆角
val AppleShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

// 标题用衬线增添书卷气与精致度，正文与数字用无衬线保持利落清晰（严格收口至规范字阶）
val AppleTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.2).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp
    )
)

@Composable
fun JiZhangTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) GardenDarkColorScheme else GardenLightColorScheme
    val teaColors = if (darkTheme) DarkTeaExtendedColors else LightTeaExtendedColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(view, darkTheme) {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
            onDispose { }
        }
    }

    ProvideAppleAccessibility {
        CompositionLocalProvider(LocalTeaColors provides teaColors) {
            MaterialTheme(
                colorScheme = colorScheme,
                shapes = AppleShapes,
                typography = AppleTypography,
                content = content
            )
        }
    }
}
