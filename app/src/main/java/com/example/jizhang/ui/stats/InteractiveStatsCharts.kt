package com.example.jizhang.ui.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.jizhang.R
import com.example.jizhang.data.db.dao.CategorySumRow
import com.example.jizhang.data.db.dao.MonthSumRow
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.ui.common.AnimatedAmountDisplay
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.CategoryInlineIcon
import com.example.jizhang.ui.common.EmptyLedgerIllustration
import com.example.jizhang.ui.common.LocalReducedMotion
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.theme.LocalTeaColors
import com.example.jizhang.util.Money
import java.time.YearMonth
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 紧凑双态切换胶囊（用于图表内部视图模式切换，如「环盘 / 面积块」「曲线 / 净结余」）
 */
@Composable
internal fun ChartMiniToggle(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) MaterialTheme.colorScheme.surface else Color.Transparent)
                    .appleClickable(role = Role.Tab, pressedScale = 0.95f) { onSelect(idx) }
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// =========================================================================
// 1. 径向弹射环盘 ↔ 矩形树图（CategoryStructureCard）
// =========================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryStructureCard(
    ranks: List<CategorySumRow>,
    totalCents: Long,
    selectedType: Int,
    granularity: TimeGranularity,
    animationProgress: Float,
    selectedHighlightCatId: Long?,
    onSelectCategory: (Long?) -> Unit,
    onDrillDownCategory: (Long) -> Unit
) {
    var viewMode by remember { mutableIntStateOf(0) } // 0 = 环盘, 1 = 面积块 (Treemap)
    val haptic = LocalHapticFeedback.current
    val isReducedMotion = LocalReducedMotion.current
    val highlightCat = ranks.find { it.categoryId == selectedHighlightCatId }

    AppleCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (selectedType == RecordType.EXPENSE) "支出结构分布" else "收入来源构成",
                        fontSize = 16.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (ranks.isNotEmpty()) {
                        Text(
                            text = "${ranks.size} 个分类",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (ranks.isNotEmpty() && totalCents > 0L) {
                    ChartMiniToggle(
                        options = listOf("环盘", "面积块"),
                        selectedIndex = viewMode,
                        onSelect = { viewMode = it }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (totalCents > 0L && ranks.isNotEmpty()) {
                AnimatedContent(
                    targetState = viewMode,
                    transitionSpec = { fadeIn(tween(200)).togetherWith(fadeOut(tween(140))) },
                    label = "CategoryStructureMode"
                ) { mode ->
                    if (mode == 0) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // 径向弹射环盘
                            val popProgress by animateFloatAsState(
                                targetValue = if (selectedHighlightCatId != null) 1f else 0f,
                                animationSpec = if (isReducedMotion) {
                                    spring(stiffness = Spring.StiffnessHigh)
                                } else {
                                    spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
                                },
                                label = "ringPopOut"
                            )

                            Box(
                                modifier = Modifier.size(216.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                val baseTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = buildString {
                                                append(if (selectedType == RecordType.EXPENSE) "支出分类占比。" else "收入分类占比。")
                                                ranks.take(8).forEach { item ->
                                                    val pct = (item.totalCents.toDouble() / totalCents) * 100.0
                                                    append("${item.categoryName} ${String.format(Locale.getDefault(), "%.1f", pct)}%。")
                                                }
                                            }
                                        }
                                        .pointerInput(ranks, totalCents, selectedHighlightCatId) {
                                            detectTapGestures { offset ->
                                                val dx = offset.x - size.width / 2f
                                                val dy = offset.y - size.height / 2f
                                                val radius = sqrt(dx * dx + dy * dy)
                                                val outer = minOf(size.width, size.height) / 2f
                                                val inner = outer - 38.dp.toPx()
                                                if (radius in inner..outer) {
                                                    var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                                                    if (angle < 0f) angle += 360f
                                                    var acc = 0f
                                                    val tapped = ranks.firstOrNull { item ->
                                                        acc += (item.totalCents.toFloat() / totalCents) * 360f
                                                        angle <= acc
                                                    }
                                                    if (tapped != null) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onSelectCategory(if (selectedHighlightCatId == tapped.categoryId) null else tapped.categoryId)
                                                    }
                                                } else {
                                                    onSelectCategory(null)
                                                }
                                            }
                                        }
                                ) {
                                    val strokeW = 24.dp.toPx()
                                    val inset = strokeW / 2f + 8.dp.toPx()
                                    val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                                    val baseTopLeft = Offset(inset, inset)

                                    drawArc(
                                        color = baseTrackColor,
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        topLeft = baseTopLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokeW)
                                    )

                                    var startAngle = -90f
                                    for (item in ranks) {
                                        val sweep = (item.totalCents.toFloat() / totalCents) * 360f * animationProgress
                                        val isHighlighted = selectedHighlightCatId == item.categoryId
                                        val isDimmed = selectedHighlightCatId != null && !isHighlighted
                                        val arcColor = Color(item.colorArgb).copy(alpha = if (isDimmed) 0.24f else 1f)
                                        val actualStroke = if (isHighlighted) strokeW + 4.dp.toPx() * popProgress else strokeW

                                        if (sweep > 0.5f) {
                                            val midRad = ((startAngle + sweep / 2f) * PI / 180.0)
                                            val popPx = if (isHighlighted) 6.5.dp.toPx() * popProgress else 0f
                                            val popOffset = Offset(
                                                (cos(midRad) * popPx).toFloat(),
                                                (sin(midRad) * popPx).toFloat()
                                            )
                                            val adjustedTopLeft = baseTopLeft + popOffset

                                            // 柔和外晕衬托选中弧段
                                            if (isHighlighted && popProgress > 0.1f) {
                                                drawArc(
                                                    color = arcColor.copy(alpha = 0.22f * popProgress),
                                                    startAngle = startAngle,
                                                    sweepAngle = (sweep - 1.6f).coerceAtLeast(0.4f),
                                                    useCenter = false,
                                                    topLeft = adjustedTopLeft,
                                                    size = arcSize,
                                                    style = Stroke(width = actualStroke + 7.dp.toPx(), cap = StrokeCap.Round)
                                                )
                                            }
                                            drawArc(
                                                color = arcColor,
                                                startAngle = startAngle,
                                                sweepAngle = (sweep - 1.6f).coerceAtLeast(0.4f),
                                                useCenter = false,
                                                topLeft = adjustedTopLeft,
                                                size = arcSize,
                                                style = Stroke(width = actualStroke, cap = StrokeCap.Round)
                                            )
                                        }
                                        startAngle += sweep
                                    }
                                }

                                // 环心数据展示（点击钻取明细）
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .padding(horizontal = 32.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .appleClickable(role = Role.Button, pressedScale = 0.95f) {
                                            if (highlightCat != null) {
                                                onDrillDownCategory(highlightCat.categoryId)
                                            }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    if (highlightCat != null) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            CategoryInlineIcon(
                                                categoryName = highlightCat.categoryName,
                                                fallbackEmoji = highlightCat.icon,
                                                size = 15.dp
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = highlightCat.categoryName,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(highlightCat.colorArgb),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Row(verticalAlignment = Alignment.Bottom) {
                                            Text(
                                                text = "¥",
                                                fontSize = 13.sp,
                                                fontFamily = FontFamily.Serif,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(bottom = 2.dp, end = 1.dp)
                                            )
                                            AnimatedAmountDisplay(
                                                amountCents = highlightCat.totalCents,
                                                fontSize = 20.sp,
                                                fontFamily = FontFamily.Serif,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                letterSpacing = (-0.4).sp
                                            )
                                        }
                                        val pct = (highlightCat.totalCents.toDouble() / totalCents) * 100.0
                                        Text(
                                            text = "${String.format(Locale.getDefault(), "%.1f", pct)}% · 明细 ›",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    } else {
                                        val periodLabel = when (granularity) {
                                            TimeGranularity.DAY -> "今日总"
                                            TimeGranularity.WEEK -> "本周总"
                                            TimeGranularity.MONTH -> "月度总"
                                            TimeGranularity.YEAR -> "年度总"
                                        }
                                        Text(
                                            text = if (selectedType == RecordType.EXPENSE) "${periodLabel}支出" else "${periodLabel}收入",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Row(verticalAlignment = Alignment.Bottom) {
                                            Text(
                                                text = "¥",
                                                fontSize = 14.sp,
                                                fontFamily = FontFamily.Serif,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(bottom = 2.dp, end = 2.dp)
                                            )
                                            AnimatedAmountDisplay(
                                                amountCents = totalCents,
                                                fontSize = 22.sp,
                                                fontFamily = FontFamily.Serif,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                letterSpacing = (-0.5).sp
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // 底部可点分类色点图例（解决小占比弧段手指难点击的问题）
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ranks.take(8).forEach { item ->
                                    val isSel = selectedHighlightCatId == item.categoryId
                                    val isDim = selectedHighlightCatId != null && !isSel
                                    val pct = (item.totalCents.toDouble() / totalCents) * 100.0
                                    Row(
                                        modifier = Modifier
                                            .alpha(if (isDim) 0.42f else 1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (isSel) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                                else Color.Transparent
                                            )
                                            .appleClickable(role = Role.RadioButton, pressedScale = 0.95f) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectCategory(if (isSel) null else item.categoryId)
                                            }
                                            .padding(horizontal = 6.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(Color(item.colorArgb))
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "${item.categoryName} ${String.format(Locale.getDefault(), "%.0f", pct)}%",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isSel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // 矩形树图（Treemap 面积比例块视图）
                        CategoryTreemapView(
                            ranks = ranks,
                            totalCents = totalCents,
                            selectedHighlightCatId = selectedHighlightCatId,
                            onSelectCategory = { id ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectCategory(id)
                            },
                            onDrillDownCategory = onDrillDownCategory
                        )
                    }
                }
            } else {
                EmptyLedgerIllustration(
                    title = "暂无统计数据",
                    imageSize = 124.dp,
                    imageRes = R.drawable.illus_stats_empty,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun CategoryTreemapView(
    ranks: List<CategorySumRow>,
    totalCents: Long,
    selectedHighlightCatId: Long?,
    onSelectCategory: (Long?) -> Unit,
    onDrillDownCategory: (Long) -> Unit
) {
    val teaColors = LocalTeaColors.current
    val topItems = remember(ranks) { ranks.take(6) }
    val row1 = topItems.take(2)
    val row2 = topItems.drop(2)
    val highlightCat = ranks.find { it.categoryId == selectedHighlightCatId }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (row1.isNotEmpty()) {
            val row1Sum = row1.sumOf { it.totalCents }.coerceAtLeast(1L).toFloat()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row1.forEach { item ->
                    TreemapTile(
                        item = item,
                        totalCents = totalCents,
                        isSelected = selectedHighlightCatId == item.categoryId,
                        isDimmed = selectedHighlightCatId != null && selectedHighlightCatId != item.categoryId,
                        isDark = teaColors.isDark,
                        modifier = Modifier
                            .weight((item.totalCents / row1Sum).coerceIn(0.28f, 0.72f))
                            .height(104.dp),
                        onClick = {
                            if (selectedHighlightCatId == item.categoryId) onDrillDownCategory(item.categoryId)
                            else onSelectCategory(item.categoryId)
                        }
                    )
                }
            }
        }

        if (row2.isNotEmpty()) {
            val row2Sum = row2.sumOf { it.totalCents }.coerceAtLeast(1L).toFloat()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row2.forEach { item ->
                    TreemapTile(
                        item = item,
                        totalCents = totalCents,
                        isSelected = selectedHighlightCatId == item.categoryId,
                        isDimmed = selectedHighlightCatId != null && selectedHighlightCatId != item.categoryId,
                        isDark = teaColors.isDark,
                        modifier = Modifier
                            .weight((item.totalCents / row2Sum).coerceAtLeast(0.18f))
                            .height(84.dp),
                        onClick = {
                            if (selectedHighlightCatId == item.categoryId) onDrillDownCategory(item.categoryId)
                            else onSelectCategory(item.categoryId)
                        }
                    )
                }
            }
        }

        if (highlightCat != null) {
            val pct = (highlightCat.totalCents.toDouble() / totalCents) * 100.0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .appleClickable(role = Role.Button, pressedScale = 0.98f) {
                        onDrillDownCategory(highlightCat.categoryId)
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryInlineIcon(
                        categoryName = highlightCat.categoryName,
                        fallbackEmoji = highlightCat.icon,
                        size = 16.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${highlightCat.categoryName} · ${String.format(Locale.getDefault(), "%.1f", pct)}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "¥${Money.formatCents(highlightCat.totalCents)} · 明细",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun TreemapTile(
    item: CategorySumRow,
    totalCents: Long,
    isSelected: Boolean,
    isDimmed: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val accent = Color(item.colorArgb)
    val pct = (item.totalCents.toDouble() / totalCents) * 100.0
    val bgAlpha = if (isDark) 0.24f else 0.14f
    Column(
        modifier = modifier
            .alpha(if (isDimmed) 0.42f else 1f)
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = bgAlpha))
            .border(
                width = if (isSelected) 1.75.dp else 0.75.dp,
                color = if (isSelected) accent else accent.copy(alpha = 0.35f),
                shape = RoundedCornerShape(14.dp)
            )
            .appleClickable(role = Role.Button, pressedScale = 0.96f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = item.categoryName,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "${String.format(Locale.getDefault(), "%.0f", pct)}%",
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }
        Text(
            text = "¥${Money.formatCents(item.totalCents)}",
            fontSize = 15.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum")
        )
    }
}

// =========================================================================
// 2. 划动式 12 个月收支走势图（曲线 / 净结余切换 + 均值基准线 + 拖拽准星）
// =========================================================================
@Composable
fun InteractiveMonthlyTrendCard(
    trendMonths: List<MonthSumRow>,
    selectedYearMonth: YearMonth,
    animationProgress: Float
) {
    val teaColors = LocalTeaColors.current
    val haptic = LocalHapticFeedback.current
    var mode by remember { mutableIntStateOf(0) } // 0 = 曲线, 1 = 净结余柱图
    val defaultIndex = remember(trendMonths, selectedYearMonth) {
        val currentKey = "${selectedYearMonth.year}${selectedYearMonth.monthValue.toString().padStart(2, '0')}"
        trendMonths.indexOfFirst { it.ym == currentKey }.takeIf { it >= 0 }
            ?: (trendMonths.lastIndex.coerceAtLeast(0))
    }
    var focusedIndex by remember(trendMonths, selectedYearMonth) { mutableIntStateOf(defaultIndex) }

    AppleCard {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "12 个月收支走势",
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                ChartMiniToggle(
                    options = listOf("曲线", "净结余"),
                    selectedIndex = mode,
                    onSelect = { mode = it }
                )
            }

            if (trendMonths.isNotEmpty()) {
                val safeIdx = focusedIndex.coerceIn(0, trendMonths.lastIndex)
                val focused = trendMonths[safeIdx]
                val focusedBal = focused.incomeCents - focused.expenseCents
                val ymLabel = if (focused.ym.length >= 6) {
                    "${focused.ym.take(4)}年${focused.ym.takeLast(2).trimStart('0')}月"
                } else focused.ym

                Spacer(modifier = Modifier.height(12.dp))

                // 实时跟手数值条
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = ymLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "收 ¥${Money.formatCents(focused.incomeCents)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = teaColors.income
                        )
                        Text(
                            text = "支 ¥${Money.formatCents(focused.expenseCents)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = teaColors.expense
                        )
                        Text(
                            text = "余 ${if (focusedBal < 0) "-" else ""}¥${Money.formatCents(kotlin.math.abs(focusedBal))}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = if (focusedBal < 0) teaColors.expense else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                val nonZeroExpMonths = trendMonths.filter { it.expenseCents > 0L }
                val avgExpCents = if (nonZeroExpMonths.isNotEmpty()) {
                    nonZeroExpMonths.sumOf { it.expenseCents } / nonZeroExpMonths.size
                } else 0L
                val maxVal = trendMonths.maxOfOrNull { max(it.expenseCents, it.incomeCents) }?.coerceAtLeast(1L) ?: 1L
                val maxAbsBal = trendMonths.maxOfOrNull { kotlin.math.abs(it.incomeCents - it.expenseCents) }?.coerceAtLeast(1L) ?: 1L
                val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                val primaryColor = MaterialTheme.colorScheme.primary
                val surfaceColor = MaterialTheme.colorScheme.surface

                fun pickIndex(xPx: Float, widthPx: Float) {
                    if (widthPx <= 0f || trendMonths.size <= 1) return
                    val norm = (xPx / widthPx).coerceIn(0f, 1f)
                    val newIdx = (norm * (trendMonths.size - 1)).roundToInt().coerceIn(0, trendMonths.lastIndex)
                    if (newIdx != focusedIndex) {
                        focusedIndex = newIdx
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                        .pointerInput(trendMonths) {
                            detectTapGestures { offset ->
                                pickIndex(offset.x, size.width.toFloat())
                            }
                        }
                        .pointerInput(trendMonths) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                pickIndex(change.position.x, size.width.toFloat())
                            }
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    val padV = 12.dp.toPx()
                    val usableH = (h - padV * 2f).coerceAtLeast(1f)
                    val stepX = w / (trendMonths.size - 1).coerceAtLeast(1)
                    val dashedEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                    // 参考虚线
                    for (i in 1..3) {
                        val y = padV + usableH * (i / 4f)
                        drawLine(
                            color = gridLineColor,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashedEffect
                        )
                    }

                    if (mode == 0) {
                        // 月均支出基准虚线
                        if (avgExpCents > 0L) {
                            val avgY = h - padV - ((avgExpCents.toFloat() / maxVal) * usableH * animationProgress)
                            drawLine(
                                color = teaColors.warning.copy(alpha = 0.8f),
                                start = Offset(0f, avgY),
                                end = Offset(w, avgY),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                            )
                        }

                        val expensePoints = trendMonths.mapIndexed { i, m ->
                            Offset(i * stepX, h - padV - ((m.expenseCents.toFloat() / maxVal) * usableH * animationProgress))
                        }
                        val incomePoints = trendMonths.mapIndexed { i, m ->
                            Offset(i * stepX, h - padV - ((m.incomeCents.toFloat() / maxVal) * usableH * animationProgress))
                        }

                        fun drawSmoothAreaAndLine(points: List<Offset>, strokeColor: Color) {
                            if (points.size < 2) return
                            val linePath = Path()
                            val areaPath = Path()
                            linePath.moveTo(points[0].x, points[0].y)
                            areaPath.moveTo(points[0].x, h - padV)
                            areaPath.lineTo(points[0].x, points[0].y)

                            for (i in 0 until points.size - 1) {
                                val p0 = points[i]
                                val p1 = points[i + 1]
                                val cx = (p0.x + p1.x) / 2f
                                linePath.cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                                areaPath.cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                            }
                            areaPath.lineTo(points.last().x, h - padV)
                            areaPath.close()

                            drawPath(
                                path = areaPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(strokeColor.copy(alpha = 0.22f * animationProgress), Color.Transparent),
                                    startY = padV,
                                    endY = h - padV
                                )
                            )
                            drawPath(
                                path = linePath,
                                color = strokeColor,
                                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }

                        drawSmoothAreaAndLine(incomePoints, teaColors.income)
                        drawSmoothAreaAndLine(expensePoints, teaColors.expense)

                        // 交互竖向准星线 + 发光锚点
                        val fx = safeIdx * stepX
                        drawLine(
                            color = primaryColor.copy(alpha = 0.7f),
                            start = Offset(fx, padV * 0.5f),
                            end = Offset(fx, h - padV),
                            strokeWidth = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
                        )
                        val incAnchor = incomePoints[safeIdx]
                        val expAnchor = expensePoints[safeIdx]
                        listOf(incAnchor to teaColors.income, expAnchor to teaColors.expense).forEach { (pt, col) ->
                            drawCircle(color = col.copy(alpha = 0.22f), radius = 8.dp.toPx(), center = pt)
                            drawCircle(color = surfaceColor, radius = 4.2.dp.toPx(), center = pt)
                            drawCircle(color = col, radius = 4.2.dp.toPx(), center = pt, style = Stroke(width = 2.dp.toPx()))
                        }
                    } else {
                        // 净结余柱状图模式
                        val barW = (w / trendMonths.size * 0.54f).coerceIn(8.dp.toPx(), 18.dp.toPx())
                        trendMonths.forEachIndexed { idx, m ->
                            val bal = m.incomeCents - m.expenseCents
                            val ratio = (kotlin.math.abs(bal).toFloat() / maxAbsBal).coerceIn(0.05f, 1f) * animationProgress
                            val barH = usableH * ratio
                            val cx = idx * stepX
                            val left = (cx - barW / 2f).coerceIn(0f, (w - barW).coerceAtLeast(0f))
                            val top = h - padV - barH
                            val col = if (bal >= 0L) teaColors.income else teaColors.expense
                            val isSel = idx == safeIdx
                            drawRoundRect(
                                color = col.copy(alpha = if (isSel) 1f else 0.36f),
                                topLeft = Offset(left, top),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // X 轴月份标签 + 月均提示
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    trendMonths.forEachIndexed { idx, month ->
                        val isFocused = idx == safeIdx
                        Text(
                            text = month.ym.takeLast(2).trimStart('0'),
                            fontSize = 11.sp,
                            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Normal,
                            color = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (mode == 0 && avgExpCents > 0L) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(12.dp)
                                .height(1.5.dp)
                                .background(teaColors.warning)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "月均支出 ¥${Money.formatCents(avgExpCents)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = teaColors.warning
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(12.dp))
                Text("暂无走势数据", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// =========================================================================
// 3. 交互式本周每日收支柱图（带弹簧入场 + 点击/划动聚焦 + 日均虚线）
// =========================================================================
@Composable
fun InteractiveWeeklyTrendCard(
    trendWeekDays: List<DayTrendItem>,
    animationProgress: Float
) {
    val teaColors = LocalTeaColors.current
    val haptic = LocalHapticFeedback.current
    var focusedIdx by remember(trendWeekDays) {
        val peakIdx = trendWeekDays.indices.maxByOrNull { trendWeekDays[it].expenseCents } ?: 0
        mutableIntStateOf(peakIdx)
    }

    AppleCard {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "本周每日收支走势",
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(teaColors.expense))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("支出", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(teaColors.income))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("收入", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
            }

            if (trendWeekDays.isNotEmpty()) {
                val safeIdx = focusedIdx.coerceIn(0, trendWeekDays.lastIndex)
                val focused = trendWeekDays[safeIdx]
                val maxVal = trendWeekDays.maxOfOrNull { max(it.expenseCents, it.incomeCents) }?.coerceAtLeast(1L) ?: 1L

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "周${focused.dayLabel} · ${focused.date.monthValue}/${focused.date.dayOfMonth}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "支 ¥${Money.formatCents(focused.expenseCents)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = teaColors.expense
                        )
                        Text(
                            text = "收 ¥${Money.formatCents(focused.incomeCents)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = teaColors.income
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(124.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    trendWeekDays.forEachIndexed { idx, dayItem ->
                        val expRatio = if (dayItem.expenseCents > 0L) {
                            (dayItem.expenseCents.toFloat() / maxVal).coerceIn(0.06f, 1f) * animationProgress
                        } else 0f
                        val incRatio = if (dayItem.incomeCents > 0L) {
                            (dayItem.incomeCents.toFloat() / maxVal).coerceIn(0.06f, 1f) * animationProgress
                        } else 0f
                        val isSel = idx == safeIdx

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else Color.Transparent
                                )
                                .appleClickable(pressedScale = 0.95f) {
                                    focusedIdx = idx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.Bottom,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(8.dp)
                                        .height((84 * expRatio).dp)
                                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                        .background(
                                            if (dayItem.expenseCents > 0L) teaColors.expense.copy(alpha = if (isSel) 1f else 0.65f)
                                            else Color.Transparent
                                        )
                                )
                                Box(
                                    modifier = Modifier
                                        .width(8.dp)
                                        .height((84 * incRatio).dp)
                                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                        .background(
                                            if (dayItem.incomeCents > 0L) teaColors.income.copy(alpha = if (isSel) 1f else 0.65f)
                                            else Color.Transparent
                                        )
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "周${dayItem.dayLabel}",
                                fontSize = 11.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 4. 茶流 · 交互式资金流向图（Tea-Silk Sankey Flow）
// =========================================================================
private data class SankeyNode(
    val id: String,
    val label: String,
    val amountCents: Long,
    val color: Color,
    val categoryId: Long? = null,
    val isSaving: Boolean = false
)

@Composable
fun TeaSankeyFlowCard(
    periodIncomeCents: Long,
    periodExpenseCents: Long,
    expenseRanks: List<CategorySumRow>,
    onDrillDownCategory: (Long) -> Unit
) {
    if (periodIncomeCents <= 0L || expenseRanks.isEmpty()) return

    val teaColors = LocalTeaColors.current
    val haptic = LocalHapticFeedback.current
    val fallbackMutedColor = MaterialTheme.colorScheme.onSurfaceVariant

    val nodes = remember(periodIncomeCents, periodExpenseCents, expenseRanks, teaColors) {
        buildList {
            val saving = (periodIncomeCents - periodExpenseCents).coerceAtLeast(0L)
            if (saving > 0L) {
                add(
                    SankeyNode(
                        id = "saving",
                        label = "净结余",
                        amountCents = saving,
                        color = teaColors.income,
                        isSaving = true
                    )
                )
            }
            val top5 = expenseRanks.take(4)
            top5.forEach { cat ->
                add(
                    SankeyNode(
                        id = "cat_${cat.categoryId}",
                        label = cat.categoryName,
                        amountCents = cat.totalCents,
                        color = Color(cat.colorArgb),
                        categoryId = cat.categoryId
                    )
                )
            }
            val otherSum = expenseRanks.drop(4).sumOf { it.totalCents }
            if (otherSum > 0L) {
                add(
                    SankeyNode(
                        id = "other",
                        label = "其他支出",
                        amountCents = otherSum,
                        color = fallbackMutedColor
                    )
                )
            }
        }
    }
    if (nodes.isEmpty()) return

    val flowBaseTotal = nodes.sumOf { it.amountCents }.coerceAtLeast(1L)
    var selectedNodeId by remember(nodes) { mutableStateOf<String?>(null) }
    val selectedNode = nodes.find { it.id == selectedNodeId }

    AppleCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "茶流 · 资金流向",
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "总收入 ¥${Money.formatCents(periodIncomeCents)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = teaColors.income
                )
            }

            // 选中某条河流时浮现精确占比洞察 & 明细入口
            if (selectedNode != null) {
                val pctOfIncome = (selectedNode.amountCents.toDouble() / periodIncomeCents.toDouble()) * 100.0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f))
                        .then(
                            if (selectedNode.categoryId != null) {
                                Modifier.appleClickable(role = Role.Button, pressedScale = 0.98f) {
                                    onDrillDownCategory(selectedNode.categoryId)
                                }
                            } else Modifier
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedNode.isSaving) {
                            "净结余留存 ${String.format(Locale.getDefault(), "%.1f", pctOfIncome)}% · ¥${Money.formatCents(selectedNode.amountCents)}"
                        } else {
                            "${selectedNode.label}占收入 ${String.format(Locale.getDefault(), "%.1f", pctOfIncome)}% · ¥${Money.formatCents(selectedNode.amountCents)}"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (selectedNode.categoryId != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "明细",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                Icons.Default.ChevronRight,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // 左右节点 + 丝绸贝塞尔流带画布
            val canvasHeight = (nodes.size * 34).coerceIn(146, 220).dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(canvasHeight),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 流带与左/右色柱画布
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .pointerInput(nodes, selectedNodeId) {
                            detectTapGestures { offset ->
                                val gapPx = 8.dp.toPx()
                                val totalGap = gapPx * (nodes.size - 1)
                                val usableH = (size.height - totalGap).coerceAtLeast(1f)
                                var accY = 0f
                                val hit = nodes.firstOrNull { node ->
                                    val segH = max(12.dp.toPx(), (node.amountCents.toFloat() / flowBaseTotal) * usableH)
                                    val matched = offset.y in accY..(accY + segH + gapPx * 0.5f)
                                    accY += segH + gapPx
                                    matched
                                }
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedNodeId = if (hit == null || selectedNodeId == hit.id) null else hit.id
                            }
                        }
                ) {
                    val leftBarW = 10.dp.toPx()
                    val rightBarW = 8.dp.toPx()
                    val gapPx = 8.dp.toPx()
                    val minSegH = 8.dp.toPx()

                    val rawHeights = nodes.map { (it.amountCents.toFloat() / flowBaseTotal) }
                    val totalGap = gapPx * (nodes.size - 1)
                    val usableRightH = (size.height - totalGap).coerceAtLeast(1f)
                    val rightHeights = rawHeights.map { max(minSegH, it * usableRightH) }
                    val rightScale = if (rightHeights.sum() > usableRightH) usableRightH / rightHeights.sum() else 1f
                    val scaledRightHeights = rightHeights.map { it * rightScale }

                    val leftTotalH = scaledRightHeights.sum().coerceAtMost(size.height)
                    val leftStartY = (size.height - leftTotalH) / 2f
                    var leftAccY = leftStartY
                    var rightAccY = ((size.height - (scaledRightHeights.sum() + totalGap)) / 2f).coerceAtLeast(0f)

                    // 左侧总收入源色柱
                    drawRoundRect(
                        color = teaColors.income.copy(alpha = 0.88f),
                        topLeft = Offset(0f, leftStartY),
                        size = Size(leftBarW, leftTotalH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )

                    val x0 = leftBarW
                    val x1 = size.width - rightBarW
                    val cx = (x0 + x1) / 2f

                    nodes.forEachIndexed { idx, node ->
                        val segH = scaledRightHeights[idx]
                        val ly0 = leftAccY
                        val ly1 = ly0 + segH
                        leftAccY = ly1

                        val ry0 = rightAccY
                        val ry1 = ry0 + segH
                        rightAccY = ry1 + gapPx

                        val isSel = selectedNodeId == node.id
                        val isDim = selectedNodeId != null && !isSel
                        val ribbonAlpha = when {
                            isSel -> 0.58f
                            isDim -> 0.11f
                            else -> 0.30f
                        }

                        val path = Path().apply {
                            moveTo(x0, ly0)
                            cubicTo(cx, ly0, cx, ry0, x1, ry0)
                            lineTo(x1, ry1)
                            cubicTo(cx, ry1, cx, ly1, x0, ly1)
                            close()
                        }
                        drawPath(path = path, color = node.color.copy(alpha = ribbonAlpha))
                        drawRoundRect(
                            color = node.color.copy(alpha = if (isDim) 0.3f else 0.95f),
                            topLeft = Offset(x1, ry0),
                            size = Size(rightBarW, segH),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                // 右侧可点分类标签列
                Column(
                    modifier = Modifier
                        .width(114.dp)
                        .fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceEvenly
                ) {
                    nodes.forEach { node ->
                        val pct = (node.amountCents.toDouble() / periodIncomeCents.toDouble()) * 100.0
                        val isSel = selectedNodeId == node.id
                        val isDim = selectedNodeId != null && !isSel
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (isDim) 0.4f else 1f)
                                .clip(RoundedCornerShape(6.dp))
                                .appleClickable(role = Role.RadioButton, pressedScale = 0.96f) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedNodeId = if (isSel) null else node.id
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = node.label,
                                fontSize = 12.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSel) node.color else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${String.format(Locale.getDefault(), "%.0f", pct)}%",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
