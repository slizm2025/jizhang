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
import androidx.compose.runtime.SideEffect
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

// 茶园账本 · 浅色：露水纸底 + 茶叶主色
private val GardenLightColorScheme = lightColorScheme(
    primary = TeaLeaf,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7EDDD),
    onPrimaryContainer = Color(0xFF163824),

    secondary = Celadon,
    onSecondary = Color.White,
    secondaryContainer = MossVein,
    onSecondaryContainer = MossInk,

    tertiary = HoneyAmber,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF8E7C8),
    onTertiaryContainer = Color(0xFF4A3510),

    background = DewPaper,
    onBackground = MossInk,

    surface = Porcelain,
    onSurface = MossInk,
    surfaceVariant = MossVein,
    onSurfaceVariant = QuietSage,
    surfaceTint = TeaLeaf,

    outline = Color(0xFFB7CBBE),
    outlineVariant = Color(0xFFD5E4D9),

    error = ClayCoral,
    errorContainer = Color(0xFFF8DDD8),
    onError = Color.White,
    onErrorContainer = Color(0xFF6B2A22)
)

// 茶园账本 · 深色：林夜底 + 月下新芽
private val GardenDarkColorScheme = darkColorScheme(
    primary = Moonleaf,
    onPrimary = Color(0xFF0C1F14),
    primaryContainer = Color(0xFF1E4A32),
    onPrimaryContainer = Color(0xFFC8EBD3),

    secondary = Color(0xFF7EB8AB),
    onSecondary = Color(0xFF0C1F14),
    secondaryContainer = Understory,
    onSecondaryContainer = DewLabel,

    tertiary = Color(0xFFE8B86A),
    onTertiary = Color(0xFF2A1C08),
    tertiaryContainer = Color(0xFF4A3510),
    onTertiaryContainer = Color(0xFFF8E7C8),

    background = ForestNight,
    onBackground = DewLabel,

    surface = Canopy,
    onSurface = DewLabel,
    surfaceVariant = Understory,
    onSurfaceVariant = QuietMoon,
    surfaceTint = Moonleaf,

    outline = Color(0xFF4A6354),
    outlineVariant = Color(0xFF2E4438),

    error = ClayCoralBright,
    errorContainer = Color(0xFF5A2E28),
    onError = Color.White,
    onErrorContainer = Color(0xFFF8DDD8)
)

// 鹅卵石圆角：比系统默认更柔，贴近手账纸面
val AppleShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

// 标题用衬线（家用账本的纸面感），正文与数字用无衬线保持清爽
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
        letterSpacing = 0.sp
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
        fontSize = 16.sp,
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
    dynamicColor: Boolean = false, // 关闭动态取色，全站统一茶园绿
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) GardenDarkColorScheme else GardenLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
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
