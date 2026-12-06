package com.example.jizhang.ui.stats

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.jizhang.R
import com.example.jizhang.data.stats.BehaviorInsights
import com.example.jizhang.data.stats.BehaviorInsightsCalculator
import com.example.jizhang.data.stats.FrequentNoteItem
import com.example.jizhang.data.stats.LatteFactorInsight
import com.example.jizhang.data.stats.TimePatternInsight
import com.example.jizhang.data.stats.TimeSlotBucket
import com.example.jizhang.data.stats.YoYBaselineInsight
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.AppleSectionHeader
import com.example.jizhang.ui.common.LocalReducedMotion
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.theme.LocalTeaColors
import com.example.jizhang.util.Money
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun BehaviorInsightsBlock(
    insights: BehaviorInsights,
    onSelectLatteThreshold: (Long) -> Unit,
    onClickNoteKeyword: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 板块标题（统一 AppleSectionHeader）
        AppleSectionHeader(title = "消费行为洞察")

        // 1. 拿铁因子雷达（高频小额漏水）
        LatteFactorCard(
            latte = insights.latte,
            onSelectThreshold = onSelectLatteThreshold
        )

        // 2. 消费时段画像（工作日 vs 周末 + 深夜雷达）
        TimePatternCard(timePattern = insights.timePattern)

        // 3. 去年同期 / 近3月均值基线对比
        insights.yoyBaseline?.let { baseline ->
            YoYBaselineCard(baseline = baseline)
        }

        // 4. 高频备注 / 店铺排行 Top 5
        if (insights.topNotes.isNotEmpty()) {
            FrequentNotesCard(
                items = insights.topNotes,
                onClickKeyword = onClickNoteKeyword
            )
        }
    }
}

@Composable
private fun LatteFactorCard(
    latte: LatteFactorInsight,
    onSelectThreshold: (Long) -> Unit
) {
    AppleCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(LocalTeaColors.current.warning.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_insight_latte),
                            contentDescription = null,
                            modifier = Modifier.size(26.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "拿铁因子雷达",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // 阈值快捷切换 ¥20 / ¥30 / ¥50
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    BehaviorInsightsCalculator.LATTE_THRESHOLD_OPTIONS.forEach { opt ->
                        val selected = opt == latte.thresholdCents
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) LocalTeaColors.current.warning.copy(alpha = 0.18f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                )
                                .border(
                                    0.75.dp,
                                    if (selected) LocalTeaColors.current.warning else Color.Transparent,
                                    RoundedCornerShape(8.dp)
                                )
                                .appleClickable(role = Role.RadioButton) { onSelectThreshold(opt) }
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "≤¥${opt / 100}",
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) LocalTeaColors.current.warning else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (latte.count == 0) {
                Text(
                    text = "当期暂无单笔 ≤¥${latte.thresholdCents / 100} 的小额零碎支出",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = "¥${Money.formatCents(latte.totalCents)}",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum")
                        )
                        Text(
                            text = "${latte.count} 笔小额累计 · 占总支出 ${String.format("%.1f", latte.sharePercent)}%",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 占比条
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth((latte.sharePercent / 100f).coerceIn(0f, 1f))
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(LocalTeaColors.current.warning)
                    )
                }

                if (latte.topContributors.isNotEmpty()) {
                    // 去除嵌套小卡，改用 0.5dp 细分割线与 12sp 清晰排版分列
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.5.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        latte.topContributors.forEachIndexed { idx, item ->
                            if (idx > 0) {
                                Box(
                                    modifier = Modifier
                                        .width(0.5.dp)
                                        .height(30.dp)
                                        .background(MaterialTheme.colorScheme.outlineVariant)
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = if (idx == 0) 2.dp else 8.dp)
                            ) {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${item.count}笔 · ¥${Money.formatCents(item.totalCents)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimePatternCard(timePattern: TimePatternInsight) {
    AppleCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(LocalTeaColors.current.income.copy(alpha = 0.13f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_insight_clock),
                            contentDescription = null,
                            modifier = Modifier.size(26.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "消费时段画像",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                timePattern.weekendVsWeekdayPercent?.let { pct ->
                    val isHigher = pct >= 0.0
                    val badgeColor = if (isHigher) LocalTeaColors.current.expense else LocalTeaColors.current.income
                    val sign = if (isHigher) "+" else ""
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(badgeColor.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "周末日均 ${sign}${String.format("%.0f", pct)}%",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeColor
                        )
                    }
                }
            }

            // 工作日 vs 周末日均双栏
            val maxDaily = maxOf(timePattern.weekdayDailyAvgCents, timePattern.weekendDailyAvgCents, 1L).toFloat()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DayTypeBarRow(
                    label = "工作日日均",
                    subLabel = "${timePattern.weekdayDays}天 · 总¥${Money.formatCents(timePattern.weekdayTotalCents)}",
                    avgCents = timePattern.weekdayDailyAvgCents,
                    fraction = (timePattern.weekdayDailyAvgCents / maxDaily).coerceIn(0f, 1f),
                    barColor = LocalTeaColors.current.income
                )
                DayTypeBarRow(
                    label = "周末日均",
                    subLabel = "${timePattern.weekendDays}天 · 总¥${Money.formatCents(timePattern.weekendTotalCents)}",
                    avgCents = timePattern.weekendDailyAvgCents,
                    fraction = (timePattern.weekendDailyAvgCents / maxDaily).coerceIn(0f, 1f),
                    barColor = LocalTeaColors.current.warning
                )
            }

            AppleListDivider(startIndent = 0.dp)

            // 24 小时消费节律玫瑰钟盘（可点象限花瓣 + 笔数/均价详情联动）
            if (timePattern.buckets.isNotEmpty()) {
                PolarRhythmClockSection(buckets = timePattern.buckets)
            }

            // 深夜冲动消费提示条（22:00–02:00，已自动排除 00:00 周期账单）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (timePattern.lateNightCount > 0) LocalTeaColors.current.expense.copy(alpha = 0.10f)
                        else LocalTeaColors.current.income.copy(alpha = 0.08f)
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_insight_night),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    contentScale = ContentScale.Fit
                )
                val lateMsg = if (timePattern.lateNightCount > 0) {
                    "深夜 (22:00–02:00) 消费 ${timePattern.lateNightCount} 笔，共 ¥${Money.formatCents(timePattern.lateNightTotalCents)}（占 ${String.format("%.1f", timePattern.lateNightSharePercent)}%）"
                } else {
                    "深夜 (22:00–02:00) 零冲动消费，作息与钱包都很克制"
                }
                Text(
                    text = lateMsg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (timePattern.lateNightCount > 0) LocalTeaColors.current.expense else LocalTeaColors.current.income
                )
            }
        }
    }
}

@Composable
private fun PolarRhythmClockSection(buckets: List<TimeSlotBucket>) {
    val teaColors = LocalTeaColors.current
    val haptic = LocalHapticFeedback.current
    val isReducedMotion = LocalReducedMotion.current
    val defaultIndex = remember(buckets) {
        buckets.indices.maxByOrNull { buckets[it].totalCents } ?: 0
    }
    var selectedIdx by remember(buckets) { mutableIntStateOf(defaultIndex) }
    val safeIdx = selectedIdx.coerceIn(0, (buckets.size - 1).coerceAtLeast(0))
    val focused = buckets[safeIdx]
    val maxBucket = buckets.maxOfOrNull { it.totalCents }?.coerceAtLeast(1L)?.toFloat() ?: 1f
    val slotCount = buckets.size.coerceAtLeast(1)
    val sweepPerSlot = 360f / slotCount

    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val surfaceColor = MaterialTheme.colorScheme.surface

    val popAnim = remember { Animatable(1f) }
    LaunchedEffect(safeIdx, isReducedMotion) {
        if (isReducedMotion) {
            popAnim.snapTo(1f)
        } else {
            popAnim.snapTo(0f)
            popAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
            )
        }
    }
    val popFraction = popAnim.value

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 左侧：24 小时极坐标玫瑰钟盘
            Box(
                modifier = Modifier.size(164.dp),
                contentAlignment = Alignment.Center
            ) {
                // 四向钟点边界刻度标签（与四时段 22–05 / 05–11 / 11–17 / 17–22 顺时针严格对齐）
                Text(
                    text = "22",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
                Text(
                    text = "05",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
                Text(
                    text = "11",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
                Text(
                    text = "17",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterStart)
                )

                Canvas(
                    modifier = Modifier
                        .size(138.dp)
                        .pointerInput(buckets) {
                            detectTapGestures { offset ->
                                val dx = offset.x - size.width / 2f
                                val dy = offset.y - size.height / 2f
                                var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                                if (deg < 0f) deg += 360f
                                // 将 0..360 度映射至对应时段象限（顺时针 00->06->12->18）
                                val quadrant = ((deg / sweepPerSlot).toInt()).coerceIn(0, slotCount - 1)
                                // 约定 buckets 顺序为：上午/清晨(0), 午后(1), 傍晚(2), 深夜(3) -> 钟盘 06-12-18-00 顺时针对应
                                val mappedIdx = when (slotCount) {
                                    4 -> when (quadrant) {
                                        0 -> 3 // 00-06 深夜
                                        1 -> 0 // 06-12 清晨/上午
                                        2 -> 1 // 12-18 午间/午后
                                        else -> 2 // 18-24 傍晚
                                    }
                                    else -> quadrant
                                }
                                if (mappedIdx != selectedIdx) {
                                    selectedIdx = mappedIdx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        }
                ) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val maxR = size.minDimension / 2f - 4.dp.toPx()
                    val innerR = maxR * 0.42f
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                    // 同心虚线参考环
                    drawCircle(color = borderColor.copy(alpha = 0.65f), radius = maxR, center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx(), pathEffect = dashEffect))
                    drawCircle(color = borderColor.copy(alpha = 0.45f), radius = (maxR + innerR) / 2f, center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx(), pathEffect = dashEffect))

                    buckets.forEachIndexed { idx, bucket ->
                        // 钟盘象限起始角（Android Canvas 0° 在右侧 3 点钟方向，-90° 在顶部 00:00）
                        val startDeg = when (slotCount) {
                            4 -> when (idx) {
                                3 -> -90f   // 深夜 00-06 (右上)
                                0 -> 0f     // 清晨 06-12 (右下)
                                1 -> 90f    // 午间 12-18 (左下)
                                else -> 180f // 傍晚 18-24 (左上)
                            }
                            else -> -90f + idx * sweepPerSlot
                        }
                        val ratio = (bucket.totalCents.toFloat() / maxBucket).coerceIn(0.12f, 1f)
                        val isSel = idx == safeIdx
                        val outerR = innerR + (maxR - innerR - 6.dp.toPx()) * ratio + (if (isSel) 5.dp.toPx() * popFraction else 0f)
                        val petalColor = when {
                            bucket.isLateNight -> teaColors.expense
                            idx == 2 -> teaColors.warning
                            else -> teaColors.income
                        }

                        val gapDeg = 4f
                        val sDeg = startDeg + gapDeg
                        val swDeg = (sweepPerSlot - gapDeg * 2f).coerceAtLeast(10f)
                        val sRad = sDeg * PI / 180.0
                        val eRad = (sDeg + swDeg) * PI / 180.0
                        val rIn = innerR + 2.dp.toPx()

                        val path = Path().apply {
                            moveTo((cx + rIn * cos(sRad)).toFloat(), (cy + rIn * sin(sRad)).toFloat())
                            lineTo((cx + outerR * cos(sRad)).toFloat(), (cy + outerR * sin(sRad)).toFloat())
                            arcTo(
                                rect = Rect(cx - outerR, cy - outerR, cx + outerR, cy + outerR),
                                startAngleDegrees = sDeg,
                                sweepAngleDegrees = swDeg,
                                forceMoveTo = false
                            )
                            lineTo((cx + rIn * cos(eRad)).toFloat(), (cy + rIn * sin(eRad)).toFloat())
                            arcTo(
                                rect = Rect(cx - rIn, cy - rIn, cx + rIn, cy + rIn),
                                startAngleDegrees = sDeg + swDeg,
                                sweepAngleDegrees = -swDeg,
                                forceMoveTo = false
                            )
                            close()
                        }

                        drawPath(
                            path = path,
                            color = petalColor.copy(alpha = if (bucket.totalCents <= 0L) 0.10f else if (isSel) 0.85f else 0.34f)
                        )
                        if (isSel && bucket.totalCents > 0L) {
                            drawPath(
                                path = path,
                                color = petalColor,
                                style = Stroke(width = 1.5.dp.toPx())
                            )
                        }
                    }

                    // 中心瓷白表盘圆心
                    drawCircle(color = surfaceColor, radius = innerR, center = Offset(cx, cy))
                    drawCircle(color = borderColor.copy(alpha = 0.7f), radius = innerR, center = Offset(cx, cy), style = Stroke(width = 0.8.dp.toPx()))
                }

                // 表盘圆心聚焦文字
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = focused.label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (focused.isLateNight) teaColors.expense else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${String.format("%.0f", focused.sharePercent)}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // 右侧：当前时段详情 + 2×2 快选按钮
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val avgPerTx = if (focused.count > 0) focused.totalCents / focused.count else 0L
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${focused.label} ${focused.rangeHint}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "¥${Money.formatCents(focused.totalCents)}",
                        fontSize = 18.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        color = if (focused.isLateNight && focused.totalCents > 0L) teaColors.expense else MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = "${focused.count}笔 · 均 ¥${Money.formatCents(avgPerTx)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // 2×2 时段快选网格
                buckets.chunked(2).forEachIndexed { rowIdx, rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowItems.forEachIndexed { colIdx, b ->
                            val idx = rowIdx * 2 + colIdx
                            val isSel = idx == safeIdx
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        else Color.Transparent
                                    )
                                    .border(
                                        width = if (isSel) 1.dp else 0.75.dp,
                                        color = if (isSel) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                        else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .appleClickable(role = Role.RadioButton, pressedScale = 0.95f) {
                                        selectedIdx = idx
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = b.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (b.totalCents > 0L) "¥${Money.formatCents(b.totalCents)}" else "0",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayTypeBarRow(
    label: String,
    subLabel: String,
    avgCents: Long,
    fraction: Float,
    barColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(subLabel, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = "¥${Money.formatCents(avgCents)}/天",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun YoYBaselineCard(baseline: YoYBaselineInsight) {
    val isUp = baseline.deltaCents > 0L
    val accent = if (isUp) LocalTeaColors.current.expense else LocalTeaColors.current.income
    val pctText = baseline.growthPercent?.let { pct ->
        val sign = if (pct >= 0.0) "+" else ""
        "${sign}${String.format("%.1f", pct)}%"
    } ?: "--"

    AppleCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(LocalTeaColors.current.income.copy(alpha = 0.11f)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_insight_yoy),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    contentScale = ContentScale.Fit
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (baseline.isYoY) "${baseline.baselineLabel}同比" else "较${baseline.baselineLabel}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (!baseline.isYoY) {
                        Text(
                            text = "暂无去年数据",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${baseline.baselineLabel} ¥${Money.formatCents(baseline.baselineExpenseCents)} → 当期 ¥${Money.formatCents(baseline.currentExpenseCents)}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(horizontalAlignment = Alignment.End) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(accent.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = if (isUp) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = pctText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                val deltaPrefix = if (isUp) "+" else "-"
                Text(
                    text = "${deltaPrefix}¥${Money.formatCents(abs(baseline.deltaCents))}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}

@Composable
private fun FrequentNotesCard(
    items: List<FrequentNoteItem>,
    onClickKeyword: (String) -> Unit
) {
    AppleCard {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(LocalTeaColors.current.income.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_insight_merchant),
                            contentDescription = null,
                            modifier = Modifier.size(26.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "高频备注 / 店铺排行",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "点击看明细",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            items.forEachIndexed { idx, item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .appleClickable(role = Role.Button, pressedScale = 0.985f) {
                            onClickKeyword(item.keyword)
                        }
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val rankColor = when (idx) {
                        0 -> LocalTeaColors.current.warning
                        1 -> LocalTeaColors.current.income
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(rankColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${idx + 1}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = rankColor,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.keyword,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${item.count} 笔 · 均 ¥${Money.formatCents(item.avgCents)}" +
                                if (item.topCategoryName.isNotEmpty()) " · ${item.topCategoryName}" else "",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "¥${Money.formatCents(item.totalCents)}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    )
                }
                if (idx < items.lastIndex) {
                    AppleListDivider(startIndent = 50.dp)
                }
            }
        }
    }
}
