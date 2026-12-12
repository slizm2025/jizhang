package com.example.jizhang.ui.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.graphics.Matrix as AndroidMatrix
import android.graphics.SweepGradient as AndroidSweepGradient
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import com.example.jizhang.ui.theme.LocalTeaColors
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.roundToInt

/**
 * 极简分段选择器 (Segmented Control)
 * 克制的底槽 + 瓷白浮标 + 丝滑弹簧位移
 */
@Composable
fun AppleSegmentedControl(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 36.dp
) {
    val isReducedMotion = LocalReducedMotion.current
    val safeIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val segmentCount = items.size.coerceAtLeast(1)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
            .border(
                0.5.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                RoundedCornerShape(12.dp)
            )
            .padding(3.dp)
            .height(height)
    ) {
        val density = LocalDensity.current
        val segmentWidthPx = constraints.maxWidth.toFloat() / segmentCount
        val targetOffset = segmentWidthPx * safeIndex
        val indicatorOffset by animateFloatAsState(
            targetValue = targetOffset,
            animationSpec = if (isReducedMotion) {
                spring(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy)
            } else {
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            },
            label = "segmentIndicator"
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(indicatorOffset.roundToInt(), 0) }
                .width(with(density) { segmentWidthPx.toDp() })
                .fillMaxHeight()
                .padding(horizontal = 1.dp)
                .shadow(0.5.dp, RoundedCornerShape(9.dp), ambientColor = Color.Black.copy(alpha = 0.08f))
                .clip(RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(
                    0.5.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    RoundedCornerShape(9.dp)
                )
        )

        Box(modifier = Modifier.matchParentSize()) {
            items.forEachIndexed { index, title ->
                val isSelected = index == safeIndex
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset { IntOffset((segmentWidthPx * index).roundToInt(), 0) }
                        .width(with(density) { segmentWidthPx.toDp() })
                        .fillMaxHeight()
                        .semantics { this.selected = isSelected }
                        .appleClickable(
                            role = Role.Tab,
                            pressedScale = 0.96f
                        ) {
                            onSelect(index)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * 素雅纸面分组卡片 (Porcelain Hairline Card)
 * 以 0.75dp 细描边与纯净瓷白底替代厚重投影，观感更清雅轻盈
 */
@Composable
fun AppleCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        content = content
    )
}

/**
 * 玉青流光卡片 (TeaFlowAuraCard)
 * 外围绘制 1.75dp 克制慢速旋转的「玉青 × 暖金」扫光描边与柔和微光，
 * 自动适配深浅主题与系统 Reduced Motion（减弱动态效果时降级为静态优雅渐变描边）。
 */
@Composable
fun TeaFlowAuraCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    borderWidth: Dp = 1.75.dp,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    val teaColors = LocalTeaColors.current
    val isReducedMotion = LocalReducedMotion.current
    val angleState: State<Float> = if (isReducedMotion) {
        remember { mutableFloatStateOf(35f) }
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "teaFlowAura")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 7600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "teaFlowAuraAngle"
        )
    }

    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val baseRim = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val sweepColorInts = remember(baseRim, teaColors) {
        intArrayOf(
            baseRim.toArgb(),
            teaColors.auraPrimary.toArgb(),
            teaColors.auraAccent.toArgb(),
            baseRim.toArgb(),
            teaColors.auraTeal.toArgb(),
            teaColors.auraPrimary.toArgb(),
            baseRim.toArgb()
        )
    }
    val shaderMatrix = remember { AndroidMatrix() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = teaColors.auraGlow,
                spotColor = teaColors.auraGlow
            )
            .clip(shape)
            .background(containerColor)
            .drawWithContent {
                drawContent()
                val strokePx = borderWidth.toPx()
                val halfStroke = strokePx / 2f
                val cornerPx = cornerRadius.toPx()
                val cx = size.width / 2f
                val cy = size.height / 2f
                // 仅在绘制阶段读取 angleState.value，避免每帧触发整个卡片与子内容重组
                val shader = AndroidSweepGradient(cx, cy, sweepColorInts, null)
                shaderMatrix.reset()
                shaderMatrix.setRotate(angleState.value, cx, cy)
                shader.setLocalMatrix(shaderMatrix)
                drawRoundRect(
                    brush = ShaderBrush(shader),
                    topLeft = Offset(halfStroke, halfStroke),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(
                        (cornerPx - halfStroke).coerceAtLeast(0f),
                        (cornerPx - halfStroke).coerceAtLeast(0f)
                    ),
                    style = Stroke(width = strokePx)
                )
            }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}

/**
 * 顶栏滚动分离细线：当下方列表滚动离顶时柔和浮现，避免内容直接生硬撞入顶栏。
 */
@Composable
fun TopBarScrollDivider(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val alpha by animateFloatAsState(
        targetValue = if (visible) 0.85f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "topBarScrollDividerAlpha"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = alpha))
    )
}

/**
 * 统一的小节标题栏，提升各页面的节奏与排版一致性
 */
@Composable
fun AppleSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 15.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            letterSpacing = (-0.1).sp
        )
        trailing?.invoke()
    }
}

/**
 * 极细列表分割线
 */
@Composable
fun AppleListDivider(
    startIndent: Dp = 66.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startIndent, end = 16.dp)
            .height(0.5.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f))
    )
}

/**
 * 原生质感下拉菜单 (AppleDropdownMenu)
 */
@Composable
fun AppleDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    maxHeight: Dp = 260.dp,
    minWidth: Dp = 132.dp,
    maxWidth: Dp = 220.dp,
    offset: DpOffset = DpOffset(0.dp, 6.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    if (expanded) {
        val density = LocalDensity.current
        val offsetXPx = with(density) { offset.x.roundToPx() }
        val offsetYPx = with(density) { offset.y.roundToPx() }

        val positionProvider = object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val x = (anchorBounds.left + offsetXPx).coerceIn(
                    16,
                    (windowSize.width - popupContentSize.width - 16).coerceAtLeast(16)
                )
                val y = if (anchorBounds.bottom + offsetYPx + popupContentSize.height <= windowSize.height) {
                    anchorBounds.bottom + offsetYPx
                } else if (anchorBounds.top - offsetYPx - popupContentSize.height >= 0) {
                    anchorBounds.top - offsetYPx - popupContentSize.height
                } else {
                    anchorBounds.bottom + offsetYPx
                }
                return IntOffset(x, y)
            }
        }

        Popup(
            popupPositionProvider = positionProvider,
            onDismissRequest = onDismissRequest,
            properties = PopupProperties(focusable = true)
        ) {
            val scrollState = rememberScrollState()
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                border = BorderStroke(
                    0.75.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
                ),
                modifier = modifier
                    .width(IntrinsicSize.Max)
                    .widthIn(min = minWidth, max = maxWidth)
                    .heightIn(max = maxHeight)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(scrollState)
                        .padding(vertical = 5.dp, horizontal = 5.dp),
                    content = content
                )
            }
        }
    }
}

/**
 * 下拉菜单选项项 (AppleDropdownMenuItem)
 */
@Composable
fun AppleDropdownMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: String? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    isSelected: Boolean = false
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                else Color.Transparent
            )
            .appleClickable(role = Role.DropdownList, pressedScale = 0.96f) {
                onClick()
            }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingContent != null) {
            leadingContent()
            Spacer(modifier = Modifier.width(8.dp))
        } else if (icon != null) {
            Text(text = icon, fontSize = 15.sp)
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (isSelected) {
            Spacer(modifier = Modifier.width(10.dp))
            Icon(
                Icons.Default.Check,
                contentDescription = "已选择",
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}
