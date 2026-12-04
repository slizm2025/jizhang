package com.example.jizhang.ui.splash

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.ui.common.appleClickable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 意识流 · 收支心流启动画境 (Fluid Mindfulness)
 *
 * 1. 全屏柔和清茶 × 浅蜜暖阳双流体画境，状态栏与导航栏全透明沉浸；
 * 2. 顶部品牌抬首与底部微透玻璃胶囊锚定上下安全区，留白克制匀称；
 * 3. 收入与支出核心百分比根据实际水位动态居中于各自水域重心，互不遮挡、永不撞线；
 * 4. 轻触水面激起弹簧波纹与独立浮层心语，不推挤主画面排版。
 */
@Composable
fun FluidSplashScreen(
    onEnterApp: () -> Unit,
    onNavigateToAddRecord: ((Int?) -> Unit)? = null,
    viewModel: FluidSplashViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()

    // 沉浸式透明状态栏（浅色图标配柔和茶绿顶色），离开启动画境后自动恢复主题状态栏
    val view = LocalView.current
    val isDarkTheme = isSystemInDarkTheme()
    val restoreStatusBarColor = MaterialTheme.colorScheme.background.toArgb()
    if (!view.isInEditMode) {
        DisposableEffect(view, isDarkTheme, restoreStatusBarColor) {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                window.statusBarColor = Color.Transparent.toArgb()
                window.navigationBarColor = Color.Transparent.toArgb()
                window.isStatusBarContrastEnforced = false
                window.isNavigationBarContrastEnforced = false
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
            }
            onDispose {
                if (window != null) {
                    window.statusBarColor = restoreStatusBarColor
                    WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !isDarkTheme
                }
            }
        }
    }

    // 交互微提示气泡（独立浮层，不占用主列排版空间）
    var floatingNotice by remember { mutableStateOf<String?>(null) }

    fun triggerWaterNotice(text: String) {
        scope.launch {
            floatingNotice = text
            delay(2400)
            if (floatingNotice == text) {
                floatingNotice = null
            }
        }
    }

    // 与画布保持完全同频的水位弹簧，驱动上下数据块动态定位
    val targetExpRatio = computeEffectiveExpenseRatio(uiState.incomeRatio, uiState.expenseRatio)
    val animatedExpRatio by animateFloatAsState(
        targetValue = targetExpRatio,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 120f
        ),
        label = "SplashTextAnchorSpring"
    )

    // 柔焦微影：让柔和清亮的茶绿与浅蜜底色上的纯白文字清透清晰而不生硬
    val jadeTextShadow = remember {
        Shadow(
            color = Color(0x2E1D4B33),
            offset = Offset(0f, 3f),
            blurRadius = 14f
        )
    }
    val honeyTextShadow = remember {
        Shadow(
            color = Color(0x367A5114),
            offset = Offset(0f, 3f),
            blurRadius = 14f
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF6FB48E))
    ) {
        val totalHeight = maxHeight
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

        // 1. 全屏柔和双流体物理 Canvas
        FluidSplashCanvas(
            incomeRatio = uiState.incomeRatio,
            expenseRatio = uiState.expenseRatio,
            modifier = Modifier.fillMaxSize(),
            onWaterClick = {
                val notices = listOf(
                    "💧 水善利万物而不争",
                    "🍃 源头活水，清澈流淌",
                    "🌊 观水知盈虚，静候充盈",
                    "🍵 暖阳茶汤，细水长流",
                    "✨ 每一笔收支，皆是生活的一叶扁舟"
                )
                triggerWaterNotice(notices.random())
            }
        )

        // 2. 顶部极简抬首（固定锚定顶部安全区）
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 14.dp, start = 24.dp, end = 24.dp)
        ) {
            Text(
                text = "茶 园 记 账",
                style = TextStyle(
                    fontSize = 22.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 5.sp,
                    color = Color.White.copy(alpha = 0.96f),
                    shadow = jadeTextShadow
                )
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "— ${uiState.yearMonthDisplay} · 盈虚之流 —",
                style = TextStyle(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 1.4.sp,
                    color = Color.White.copy(alpha = 0.78f),
                    shadow = jadeTextShadow
                )
            )
        }

        // 3. 独立心语微提示浮层（不参与主布局排版，绝不推挤上下文字）
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 74.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = floatingNotice != null,
                enter = fadeIn(tween(240)) + scaleIn(initialScale = 0.94f, animationSpec = tween(240)),
                exit = fadeOut(tween(280)) + scaleOut(targetScale = 0.94f, animationSpec = tween(280))
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF1F4D35).copy(alpha = 0.34f))
                        .border(
                            width = 0.75.dp,
                            color = Color.White.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(50)
                        )
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = floatingNotice ?: "",
                        fontSize = 12.sp,
                        letterSpacing = 0.4.sp,
                        color = Color.White.copy(alpha = 0.96f),
                        fontWeight = FontWeight.Normal
                    )
                }
            }
        }

        // 4. 动态水心锚定计算：保证收入与支出区块始终优雅居于各自水域正中（含 0%/100% 极端比例）
        val waterYDp = totalHeight * (1f - animatedExpRatio)
        val headerSafeBottom = statusBarTop + 82.dp
        val footerSafeTop = totalHeight - navBarBottom - 124.dp
        val blockHalfHeight = 42.dp
        val waveBreathGap = 50.dp

        val rawIncomeCenter = headerSafeBottom + (waterYDp - headerSafeBottom) * 0.50f
        val minIncomeCenter = headerSafeBottom + blockHalfHeight
        val maxIncomeCenter = (waterYDp - waveBreathGap).coerceAtLeast(minIncomeCenter)
        val incomeCenterY = rawIncomeCenter.coerceIn(minIncomeCenter, maxIncomeCenter)

        val rawExpenseCenter = waterYDp + (footerSafeTop - waterYDp) * 0.48f
        val maxExpenseCenter = (footerSafeTop - blockHalfHeight).coerceAtLeast(headerSafeBottom + 120.dp)
        val minExpenseCenter = (waterYDp + waveBreathGap).coerceAtMost(maxExpenseCenter)
        val expenseCenterY = rawExpenseCenter.coerceIn(minExpenseCenter, maxExpenseCenter)

        // 中部上部：【收入流体之源】随上水域重心定位
        WaterMetricBlock(
            label = "露 华 初 凝 · 进 账",
            percent = (uiState.incomeRatio * 100).toInt(),
            dotColor = Color(0xFFD8F7E5).copy(alpha = 0.92f),
            textColor = Color.White,
            subTextColor = Color(0xFFF0FBF4).copy(alpha = 0.88f),
            shadow = jadeTextShadow,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (incomeCenterY - blockHalfHeight).coerceAtLeast(headerSafeBottom))
                .fillMaxWidth()
                .padding(horizontal = 32.dp)
                .appleClickable(pressedScale = 0.96f) {
                    if (onNavigateToAddRecord != null) {
                        onNavigateToAddRecord(RecordType.INCOME)
                    } else {
                        triggerWaterNotice("🍃 晨露润泽：本月收入占比 ${(uiState.incomeRatio * 100).toInt()}%")
                    }
                }
        )

        // 中部下部：【支出流体之源】随下水域重心定位
        WaterMetricBlock(
            label = "暖 阳 沏 茶 · 支 付",
            percent = (uiState.expenseRatio * 100).toInt(),
            dotColor = Color(0xFFFFF4D6).copy(alpha = 0.95f),
            textColor = Color(0xFFFFFEF9),
            subTextColor = Color(0xFFFFFAF0).copy(alpha = 0.92f),
            shadow = honeyTextShadow,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (expenseCenterY - blockHalfHeight).coerceAtLeast(waterYDp + 16.dp))
                .fillMaxWidth()
                .padding(horizontal = 32.dp)
                .appleClickable(pressedScale = 0.96f) {
                    if (onNavigateToAddRecord != null) {
                        onNavigateToAddRecord(RecordType.EXPENSE)
                    } else {
                        triggerWaterNotice("🍵 暖阳茶汤：本月支出占比 ${(uiState.expenseRatio * 100).toInt()}%")
                    }
                }
        )

        // 5. 底部：财务箴言与【踏入茶园】液态微透胶囊（适配底部导航栏安全区）
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 28.dp)
                .padding(bottom = 26.dp)
        ) {
            Text(
                text = "“${uiState.quote}”",
                style = TextStyle(
                    fontSize = 12.5.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 0.9.sp,
                    color = Color(0xFFFFFCF5).copy(alpha = 0.90f),
                    textAlign = TextAlign.Center,
                    shadow = honeyTextShadow
                )
            )

            Spacer(modifier = Modifier.height(18.dp))

            // 【踏入茶园】轻盈高光玻璃胶囊
            val pillShape = RoundedCornerShape(50)
            Box(
                modifier = Modifier
                    .clip(pillShape)
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.32f),
                                Color.White.copy(alpha = 0.20f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.68f),
                                Color.White.copy(alpha = 0.24f)
                            )
                        ),
                        shape = pillShape
                    )
                    .appleClickable(pressedScale = 0.95f) {
                        onEnterApp()
                    }
                    .padding(horizontal = 34.dp, vertical = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "踏 入 茶 园",
                        style = TextStyle(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 2.8.sp,
                            color = Color.White,
                            shadow = honeyTextShadow
                        )
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "进入",
                        tint = Color.White.copy(alpha = 0.95f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun WaterMetricBlock(
    label: String,
    percent: Int,
    dotColor: Color,
    textColor: Color,
    subTextColor: Color,
    shadow: Shadow,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = TextStyle(
                    fontSize = 12.sp,
                    letterSpacing = 2.2.sp,
                    fontWeight = FontWeight.Normal,
                    color = subTextColor,
                    shadow = shadow
                )
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = "$percent",
                style = TextStyle(
                    fontSize = 52.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Light,
                    letterSpacing = (-1.2).sp,
                    lineHeight = 54.sp,
                    color = textColor,
                    shadow = shadow
                )
            )
            Text(
                text = "%",
                style = TextStyle(
                    fontSize = 20.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Light,
                    color = subTextColor,
                    shadow = shadow
                ),
                modifier = Modifier.padding(bottom = 8.dp, start = 3.dp)
            )
        }
    }
}
