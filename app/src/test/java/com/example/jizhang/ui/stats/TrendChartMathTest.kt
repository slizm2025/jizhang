package com.example.jizhang.ui.stats

import com.example.jizhang.data.db.dao.CategorySumRow
import com.example.jizhang.data.db.dao.MonthSumRow
import com.example.jizhang.ui.common.formatShare
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrendChartMathTest {
    @Test fun curveStaysFlatAtExtremaAndZeroRuns() {
        assertEquals(0f, trendSlope(listOf(12f), 0), 0f)
        val series = listOf(0f, 0f, 100f, 0f, 0f)
        series.indices.forEach { assertEquals(0f, trendSlope(series, it), 0f) }
    }

    @Test fun curveControlsStayWithinEachObservedInterval() {
        val points = listOf(0f, 1f, 400f, 402f, 405f, 3f, 1f, 0f)
        points.zipWithNext().forEachIndexed { i, (a, b) ->
            val bounds = minOf(a, b)..maxOf(a, b)
            check(a + trendSlope(points, i) / 3 in bounds)
            check(b - trendSlope(points, i + 1) / 3 in bounds)
        }
    }

    @Test fun smallSharesAreNotRoundedToZero() {
        assertEquals("<0.1%", formatShare(0.01, Locale.US))
        assertEquals("0.4%", formatShare(0.4, Locale.US))
        assertEquals("42%", formatShare(42.0, Locale.US))
    }

    @Test fun categoryBucketsKeepAmountsAndCounts() {
        val rows = (1L..9L).map { CategorySumRow(it, "C$it", "", 0, 100L - it, 2) }
        assertEquals(rows.take(6), chartCategories(rows.take(6), 42))
        val sectors = chartCategories(rows, 42)
        assertEquals(rows.take(6), sectors.dropLast(1))
        assertEquals(OTHER_CATEGORY_KEY, sectors.last().categoryId)
        assertEquals("其余分类", sectors.last().categoryName)
        assertEquals(6, sectors.last().cnt)
        assertEquals(rows.sumOf { it.totalCents }, sectors.sumOf { it.totalCents })
        assertEquals(sectors.last(), ringCategoryAt(sectors, rows.sumOf { it.totalCents }, 1f, 300f))
    }

    @Test fun gapsAreNotTappableAndTinySectorsRemainSelectable() {
        val tiny = CategorySumRow(1, "A", "", 0, 1L, 1)
        val rows = listOf(tiny, tiny.copy(categoryId = 2L, totalCents = 999L))
        assertEquals(tiny, ringCategoryAt(rows, 1000, 1f, 0.1f))
        assertNull(ringCategoryAt(rows, 1000, 1f, 0.35f))
        assertNull(ringCategoryAt(rows, 1000, 1f, 359f))
        assertEquals(tiny, ringCategoryAt(listOf(tiny), 1, 1f, 359f))
    }

    @Test fun dailyAverageCountsElapsedCalendarDaysIncludingToday() {
        val zone = ZoneId.of("America/New_York")
        val march = LocalDate.of(2026, 3, 1)
        val from = march.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = march.plusMonths(1).atStartOfDay(zone).toInstant().toEpochMilli()
        assertEquals(1L, periodDays(from, to, zone, march))
        assertEquals(10L, periodDays(from, to, zone, march.plusDays(9)))
        assertEquals(31L, periodDays(from, to, zone, march.plusMonths(1)))
    }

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
