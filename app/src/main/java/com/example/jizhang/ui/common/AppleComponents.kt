package com.example.jizhang.ui.common

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlin.math.roundToInt

/**
 * Apple Design 标准分段选择器 (Segmented Control)
 * 1. 语义化角色识别与状态暴露 (selected = true/false)
 * 2. 经典 iOS 胶囊式轻量背景与选中浮层阴影
 * 3. 指示器使用弹簧位移动画
 */
@Composable
fun AppleSegmentedControl(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 34.dp
) {
    val isReducedMotion = LocalReducedMotion.current
    val safeIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val segmentCount = items.size.coerceAtLeast(1)

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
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
                .shadow(1.dp, RoundedCornerShape(9.dp))
                .clip(RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.surface)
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
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Apple Design 标准卡片式分组列表 (Inset Grouped Card)
 */
@Composable
fun AppleCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
        content = content
    )
}

/**
 * Apple Design 标准列表分割线 (带经典图标宽度自适应缩进)
 */
@Composable
fun AppleListDivider(
    startIndent: Dp = 66.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(0.5.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
    )
}

/**
 * Apple Design 原生质感下拉菜单 (AppleDropdownMenu)
 * 1. 采用 iOS 风格的高级卡片、圆角、精致边框与平滑阴影
 * 2. 紧贴触发器下方展示，不溢出全屏，支持上下平滑滑动
 * 3. 完美融入「茶园纸面」全站统一设计语言
 */
@Composable
fun AppleDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    maxHeight: Dp = 240.dp,
    minWidth: Dp = 120.dp,
    maxWidth: Dp = 200.dp,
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
                // 保证弹窗顶端从触发器(anchorBounds)的底端 (bottom) 加上微小间隙 (offsetY) 开始
                val x = (anchorBounds.left + offsetXPx).coerceIn(
                    16,
                    (windowSize.width - popupContentSize.width - 16).coerceAtLeast(16)
                )
                // 若下方放得下则放下方，放不下则自动弹到触发器上方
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
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                border = androidx.compose.foundation.BorderStroke(
                    0.5.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                ),
                modifier = modifier
                    .width(IntrinsicSize.Max)
                    .widthIn(min = minWidth, max = maxWidth)
                    .heightIn(max = maxHeight)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(scrollState)
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    content = content
                )
            }
        }
    }
}

/**
 * Apple 风格下拉菜单选项项 (AppleDropdownMenuItem)
 * 支持图标、文字、选中状态（带优雅打勾）、按压弹性物理反馈与温润圆角高亮
 */
@Composable
fun AppleDropdownMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: String? = null,
    isSelected: Boolean = false
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                else Color.Transparent
            )
            .appleClickable(role = Role.DropdownList, pressedScale = 0.96f) {
                onClick()
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Text(text = icon, fontSize = 15.sp)
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1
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
