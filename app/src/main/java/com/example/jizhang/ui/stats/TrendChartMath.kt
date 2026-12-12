package com.example.jizhang.ui.stats

import com.example.jizhang.data.db.dao.CategorySumRow
import com.example.jizhang.data.db.dao.MonthSumRow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

internal fun periodDays(from: Long, to: Long, zone: ZoneId, today: LocalDate = LocalDate.now(zone)): Long {
    val start = Instant.ofEpochMilli(from).atZone(zone).toLocalDate()
    val end = Instant.ofEpochMilli(to).atZone(zone).toLocalDate()
    val until = if (today >= start) minOf(end, today.plusDays(1)) else end
    return ChronoUnit.DAYS.between(start, until).coerceAtLeast(1L)
}

internal fun monthlyExpenseAverage(months: List<MonthSumRow>, includeZero: Boolean): Long {
    val count = if (includeZero) months.size else months.count { it.expenseCents > 0L }
    return if (count == 0) 0L else months.sumOf { it.expenseCents } / count
}

// Harmonic tangents keep each cubic segment inside its two observed values.
internal fun trendSlope(points: List<Float>, index: Int): Float {
    if (points.size <= 1) return 0f
    if (index == 0) return points[1] - points[0]
    if (index == points.lastIndex) return points[index] - points[index - 1]
    val left = points[index] - points[index - 1]
    val right = points[index + 1] - points[index]
    return if (left * right <= 0f) 0f else 2f * left * right / (left + right)
}

internal const val OTHER_CATEGORY_KEY = Long.MIN_VALUE
internal const val CHART_CATEGORY_LIMIT = 6

internal fun chartCategories(rows: List<CategorySumRow>, otherColor: Int): List<CategorySumRow> {
    if (rows.size <= CHART_CATEGORY_LIMIT) return rows
    val tail = rows.drop(CHART_CATEGORY_LIMIT)
    return rows.take(CHART_CATEGORY_LIMIT) + CategorySumRow(
        OTHER_CATEGORY_KEY, "其余分类", "", otherColor, tail.sumOf { it.totalCents }, tail.sumOf { it.cnt }
    )
}

// Leave a small seam without erasing narrow sectors.
internal fun ringGap(sweep: Float, count: Int): Float =
    if (count <= 1) 0f else minOf(1.8f, sweep * 0.25f)

internal fun ringSweep(row: CategorySumRow, total: Long, progress: Float): Float =
    if (total > 0) row.totalCents.toFloat() / total * 360f * progress else 0f

internal fun ringCategoryAt(rows: List<CategorySumRow>, total: Long, progress: Float, angle: Float): CategorySumRow? {
    val normalizedAngle = if (angle >= 360f) angle % 360f else if (angle < 0f) (angle % 360f + 360f) % 360f else angle
    var start = 0f
    for (row in rows) {
        val sweep = ringSweep(row, total, progress)
        val end = start + sweep
        if (normalizedAngle >= start && normalizedAngle < end - ringGap(sweep, rows.size)) return row
        start = end
    }
    return null
}
