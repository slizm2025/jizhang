package com.example.jizhang.ui.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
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
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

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

/**
 * 分类分布纯图标双态切换胶囊（环盘 icon ↔ 玻璃果冻罐 icon，以图表意）
 */
@Composable
private fun CategoryViewIconToggle(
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
        listOf("环盘视图", "果冻罐视图").forEachIndexed { idx, desc ->
            val selected = idx == selectedIndex
            val iconColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) MaterialTheme.colorScheme.surface else Color.Transparent)
                    .semantics { contentDescription = desc }
                    .appleClickable(role = Role.Tab, pressedScale = 0.94f) { onSelect(idx) }
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(15.dp)) {
                    val strokeW = 1.6.dp.toPx()
                    if (idx == 0) {
                        // 分段环盘图标
                        val pad = strokeW * 0.85f
                        val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
                        val tl = Offset(pad, pad)
                        drawArc(
                            color = iconColor,
                            startAngle = -85f,
                            sweepAngle = 200f,
                            useCenter = false,
                            topLeft = tl,
                            size = arcSize,
                            style = Stroke(width = strokeW + 0.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = iconColor.copy(alpha = if (selected) 0.55f else 0.45f),
                            startAngle = 140f,
                            sweepAngle = 110f,
                            useCenter = false,
                            topLeft = tl,
                            size = arcSize,
                            style = Stroke(width = strokeW + 0.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    } else {
                        // 玻璃梅森果冻罐图标（木塞盖 + 罐身 + 罐内双层果冻）
                        val w = size.width
                        val h = size.height
                        // 木塞盖
                        drawRoundRect(
                            color = iconColor,
                            topLeft = Offset(w * 0.30f, h * 0.06f),
                            size = Size(w * 0.40f, h * 0.16f),
                            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                        )
                        // 玻璃罐身
                        drawRoundRect(
                            color = iconColor,
                            topLeft = Offset(w * 0.14f, h * 0.27f),
                            size = Size(w * 0.72f, h * 0.67f),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                            style = Stroke(width = strokeW)
                        )
                        // 罐内两颗小果冻色块
                        drawRoundRect(
                            color = iconColor.copy(alpha = if (selected) 0.42f else 0.32f),
                            topLeft = Offset(w * 0.25f, h * 0.57f),
                            size = Size(w * 0.50f, h * 0.27f),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        )
                    }
                }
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
    var viewMode by rememberSaveable { mutableIntStateOf(0) }
    val layoutSeed = rememberSaveable { Random.nextInt() }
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
                Text(
                    text = if (selectedType == RecordType.EXPENSE) "支出分布" else "收入构成",
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (ranks.isNotEmpty() && totalCents > 0L) {
                    CategoryViewIconToggle(
                        selectedIndex = viewMode,
                        onSelect = {
                            if (it == 0 && selectedHighlightCatId == JELLY_OTHER_KEY) onSelectCategory(null)
                            viewMode = it
                        }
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
                            // 径向弹射环盘（切换任意分类均重新触发弹簧外弹）
                            val popAnim = remember { Animatable(0f) }
                            val ringProgress by rememberUpdatedState(animationProgress.coerceIn(0f, 1f))
                            LaunchedEffect(selectedHighlightCatId, isReducedMotion) {
                                if (selectedHighlightCatId == null) {
                                    popAnim.animateTo(
                                        targetValue = 0f,
                                        animationSpec = if (isReducedMotion) {
                                            spring(stiffness = Spring.StiffnessHigh)
                                        } else {
                                            spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)
                                        }
                                    )
                                } else if (isReducedMotion) {
                                    popAnim.snapTo(1f)
                                } else {
                                    popAnim.snapTo(0f)
                                    popAnim.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(
                                            dampingRatio = 0.72f,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                }
                            }
                            val popProgress = popAnim.value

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
                                                    if (angle >= 360f) angle -= 360f
                                                    val tapped = ringCategoryAt(ranks, totalCents, ringProgress, angle)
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
                                        val sweep = ringSweep(item, totalCents, ringProgress)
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
                                        Text(
                                            text = if (selectedType == RecordType.EXPENSE) "总支出" else "总收入",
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
                        // 可爱果冻罐（容器内不同颜色 Q 弹果冻按分类面积占比盛满）
                        CategoryJellyJarView(
                            layoutSeed = layoutSeed,
                            ranks = ranks,
                            totalCents = totalCents,
                            animationProgress = animationProgress,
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
                    title = "暂无数据",
                    imageSize = 124.dp,
                    imageRes = R.drawable.illus_stats_empty,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

// =========================================================================
// 1.5 可爱玻璃果冻罐（随机分块 + 物理流动垂感 + 挤压形变 + 纯果冻无文字）
// =========================================================================
internal data class JellyItemInput(
    val categoryId: Long?,
    val categoryName: String,
    val icon: String,
    val colorArgb: Int,
    val totalCents: Long,
    val truePercent: Double
)

internal data class JellyBlockLayout(
    val pieceId: Int,
    val item: JellyItemInput,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val hasFace: Boolean = false
)

private data class JellyChunk(
    val pieceId: Int,
    val item: JellyItemInput,
    val weight: Float,
    val hasFace: Boolean
)

/**
 * 单类别单果冻的随机有机分块算法（Randomized BSP）：
 * 1. 每个分类仅对应唯一一颗饱满果冻块，总面积严格与分类占比一致；
 * 2. 按进入页面时生成的随机种子打散顺序并随机决定切分方向与位置，每次进入呈现不同排布；
 * 3. 进入后种子保持锁定不再变动，避免使用中布局跳动。
 */
internal fun computeRandomizedJellyLayout(
    items: List<JellyItemInput>,
    containerWidth: Float,
    containerHeight: Float,
    seed: Int = 0
): List<JellyBlockLayout> {
    if (items.isEmpty() || containerWidth <= 0f || containerHeight <= 0f) return emptyList()
    val valid = items.filter { it.totalCents > 0L }.sortedByDescending { it.totalCents }
    if (valid.isEmpty()) return emptyList()

    val rng = Random(seed.toLong() * 2654435761L xor valid.fold(17L) { acc, it ->
        acc * 31L + (it.categoryId ?: 99L) * 13L + it.totalCents
    })

    val rawTotal = valid.sumOf { it.totalCents }.toFloat().coerceAtLeast(1f)
    val minShare = if (valid.size <= 1) 1f else minOf(0.065f, 0.55f / valid.size)
    val smoothed = valid.map { max(it.totalCents / rawTotal, minShare) }
    val shareSum = smoothed.sum().coerceAtLeast(1e-4f)
    val normShares = smoothed.map { it / shareSum }

    // 每个类别严格对应 1 颗果冻块，较大占比的果冻点缀萌系表情
    val chunks = valid.mapIndexed { idx, item ->
        val share = normShares[idx]
        JellyChunk(
            pieceId = idx,
            item = item,
            weight = share,
            hasFace = idx < 2 || share >= 0.16f
        )
    }.toMutableList()

    // 随机打散果冻位置顺序（每次进入随机，进入后固定）
    chunks.shuffle(rng)

    val result = ArrayList<JellyBlockLayout>(chunks.size)
    fun splitBsp(list: List<JellyChunk>, x: Float, y: Float, w: Float, h: Float) {
        if (list.isEmpty() || w <= 0.5f || h <= 0.5f) return
        if (list.size == 1) {
            val c = list[0]
            result.add(JellyBlockLayout(c.pieceId, c.item, x, y, w, h, c.hasFace))
            return
        }
        val totalW = list.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1e-4f)
        val targetFrac = 0.28f + rng.nextFloat() * 0.44f
        var acc = 0f
        var bestSplit = 1
        var bestDiff = Float.MAX_VALUE
        for (i in 1 until list.size) {
            acc += list[i - 1].weight
            val diff = abs(acc / totalW - targetFrac)
            if (diff < bestDiff) {
                bestDiff = diff
                bestSplit = i
            }
        }
        val groupA = list.subList(0, bestSplit)
        val groupB = list.subList(bestSplit, list.size)
        val weightA = groupA.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1e-4f)
        val ratioA = (weightA / totalW).coerceIn(0.14f, 0.86f)

        val aspect = w / h.coerceAtLeast(1f)
        val splitVertically = when {
            aspect > 1.55f -> true
            aspect < 0.65f -> false
            else -> rng.nextBoolean()
        }

        if (splitVertically) {
            val wA = w * ratioA
            splitBsp(groupA, x, y, wA, h)
            splitBsp(groupB, x + wA, y, w - wA, h)
        } else {
            val hA = h * ratioA
            splitBsp(groupA, x, y, w, hA)
            splitBsp(groupB, x, y + hA, w, h - hA)
        }
    }

    splitBsp(chunks, 0f, 0f, containerWidth, containerHeight)
    return result
}

/**
 * 构建玻璃梅森果冻罐轮廓路径（收窄瓶口 -> 柔和弧肩 -> 圆润鼓腹 -> 厚圆罐底）
 */
private fun buildMasonJarBodyPath(
    left: Float,
    top: Float,
    width: Float,
    height: Float
): Path {
    val neckW = width * 0.56f
    val neckLeft = left + (width - neckW) / 2f
    val neckRight = left + width - (width - neckW) / 2f
    val shoulderY = top + height * 0.17f
    val bottomCurve = height * 0.23f
    val right = left + width
    val bottom = top + height

    return Path().apply {
        moveTo(neckLeft, top)
        // 左肩柔弧外扩
        cubicTo(
            neckLeft, top + (shoulderY - top) * 0.56f,
            left, top + (shoulderY - top) * 0.24f,
            left, shoulderY
        )
        // 鼓腹左侧外壁
        lineTo(left, bottom - bottomCurve)
        // 左下圆润罐底
        cubicTo(
            left, bottom - bottomCurve * 0.26f,
            left + bottomCurve * 0.32f, bottom,
            left + bottomCurve, bottom
        )
        // 罐底微弧
        lineTo(right - bottomCurve, bottom)
        // 右下圆润罐底
        cubicTo(
            right - bottomCurve * 0.32f, bottom,
            right, bottom - bottomCurve * 0.26f,
            right, bottom - bottomCurve
        )
        // 鼓腹右侧外壁
        lineTo(right, shoulderY)
        // 右肩柔弧收窄至瓶颈
        cubicTo(
            right, top + (shoulderY - top) * 0.24f,
            neckRight, top + (shoulderY - top) * 0.56f,
            neckRight, top
        )
        close()
    }
}

private data class JellyWarpParams(
    val cavityLeft: Float,
    val cavityTop: Float,
    val cavityW: Float,
    val cavityH: Float,
    val dpPx: Float,
    val p1: Float,
    val p2: Float,
    val p3: Float,
    val p4: Float,
    val phase: Float,
    val pressCenter: Offset?,
    val pressStrength: Float
)

/**
 * 连续二维果冻物理形变场：
 * - 垂感（重力下坠弧度）：中下部水平接缝自然下垂；
 * - 挤压波（有机波浪形变）：相邻果冻共享同一数学形变边界，彼此严丝合缝互相顶挤；
 * - 顶面液态波动：顶部果冻随流动相位轻轻起伏；
 * - 点击挤压波：触点向外发射弹性压缩波，被点果冻膨胀、周围果冻同步受压退让。
 */
private fun warpJellyPoint(
    rawX: Float,
    rawY: Float,
    params: JellyWarpParams
): Offset {
    val u = (rawX / params.cavityW.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val v = (rawY / params.cavityH.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val sinU = sin(PI * u).toFloat()
    val sinV = sin(PI * v).toFloat()
    val env = sinU * sinV

    // 1. 重力垂感（水平接缝下坠 + 底部轻微外鼓）
    val dyGravity = (params.cavityH * 0.088f) * env * (0.60f + 0.40f * v)
    val dxGravity = (params.cavityW * 0.026f) * sin(2.0 * PI * u).toFloat() * v * (1f - v)

    // 2. 有机挤压波浪 + 无缝周期凝胶流动（所有相位倍率均为整数倍，确保 2π 首尾 C∞ 连续零割裂）
    val dxWave = (params.cavityW * 0.062f) * env * (
        sin(2.0 * PI * v + params.p1 + params.phase).toFloat() +
            0.38f * cos(3.0 * PI * u + params.p2 - params.phase).toFloat()
        )
    val dyWave = (params.cavityH * 0.052f) * env * (
        cos(2.0 * PI * u + params.p3 + params.phase).toFloat() +
            0.32f * sin(3.0 * PI * v + params.p4 + 2.0 * params.phase).toFloat()
        )

    // 3. 顶层自由液面起伏波纹（整数倍谐波叠加，柔和流动无循环跳帧）
    val topMask = (1f - v / 0.24f).coerceIn(0f, 1f)
    val dyTopWave = topMask * sinU * params.dpPx * (
        4.4f * sin(2.4 * PI * u + params.phase + params.p1).toFloat() +
            2.0f * cos(4.0 * PI * u - 2.0 * params.phase + params.p2).toFloat()
        )

    // 4. 点击时的实时径向挤压传播波
    var dxPress = 0f
    var dyPress = 0f
    val pc = params.pressCenter
    if (pc != null && abs(params.pressStrength) > 0.002f) {
        val localPx = pc.x - params.cavityLeft
        val localPy = pc.y - params.cavityTop
        val vx = rawX - localPx
        val vy = rawY - localPy
        val dist = sqrt(vx * vx + vy * vy)
        val radius = minOf(params.cavityW, params.cavityH) * 0.34f
        if (radius > 1f && dist > 0.5f) {
            val falloff = exp(-((dist * dist) / (2f * radius * radius)).toDouble()).toFloat()
            val push = 14f * params.dpPx * params.pressStrength * falloff * env
            dxPress = (vx / dist) * push
            dyPress = (vy / dist) * push
        }
    }

    return Offset(
        x = params.cavityLeft + rawX + dxGravity + dxWave + dxPress,
        y = params.cavityTop + rawY + dyGravity + dyWave + dyTopWave + dyPress
    )
}

/**
 * 采样单颗果冻变形后的闭合多边形顶点，并向果冻中心微收形成湿润挤压缝隙，
 * 同时通过中点二次贝塞尔平滑让四角圆润饱满如 Q 弹布丁块。
 */
private fun buildWarpedJellyPolygon(
    block: JellyBlockLayout,
    params: JellyWarpParams,
    insetPx: Float,
    extraBoost: Float
): Pair<List<Offset>, Offset> {
    val samples = 6
    val rawPts = ArrayList<Offset>(samples * 4)
    // 顶边（左 -> 右）
    for (i in 0 until samples) {
        val t = i.toFloat() / samples
        rawPts.add(warpJellyPoint(block.left + block.width * t, block.top, params))
    }
    // 右边（上 -> 下）
    for (i in 0 until samples) {
        val t = i.toFloat() / samples
        rawPts.add(warpJellyPoint(block.left + block.width, block.top + block.height * t, params))
    }
    // 底边（右 -> 左）
    for (i in 0 until samples) {
        val t = i.toFloat() / samples
        rawPts.add(warpJellyPoint(block.left + block.width * (1f - t), block.top + block.height, params))
    }
    // 左边（下 -> 上）
    for (i in 0 until samples) {
        val t = i.toFloat() / samples
        rawPts.add(warpJellyPoint(block.left, block.top + block.height * (1f - t), params))
    }

    var cx = 0f
    var cy = 0f
    for (p in rawPts) {
        cx += p.x
        cy += p.y
    }
    val center = Offset(cx / rawPts.size, cy / rawPts.size)

    // 向心微收产生湿润果冻接触缝（四角多收一点，使三岔接触点呈圆润挤压枕角）
    val insetPts = rawPts.mapIndexed { idx, p ->
        val isCorner = idx % samples == 0
        val dx = p.x - center.x
        val dy = p.y - center.y
        val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
        val localInset = if (isCorner) insetPx * 1.45f else insetPx
        val scale = ((len - localInset) / len).coerceIn(0.68f, 1.05f) * (1f + extraBoost)
        Offset(center.x + dx * scale, center.y + dy * scale)
    }
    return insetPts to center
}

private fun buildSmoothClosedPath(pts: List<Offset>): Path {
    val path = Path()
    if (pts.size < 3) return path
    val n = pts.size
    val firstMid = Offset((pts[n - 1].x + pts[0].x) * 0.5f, (pts[n - 1].y + pts[0].y) * 0.5f)
    path.moveTo(firstMid.x, firstMid.y)
    for (i in 0 until n) {
        val curr = pts[i]
        val next = pts[(i + 1) % n]
        val mid = Offset((curr.x + next.x) * 0.5f, (curr.y + next.y) * 0.5f)
        path.quadraticTo(curr.x, curr.y, mid.x, mid.y)
    }
    path.close()
    return path
}

private fun pointInPolygon(pt: Offset, polygon: List<Offset>): Boolean {
    var inside = false
    var j = polygon.lastIndex
    for (i in polygon.indices) {
        val xi = polygon[i].x
        val yi = polygon[i].y
        val xj = polygon[j].x
        val yj = polygon[j].y
        val intersect = ((yi > pt.y) != (yj > pt.y)) &&
            (pt.x < (xj - xi) * (pt.y - yi) / ((yj - yi).takeIf { abs(it) > 1e-5f } ?: 1e-5f) + xi)
        if (intersect) inside = !inside
        j = i
    }
    return inside
}

// UI-only key for the overflow bucket; never used to navigate to a category.
private const val JELLY_OTHER_KEY = Long.MIN_VALUE

private class JellyFrameCache {
    var baseSize = Size.Zero
    var blocks: List<JellyBlockLayout> = emptyList()
    var warp: JellyWarpParams? = null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryJellyJarView(
    layoutSeed: Int,
    ranks: List<CategorySumRow>,
    totalCents: Long,
    animationProgress: Float,
    selectedHighlightCatId: Long?,
    onSelectCategory: (Long?) -> Unit,
    onDrillDownCategory: (Long) -> Unit
) {
    val teaColors = LocalTeaColors.current
    val isDark = teaColors.isDark
    val isReducedMotion = LocalReducedMotion.current

    // 最多展示前 7 大分类，其余自动归拢为「其他」果冻
    val jellyInputs = remember(ranks, totalCents, isDark) {
        val safeTotal = totalCents.coerceAtLeast(1L).toDouble()
        val top7 = ranks.take(7)
        val overflow = ranks.drop(7)
        buildList {
            top7.forEach { cat ->
                add(
                    JellyItemInput(
                        categoryId = cat.categoryId,
                        categoryName = cat.categoryName,
                        icon = cat.icon,
                        colorArgb = cat.colorArgb,
                        totalCents = cat.totalCents,
                        truePercent = (cat.totalCents.toDouble() / safeTotal) * 100.0
                    )
                )
            }
            if (overflow.isNotEmpty()) {
                val otherSum = overflow.sumOf { it.totalCents }
                if (otherSum > 0L) {
                    add(
                        JellyItemInput(
                            categoryId = null,
                            categoryName = "其他",
                            icon = "🍮",
                            colorArgb = if (isDark) 0xFF6B8477.toInt() else 0xFF93AA9D.toInt(),
                            totalCents = otherSum,
                            truePercent = (otherSum.toDouble() / safeTotal) * 100.0
                        )
                    )
                }
            }
        }
    }

    val highlightCat = ranks.find { it.categoryId == selectedHighlightCatId }
    val selectedBucket = selectedHighlightCatId?.let { id ->
        if (jellyInputs.any { it.categoryId == id }) id else JELLY_OTHER_KEY
    }
    var lastTapOffset by remember { mutableStateOf<Offset?>(null) }

    // 慢速流动凝胶呼吸相位（仅在 Canvas 绘制阶段读取 .value，零重组；所有谐波为整数倍确保首尾完全无缝衔接）
    val fluidPhaseState: State<Float> = if (isReducedMotion) {
        remember { mutableFloatStateOf(0.8f) }
    } else {
        val inf = rememberInfiniteTransition(label = "jellyFluid")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "jellyFluidPhase"
        )
    }

    // 倒入罐中时的重力坠落挤压回弹动画
    val dropSquishAnim = remember { Animatable(0f) }
    LaunchedEffect(ranks, isReducedMotion) {
        if (isReducedMotion) {
            dropSquishAnim.snapTo(0f)
        } else {
            dropSquishAnim.snapTo(1f)
            dropSquishAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.36f, stiffness = 340f)
            )
        }
    }

    // 点击果冻时的径向挤压传播波（选中果冻膨胀、周围果冻被挤开后弹性回位）
    val pressWaveAnim = remember { Animatable(0f) }
    LaunchedEffect(selectedHighlightCatId, lastTapOffset, isReducedMotion) {
        if (selectedHighlightCatId != null && !isReducedMotion) {
            pressWaveAnim.snapTo(1f)
            pressWaveAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.28f, stiffness = 300f)
            )
        } else {
            pressWaveAnim.snapTo(0f)
        }
    }

    // 根据进入时的固定种子派生波浪相位
    val wavePhases = remember(layoutSeed, jellyInputs) {
        val r = Random(layoutSeed.toLong() * 9973L + jellyInputs.size * 131L + 42L)
        floatArrayOf(
            r.nextFloat() * 6.28f,
            r.nextFloat() * 6.28f,
            r.nextFloat() * 6.28f,
            r.nextFloat() * 6.28f
        )
    }

    val outlineColor = MaterialTheme.colorScheme.outline
    val surfaceVariantColor = MaterialTheme.colorScheme.surfaceVariant
    val primaryColor = MaterialTheme.colorScheme.primary

    // 记住最近一次布局用于点击命中检测
    val cache = remember(jellyInputs, layoutSeed) { JellyFrameCache() }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // =================================================================
        // 萌系玻璃梅森果冻罐（木质奶油罐盖 + 茶芽 + 螺纹玻璃瓶颈 + 鼓腹罐身）
        // =================================================================
        Column(
            modifier = Modifier.width(256.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. 罐盖 + 顶部圆润小提手 + 茶芽
            Box(
                modifier = Modifier
                    .width(156.dp)
                    .height(32.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val knobW = 28.dp.toPx()
                    val knobH = 10.dp.toPx()
                    val lidTop = 9.dp.toPx()
                    val lidH = size.height - lidTop
                    val lidR = 11.dp.toPx()

                    // 顶部可爱圆润小盖钮
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = if (isDark) listOf(Color(0xFF7B6348), Color(0xFF53412E))
                            else listOf(Color(0xFFFBF2E0), Color(0xFFE7D0AC))
                        ),
                        topLeft = Offset((size.width - knobW) / 2f, 2.dp.toPx()),
                        size = Size(knobW, knobH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                    drawRoundRect(
                        color = if (isDark) Color(0xFF9C8162).copy(alpha = 0.55f) else Color(0xFFCBB18B),
                        topLeft = Offset((size.width - knobW) / 2f + 0.5f, 2.5.dp.toPx()),
                        size = Size(knobW - 1f, knobH - 1f),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                        style = Stroke(width = 1.dp.toPx())
                    )

                    // 温润奶油木塞罐盖主体
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = if (isDark) listOf(Color(0xFF6B563E), Color(0xFF4B3B29))
                            else listOf(Color(0xFFFDF6E9), Color(0xFFEFDEC0), Color(0xFFE0C79E))
                        ),
                        topLeft = Offset(4.dp.toPx(), lidTop),
                        size = Size(size.width - 8.dp.toPx(), lidH),
                        cornerRadius = CornerRadius(lidR, lidR)
                    )
                    // 盖面高光柔条
                    drawRoundRect(
                        color = Color.White.copy(alpha = if (isDark) 0.16f else 0.72f),
                        topLeft = Offset(16.dp.toPx(), lidTop + 3.dp.toPx()),
                        size = Size(size.width * 0.44f, 3.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                    // 盖底细微厚度影
                    drawLine(
                        color = if (isDark) Color.Black.copy(alpha = 0.35f) else Color(0xFFBA9B6E).copy(alpha = 0.55f),
                        start = Offset(14.dp.toPx(), size.height - 2.dp.toPx()),
                        end = Offset(size.width - 14.dp.toPx(), size.height - 2.dp.toPx()),
                        strokeWidth = 1.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    // 罐盖外描边
                    drawRoundRect(
                        color = if (isDark) Color(0xFF8C7357).copy(alpha = 0.65f) else Color(0xFFC6AA82),
                        topLeft = Offset(4.6.dp.toPx(), lidTop + 0.6.dp.toPx()),
                        size = Size(size.width - 9.2.dp.toPx(), lidH - 1.2.dp.toPx()),
                        cornerRadius = CornerRadius(lidR, lidR),
                        style = Stroke(width = 1.2.dp.toPx())
                    )

                    // 盖肩萌系双叶茶芽
                    val leafX = size.width - 24.dp.toPx()
                    val leafY = lidTop + 1.dp.toPx()
                    val rightLeaf = Path().apply {
                        moveTo(leafX, leafY)
                        cubicTo(
                            leafX + 2.dp.toPx(), leafY - 8.dp.toPx(),
                            leafX + 12.dp.toPx(), leafY - 9.dp.toPx(),
                            leafX + 13.dp.toPx(), leafY - 2.dp.toPx()
                        )
                        cubicTo(
                            leafX + 8.dp.toPx(), leafY + 1.dp.toPx(),
                            leafX + 3.dp.toPx(), leafY + 1.dp.toPx(),
                            leafX, leafY
                        )
                        close()
                    }
                    val leftLeaf = Path().apply {
                        moveTo(leafX, leafY)
                        cubicTo(
                            leafX - 2.dp.toPx(), leafY - 7.dp.toPx(),
                            leafX - 10.dp.toPx(), leafY - 6.dp.toPx(),
                            leafX - 9.dp.toPx(), leafY - 1.dp.toPx()
                        )
                        cubicTo(
                            leafX - 6.dp.toPx(), leafY + 1.dp.toPx(),
                            leafX - 2.dp.toPx(), leafY + 1.dp.toPx(),
                            leafX, leafY
                        )
                        close()
                    }
                    drawPath(leftLeaf, color = teaColors.income.copy(alpha = 0.78f))
                    drawPath(rightLeaf, color = teaColors.income)
                }
            }

            // 2. 透明玻璃梅森罐颈（带螺纹环）+ 圆润鼓腹罐身 + 满盛物理流动果冻
            Canvas(
                modifier = Modifier
                    .width(256.dp)
                    .height(224.dp)
                    .semantics {
                        contentDescription = buildString {
                            append("果冻罐占比图。")
                            jellyInputs.forEach { item ->
                                val pct = item.truePercent
                                append("${item.categoryName} ${String.format(Locale.getDefault(), "%.1f", pct)}%。")
                            }
                        }
                    }
                    .pointerInput(jellyInputs, layoutSeed, selectedHighlightCatId) {
                        detectTapGestures { offset ->
                            val params = cache.warp
                            val blocks = cache.blocks
                            if (params == null || blocks.isEmpty()) return@detectTapGestures
                            val insetPx = 1.6.dp.toPx()
                            var hitBlock = blocks.firstOrNull { b ->
                                val (poly, _) = buildWarpedJellyPolygon(b, params, insetPx, 0f)
                                pointInPolygon(offset, poly)
                            }
                            if (hitBlock == null) {
                                // 若恰好点在两颗果冻湿润缝隙处，吸附到距离最近的果冻
                                val inCavity = offset.x in params.cavityLeft..(params.cavityLeft + params.cavityW) &&
                                    offset.y in params.cavityTop..(params.cavityTop + params.cavityH)
                                if (inCavity) {
                                    hitBlock = blocks.minByOrNull { b ->
                                        val cx = params.cavityLeft + b.left + b.width * 0.5f
                                        val cy = params.cavityTop + b.top + b.height * 0.5f
                                        val dx = offset.x - cx
                                        val dy = offset.y - cy
                                        dx * dx + dy * dy
                                    }
                                }
                            }
                            if (hitBlock != null) {
                                lastTapOffset = offset
                                val catId = hitBlock.item.categoryId
                                if (catId == null) {
                                    onSelectCategory(if (selectedBucket == JELLY_OTHER_KEY) null else JELLY_OTHER_KEY)
                                } else if (selectedHighlightCatId == catId) {
                                    onDrillDownCategory(catId)
                                } else {
                                    onSelectCategory(catId)
                                }
                            } else {
                                onSelectCategory(null)
                            }
                        }
                    }
            ) {
                val dpPx = 1.dp.toPx()
                val neckH = 15.dp.toPx()
                val bodyTop = neckH
                val bodyH = (size.height - neckH - 4.dp.toPx()).coerceAtLeast(40f)
                val neckW = size.width * 0.56f
                val neckLeft = (size.width - neckW) / 2f
                val neckRight = neckLeft + neckW

                // 2.1 玻璃瓶颈底色与螺纹环
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = if (isDark) {
                            listOf(Color(0xFF283A30), Color(0xFF1E2D25), Color(0xFF2B3E33))
                        } else {
                            listOf(Color(0xFFE6F0EA), Color(0xFFF8FCF9), Color(0xFFE2ECE6))
                        },
                        startX = neckLeft,
                        endX = neckRight
                    ),
                    topLeft = Offset(neckLeft, 0f),
                    size = Size(neckW, neckH + 4.dp.toPx()),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                // 两条玻璃螺纹凸棱
                val threadColor = if (isDark) Color.White.copy(alpha = 0.22f) else outlineColor.copy(alpha = 0.72f)
                for (i in 0..1) {
                    val ty = 4.5.dp.toPx() + i * 5.dp.toPx()
                    drawLine(
                        color = threadColor,
                        start = Offset(neckLeft - 3.dp.toPx(), ty),
                        end = Offset(neckRight + 3.dp.toPx(), ty),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color.White.copy(alpha = if (isDark) 0.12f else 0.72f),
                        start = Offset(neckLeft + 6.dp.toPx(), ty - 0.8.dp.toPx()),
                        end = Offset(neckLeft + neckW * 0.45f, ty - 0.8.dp.toPx()),
                        strokeWidth = 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // 2.2 鼓腹玻璃罐身底色
                val outerJarPath = buildMasonJarBodyPath(
                    left = 2.dp.toPx(),
                    top = bodyTop,
                    width = size.width - 4.dp.toPx(),
                    height = bodyH
                )
                drawPath(
                    path = outerJarPath,
                    brush = Brush.verticalGradient(
                        colors = if (isDark) {
                            listOf(Color(0xFF1F2F27), Color(0xFF18251E), Color(0xFF131E18))
                        } else {
                            listOf(Color(0xFFF6FBF8), Color(0xFFECF4EF), Color(0xFFE1ECE5))
                        },
                        startY = bodyTop,
                        endY = bodyTop + bodyH
                    )
                )

                // 2.3 玻璃内壁果冻腔体（比外壁厚 6.5dp，展现通透玻璃壁厚）
                val wallPx = 6.5.dp.toPx()
                val innerJarPath = buildMasonJarBodyPath(
                    left = 2.dp.toPx() + wallPx,
                    top = bodyTop + 3.dp.toPx(),
                    width = size.width - 4.dp.toPx() - wallPx * 2f,
                    height = bodyH - wallPx - 4.dp.toPx()
                )

                // 果冻盛装矩形区域（留出顶部空气感，向下沉满鼓腹罐底）
                val headroomPx = 15.dp.toPx()
                val cavityLeft = 2.dp.toPx() + wallPx
                val cavityTop = bodyTop + headroomPx
                val cavityW = (size.width - 4.dp.toPx() - wallPx * 2f).coerceAtLeast(10f)
                val cavityH = (bodyH - headroomPx - wallPx - 2.dp.toPx()).coerceAtLeast(10f)

                val baseSize = Size(cavityW, cavityH)
                if (cache.baseSize != baseSize) {
                    cache.blocks = computeRandomizedJellyLayout(jellyInputs, cavityW, cavityH, seed = layoutSeed)
                    cache.baseSize = baseSize
                }
                val blocks = cache.blocks

                // 重力坠落挤压变形系数（入场/摇罐时果冻整体压扁弹起）
                val dropSquish = dropSquishAnim.value
                val phase = fluidPhaseState.value
                val pressStrength = pressWaveAnim.value
                val warpParams = JellyWarpParams(
                    cavityLeft = cavityLeft,
                    cavityTop = cavityTop + (1f - animationProgress.coerceIn(0f, 1f)) * cavityH * 0.25f + dropSquish * 6.dp.toPx(),
                    cavityW = cavityW,
                    cavityH = (cavityH * (1f - dropSquish * 0.10f)).coerceAtLeast(10f),
                    dpPx = dpPx,
                    p1 = wavePhases[0],
                    p2 = wavePhases[1],
                    p3 = wavePhases[2],
                    p4 = wavePhases[3],
                    phase = phase,
                    pressCenter = lastTapOffset,
                    pressStrength = pressStrength
                )
                cache.warp = warpParams

                // 在玻璃内腔裁剪下绘制所有互相挤压、垂坠、带流动感的无字彩色果冻
                clipPath(innerJarPath) {
                    val insetPx = 1.6.dp.toPx()
                    blocks.forEach { block ->
                        val catId = block.item.categoryId
                        val isSelected = selectedBucket == (catId ?: JELLY_OTHER_KEY)
                        val isDimmed = selectedHighlightCatId != null && !isSelected
                        val baseColor = Color(block.item.colorArgb)
                        val alphaMult = if (isDimmed) 0.42f else 1f

                        val topGlossColor = lerp(baseColor, Color.White, if (isDark) 0.20f else 0.25f)
                        val midBodyColor = lerp(baseColor, Color.White, if (isDark) 0.02f else 0.04f)
                        val bottomRichColor = lerp(baseColor, Color.Black, if (isDark) 0.24f else 0.16f)
                        val subGlowColor = lerp(baseColor, Color.White, if (isDark) 0.36f else 0.54f)

                        // 选中果冻略微饱满外扩并随挤压波轻颤
                        val selBoost = if (isSelected) 0.032f + 0.042f * pressStrength else 0f
                        val (polyPts, center) = buildWarpedJellyPolygon(block, warpParams, insetPx, selBoost)
                        val jellyPath = buildSmoothClosedPath(polyPts)

                        var minX = Float.MAX_VALUE
                        var maxX = -Float.MAX_VALUE
                        var minY = Float.MAX_VALUE
                        var maxY = -Float.MAX_VALUE
                        for (p in polyPts) {
                            if (p.x < minX) minX = p.x
                            if (p.x > maxX) maxX = p.x
                            if (p.y < minY) minY = p.y
                            if (p.y > maxY) maxY = p.y
                        }
                        val bW = (maxX - minX).coerceAtLeast(1f)
                        val bH = (maxY - minY).coerceAtLeast(1f)

                        // A. 果冻下方软接触压痕影（体现上方果冻的重量与挤压感）
                        drawPath(
                            path = jellyPath,
                            color = bottomRichColor.copy(alpha = 0.26f * alphaMult),
                            style = Stroke(width = 2.6.dp.toPx(), join = StrokeJoin.Round)
                        )

                        // B. 水润半透明果冻本体渐变（上清透、中鲜亮、下沉润显垂感）
                        drawPath(
                            path = jellyPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    topGlossColor.copy(alpha = (if (isDark) 0.90f else 0.92f) * alphaMult),
                                    midBodyColor.copy(alpha = (if (isDark) 0.88f else 0.89f) * alphaMult),
                                    bottomRichColor.copy(alpha = (if (isDark) 0.95f else 0.93f) * alphaMult)
                                ),
                                startY = minY,
                                endY = maxY
                            )
                        )

                        // C. 果冻内部立体水光（在单颗果冻轮廓内裁剪绘制）
                        clipPath(jellyPath) {
                            // 顶部湿润液膜高光
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = (if (isDark) 0.24f else 0.38f) * alphaMult),
                                        Color.Transparent
                                    ),
                                    startY = minY,
                                    endY = minY + bH * 0.36f
                                ),
                                topLeft = Offset(minX, minY),
                                size = Size(bW, bH * 0.38f)
                            )
                            // 底部次表面透光回弹柔光（表现透明果冻折射感）
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        subGlowColor.copy(alpha = (if (isDark) 0.22f else 0.32f) * alphaMult),
                                        Color.Transparent
                                    ),
                                    startY = minY + bH * 0.60f,
                                    endY = maxY
                                ),
                                topLeft = Offset(minX, minY + bH * 0.58f),
                                size = Size(bW, bH * 0.42f)
                            )

                            // 左上角可爱 Q 弹水光豆 + 小亮星
                            if (bW >= 26.dp.toPx() && bH >= 24.dp.toPx()) {
                                val gx = minX + bW * 0.16f
                                val gy = minY + bH * 0.16f
                                val gw = (bW * 0.24f).coerceIn(7.dp.toPx(), 18.dp.toPx())
                                val gh = 4.dp.toPx()
                                drawRoundRect(
                                    color = Color.White.copy(alpha = (if (isDark) 0.38f else 0.68f) * alphaMult),
                                    topLeft = Offset(gx, gy),
                                    size = Size(gw, gh),
                                    cornerRadius = CornerRadius(gh / 2f, gh / 2f)
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = (if (isDark) 0.32f else 0.60f) * alphaMult),
                                    radius = 1.9.dp.toPx(),
                                    center = Offset(gx + gw + 4.dp.toPx(), gy + gh * 0.5f)
                                )
                            }

                            // 缓慢飘动的悬浮微气泡（整数倍相位保证闭合椭圆轨道无缝循环）
                            if (bW >= 42.dp.toPx() && bH >= 38.dp.toPx()) {
                                val driftY = sin(phase + block.pieceId * 1.3f).toFloat() * 2.dp.toPx()
                                val driftX = cos(phase + block.pieceId * 1.3f).toFloat() * 1.4.dp.toPx()
                                val b1 = Offset(minX + bW * 0.76f + driftX, minY + bH * 0.28f + driftY)
                                drawCircle(
                                    color = Color.White.copy(alpha = (if (isDark) 0.20f else 0.34f) * alphaMult),
                                    radius = 2.6.dp.toPx(),
                                    center = b1
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = (if (isDark) 0.16f else 0.28f) * alphaMult),
                                    radius = 1.5.dp.toPx(),
                                    center = Offset(b1.x - 5.dp.toPx(), b1.y + 6.dp.toPx())
                                )
                            }

                            // 大块果冻中央极简软萌表情（无文字干扰，果冻纯萌治愈）
                            if (block.hasFace && bW >= 54.dp.toPx() && bH >= 46.dp.toPx()) {
                                val isLightBody = midBodyColor.luminance() > 0.48f
                                val faceInk = (if (isLightBody) Color(0xFF1A2820) else Color.White).copy(alpha = 0.66f * alphaMult)
                                val blush = Color(0xFFFF8A80).copy(alpha = (if (isLightBody) 0.45f else 0.55f) * alphaMult)
                                val fy = center.y + 2.dp.toPx()
                                val fx = center.x
                                // 小豆眼
                                drawCircle(color = faceInk, radius = 1.9.dp.toPx(), center = Offset(fx - 7.dp.toPx(), fy - 1.dp.toPx()))
                                drawCircle(color = faceInk, radius = 1.9.dp.toPx(), center = Offset(fx + 7.dp.toPx(), fy - 1.dp.toPx()))
                                // 软糯小腮红
                                drawOval(
                                    color = blush,
                                    topLeft = Offset(fx - 13.5.dp.toPx(), fy + 0.5.dp.toPx()),
                                    size = Size(5.2.dp.toPx(), 2.9.dp.toPx())
                                )
                                drawOval(
                                    color = blush,
                                    topLeft = Offset(fx + 8.3.dp.toPx(), fy + 0.5.dp.toPx()),
                                    size = Size(5.2.dp.toPx(), 2.9.dp.toPx())
                                )
                                // 微笑小嘴
                                val smile = Path().apply {
                                    moveTo(fx - 3.dp.toPx(), fy + 0.5.dp.toPx())
                                    quadraticTo(fx, fy + 3.8.dp.toPx(), fx + 3.dp.toPx(), fy + 0.5.dp.toPx())
                                }
                                drawPath(
                                    path = smile,
                                    color = faceInk,
                                    style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                        }

                        // D. 湿润果冻外圈折光轮廓（选中时高亮纯白光环）
                        drawPath(
                            path = jellyPath,
                            color = if (isSelected) Color.White.copy(alpha = 0.94f)
                            else Color.White.copy(alpha = (if (isDark) 0.24f else 0.48f) * alphaMult),
                            style = Stroke(width = if (isSelected) 2.2.dp.toPx() else 1.1.dp.toPx(), join = StrokeJoin.Round)
                        )
                    }
                }

                // 2.4 强烈玻璃容器质感叠加层（双层厚玻璃壁 + 弧肩高光带 + 右侧容量刻度线 + 厚底折射）
                // 左侧沿瓶肩向下弯曲的玻璃反光弧带
                val leftGlassArc = Path().apply {
                    moveTo(22.dp.toPx(), bodyTop + 16.dp.toPx())
                    cubicTo(
                        11.dp.toPx(), bodyTop + 26.dp.toPx(),
                        12.dp.toPx(), bodyTop + 48.dp.toPx(),
                        12.dp.toPx(), bodyTop + bodyH * 0.66f
                    )
                }
                drawPath(
                    path = leftGlassArc,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isDark) 0.24f else 0.72f),
                            Color.White.copy(alpha = if (isDark) 0.08f else 0.26f),
                            Color.Transparent
                        ),
                        startY = bodyTop + 14.dp.toPx(),
                        endY = bodyTop + bodyH * 0.70f
                    ),
                    style = Stroke(width = 5.5.dp.toPx(), cap = StrokeCap.Round)
                )
                // 左下玻璃高光小光点
                drawCircle(
                    color = Color.White.copy(alpha = if (isDark) 0.20f else 0.65f),
                    radius = 2.8.dp.toPx(),
                    center = Offset(13.dp.toPx(), bodyTop + bodyH * 0.73f)
                )

                // 右侧玻璃外壁容量刻度线（鲜明的透明量杯/糖果罐特征）
                val tickColor = if (isDark) Color.White.copy(alpha = 0.24f) else outlineColor.copy(alpha = 0.62f)
                for (tIdx in 0..3) {
                    val ty = bodyTop + bodyH * (0.28f + tIdx * 0.16f)
                    val tickLen = if (tIdx % 2 == 0) 11.dp.toPx() else 6.5.dp.toPx()
                    drawLine(
                        color = tickColor,
                        start = Offset(size.width - 13.dp.toPx() - tickLen, ty),
                        end = Offset(size.width - 13.dp.toPx(), ty),
                        strokeWidth = 1.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // 玻璃罐厚底折射光带
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = if (isDark) 0.16f else 0.62f),
                            Color.Transparent
                        )
                    ),
                    topLeft = Offset(size.width * 0.22f, bodyTop + bodyH - 7.5.dp.toPx()),
                    size = Size(size.width * 0.56f, 3.6.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )

                // 玻璃内壁细亮轮廓
                drawPath(
                    path = innerJarPath,
                    color = Color.White.copy(alpha = if (isDark) 0.10f else 0.60f),
                    style = Stroke(width = 1.1.dp.toPx())
                )
                // 玻璃外壁厚实轮廓描边
                drawPath(
                    path = outerJarPath,
                    brush = Brush.verticalGradient(
                        colors = if (isDark) {
                            listOf(
                                Color.White.copy(alpha = 0.30f),
                                outlineColor.copy(alpha = 0.56f),
                                primaryColor.copy(alpha = 0.36f)
                            )
                        } else {
                            listOf(
                                outlineColor.copy(alpha = 0.68f),
                                outlineColor.copy(alpha = 0.56f),
                                outlineColor.copy(alpha = 0.85f)
                            )
                        },
                        startY = bodyTop,
                        endY = bodyTop + bodyH
                    ),
                    style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round)
                )
                // 瓶颈左右竖线与底部平滑过渡
                drawLine(
                    color = if (isDark) Color.White.copy(alpha = 0.26f) else outlineColor.copy(alpha = 0.72f),
                    start = Offset(neckLeft, 0f),
                    end = Offset(neckLeft, bodyTop + 1.dp.toPx()),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = if (isDark) Color.White.copy(alpha = 0.26f) else outlineColor.copy(alpha = 0.72f),
                    start = Offset(neckRight, 0f),
                    end = Offset(neckRight, bodyTop + 1.dp.toPx()),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // 3. 罐底温和落地阴影
            Canvas(
                modifier = Modifier
                    .width(196.dp)
                    .height(10.dp)
            ) {
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            if (isDark) Color.Black.copy(alpha = 0.36f) else surfaceVariantColor.copy(alpha = 0.95f),
                            Color.Transparent
                        ),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = size.width / 2f
                    )
                )
            }
        }

        // 选中分类明细直达条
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
                        text = "¥${Money.formatCents(highlightCat.totalCents)}",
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

        // 底部可点果冻色点图例（颜色与罐内果冻一一对应）
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            jellyInputs.forEach { item ->
                val bucket = item.categoryId ?: JELLY_OTHER_KEY
                val isSel = selectedBucket == bucket
                val isDim = selectedBucket != null && !isSel
                val pct = item.truePercent
                Row(
                    modifier = Modifier
                        .alpha(if (isDim) 0.42f else 1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isSel) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            else Color.Transparent
                        )
                        .appleClickable(role = Role.RadioButton, pressedScale = 0.95f) {
                            onSelectCategory(if (isSel) null else bucket)
                        }
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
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
}

// =========================================================================
// 2. 划动式 12 个月收支走势图（曲线 / 净结余切换 + 均值基准线 + 拖拽准星）
// =========================================================================
@Composable
fun InteractiveMonthlyTrendCard(
    includeZeroExpenseMonths: Boolean,
    onIncludeZeroExpenseMonthsChange: (Boolean) -> Unit,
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
                    text = "近12月走势",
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

                // 实时跟手数值条（双行防折行布局，确保大额数字与游标滑动高度稳定）
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = ymLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "结余 ${if (focusedBal < 0) "-" else ""}¥${Money.formatCents(kotlin.math.abs(focusedBal))}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = if (focusedBal < 0) teaColors.expense else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "收 ¥${Money.formatCents(focused.incomeCents)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = teaColors.income,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "支 ¥${Money.formatCents(focused.expenseCents)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = teaColors.expense,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                val avgExpCents = remember(trendMonths, includeZeroExpenseMonths) {
                    monthlyExpenseAverage(trendMonths, includeZeroExpenseMonths)
                }
                val maxVal = trendMonths.maxOfOrNull { max(it.expenseCents, it.incomeCents) }?.coerceAtLeast(1L) ?: 1L
                val maxAbsBal = trendMonths.maxOfOrNull { kotlin.math.abs(it.incomeCents - it.expenseCents) }?.coerceAtLeast(1L) ?: 1L
                val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                val primaryColor = MaterialTheme.colorScheme.primary
                val surfaceColor = MaterialTheme.colorScheme.surface

                fun pickIndex(xPx: Float, widthPx: Float, padHPx: Float) {
                    val usableW = (widthPx - padHPx * 2f).coerceAtLeast(1f)
                    if (trendMonths.size <= 1) return
                    val norm = ((xPx - padHPx) / usableW).coerceIn(0f, 1f)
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
                                pickIndex(offset.x, size.width.toFloat(), 10.dp.toPx())
                            }
                        }
                        .pointerInput(trendMonths) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                pickIndex(change.position.x, size.width.toFloat(), 10.dp.toPx())
                            }
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    val padH = 10.dp.toPx()
                    val padV = 12.dp.toPx()
                    val usableW = (w - padH * 2f).coerceAtLeast(1f)
                    val usableH = (h - padV * 2f).coerceAtLeast(1f)
                    val stepX = usableW / (trendMonths.size - 1).coerceAtLeast(1)
                    val dashedEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                    if (mode == 0) {
                        // 参考虚线
                        for (i in 1..3) {
                            val y = padV + usableH * (i / 4f)
                            drawLine(
                                color = gridLineColor,
                                start = Offset(padH, y),
                                end = Offset(w - padH, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dashedEffect
                            )
                        }

                        // 月均支出基准虚线
                        if (avgExpCents > 0L) {
                            val avgY = h - padV - ((avgExpCents.toFloat() / maxVal) * usableH * animationProgress)
                            drawLine(
                                color = teaColors.warning.copy(alpha = 0.8f),
                                start = Offset(padH, avgY),
                                end = Offset(w - padH, avgY),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                            )
                        }

                        val expensePoints = trendMonths.mapIndexed { i, m ->
                            Offset(padH + i * stepX, h - padV - ((m.expenseCents.toFloat() / maxVal) * usableH * animationProgress))
                        }
                        val incomePoints = trendMonths.mapIndexed { i, m ->
                            Offset(padH + i * stepX, h - padV - ((m.incomeCents.toFloat() / maxVal) * usableH * animationProgress))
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
                        val fx = padH + safeIdx * stepX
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
                        // 净结余 0 轴双向柱状图（盈余向上、赤字向下，清晰分辨正负）
                        val zeroY = padV + usableH / 2f
                        val halfH = (usableH / 2f - 4.dp.toPx()).coerceAtLeast(1f)
                        // 上下对称虚线 + 居中 0 轴实线
                        drawLine(
                            color = gridLineColor,
                            start = Offset(padH, padV + usableH * 0.25f),
                            end = Offset(w - padH, padV + usableH * 0.25f),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashedEffect
                        )
                        drawLine(
                            color = gridLineColor,
                            start = Offset(padH, padV + usableH * 0.75f),
                            end = Offset(w - padH, padV + usableH * 0.75f),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashedEffect
                        )
                        drawLine(
                            color = gridLineColor.copy(alpha = 0.85f),
                            start = Offset(padH, zeroY),
                            end = Offset(w - padH, zeroY),
                            strokeWidth = 1.dp.toPx()
                        )

                        val barW = (usableW / trendMonths.size * 0.56f).coerceIn(8.dp.toPx(), 16.dp.toPx())
                        val neutralH = 3.dp.toPx()
                        trendMonths.forEachIndexed { idx, m ->
                            val bal = m.incomeCents - m.expenseCents
                            val cx = padH + idx * stepX
                            val left = (cx - barW / 2f).coerceIn(0f, (w - barW).coerceAtLeast(0f))
                            val isSel = idx == safeIdx
                            if (bal == 0L) {
                                drawRoundRect(
                                    color = gridLineColor.copy(alpha = if (isSel) 0.95f else 0.55f),
                                    topLeft = Offset(left, zeroY - neutralH / 2f),
                                    size = Size(barW, neutralH),
                                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                )
                            } else {
                                val ratio = (kotlin.math.abs(bal).toFloat() / maxAbsBal).coerceIn(0.08f, 1f) * animationProgress
                                val barH = (halfH * ratio).coerceAtLeast(4.dp.toPx())
                                val col = if (bal > 0L) teaColors.income else teaColors.expense
                                val top = if (bal > 0L) zeroY - barH else zeroY
                                drawRoundRect(
                                    color = col.copy(alpha = if (isSel) 1f else 0.36f),
                                    topLeft = Offset(left, top),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // X 轴月份标签（与画布 padH 对齐）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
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

                if (mode == 0) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).toggleable(
                                value = includeZeroExpenseMonths,
                                role = Role.Checkbox,
                                onValueChange = onIncludeZeroExpenseMonthsChange
                            ).padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = includeZeroExpenseMonths, onCheckedChange = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("计入零支出月", style = MaterialTheme.typography.labelMedium)
                        }
                        if (avgExpCents > 0L) {
                            Canvas(
                                modifier = Modifier
                                    .width(14.dp)
                                    .height(2.dp)
                            ) {
                                drawLine(
                                    color = teaColors.warning,
                                    start = Offset(0f, size.height / 2f),
                                    end = Offset(size.width, size.height / 2f),
                                    strokeWidth = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 2.5.dp.toPx()))
                                )
                            }
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "月均 ¥${Money.formatCents(avgExpCents)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = teaColors.warning
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(12.dp))
                Text("暂无数据", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    "每日收支",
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
internal data class SankeyNode(
    val id: String,
    val label: String,
    val amountCents: Long,
    val color: Color,
    val categoryId: Long? = null,
    val isSaving: Boolean = false
)

internal data class SankeySegmentLayout(
    val node: SankeyNode,
    val ly0: Float,
    val ly1: Float,
    val ry0: Float,
    val ry1: Float
)

internal class RibbonSpan(val start: Float, val end: Float) {
    val control1 = start + (end - start) * 0.46f
    val control2 = start + (end - start) * 0.54f

    fun hit(x: Float, y: Float, segments: List<SankeySegmentLayout>, tolerance: Float): SankeyNode? {
        // Extend the endpoints across the adjacent bars. Inside the ribbon invert its cubic x(t).
        var low = 0f
        var high = 1f
        repeat(16) {
            val t = (low + high) * 0.5f
            val u = 1f - t
            val curveX = u*u*u*start + 3f*u*t*(u*control1 + t*control2) + t*t*t*end
            if (curveX < x) low = t else high = t
        }
        val t = when { x <= start -> 0f; x >= end -> 1f; else -> (low + high) * 0.5f }
        val blend = t * t * (3f - 2f * t)
        var nearest: SankeyNode? = null
        var best = Float.POSITIVE_INFINITY
        for (seg in segments) {
            val top = seg.ly0 + (seg.ry0 - seg.ly0) * blend
            val bottom = seg.ly1 + (seg.ry1 - seg.ly1) * blend
            val distance = maxOf(top - y, y - bottom)
            if (distance <= 0f) return seg.node
            if (distance <= tolerance && distance < best) {
                best = distance
                nearest = seg.node
            }
        }
        return nearest
    }
}

private fun ribbonSpan(width: Float, leftBar: Float, rightBar: Float, inset: Float) =
    RibbonSpan(leftBar + inset, (width - rightBar - inset).coerceAtLeast(leftBar + inset + 1f))

private data class SankeyCanvasLayout(
    val leftStartY: Float,
    val leftTotalH: Float,
    val segments: List<SankeySegmentLayout>
)

private fun computeSankeyLayout(
    nodes: List<SankeyNode>,
    flowBaseTotal: Long,
    heightPx: Float,
    gapPx: Float,
    minSegH: Float
): SankeyCanvasLayout {
    val totalGap = gapPx * (nodes.size - 1).coerceAtLeast(0)
    val usableRightH = (heightPx - totalGap).coerceAtLeast(1f)
    val rawHeights = nodes.map { (it.amountCents.toFloat() / flowBaseTotal) }
    val rightHeights = rawHeights.map { max(minSegH, it * usableRightH) }
    val sumRight = rightHeights.sum()
    val rightScale = if (sumRight > usableRightH && sumRight > 0f) usableRightH / sumRight else 1f
    val scaledRightHeights = rightHeights.map { it * rightScale }

    val leftTotalH = scaledRightHeights.sum().coerceAtMost(heightPx)
    val leftStartY = (heightPx - leftTotalH) / 2f
    var leftAccY = leftStartY
    var rightAccY = ((heightPx - (scaledRightHeights.sum() + totalGap)) / 2f).coerceAtLeast(0f)

    val segments = nodes.mapIndexed { idx, node ->
        val segH = scaledRightHeights[idx]
        val ly0 = leftAccY
        val ly1 = ly0 + segH
        leftAccY = ly1

        val ry0 = rightAccY
        val ry1 = ry0 + segH
        rightAccY = ry1 + gapPx

        SankeySegmentLayout(node = node, ly0 = ly0, ly1 = ly1, ry0 = ry0, ry1 = ry1)
    }
    return SankeyCanvasLayout(leftStartY = leftStartY, leftTotalH = leftTotalH, segments = segments)
}

@OptIn(ExperimentalLayoutApi::class)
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
                        label = "其他",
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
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

            // 选中某条河流时按需浮现明细直达条
            AnimatedVisibility(visible = selectedNode != null) {
                selectedNode?.let { sel ->
                    val pctOfIncome = (sel.amountCents.toDouble() / periodIncomeCents.toDouble()) * 100.0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f))
                            .then(
                                if (sel.categoryId != null) {
                                    Modifier.appleClickable(role = Role.Button, pressedScale = 0.98f) {
                                        onDrillDownCategory(sel.categoryId)
                                    }
                                } else Modifier
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(sel.color)
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = if (sel.isSaving) {
                                    "净结余 · ¥${Money.formatCents(sel.amountCents)} (${String.format(Locale.getDefault(), "%.1f", pctOfIncome)}%)"
                                } else {
                                    "${sel.label} · ¥${Money.formatCents(sel.amountCents)} (${String.format(Locale.getDefault(), "%.1f", pctOfIncome)}%)"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (sel.categoryId != null) {
                            Spacer(modifier = Modifier.width(8.dp))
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

            // 全宽丝绸贝塞尔流向画布（左源总收入柱 -> 双色渐变丝绸流带 -> 右侧去向色柱）
            val canvasHeight = (nodes.size * 34).coerceIn(156, 216).dp
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(canvasHeight)
                    .pointerInput(nodes, flowBaseTotal, selectedNodeId) {
                        detectTapGestures { offset ->
                            val leftBarW = 12.dp.toPx()
                            val rightBarW = 10.dp.toPx()
                            val gapPx = 10.dp.toPx()
                            val minSegH = 10.dp.toPx()
                            val layout = computeSankeyLayout(
                                nodes = nodes,
                                flowBaseTotal = flowBaseTotal,
                                heightPx = size.height.toFloat(),
                                gapPx = gapPx,
                                minSegH = minSegH
                            )
                            val span = ribbonSpan(size.width.toFloat(), leftBarW, rightBarW, 2.dp.toPx())
                            val hit = span.hit(offset.x, offset.y, layout.segments, gapPx * 0.45f)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedNodeId = if (hit == null || selectedNodeId == hit.id) null else hit.id
                        }
                    }
            ) {
                val leftBarW = 12.dp.toPx()
                val rightBarW = 10.dp.toPx()
                val gapPx = 10.dp.toPx()
                val minSegH = 10.dp.toPx()
                val layout = computeSankeyLayout(
                    nodes = nodes,
                    flowBaseTotal = flowBaseTotal,
                    heightPx = size.height,
                    gapPx = gapPx,
                    minSegH = minSegH
                )

                val span = ribbonSpan(size.width, leftBarW, rightBarW, 2.dp.toPx())
                val x0 = span.start
                val x1 = span.end
                val cx1 = span.control1
                val cx2 = span.control2

                // 1. 先绘制非选中丝绸流带，再绘制选中流带置于顶层
                val orderedSegments = layout.segments.sortedBy { if (selectedNodeId == it.node.id) 1 else 0 }
                orderedSegments.forEach { seg ->
                    val node = seg.node
                    val isSel = selectedNodeId == node.id
                    val isDim = selectedNodeId != null && !isSel
                    val leftAlpha = when {
                        isSel -> 0.52f
                        isDim -> 0.08f
                        else -> 0.24f
                    }
                    val rightAlpha = when {
                        isSel -> 0.68f
                        isDim -> 0.11f
                        else -> 0.36f
                    }

                    val ribbonPath = Path().apply {
                        moveTo(x0, seg.ly0)
                        cubicTo(cx1, seg.ly0, cx2, seg.ry0, x1, seg.ry0)
                        lineTo(x1, seg.ry1)
                        cubicTo(cx2, seg.ry1, cx1, seg.ly1, x0, seg.ly1)
                        close()
                    }
                    drawPath(
                        path = ribbonPath,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                teaColors.income.copy(alpha = leftAlpha),
                                node.color.copy(alpha = (leftAlpha + rightAlpha) * 0.5f),
                                node.color.copy(alpha = rightAlpha)
                            ),
                            startX = x0,
                            endX = x1
                        )
                    )

                    // 选中流带叠加精致丝绸上下高光边
                    if (isSel) {
                        val topEdge = Path().apply {
                            moveTo(x0, seg.ly0)
                            cubicTo(cx1, seg.ly0, cx2, seg.ry0, x1, seg.ry0)
                        }
                        val botEdge = Path().apply {
                            moveTo(x0, seg.ly1)
                            cubicTo(cx1, seg.ly1, cx2, seg.ry1, x1, seg.ry1)
                        }
                        drawPath(
                            path = topEdge,
                            color = node.color.copy(alpha = 0.72f),
                            style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawPath(
                            path = botEdge,
                            color = node.color.copy(alpha = 0.50f),
                            style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                // 2. 左侧总收入源色柱（带柔润渐变与内高光）
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            teaColors.income.copy(alpha = 0.96f),
                            teaColors.income.copy(alpha = 0.78f)
                        ),
                        startY = layout.leftStartY,
                        endY = layout.leftStartY + layout.leftTotalH
                    ),
                    topLeft = Offset(0f, layout.leftStartY),
                    size = Size(leftBarW, layout.leftTotalH),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.24f),
                    topLeft = Offset(2.dp.toPx(), layout.leftStartY + 3.dp.toPx()),
                    size = Size(2.2.dp.toPx(), (layout.leftTotalH - 6.dp.toPx()).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )

                // 3. 右侧各去向色柱（选中时外晕高亮并微幅加厚）
                layout.segments.forEach { seg ->
                    val node = seg.node
                    val isSel = selectedNodeId == node.id
                    val isDim = selectedNodeId != null && !isSel
                    val segH = (seg.ry1 - seg.ry0).coerceAtLeast(2f)
                    val barW = if (isSel) rightBarW + 2.dp.toPx() else rightBarW
                    val barX = size.width - barW

                    if (isSel) {
                        drawRoundRect(
                            color = node.color.copy(alpha = 0.24f),
                            topLeft = Offset(barX - 2.dp.toPx(), seg.ry0 - 2.dp.toPx()),
                            size = Size(barW + 4.dp.toPx(), segH + 4.dp.toPx()),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }
                    drawRoundRect(
                        color = node.color.copy(alpha = if (isDim) 0.28f else 0.96f),
                        topLeft = Offset(barX, seg.ry0),
                        size = Size(barW, segH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }

            // 底部居中色点分类图例（与环形展示风格一致，仅展示颜色与分类名，不展示具体比例）
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                nodes.forEach { node ->
                    val isSel = selectedNodeId == node.id
                    val isDim = selectedNodeId != null && !isSel
                    Row(
                        modifier = Modifier
                            .alpha(if (isDim) 0.40f else 1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isSel) node.color.copy(alpha = 0.14f)
                                else Color.Transparent
                            )
                            .appleClickable(role = Role.RadioButton, pressedScale = 0.95f) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedNodeId = if (isSel) null else node.id
                            }
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(node.color)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = node.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
