package com.example.jizhang.ui.splash

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import com.example.jizhang.ui.common.LocalReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private data class RippleParticle(
    val id: Long,
    val x: Float,
    val y: Float,
    val maxRadius: Float,
    var progress: Float = 0f
)

private class InterfaceBubble(
    var xRatio: Float,
    var yOffsetDp: Float,
    val radiusDp: Float,
    val speed: Float,
    val driftPhase: Float,
    val driftAmpDp: Float,
    val goingUp: Boolean,
    var life: Float
)

// =========================================================================
// 柔和清茶 × 浅蜜暖阳配色（素雅、通透、轻盈不暗沉）
// =========================================================================
// 上部水域：晨雾清茶青（Soft Celadon Jade）
private val SoftJadeTop = Color(0xFF549D77)
private val SoftJadeMid = Color(0xFF6FB48E)
private val SoftJadeNear = Color(0xFF8ECAA7)
private val SoftJadeGlow = Color(0xFFD9F4E4)

// 下部水域：浅蜜暖阳茶汤（Soft Warm Honey Tea）
private val SoftHoneyEdge = Color(0xFFF6DB94)
private val SoftHoneyMid = Color(0xFFECC56E)
private val SoftHoneyLow = Color(0xFFE2B459)
private val SoftHoneyBottom = Color(0xFFD7A348)
private val SoftHoneyGlow = Color(0xFFFFF2CC)

// 交界融合光学色（珍珠微光 & 玉青潜流 & 浅蜜潜浪）
private val InterfaceMist = Color(0xFFFDF4D9)
private val SubAmberTop = Color(0xFFF9E4AA)
private val SubAmberBottom = Color(0xFFEAC169)
private val JadeCounterTop = Color(0xFF74BC95)
private val JadeCounterMid = Color(0xFFAED7B8)
private val PearlRimBright = Color(0xFFFFFEF7)
private val PearlRimSoft = Color(0xFFFFF8E3)

private const val WAVE_NODES = 64
private const val WAVE_TENSION = 0.022f
private const val WAVE_DAMPING = 0.968f
private const val WAVE_SPREAD = 0.22f

/**
 * 计算与布局共享的有效支出水位比例（保证两片水域皆留有优雅呼吸空间）。
 */
internal fun computeEffectiveExpenseRatio(incomeRatio: Float, expenseRatio: Float): Float {
    return when {
        incomeRatio == 0f && expenseRatio == 0f -> 0.50f
        else -> 0.33f + 0.34f * expenseRatio.coerceIn(0f, 1f)
    }
}

/**
 * 素雅双流体动力学画布 (Soft Dual-Fluid Interface Field)
 *
 * 1. 【柔和清雅双色场】：晨雾玉青与浅蜜暖阳温柔过渡，去除发白浑浊的光斑与大白核圆球。
 * 2. 【64 节点浅水弹簧波场】：点击或拖拽水面时，波能从触点向左右真实传导、反射并阻尼衰减，
 *    叠加三重非公倍数频率自然缓波，呈现丝绸般的柔和律动。
 * 3. 【三明治双液交界光学】：
 *    - 后层柔焦玉金交融雾带，消除色块硬切；
 *    - 中层下方浅蜜潜浪 + 裁剪叠加的上方玉青折射回流，呈现双液交织的琉璃叠影；
 *    - 前层流动珍珠表面张力丝线（Specular Meniscus Rim），赋予水面清透湿润质感；
 *    - 交界窄带内轻盈生灭的微光灵泡，克制而富于生机。
 */
@Composable
fun FluidSplashCanvas(
    incomeRatio: Float,
    expenseRatio: Float,
    modifier: Modifier = Modifier,
    onWaterClick: ((Offset) -> Unit)? = null
) {
    val isReducedMotion = LocalReducedMotion.current

    // 水位随数据平滑过渡
    val targetExpRatio = computeEffectiveExpenseRatio(incomeRatio, expenseRatio)
    val animatedExpRatio by animateFloatAsState(
        targetValue = targetExpRatio,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 120f
        ),
        label = "WaterLevelSpring"
    )

    // 1D 浅水波弹簧节点状态（预分配数组避免每帧 GC）
    val waveDisp = remember { FloatArray(WAVE_NODES) }
    val waveVel = remember { FloatArray(WAVE_NODES) }
    val waveDelta = remember { FloatArray(WAVE_NODES) }

    // 复用采样点与 Path，零分配渲染
    val mainX = remember { FloatArray(WAVE_NODES) }
    val mainY = remember { FloatArray(WAVE_NODES) }
    val upperCounterY = remember { FloatArray(WAVE_NODES) }
    val lowerSubY = remember { FloatArray(WAVE_NODES) }

    val mainWavePath = remember { Path() }
    val mainLinePath = remember { Path() }
    val lowerSubPath = remember { Path() }
    val lowerSubLinePath = remember { Path() }
    val upperCounterPath = remember { Path() }

    // 交界微光灵泡（仅在波浪交界上下窄带优雅生灭）
    val microBubbles = remember {
        List(14) { i ->
            InterfaceBubble(
                xRatio = 0.08f + Random.nextFloat() * 0.84f,
                yOffsetDp = (Random.nextFloat() - 0.5f) * 44f,
                radiusDp = 1.8f + Random.nextFloat() * 2.6f,
                speed = 0.14f + Random.nextFloat() * 0.20f,
                driftPhase = Random.nextFloat() * (2f * PI.toFloat()),
                driftAmpDp = 5f + Random.nextFloat() * 7f,
                goingUp = i % 2 == 0,
                life = Random.nextFloat()
            )
        }
    }

    // 触控柔和涟漪
    val ripples = remember { mutableStateListOf<RippleParticle>() }

    // 帧时钟（驱动 60~120fps 同步动画与物理步进）
    var frameTickNanos by remember { mutableLongStateOf(0L) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }
    val latestExpRatio by rememberUpdatedState(animatedExpRatio)

    fun injectWaveImpulse(normX: Float, strengthPx: Float, spreadNodes: Int = 7) {
        if (isReducedMotion) return
        val center = (normX.coerceIn(0f, 1f) * (WAVE_NODES - 1)).roundToInt()
        val start = max(0, center - spreadNodes)
        val end = min(WAVE_NODES - 1, center + spreadNodes)
        for (i in start..end) {
            val dist = (i - center).toFloat() / spreadNodes.toFloat()
            val falloff = cos(dist * (PI.toFloat() * 0.5f))
            waveVel[i] += strengthPx * falloff * falloff
        }
    }

    // 与屏幕刷新率同步的物理与时间循环
    LaunchedEffect(isReducedMotion) {
        if (isReducedMotion) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nowNanos ->
                val dtSec = if (lastNanos == 0L) {
                    1f / 60f
                } else {
                    ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0.004f, 0.033f)
                }
                lastNanos = nowNanos
                elapsedSec += dtSec

                // 以 60Hz 为基准做时间比例缩放，保证 60/90/120Hz 物理手感一致
                val stepScale = (dtSec * 60f).coerceIn(0.5f, 1.8f)

                // 1. 弹簧阻尼更新
                for (i in 0 until WAVE_NODES) {
                    val accel = -WAVE_TENSION * waveDisp[i] * stepScale
                    waveVel[i] = (waveVel[i] + accel) * WAVE_DAMPING.pow(stepScale)
                    waveDisp[i] = (waveDisp[i] + waveVel[i] * stepScale).coerceIn(-120f, 120f)
                }
                // 2. 邻域波能传播（2 遍迭代产生柔和丝滑扩散）
                repeat(2) {
                    for (i in 0 until WAVE_NODES) {
                        var d = 0f
                        if (i > 0) d += WAVE_SPREAD * (waveDisp[i - 1] - waveDisp[i])
                        if (i < WAVE_NODES - 1) d += WAVE_SPREAD * (waveDisp[i + 1] - waveDisp[i])
                        waveDelta[i] = d * stepScale
                    }
                    for (i in 0 until WAVE_NODES) {
                        waveVel[i] += waveDelta[i]
                        waveDisp[i] += waveDelta[i] * 0.48f
                    }
                }

                // 3. 交界微泡演进
                for (b in microBubbles) {
                    b.life += dtSec * b.speed * 0.72f
                    if (b.life >= 1f) {
                        b.life = 0f
                        b.xRatio = 0.08f + Random.nextFloat() * 0.84f
                        b.yOffsetDp = if (b.goingUp) {
                            10f + Random.nextFloat() * 18f
                        } else {
                            -(10f + Random.nextFloat() * 18f)
                        }
                    }
                }

                // 4. 触控涟漪演进
                for (i in ripples.lastIndex downTo 0) {
                    val rp = ripples[i]
                    rp.progress += dtSec * 1.15f
                    if (rp.progress >= 1f) {
                        ripples.removeAt(i)
                    }
                }

                frameTickNanos = nowNanos
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(isReducedMotion) {
                detectTapGestures(
                    onTap = { offset ->
                        val waterY = size.height * (1f - latestExpRatio)
                        val normX = if (size.width > 0) offset.x / size.width.toFloat() else 0.5f
                        val impulse = (if (offset.y < waterY) 1f else -1f) * (10f * density)
                        injectWaveImpulse(normX, impulse, spreadNodes = 7)

                        if (!isReducedMotion) {
                            ripples.add(
                                RippleParticle(
                                    id = System.nanoTime(),
                                    x = offset.x,
                                    y = offset.y,
                                    maxRadius = 72f * density
                                )
                            )
                        }
                        onWaterClick?.invoke(offset)
                    }
                )
            }
            .pointerInput(isReducedMotion) {
                detectDragGestures(
                    onDrag = { change, dragAmount ->
                        val normX = if (size.width > 0) change.position.x / size.width.toFloat() else 0.5f
                        val impulse = (dragAmount.y * 0.36f).coerceIn(-9f * density, 9f * density)
                        injectWaveImpulse(normX, impulse, spreadNodes = 6)
                    }
                )
            }
    ) {
        // 读取帧状态触发重绘
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTickNanos

        val width = size.width
        val height = size.height
        if (width <= 0f || height <= 0f) return@Canvas

        val dp = density
        val t = elapsedSec
        val waterY = height * (1f - animatedExpRatio)

        // -----------------------------------------------------------------
        // 1. 上部水域：柔和晨雾清茶底色 + 极轻盈流动光晕
        // -----------------------------------------------------------------
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(SoftJadeTop, SoftJadeMid, SoftJadeNear),
                start = Offset(0f, 0f),
                end = Offset(width * 0.25f, waterY + 60f * dp)
            )
        )

        val upperDriftX = width * (0.5f + 0.16f * sin(t * 0.35f))
        val upperGlowCenter = Offset(upperDriftX, waterY * 0.44f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    SoftJadeGlow.copy(alpha = 0.20f),
                    SoftJadeNear.copy(alpha = 0.06f),
                    Color.Transparent
                ),
                center = upperGlowCenter,
                radius = width * 0.72f
            ),
            radius = width * 0.72f,
            center = upperGlowCenter
        )

        // -----------------------------------------------------------------
        // 计算 64 节点三层有机波形（复合谐波 + 真实弹簧位移）
        // -----------------------------------------------------------------
        val twoPi = (2.0 * PI).toFloat()
        for (i in 0 until WAVE_NODES) {
            val nx = i.toFloat() / (WAVE_NODES - 1).toFloat()
            val x = nx * width
            val phys = waveDisp[i]

            val mainHarmonic =
                sin(nx * twoPi * 1.05f + t * 1.02f) * (10.5f * dp) +
                    sin(nx * twoPi * 1.85f - t * 0.70f + 1.2f) * (4.6f * dp) +
                    cos(nx * twoPi * 2.95f + t * 1.40f) * (1.9f * dp)

            val upperCounterHarmonic =
                sin(nx * twoPi * 0.90f - t * 0.82f + 0.8f) * (12.0f * dp) +
                    cos(nx * twoPi * 1.65f + t * 0.56f) * (4.8f * dp)

            val lowerSubHarmonic =
                sin(nx * twoPi * 1.20f - t * 0.90f + 2.4f) * (11.5f * dp) +
                    sin(nx * twoPi * 2.15f + t * 0.64f) * (4.0f * dp)

            mainX[i] = x
            mainY[i] = waterY + mainHarmonic + phys
            upperCounterY[i] = waterY + upperCounterHarmonic + phys * 0.65f + 5f * dp
            lowerSubY[i] = waterY + lowerSubHarmonic + phys * 0.80f - 2f * dp
        }

        // 构造复用 Path（平滑二次贝塞尔曲线，杜绝折线锯齿）
        buildSmoothWaveAreaPath(mainWavePath, mainX, mainY, width, height)
        buildSmoothWaveLinePath(mainLinePath, mainX, mainY)
        buildSmoothWaveAreaPath(lowerSubPath, mainX, lowerSubY, width, height)
        buildSmoothWaveLinePath(lowerSubLinePath, mainX, lowerSubY)

        // -----------------------------------------------------------------
        // 2. 后层交融晕染雾带（多层羽化模拟高斯柔光，消除色块硬边界）
        // -----------------------------------------------------------------
        drawPath(
            path = mainLinePath,
            color = InterfaceMist.copy(alpha = 0.14f),
            style = Stroke(width = 42f * dp, cap = StrokeCap.Round)
        )
        drawPath(
            path = mainLinePath,
            color = InterfaceMist.copy(alpha = 0.22f),
            style = Stroke(width = 22f * dp, cap = StrokeCap.Round)
        )
        drawPath(
            path = mainLinePath,
            color = SoftHoneyGlow.copy(alpha = 0.24f),
            style = Stroke(width = 10f * dp, cap = StrokeCap.Round)
        )

        // -----------------------------------------------------------------
        // 3. 中层潜浪：下方浅蜜半透明回涌波（柔和漫入青绿水域）
        // -----------------------------------------------------------------
        drawPath(
            path = lowerSubPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    SubAmberTop.copy(alpha = 0.52f),
                    SubAmberBottom.copy(alpha = 0.74f),
                    SoftHoneyLow.copy(alpha = 0.86f)
                ),
                startY = waterY - 26f * dp,
                endY = waterY + 130f * dp
            )
        )

        // -----------------------------------------------------------------
        // 4. 下部主水体：温润浅蜜暖阳茶汤（明亮柔和、过渡顺滑）
        // -----------------------------------------------------------------
        drawPath(
            path = mainWavePath,
            brush = Brush.linearGradient(
                colors = listOf(SoftHoneyEdge, SoftHoneyMid, SoftHoneyLow, SoftHoneyBottom),
                start = Offset(0f, waterY - 14f * dp),
                end = Offset(width * 0.2f, height)
            )
        )

        // -----------------------------------------------------------------
        // 5. 双液交织折射层：裁剪在主水体内部绘制上方玉青的半透明回流波 + 暖阳焦散光
        // -----------------------------------------------------------------
        buildUpperOverlapPath(upperCounterPath, mainX, upperCounterY, width, waterY - 64f * dp, 8f * dp)
        clipPath(mainWavePath) {
            drawPath(
                path = upperCounterPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        JadeCounterTop.copy(alpha = 0.28f),
                        JadeCounterMid.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    startY = waterY - 18f * dp,
                    endY = waterY + 34f * dp
                )
            )

            // 下部水体内部的柔和浅暖光漂移
            val lowerDriftX = width * (0.5f - 0.20f * sin(t * 0.40f + 1.0f))
            val lowerGlowCenter = Offset(lowerDriftX, waterY + 62f * dp)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SoftHoneyGlow.copy(alpha = 0.24f),
                        SoftHoneyEdge.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    center = lowerGlowCenter,
                    radius = width * 0.65f
                ),
                radius = width * 0.65f,
                center = lowerGlowCenter
            )
        }

        // -----------------------------------------------------------------
        // 6. 表面张力流光丝线（Specular Meniscus Rim）
        // -----------------------------------------------------------------
        val shimmerPos = ((t * 0.18f) % 1.4f) - 0.2f
        val s1 = shimmerPos.coerceIn(0.06f, 0.88f)
        val s2 = (s1 + 0.12f).coerceIn(0.18f, 0.96f)
        val rimBrush = Brush.horizontalGradient(
            colorStops = arrayOf(
                0.0f to PearlRimSoft.copy(alpha = 0.24f),
                s1 to PearlRimBright.copy(alpha = 0.88f),
                s2 to PearlRimSoft.copy(alpha = 0.36f),
                1.0f to PearlRimSoft.copy(alpha = 0.20f)
            )
        )

        // 主界面柔光底层
        drawPath(
            path = mainLinePath,
            color = PearlRimSoft.copy(alpha = 0.26f),
            style = Stroke(width = 5.5f * dp, cap = StrokeCap.Round)
        )
        // 丝绸般清晰的 1.4dp 表面张力高光线
        drawPath(
            path = mainLinePath,
            brush = rimBrush,
            style = Stroke(width = 1.4f * dp, cap = StrokeCap.Round)
        )
        // 次级潜浪极细高光边
        drawPath(
            path = lowerSubLinePath,
            color = PearlRimBright.copy(alpha = 0.28f),
            style = Stroke(width = 0.9f * dp, cap = StrokeCap.Round)
        )

        // -----------------------------------------------------------------
        // 7. 交界微光灵泡（克制细腻，仅沿交界线上下轻盈生灭）
        // -----------------------------------------------------------------
        if (!isReducedMotion) {
            drawInterfaceBubbles(microBubbles, mainY, width, t, dp)
        }

        // -----------------------------------------------------------------
        // 8. 触控细腻双环涟漪
        // -----------------------------------------------------------------
        for (ripple in ripples) {
            val p = ripple.progress.coerceIn(0f, 1f)
            val easeOut = 1f - (1f - p).pow(3)
            val alpha = (1f - p).pow(1.6f)
            val center = Offset(ripple.x, ripple.y)

            drawCircle(
                color = PearlRimBright.copy(alpha = alpha * 0.62f),
                radius = ripple.maxRadius * easeOut,
                center = center,
                style = Stroke(width = (1.5f * dp) * (1f - p * 0.55f))
            )

            if (p > 0.12f) {
                val p2 = ((p - 0.12f) / 0.88f).coerceIn(0f, 1f)
                val e2 = 1f - (1f - p2).pow(3)
                drawCircle(
                    color = PearlRimSoft.copy(alpha = (1f - p2) * 0.34f),
                    radius = ripple.maxRadius * 0.62f * e2,
                    center = center,
                    style = Stroke(width = 0.9f * dp)
                )
            }
        }
    }
}

private fun DrawScope.drawInterfaceBubbles(
    bubbles: List<InterfaceBubble>,
    mainY: FloatArray,
    width: Float,
    timeSec: Float,
    dp: Float
) {
    for (b in bubbles) {
        val travel = (if (b.goingUp) -1f else 1f) * b.life * (48f * dp)
        val bx = b.xRatio * width + sin(timeSec * 1.35f + b.driftPhase) * (b.driftAmpDp * dp)
        val idx = ((bx / width) * (WAVE_NODES - 1)).roundToInt().coerceIn(0, WAVE_NODES - 1)
        val by = mainY[idx] + b.yOffsetDp * dp + travel

        val envelope = sin(b.life * PI.toFloat()).coerceIn(0f, 1f)
        val alpha = envelope * 0.48f
        val r = b.radiusDp * dp
        val center = Offset(bx, by)

        drawCircle(
            color = PearlRimBright.copy(alpha = alpha * 0.42f),
            radius = r,
            center = center
        )
        drawCircle(
            color = PearlRimBright.copy(alpha = alpha * 0.92f),
            radius = r,
            center = center,
            style = Stroke(width = 0.75f * dp)
        )
    }
}

private fun buildSmoothWaveLinePath(path: Path, xs: FloatArray, ys: FloatArray) {
    path.reset()
    path.moveTo(xs[0], ys[0])
    for (i in 1 until WAVE_NODES - 1) {
        val midX = (xs[i] + xs[i + 1]) * 0.5f
        val midY = (ys[i] + ys[i + 1]) * 0.5f
        path.quadraticTo(xs[i], ys[i], midX, midY)
    }
    path.lineTo(xs[WAVE_NODES - 1], ys[WAVE_NODES - 1])
}

private fun buildSmoothWaveAreaPath(
    path: Path,
    xs: FloatArray,
    ys: FloatArray,
    width: Float,
    height: Float
) {
    buildSmoothWaveLinePath(path, xs, ys)
    path.lineTo(width, height)
    path.lineTo(0f, height)
    path.close()
}

private fun buildUpperOverlapPath(
    path: Path,
    xs: FloatArray,
    ys: FloatArray,
    width: Float,
    topY: Float,
    dipOffsetPx: Float
) {
    path.reset()
    path.moveTo(0f, topY)
    path.lineTo(width, topY)
    path.lineTo(xs[WAVE_NODES - 1], ys[WAVE_NODES - 1] + dipOffsetPx)
    for (i in WAVE_NODES - 2 downTo 1) {
        val midX = (xs[i] + xs[i - 1]) * 0.5f
        val midY = (ys[i] + ys[i - 1]) * 0.5f + dipOffsetPx
        path.quadraticTo(xs[i], ys[i] + dipOffsetPx, midX, midY)
    }
    path.lineTo(xs[0], ys[0] + dipOffsetPx)
    path.close()
}
