package com.example.jizhang.ui.stats

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
import com.example.jizhang.data.stats.YoYBaselineInsight
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.AppleSectionHeader
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.theme.LocalTeaColors
import com.example.jizhang.util.Money
import kotlin.math.abs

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

            // 4 时段柱状迷你分布
            val maxBucket = timePattern.buckets.maxOfOrNull { it.totalCents }?.coerceAtLeast(1L)?.toFloat() ?: 1f
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                timePattern.buckets.forEach { bucket ->
                    val heightFraction = (bucket.totalCents / maxBucket).coerceIn(0.08f, 1f)
                    val barColor = if (bucket.isLateNight && bucket.totalCents > 0L) LocalTeaColors.current.expense else LocalTeaColors.current.income
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (bucket.totalCents > 0L) "¥${Money.formatCents(bucket.totalCents)}" else "0",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (bucket.totalCents > 0L) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .height(46.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height((46f * if (bucket.totalCents > 0L) heightFraction else 0.08f).dp)
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                    .background(
                                        if (bucket.totalCents > 0L) barColor.copy(alpha = 0.78f)
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(bucket.label, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Text(bucket.rangeHint, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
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
