package com.example.jizhang.ui.splash

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import com.example.jizhang.ui.theme.ExpenseRed
import com.example.jizhang.ui.theme.IncomeGreen
import kotlin.math.PI
import kotlin.math.sin

/**
 * Apple 风格有机液态双波浪流体 Canvas
 * 1. 顶部为青绿收入流体 (Income Dew Stream)，底部为枫红支出流体 (Expense Tea Stream)
 * 2. 液体界面高度根据 incomeRatio 与 expenseRatio 自适应融合
 * 3. 支持手指滑动波浪物理扰动 (Touch Wave Disturbance) 与连贯正弦流动
 */
@Composable
fun FluidSplashCanvas(
    incomeRatio: Float,
    expenseRatio: Float,
    modifier: Modifier = Modifier,
    onTap: () -> Unit
) {
    // 流体流动基础周期相位 (3.8s 优雅慢呼吸)
    val infiniteTransition = rememberInfiniteTransition(label = "FluidWaveTransition")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "WavePhase"
    )

    // 手指扰动波幅衰减偏移
    var touchWaveOffset by remember { mutableFloatStateOf(0f) }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() }
                )
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        touchWaveOffset = 18f
                    },
                    onDrag = { change, dragAmount ->
                        touchWaveOffset = (touchWaveOffset + dragAmount.y * 0.1f).coerceIn(-30f, 30f)
                    },
                    onDragEnd = {
                        touchWaveOffset = 0f
                    },
                    onDragCancel = {
                        touchWaveOffset = 0f
                    }
                )
            }
    ) {
        val width = size.width
        val height = size.height

        // 界面分界水位（支出从底向上升起，收入从顶向下延展）
        // expenseRatio 越大，支出水面越高（baseY 越小）
        val baseWaterY = height * (1f - expenseRatio.coerceIn(0.15f, 0.85f))

        // 波长与波幅
        val waveAmplitude1 = 24f + touchWaveOffset
        val waveAmplitude2 = 18f - (touchWaveOffset * 0.5f)
        val waveLength = width * 1.15f

        // 1. 绘制底层支出流体 (Expense Fluid Layer 1 - 深层枫红)
        val expensePath1 = Path().apply {
            moveTo(0f, height)
            lineTo(0f, baseWaterY)
            var x = 0f
            while (x <= width) {
                val relativeX = x / waveLength
                val y = baseWaterY + waveAmplitude1 * sin(2f * PI.toFloat() * relativeX + wavePhase)
                lineTo(x, y)
                x += 12f
            }
            lineTo(width, height)
            close()
        }

        drawPath(
            path = expensePath1,
            brush = Brush.verticalGradient(
                colors = listOf(
                    ExpenseRed.copy(alpha = 0.55f),
                    ExpenseRed.copy(alpha = 0.85f)
                ),
                startY = baseWaterY - waveAmplitude1,
                endY = height
            )
        )

        // 2. 绘制支出流体第二层 (Expense Fluid Layer 2 - 浅层高光波浪，反向相位差)
        val expensePath2 = Path().apply {
            moveTo(0f, height)
            lineTo(0f, baseWaterY)
            var x = 0f
            while (x <= width) {
                val relativeX = x / (waveLength * 0.85f)
                val y = baseWaterY + waveAmplitude2 * sin(2f * PI.toFloat() * relativeX - wavePhase * 1.2f + 1.2f)
                lineTo(x, y)
                x += 12f
            }
            lineTo(width, height)
            close()
        }

        drawPath(
            path = expensePath2,
            brush = Brush.verticalGradient(
                colors = listOf(
                    ExpenseRed.copy(alpha = 0.40f),
                    ExpenseRed.copy(alpha = 0.70f)
                ),
                startY = baseWaterY - waveAmplitude2,
                endY = height
            )
        )

        // 3. 绘制顶部收入流体 (Income Fluid Layer - 晨露青绿从顶部覆盖下落)
        val incomePath = Path().apply {
            moveTo(0f, 0f)
            lineTo(0f, baseWaterY)
            var x = 0f
            while (x <= width) {
                val relativeX = x / waveLength
                val y = baseWaterY + waveAmplitude1 * sin(2f * PI.toFloat() * relativeX + wavePhase)
                lineTo(x, y)
                x += 12f
            }
            lineTo(width, 0f)
            close()
        }

        drawPath(
            path = incomePath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    IncomeGreen.copy(alpha = 0.80f),
                    IncomeGreen.copy(alpha = 0.45f)
                ),
                startY = 0f,
                endY = baseWaterY + waveAmplitude1
            )
        )

        // 4. 交汇处毛玻璃高光微光条 (Light Caustic Sheen)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.35f), Color.Transparent),
                center = Offset(width * 0.5f, baseWaterY),
                radius = width * 0.45f
            ),
            radius = width * 0.45f,
            center = Offset(width * 0.5f, baseWaterY)
        )
    }
}
