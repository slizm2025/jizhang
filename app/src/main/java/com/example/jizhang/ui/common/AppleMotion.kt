package com.example.jizhang.ui.common

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role

/**
 * Apple Design: 减弱动态效果 (Reduced Motion) 适配与系统环境支持
 */
val LocalReducedMotion = compositionLocalOf { false }

private fun readAnimatorDurationScale(context: android.content.Context): Boolean {
    return try {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1.0f
        )
        scale == 0f
    } catch (_: Exception) {
        false
    }
}

@Composable
fun ProvideAppleAccessibility(content: @Composable () -> Unit) {
    val context = LocalContext.current
    var isReducedMotion by remember { mutableStateOf(readAnimatorDurationScale(context)) }

    DisposableEffect(context) {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                isReducedMotion = readAnimatorDurationScale(context)
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer
        )
        isReducedMotion = readAnimatorDurationScale(context)
        onDispose { resolver.unregisterContentObserver(observer) }
    }

    CompositionLocalProvider(
        LocalReducedMotion provides isReducedMotion,
        content = content
    )
}

/**
 * Apple 风格物理弹簧触控反馈。
 *
 * 1. 反馈发生在**按下瞬间**（pointer-down），不等抬手 —— 等 click 才给反馈会显得没反应。
 * 2. 按下不用 snapTo：直接跳变到 0.96 是一次可见的「啪」。Apple 是用一条很快的弹簧
 *    （response ≈ 0.12s）压下去，观感是「被按下」而不是「闪了一下」。
 * 3. 抬手用临界阻尼回弹。点按本身不带动量，加回弹会显得轻浮 —— 回弹只留给
 *    甩动/拖拽释放这类真的有动量的手势。
 * 4. 两个方向都是弹簧，所以连点、按下中途移开再移回都不会跳变。
 * 5. 适配 Reduced Motion（关闭缩放）与 TalkBack。
 */
fun Modifier.applePressAnimation(
    pressedScale: Float = 0.95f,
    interactionSource: MutableInteractionSource
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val isReducedMotion = LocalReducedMotion.current
    val scale = remember { Animatable(1f) }

    LaunchedEffect(isPressed, isReducedMotion) {
        if (isReducedMotion) {
            scale.snapTo(1f)
            return@LaunchedEffect
        }
        if (isPressed) {
            // response ≈ 0.12s → stiffness = (2π / 0.12)² ≈ 2740
            scale.animateTo(
                targetValue = pressedScale,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 2740f
                )
            )
        } else {
            // response ≈ 0.25s → stiffness = (2π / 0.25)² ≈ 632
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 632f
                )
            )
        }
    }

    this.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/**
 * 带有物理弹簧反馈的单一职责可点击 Modifier
 */
fun Modifier.appleClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    role: Role? = null,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }

    this
        .applePressAnimation(
            pressedScale = pressedScale,
            interactionSource = interactionSource
        )
        .clickable(
            interactionSource = interactionSource,
            indication = null, // 由 applePressAnimation 提供高保真触控缩放，避免遮罩冲突
            enabled = enabled,
            role = role,
            onClick = onClick
        )
}

/**
 * 带有物理弹簧反馈的点击 + 长按组合 Modifier，统一流水行与账户行的按压触感
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.appleCombinedClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.985f,
    role: Role? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }

    this
        .applePressAnimation(
            pressedScale = pressedScale,
            interactionSource = interactionSource
        )
        .combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = role,
            onLongClick = onLongClick,
            onClick = onClick
        )
}

/**
 * Apple Design 页面转场规格。
 *
 * 设计依据（WWDC 2018《Designing Fluid Interfaces》）：
 *
 * 1. **用弹簧，不用固定时长的 tween。** 预设时长的曲线无法响应新输入，观感机械。
 *    弹簧从「当前屏幕值」出发，被中途打断/反向时不会跳变，这是「不僵硬」的根本来源。
 *
 * 2. **Apple 用「阻尼比 + 响应时间」两个参数描述弹簧**，而不是质量/劲度/阻尼三元组。
 *    Compose 用 dampingRatio + stiffness，换算关系（mass = 1）：
 *
 *        stiffness = (2π / response)²
 *
 *        response 0.40s → 247      response 0.35s → 322      response 0.30s → 439
 *
 * 3. **默认临界阻尼（dampingRatio = 1.0，无回弹）。** 回弹只在手势本身带了动量时才对
 *    （甩、拖拽释放）。点一下按钮触发的页面跳转没有动量，加回弹会显得轻浮。
 *    模态卡片按 Apple 抽屉规格用 0.8 / 0.3s，略带弹性。
 *
 * 4. **进出必须走同一条路、用同一条曲线。** 从右侧推入就必须向右侧退出，且两个方向
 *    共用同一个弹簧参数 —— 回程要能retrace来路。
 *
 * 5. **不给不透明的整屏页面做交叉淡入淡出。** 两个不透明页面混合会让中间帧发灰发脏。
 *    iOS 的 push 只有位移视差，没有淡入、没有缩放。此处同样只保留纯视差。
 *
 * 6. 完整适配 Reduced Motion（由调用方 AppNav 依 LocalReducedMotion 切换为淡入淡出）。
 */
object ApplePageTransitions {
    // response 0.35s：页面推入/返回。比 iOS 略快一点，适配安卓用户对导航速度的预期。
    private const val StiffnessPage = 322f

    // response 0.30s：模态卡片，Apple 抽屉/Sheet 的官方规格。
    private const val StiffnessSheet = 439f

    // 底层页面的视差位移比例。iOS 约 30%：够读出「它退到后面去了」，又不会离开视野太多。
    private const val Parallax = 0.30f

    /** 页面位移弹簧：临界阻尼无回弹，进出与来回共用同一条曲线。 */
    private val PageSpec = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = StiffnessPage,
        // 必须给 IntOffset 设可见性阈值，否则弹簧会在亚像素级别拖出长尾，
        // 表现为转场「迟迟不结束」。1px 以内即视为到位。
        visibilityThreshold = IntOffset.VisibilityThreshold
    )

    /** 模态卡片位移弹簧：略带弹性，因为它在语义上是被「推上来」的一张实体卡片。 */
    private val SheetEnterSpec = spring<IntOffset>(
        dampingRatio = 0.8f,
        stiffness = StiffnessSheet,
        visibilityThreshold = IntOffset.VisibilityThreshold
    )

    /** 模态卡片退出：临界阻尼。回弹目标在屏幕外，弹过去看不见，反而可能「探回来」一下。 */
    private val SheetExitSpec = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = StiffnessSheet,
        visibilityThreshold = IntOffset.VisibilityThreshold
    )

    // 新页面从右侧整体滑入（设置、统计、预算、搜索等）
    fun pushEnter(): EnterTransition =
        slideInHorizontally(
            initialOffsetX = { fullWidth -> fullWidth },
            animationSpec = PageSpec
        )

    // 底层页面向左做视差退后。无缩放、无淡出：缩放会与位移互相打架，淡出会让中间帧发脏。
    fun pushExit(): ExitTransition =
        slideOutHorizontally(
            targetOffsetX = { fullWidth -> -(fullWidth * Parallax).toInt() },
            animationSpec = PageSpec
        )

    // 返回：顶层页面沿来路向右退出（与 pushEnter 严格互逆，同一条弹簧）
    fun popExit(): ExitTransition =
        slideOutHorizontally(
            targetOffsetX = { fullWidth -> fullWidth },
            animationSpec = PageSpec
        )

    // 返回：底层页面从视差位置滑回原位（与 pushExit 严格互逆）
    fun popEnter(): EnterTransition =
        slideInHorizontally(
            initialOffsetX = { fullWidth -> -(fullWidth * Parallax).toInt() },
            animationSpec = PageSpec
        )

    // 模态页（记一笔 / 编辑）自底部升起
    fun modalEnter(): EnterTransition =
        slideInVertically(
            initialOffsetY = { fullHeight -> fullHeight },
            animationSpec = SheetEnterSpec
        )

    // 模态页沿来路下沉回底部
    fun modalExit(): ExitTransition =
        slideOutVertically(
            targetOffsetY = { fullHeight -> fullHeight },
            animationSpec = SheetExitSpec
        )
}
