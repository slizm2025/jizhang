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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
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

// 温润圆角
val AppleShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

// 标题用衬线增添书卷气与精致度，正文与数字用无衬线保持利落清晰
val AppleTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.1).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp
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
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.15.sp
    )
)

@Composable
fun JiZhangTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) GardenDarkColorScheme else GardenLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(view, darkTheme, colorScheme) {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            onDispose { }
        }
    }

    ProvideAppleAccessibility {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = AppleShapes,
            typography = AppleTypography,
            content = content
        )
    }
}
