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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.example.jizhang.ui.theme.IncomeGreen
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

data class RippleParticle(
    val id: Long,
    val x: Float,
    val y: Float,
    val color: Color,
    val maxRadius: Float = 180f,
    var progress: Float = 0f
)

data class LiquidBlob(
    val id: Long,
    var xRatio: Float,
    var yRatio: Float,
    val radius: Float,
    val speedX: Float,
    val speedY: Float,
    val isUpperIncome: Boolean,
    val alpha: Float
)

// 浅黄暖茶流体色（Warm Honey Tea / Amber）
private val FluidYellowLight = Color(0xFFF0CB65)
private val FluidYellowDeep = Color(0xFFDE9F35)
private val FluidGreenLight = Color(0xFF48A868)

/**
 * 意识流全屏生动液态动力学场 (Dynamic Liquid Field)
 * 1. 【全屏涌动对流】：顶部青绿流体、底部浅黄流体内部均带有纵横交错的多重流线波浪、漂浮光斑与向上升腾的微光气泡。
 * 2. 【多层游动光斑】：18 个高显度半透明液态能量气泡在水体内自主游动，具有真实的有机浮力与碰撞边界感。
 * 3. 【多层纵深波浪流】：顶部具有悬垂水帘波浪、底部具有多层翻涌流线，交界处呈有机高光液化。
 */
@Composable
fun FluidSplashCanvas(
    incomeRatio: Float,
    expenseRatio: Float,
    modifier: Modifier = Modifier,
    onWaterClick: ((Offset) -> Unit)? = null
) {
    val infiniteTransition = rememberInfiniteTransition(label = "LiquidFieldTransition")

    // 主波浪流动相位
    val wavePhase1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "WavePhase1"
    )

    // 次级对流与内部水流涡旋相位
    val wavePhase2 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "WavePhase2"
    )

    // 内部能量脉动 (呼吸缩放)
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "Pulse"
    )

    // 手指扰动偏移
    var touchWaveOffset by remember { mutableFloatStateOf(0f) }

    // 触控涟漪
    val ripples = remember { mutableStateListOf<RippleParticle>() }

    // 内部流体能量光团（游走的有机水滴与光泡）
    val liquidBlobs = remember {
        mutableStateListOf<LiquidBlob>().apply {
            repeat(18) { i ->
                val isUpper = i < 9
                add(
                    LiquidBlob(
                        id = i.toLong(),
                        xRatio = 0.1f + (i % 5) * 0.2f + Random.nextFloat() * 0.06f,
                        yRatio = if (isUpper) 0.08f + ((i % 4) * 0.08f) else 0.62f + (((i - 9) % 4) * 0.08f),
                        radius = Random.nextFloat() * 45f + 35f,
                        speedX = Random.nextFloat() * 1.5f + 0.8f,
                        speedY = Random.nextFloat() * 1.8f + 1.0f,
                        isUpperIncome = isUpper,
                        alpha = Random.nextFloat() * 0.28f + 0.18f
                    )
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            // 涟漪物理演进
            val iterator = ripples.iterator()
            while (iterator.hasNext()) {
                val ripple = iterator.next()
                ripple.progress += 0.035f
                if (ripple.progress >= 1f) {
                    iterator.remove()
                }
            }
            delay(16)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { offset ->
                        val isUpper = offset.y < size.height * 0.5f
                        val rippleColor = if (isUpper) FluidGreenLight else FluidYellowLight
                        ripples.add(
                            RippleParticle(
                                id = System.currentTimeMillis(),
                                x = offset.x,
                                y = offset.y,
                                color = rippleColor
                            )
                        )
                        touchWaveOffset = 30f
                        onWaterClick?.invoke(offset)
                    }
                )
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { touchWaveOffset = 28f },
                    onDrag = { _, dragAmount ->
                        touchWaveOffset = (touchWaveOffset + dragAmount.y * 0.18f).coerceIn(-45f, 45f)
                    },
                    onDragEnd = { touchWaveOffset = 0f },
                    onDragCancel = { touchWaveOffset = 0f }
                )
            }
    ) {
        val width = size.width
        val height = size.height

        val effectiveExpRatio = when {
            incomeRatio == 0f && expenseRatio == 0f -> 0.5f
            else -> expenseRatio.coerceIn(0.08f, 0.92f)
        }
        val targetWaterY = height * (1f - effectiveExpRatio)

        // 1. 【顶部青绿流体全域动态底色】：随着时间有柔和的明暗光律流动
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    IncomeGreen.copy(alpha = 0.92f),
                    FluidGreenLight.copy(alpha = 0.65f),
                    Color.Transparent
                ),
                startY = 0f,
                endY = targetWaterY + 140f
            )
        )

        // 2. 【顶部青绿水帘波浪（上方也在生动起伏流动）】：
        val topWavePath = Path().apply {
            moveTo(0f, 0f)
            val topWaveY = targetWaterY * 0.45f
            lineTo(0f, topWaveY)
            var x = 0f
            while (x <= width) {
                val rel = x / (width * 0.8f)
                val y = topWaveY + 18f * sin(2f * PI.toFloat() * rel + wavePhase1 * 1.2f)
                lineTo(x, y)
                x += 12f
            }
            lineTo(width, 0f)
            close()
        }
        drawPath(
            path = topWavePath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    IncomeGreen.copy(alpha = 0.45f),
                    FluidGreenLight.copy(alpha = 0.15f)
                ),
                startY = 0f,
                endY = targetWaterY * 0.45f + 25f
            )
        )

        // 3. 【底部暖阳浅黄流体全域底色】
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    FluidYellowLight.copy(alpha = 0.60f),
                    FluidYellowDeep.copy(alpha = 0.92f)
                ),
                startY = targetWaterY - 140f,
                endY = height
            )
        )

        // 4. 【底部浅黄深层上升波浪（下方也在生动翻涌）】：
        val bottomWavePath = Path().apply {
            moveTo(0f, height)
            val bottomWaveY = targetWaterY + (height - targetWaterY) * 0.55f
            lineTo(0f, bottomWaveY)
            var x = 0f
            while (x <= width) {
                val rel = x / (width * 0.85f)
                val y = bottomWaveY + 22f * sin(2f * PI.toFloat() * rel - wavePhase2 * 1.1f)
                lineTo(x, y)
                x += 12f
            }
            lineTo(width, height)
            close()
        }
        drawPath(
            path = bottomWavePath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    FluidYellowLight.copy(alpha = 0.35f),
                    FluidYellowDeep.copy(alpha = 0.65f)
                ),
                startY = targetWaterY + (height - targetWaterY) * 0.55f - 25f,
                endY = height
            )
        )

        // 5. 【全屏游走的流体微粒与发光融球（Liquid Blobs）】：
        liquidBlobs.forEach { blob ->
            // 水流内漂浮轨迹（X横向摇曳，Y纵向缓移）
            val moveX = sin(wavePhase1 * blob.speedX) * 45f
            val moveY = cos(wavePhase2 * blob.speedY) * 35f
            val currentCenter = Offset(
                x = (blob.xRatio * width + moveX).coerceIn(40f, width - 40f),
                y = (blob.yRatio * height + moveY).coerceIn(40f, height - 40f)
            )
            val blobColor = if (blob.isUpperIncome) FluidGreenLight else FluidYellowLight
            val dynamicRadius = blob.radius * pulse

            // 绘制柔和的发光液态光团
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        blobColor.copy(alpha = blob.alpha * pulse * 1.2f),
                        blobColor.copy(alpha = blob.alpha * 0.4f),
                        Color.Transparent
                    ),
                    center = currentCenter,
                    radius = dynamicRadius * 1.8f
                ),
                radius = dynamicRadius * 1.8f,
                center = currentCenter
            )

            // 光团内部高亮微核
            drawCircle(
                color = Color.White.copy(alpha = blob.alpha * 0.7f),
                radius = dynamicRadius * 0.3f,
                center = currentCenter
            )
        }

        // 6. 【中央交汇处深层有机波浪 1】：主交界面
        val waveAmplitude1 = 32f + touchWaveOffset
        val waveLength1 = width * 0.95f
        val path1 = Path().apply {
            moveTo(0f, height)
            lineTo(0f, targetWaterY)
            var x = 0f
            while (x <= width) {
                val rel = x / waveLength1
                val y = targetWaterY + waveAmplitude1 * sin(2f * PI.toFloat() * rel + wavePhase1) +
                    12f * cos(4f * PI.toFloat() * rel - wavePhase2)
                lineTo(x, y)
                x += 10f
            }
            lineTo(width, height)
            close()
        }

        drawPath(
            path = path1,
            brush = Brush.verticalGradient(
                colors = listOf(
                    FluidYellowLight.copy(alpha = 0.75f),
                    FluidYellowDeep.copy(alpha = 0.95f)
                ),
                startY = targetWaterY - waveAmplitude1,
                endY = height
            )
        )

        // 7. 【中央交汇处反向折射波浪 2】：透光高光交织
        val waveAmplitude2 = 24f - (touchWaveOffset * 0.4f)
        val waveLength2 = width * 1.25f
        val path2 = Path().apply {
            moveTo(0f, height)
            lineTo(0f, targetWaterY)
            var x = 0f
            while (x <= width) {
                val rel = x / waveLength2
                val y = targetWaterY + waveAmplitude2 * sin(2f * PI.toFloat() * rel - wavePhase2 * 1.4f + 1.0f)
                lineTo(x, y)
                x += 10f
            }
            lineTo(width, height)
            close()
        }

        drawPath(
            path = path2,
            brush = Brush.verticalGradient(
                colors = listOf(
                    FluidYellowLight.copy(alpha = 0.45f),
                    FluidYellowDeep.copy(alpha = 0.80f)
                ),
                startY = targetWaterY - waveAmplitude2,
                endY = height
            )
        )

        // 8. 【两大核心源泉高能光晕（呼吸脉动）】：
        val upperCoreCenter = Offset(width * 0.5f, targetWaterY * 0.45f)
        val lowerCoreCenter = Offset(width * 0.5f, targetWaterY + (height - targetWaterY) * 0.55f)

        // 上部青绿核心
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.40f * pulse),
                    FluidGreenLight.copy(alpha = 0.35f),
                    Color.Transparent
                ),
                center = upperCoreCenter,
                radius = width * 0.60f * pulse
            ),
            radius = width * 0.60f * pulse,
            center = upperCoreCenter
        )

        // 下部浅黄核心
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.35f * pulse),
                    FluidYellowLight.copy(alpha = 0.35f),
                    Color.Transparent
                ),
                center = lowerCoreCenter,
                radius = width * 0.60f * pulse
            ),
            radius = width * 0.60f * pulse,
            center = lowerCoreCenter
        )

        // 9. 【触控扩散水波涟漪】：
        ripples.forEach { ripple ->
            val curRadius = ripple.maxRadius * ripple.progress
            val alpha = (1f - ripple.progress).coerceIn(0f, 1f)
            drawCircle(
                color = Color.White.copy(alpha = alpha * 0.85f),
                radius = curRadius,
                center = Offset(ripple.x, ripple.y),
                style = Stroke(width = 3.5f * (1f - ripple.progress * 0.5f))
            )
            drawCircle(
                color = ripple.color.copy(alpha = alpha * 0.65f),
                radius = curRadius * 0.65f,
                center = Offset(ripple.x, ripple.y),
                style = Stroke(width = 2.2f)
            )
        }
    }
}
