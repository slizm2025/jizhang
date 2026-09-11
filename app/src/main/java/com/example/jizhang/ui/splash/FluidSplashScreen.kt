package com.example.jizhang.ui.splash

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.util.Money
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 意识流 · 收支心流启动画境 (Fluid Mindfulness)
 * 1. 摒弃刻板的矩形卡片与传统组件，收支数据直接以「纯光影文本」沉浸式浮于青绿与枫红两片流体之中。
 * 2. 顶部青绿流体代表收入积蓄，点击收入水域可直接开启「记收入」或激起水波；
 * 3. 底部枫红流体代表支出释放，点击支出水域可直接开启「记支出」或激起水波；
 * 4. 底部留有纯净的【踏入茶园】微光胶囊，作为正式进入主页的优雅锚点。
 */
@Composable
fun FluidSplashScreen(
    onEnterApp: () -> Unit,
    onNavigateToAddRecord: ((Int?) -> Unit)? = null,
    viewModel: FluidSplashViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()

    // 交互微提示气泡（点击水面时如涟漪般浮现灵动心语）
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 1. 全屏多层意识流流体 Canvas
        FluidSplashCanvas(
            incomeRatio = uiState.incomeRatio,
            expenseRatio = uiState.expenseRatio,
            modifier = Modifier.fillMaxSize(),
            onWaterClick = { offset ->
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

        // 2. 意识流纯光影层（完全无边框、无矩形阴影，与水面合二为一）
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 顶部：品牌名与意境
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 10.dp)
            ) {
                Text(
                    text = "茶 园 记 账",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = 4.sp,
                    color = Color.White.copy(alpha = 0.96f)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "— ${uiState.yearMonthDisplay} · 盈虚之流 —",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 1.sp,
                    color = Color.White.copy(alpha = 0.80f)
                )
            }

            // 中部上部：【收入流体之源】意识流百分比展示
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .appleClickable(pressedScale = 0.95f) {
                        if (onNavigateToAddRecord != null) {
                            onNavigateToAddRecord(RecordType.INCOME)
                        } else {
                            triggerWaterNotice("🍃 晨露润泽：本月收入占比 ${(uiState.incomeRatio * 100).toInt()}%")
                        }
                    }
                    .padding(vertical = 12.dp)
            ) {
                Text(
                    text = "露 华 初 凝 · 进 账",
                    fontSize = 13.sp,
                    letterSpacing = 2.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "${(uiState.incomeRatio * 100).toInt()}",
                        fontSize = 46.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-1.0).sp,
                        color = Color.White
                    )
                    Text(
                        text = "%",
                        fontSize = 20.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Normal,
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.padding(bottom = 6.dp, start = 2.dp)
                    )
                }
            }

            // 浮动心语提示（在屏幕黄金分割位优雅浮现）
            AnimatedVisibility(
                visible = floatingNotice != null,
                enter = fadeIn(tween(250)) + scaleIn(initialScale = 0.92f),
                exit = fadeOut(tween(300)) + scaleOut(targetScale = 0.92f)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.35f))
                        .padding(horizontal = 18.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = floatingNotice ?: "",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.95f),
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // 中部下部：【支出流体之源】意识流百分比展示
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .appleClickable(pressedScale = 0.95f) {
                        if (onNavigateToAddRecord != null) {
                            onNavigateToAddRecord(RecordType.EXPENSE)
                        } else {
                            triggerWaterNotice("🍵 暖阳茶汤：本月支出占比 ${(uiState.expenseRatio * 100).toInt()}%")
                        }
                    }
                    .padding(vertical = 12.dp)
            ) {
                Text(
                    text = "暖 阳 沏 茶 · 支 付",
                    fontSize = 13.sp,
                    letterSpacing = 2.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "${(uiState.expenseRatio * 100).toInt()}",
                        fontSize = 46.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-1.0).sp,
                        color = Color.White
                    )
                    Text(
                        text = "%",
                        fontSize = 20.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Normal,
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.padding(bottom = 6.dp, start = 2.dp)
                    )
                }
            }

            // 底部：财务箴言与【踏入茶园】纯净微光按键
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = 16.dp)
            ) {
                Text(
                    text = "“${uiState.quote}”",
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.5.sp,
                    color = Color.White.copy(alpha = 0.92f),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(18.dp))

                // 【踏入茶园】微光按键
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.24f))
                        .appleClickable(pressedScale = 0.94f) {
                            onEnterApp()
                        }
                        .padding(horizontal = 30.dp, vertical = 11.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "踏 入 茶 园",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp,
                            color = Color.White
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "进入",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}
