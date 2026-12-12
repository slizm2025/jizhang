package com.example.jizhang.ui.stats

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.jizhang.R
import com.example.jizhang.data.stats.TimePatternInsight
import com.example.jizhang.data.stats.TimeSlotBucket
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.formatShare
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.LocalReducedMotion
import com.example.jizhang.ui.theme.LocalTeaColors
import com.example.jizhang.util.Money
import kotlin.math.*

@Composable
internal fun TimePatternCard(timePattern: TimePatternInsight) {
    val tea = LocalTeaColors.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    AppleCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.ic_insight_clock), null, Modifier.size(26.dp))
                Spacer(Modifier.width(8.dp))
                Text("消费时段", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            if (timePattern.buckets.any { it.count > 0 || it.totalCents > 0 }) {
                RhythmPicker(timePattern.buckets)
            } else {
                Text("暂无分时消费记录", color = muted, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
            if (timePattern.lateNightCount > 0) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Image(painterResource(R.drawable.ic_insight_night), null, Modifier.size(20.dp))
                    Text("深夜 22–02 · ${timePattern.lateNightCount} 笔 · ¥${Money.formatCents(timePattern.lateNightTotalCents)} (${formatShare(timePattern.lateNightSharePercent.toDouble())})",
                        style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
            AppleListDivider(startIndent = 0.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("日均消费", Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                timePattern.weekendVsWeekdayPercent?.let {
                    Text("周末 ${String.format("%+.0f", it)}%", fontSize = 12.sp,
                        color = if (it >= 0) tea.expense else tea.income)
                }
            }
            val peak = maxOf(timePattern.weekdayDailyAvgCents, timePattern.weekendDailyAvgCents, 1L).toFloat()
            DailyComparison("工作日", timePattern.weekdayDays, timePattern.weekdayTotalCents,
                timePattern.weekdayDailyAvgCents, peak, tea.income)
            DailyComparison("周末", timePattern.weekendDays, timePattern.weekendTotalCents,
                timePattern.weekendDailyAvgCents, peak, tea.warning)
        }
    }
}

@Composable
private fun DailyComparison(label: String, days: Int, total: Long, average: Long, peak: Float, tint: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$label · ${days}天 · 共 ¥${Money.formatCents(total)}", Modifier.weight(1f).padding(end = 6.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (days == 0) "—" else "¥${Money.formatCents(average)}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(tint.copy(alpha = .12f))) {
            Spacer(Modifier.fillMaxWidth((average / peak).coerceIn(0f, 1f)).fillMaxHeight().background(tint, CircleShape))
        }
    }
}

@Composable
private fun RhythmPicker(buckets: List<TimeSlotBucket>) {
    var active by remember(buckets) { mutableIntStateOf(buckets.indices.maxBy { buckets[it].totalCents }) }
    val focus = buckets[active]
    val haptic = LocalHapticFeedback.current
    val choose: (Int) -> Unit = {
        active = it
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    val colors = MaterialTheme.colorScheme
    val palette = if (colors.surface.luminance() < .4f) {
        listOf(Color(0xFF81CEB4), Color(0xFFF3C77C), Color(0xFFF19D85), Color(0xFFA8B5EF))
    } else {
        listOf(Color(0xFF459A81), Color(0xFFD99B3F), Color(0xFFD7765B), Color(0xFF737FB6))
    }
    val scale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = maxWidth < 286.dp * scale.coerceAtLeast(1f)
        val dialSize = minOf(maxWidth * .5f, 190.dp)
        val choices: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().selectableGroup()) {
                buckets.forEachIndexed { i, slot ->
                    val selected = i == active
                    val tint = palette[i % palette.size]
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .background(if (selected) tint.copy(alpha = .16f) else Color.Transparent)
                            .selectable(selected, role = Role.RadioButton) { choose(i) }
                            .heightIn(min = 44.dp).padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Spacer(Modifier.size(7.dp).background(tint, CircleShape))
                        Text(slot.label, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                        Text("¥${Money.formatCents(slot.totalCents)}", Modifier.weight(1f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (selected) colors.onSurface else colors.onSurfaceVariant)
                    }
                }
            }
        }
        if (stacked) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RhythmDial(buckets, active, palette, choose, Modifier.size(180.dp))
                choices()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RhythmDial(buckets, active, palette, choose, Modifier.size(dialSize))
                Box(Modifier.weight(1f)) { choices() }
            }
        }
    }
    val average = focus.totalCents / focus.count.coerceAtLeast(1)
    Text("${focus.label} ${focus.rangeHint} · ¥${Money.formatCents(focus.totalCents)} · ${focus.count} 笔 · 均 ¥${Money.formatCents(average)}",
        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
}

@Composable
private fun RhythmDial(
    buckets: List<TimeSlotBucket>, active: Int, palette: List<Color>, choose: (Int) -> Unit, modifier: Modifier
) {
    // Midnight is at the top. The final interval crosses midnight.
    val starts = remember(buckets) {
        buckets.map { it.rangeHint.takeWhile(Char::isDigit).toFloatOrNull()?.times(15f) }
    }
    val peak = buckets.maxOf { it.totalCents }.coerceAtLeast(1L).toFloat()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val reduced = LocalReducedMotion.current
    val emphasis = buckets.indices.map { i ->
        animateFloatAsState(if (i == active) 1f else 0f, label = "slot emphasis")
    }
    val onChoose by rememberUpdatedState(choose)
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().pointerInput(buckets) {
            detectTapGestures { point ->
                val delta = point - Offset(size.width / 2f, size.height / 2f)
                if (delta.getDistance() !in size.width * .21f..size.width * .5f) return@detectTapGestures
                val degrees = (atan2(delta.y, delta.x) * 180f / PI.toFloat() + 450f) % 360f
                val index = starts.indexOfLast { it != null && degrees + .0001f >= it }
                onChoose(if (index < 0) buckets.lastIndex else index)
            }
        }) {
            val r = size.minDimension / 2f
            repeat(96) { tick ->
                val angle = tick * PI / 48 - PI / 2
                val unit = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                val major = tick % 12 == 0
                val hour = tick % 4 == 0
                val length = when { major -> .095f; hour -> .065f; else -> .032f }
                drawLine(muted.copy(alpha = if (major) .76f else if (hour) .45f else .21f),
                    center + unit * (r * (.99f - length)), center + unit * (r * .99f),
                    if (major) 1.5.dp.toPx() else .8.dp.toPx(), StrokeCap.Round)
            }
            buckets.forEachIndexed { i, slot ->
                val start = starts[i] ?: return@forEachIndexed
                val end = starts[(i + 1) % starts.size] ?: return@forEachIndexed
                val sweep = (if (end <= start) end + 360f else end) - start
                val tint = palette[i % palette.size]
                val pop = if (!reduced) emphasis[i].value else if (active == i) 1f else 0f
                fun band(inner: Float, outer: Float, alpha: Float) {
                    val radius = r * (inner + outer) / 2f
                    drawArc(tint.copy(alpha = alpha), start - 88f, (sweep - 4f).coerceAtLeast(0f), false,
                        center - Offset(radius, radius), Size(radius * 2, radius * 2),
                        style = Stroke(width = r * (outer - inner)))
                }
                band(.48f, .84f, .12f)
                if (slot.totalCents > 0) {
                    band(.48f, .52f + .28f * (slot.totalCents / peak) + .04f * pop, .57f + .43f * pop)
                }
                band(.855f, .88f, pop)
            }
        }
        val focus = buckets[active]
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(focus.label, color = muted, fontSize = 11.sp, lineHeight = 14.sp)
            Text(formatShare(focus.sharePercent.toDouble()), fontSize = 16.sp,
                lineHeight = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}
