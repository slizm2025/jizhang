package com.example.jizhang.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.jizhang.ui.theme.LocalTeaColors
import com.example.jizhang.util.Money
import kotlin.math.roundToInt

@Composable
internal fun DailyExpenseTrend(days: List<DayTrendItem>, progress: Float) {
    val tea = LocalTeaColors.current
    val colors = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val values = remember(days) { days.map { it.expenseCents } }
    val average = values.sum() / days.size
    var focus by remember(days) { mutableIntStateOf(days.lastIndex) }
    val day = days[focus]
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1.25f)) {
            Text("${day.date.monthValue}月${day.date.dayOfMonth}日", style = MaterialTheme.typography.labelMedium)
            Text("¥${Money.formatCents(day.expenseCents)}", fontFamily = FontFamily.Serif,
                fontSize = 23.sp, fontWeight = FontWeight.SemiBold, color = colors.primary)
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            Text("日均支出", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Text("¥${Money.formatCents(average)}", color = tea.warning, fontWeight = FontWeight.Medium)
        }
    }
    Spacer(Modifier.height(8.dp))
    fun pick(x: Float, width: Int, pad: Float) {
        val index = (((x - pad) / (width - 2 * pad).coerceAtLeast(1f)).coerceIn(0f, 1f) * days.lastIndex).roundToInt()
        if (index != focus) {
            focus = index
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    Canvas(Modifier.fillMaxWidth().height(148.dp)
        .pointerInput(days) { detectTapGestures { pick(it.x, size.width, 10.dp.toPx()) } }
        .pointerInput(days) { detectHorizontalDragGestures { change, _ ->
            change.consume()
            pick(change.position.x, size.width, 10.dp.toPx())
        } }) {
        drawTrendRibbon(values, emptyList(), focus, average, progress, colors.primary,
            tea.income, tea.warning, colors.surface, colors.onSurfaceVariant)
    }
    TrendTicks(days.map { it.dayLabel }, focus, minOf(6, days.size))
}

@Composable
internal fun TrendTicks(labels: List<String>, focused: Int, count: Int = labels.size) {
    val indices = (0 until count).map { (it * labels.lastIndex.toFloat() / (count - 1).coerceAtLeast(1)).roundToInt() }
    Layout(content = {
        indices.forEach { i ->
            Text(labels[i], fontSize = 11.sp, maxLines = 1,
                color = if (i == focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (i == focused) FontWeight.Bold else FontWeight.Normal)
        }
    }, modifier = Modifier.fillMaxWidth()) { children, constraints ->
        val items = children.map { it.measure(constraints.copy(minWidth = 0)) }
        val pad = 10.dp.toPx()
        val width = constraints.maxWidth
        layout(width, items.maxOfOrNull { it.height } ?: 0) {
            items.forEachIndexed { n, item ->
                val x = if (labels.size == 1) width / 2f else pad + indices[n] * (width - 2 * pad) / labels.lastIndex
                item.place((x - item.width / 2f).roundToInt(), 0)
            }
        }
    }
}

internal fun DrawScope.drawTrendRibbon(
    expenses: List<Long>, incomes: List<Long>, focused: Int, average: Long, progress: Float,
    expense: Color, income: Color, guide: Color, surface: Color, axis: Color
) {
    val pad = 10.dp.toPx()
    val bottom = size.height - 12.dp.toPx()
    val top = 12.dp.toPx()
    val peak = maxOf(expenses.maxOrNull() ?: 0L, incomes.maxOrNull() ?: 0L, 1L)
    val step = (size.width - pad * 2) / expenses.lastIndex.coerceAtLeast(1)
    fun x(i: Int) = if (expenses.size == 1) center.x else pad + i * step
    fun y(value: Long) = bottom - (bottom - top) * progress.coerceIn(0f, 1f) * value.toFloat() / peak
    for (i in expenses.indices) {
        drawCircle(axis.copy(alpha = .24f), 1.dp.toPx(), Offset(x(i), bottom))
    }
    drawLine(axis.copy(alpha = .24f), Offset(x(focused), top), Offset(x(focused), bottom), 1.dp.toPx())
    if (average > 0) {
        drawLine(guide.copy(alpha = .68f), Offset(pad, y(average)), Offset(size.width - pad, y(average)),
            1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
    }
    fun series(values: List<Long>, ink: Color) {
        val heights = values.map { y(it) }
        val path = Path().apply {
            moveTo(x(0), heights.first())
            for (i in 0 until values.lastIndex) {
                val a = heights[i]
                val b = heights[i + 1]
                cubicTo(x(i) + step / 3, a + trendSlope(heights, i) / 3,
                    x(i + 1) - step / 3, b - trendSlope(heights, i + 1) / 3, x(i + 1), b)
            }
        }
        val fill = Path().apply {
            addPath(path)
            lineTo(x(values.lastIndex), bottom)
            lineTo(x(0), bottom)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(ink.copy(alpha = .26f), ink.copy(alpha = .025f)), top, bottom))
        drawPath(path, ink, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    fun anchor(value: Long, ink: Color) {
        val p = Offset(x(focused), y(value))
        drawCircle(ink.copy(alpha = .15f), 9.dp.toPx(), p)
        drawCircle(surface, 5.4.dp.toPx(), p)
        drawCircle(ink, 3.6.dp.toPx(), p)
    }
    if (incomes.isNotEmpty()) series(incomes, income)
    series(expenses, expense)
    if (incomes.isNotEmpty()) anchor(incomes[focused], income)
    anchor(expenses[focused], expense)
}
