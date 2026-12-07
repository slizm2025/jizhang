package com.example.jizhang.ui.stats

import com.example.jizhang.data.db.dao.CategorySumRow
import com.example.jizhang.data.db.dao.MonthSumRow

internal fun monthlyExpenseAverage(months: List<MonthSumRow>, includeZero: Boolean): Long {
    val count = if (includeZero) months.size else months.count { it.expenseCents > 0L }
    return if (count == 0) 0L else months.sumOf { it.expenseCents } / count
}

internal fun ringSweep(row: CategorySumRow, total: Long, progress: Float): Float =
    if (total > 0) row.totalCents.toFloat() / total * 360f * progress else 0f

internal fun ringCategoryAt(rows: List<CategorySumRow>, total: Long, progress: Float, angle: Float): CategorySumRow? {
    val normalizedAngle = if (angle >= 360f) angle % 360f else if (angle < 0f) (angle % 360f + 360f) % 360f else angle
    var start = 0f
    for (row in rows) {
        val sweep = ringSweep(row, total, progress)
        val end = start + sweep
        if (sweep > 0.5f && normalizedAngle >= start && normalizedAngle < end) return row
        start = end
    }
    return null
}
