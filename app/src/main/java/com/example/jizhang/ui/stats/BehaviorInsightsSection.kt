package com.example.jizhang.ui.stats

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import com.example.jizhang.data.stats.YoYBaselineInsight
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.formatShare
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
        AppleSectionHeader(title = "消费洞察")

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
    val colors = MaterialTheme.colorScheme
    AppleCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val compact = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f
            val thresholds: @Composable () -> Unit = {
                Row(
                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                        .background(colors.primary.copy(alpha = 0.08f)).padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    BehaviorInsightsCalculator.LATTE_THRESHOLD_OPTIONS.forEach { opt ->
                        val selected = opt == latte.thresholdCents
                        Text(
                            text = "≤¥${opt / 100}",
                            modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                .background(if (selected) colors.primary else Color.Transparent)
                                .semantics { this.selected = selected }
                                .appleClickable(role = Role.RadioButton) { onSelectThreshold(opt) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) colors.onPrimary else colors.onSurfaceVariant
                        )
                    }
                }
            }
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                val stacked = compact || maxWidth < 268.dp
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "拿铁因子",
                            modifier = Modifier.weight(1f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface
                        )
                        if (!stacked) thresholds()
                    }
                    if (stacked) {
                        Spacer(Modifier.height(8.dp))
                        thresholds()
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (latte.count == 0) {
                        Text("暂无小额支出", color = colors.onSurfaceVariant, fontSize = 13.sp)
                    } else {
                        Text(
                            "${latte.count} 笔小额支出 · 笔均 ¥${Money.formatCents((latte.totalCents + latte.count / 2) / latte.count)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        Text(
                            "¥${Money.formatCents(latte.totalCents)}",
                            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Serif, fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface
                        )
                        Text(
                            "占总支出 ${formatShare(latte.sharePercent.toDouble())}",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                LatteVisual(latte.sharePercent / 100f, Modifier.fillMaxWidth(0.32f).size(92.dp))
            }
            if (latte.count > 0 && latte.topContributors.isNotEmpty()) {
                AppleListDivider(startIndent = 0.dp)
                val palette = listOf(colors.primary, LocalTeaColors.current.warning, LocalTeaColors.current.expense)
                latte.topContributors.forEachIndexed { index, item ->
                    val share = (item.totalCents.toFloat() / latte.totalCents.coerceAtLeast(1L)).coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(item.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurface)
                            Text("${item.count} 笔", Modifier.padding(horizontal = 10.dp),
                                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            Text("¥${Money.formatCents(item.totalCents)}", fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
                        }
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(colors.onSurface.copy(alpha = .055f))) {
                            Spacer(Modifier.fillMaxWidth(share).height(4.dp).clip(CircleShape).background(palette[index]))
                        }
                    }
                }
            }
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
                Text(
                    text = if (baseline.isYoY) "${baseline.baselineLabel}同比" else "较${baseline.baselineLabel}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "¥${Money.formatCents(baseline.baselineExpenseCents)} → ¥${Money.formatCents(baseline.currentExpenseCents)}",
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
