package com.example.jizhang.ui.stats

import com.example.jizhang.data.db.dao.CategorySumRow
import com.example.jizhang.data.db.dao.MonthSumRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrendChartMathTest {
    @Test fun averageUsesSelectedDenominator() {
        val months = List(12) { MonthSumRow(it.toString(), if (it == 0) 120000L else 0L, 100L) }
        assertEquals(120000L, monthlyExpenseAverage(months, false))
        assertEquals(10000L, monthlyExpenseAverage(months, true))
        assertEquals(0L, monthlyExpenseAverage(months.drop(1), false))
        assertEquals(0L, monthlyExpenseAverage(emptyList(), true))
    }

    @Test fun tapMatchesVisibleAnimatedSector() {
        val rows = (1L..2L).map { CategorySumRow(it, "", "", 0, 50L, 1) }
        assertEquals(rows.last(), ringCategoryAt(rows, 100L, 0.5f, 135f))
        assertNull(ringCategoryAt(rows, 100L, 0.5f, 270f))
        assertNull(ringCategoryAt(rows, 100L, 0f, 0f))
        assertEquals(rows.first(), ringCategoryAt(rows, 100L, 1f, 135f))
        assertEquals(rows.first(), ringCategoryAt(rows, 100L, 1f, 360f))
    }
}
