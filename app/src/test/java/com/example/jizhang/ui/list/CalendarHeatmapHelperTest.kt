package com.example.jizhang.ui.list

import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.util.DateRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

class CalendarHeatmapHelperTest {
    @Test
    fun dailyBarsMapToEqualWidthIntervalsAcrossMonthLengths() {
        for (days in 28..31) {
            val width = days * 10f
            for (i in 0 until days) {
                assertEquals(i, CalendarHeatmapHelper.dayIndexAt(i * 10f + 5f, width, days))
                assertEquals(i, CalendarHeatmapHelper.dayIndexAt(i * 10f, width, days))
            }
            assertEquals(0, CalendarHeatmapHelper.dayIndexAt(-8f, width, days))
            assertEquals(days - 1, CalendarHeatmapHelper.dayIndexAt(width, width, days))
        }
        assertNull(CalendarHeatmapHelper.dayIndexAt(0f, 0f, 31))
        assertNull(CalendarHeatmapHelper.dayIndexAt(0f, 320f, 0))
    }

    @Test
    fun refreshedGridUsesNewReferenceDateAcrossMonthBoundary() {
        val lastDay = LocalDate.of(2026, 12, 31)
        val month = YearMonth.from(lastDay)
        val before = CalendarHeatmapHelper.buildMonthGrid(month, emptyList(), lastDay)
        val after = CalendarHeatmapHelper.buildMonthGrid(month, emptyList(), lastDay.plusDays(1))
        assertEquals(before.referenceDate, before.weeks.flatten().filterNotNull().single { it.isToday }.date)
        assertEquals(LocalDate.of(2027, 1, 1), after.referenceDate)
        assertNull(after.weeks.flatten().filterNotNull().find { it.isToday })
    }

    private fun fakeRecord(
        id: Long,
        date: LocalDate,
        amountCents: Long,
        type: Int = RecordType.EXPENSE
    ): RecordWithCategoryAndTags {
        val millis = date.atTime(LocalTime.of(12, 0)).atZone(DateRange.zoneId).toInstant().toEpochMilli()
        return RecordWithCategoryAndTags(
            id = id,
            ledgerId = 1L,
            categoryId = 1L,
            amountCents = amountCents,
            type = type,
            occurredAt = millis,
            note = "",
            imagePath = null,
            createdAt = millis,
            updatedAt = millis,
            categoryName = "餐饮",
            parentCategoryId = null,
            parentCategoryName = null,
            categoryIcon = "🍜",
            categoryColor = 0xFF266A46.toInt()
        )
    }

    @Test
    fun buildMonthGrid_alignsMondayFirstAndCountsZeroSpendDaysUpToToday() {
        // 2026-12-01 是星期二，所以第一周索引 0 (周一) 为 null，索引 1 (周二) 为 1 号
        val ym = YearMonth.of(2026, 12)
        val today = LocalDate.of(2026, 12, 5)
        val records = listOf(
            fakeRecord(1L, LocalDate.of(2026, 12, 1), 20_00L),   // 低消费
            fakeRecord(2L, LocalDate.of(2026, 12, 3), 200_00L),  // 峰值消费
            fakeRecord(3L, LocalDate.of(2026, 12, 4), 500_00L, RecordType.INCOME) // 仅收入，当日仍算零消费日
        )

        val grid = CalendarHeatmapHelper.buildMonthGrid(ym, records, today)
        assertNull(grid.weeks[0][0])
        assertEquals(1, grid.weeks[0][1]?.dayOfMonth)
        assertEquals(SpendHeatLevel.LOW, grid.weeks[0][1]?.heatLevel)

        // 12/2, 12/4, 12/5 三天支出为 0 且 <= today，应计为 3 天零消费打卡，且 12/4-12/5 连签 2 天
        assertEquals(3, grid.zeroSpendDaysCount)
        assertEquals(2, grid.zeroSpendStreakDays)
        assertEquals(2, grid.spendDaysCount)
        assertEquals(200_00L, grid.maxDailyExpenseCents)

        // 12/3 为峰值消费
        assertEquals(SpendHeatLevel.PEAK, grid.weeks[0][3]?.heatLevel)
        // 12/4 有收入但无支出：零消费 + incomeCents = 500_00
        assertEquals(SpendHeatLevel.ZERO_SPEND, grid.weeks[0][4]?.heatLevel)
        assertEquals(500_00L, grid.weeks[0][4]?.incomeCents)
        // 12/6 是未来日期
        assertEquals(SpendHeatLevel.FUTURE, grid.weeks[0][6]?.heatLevel)
    }

    @Test
    fun formatCompactExpense_formatsCleanlyForNarrowCells() {
        assertEquals("", CalendarHeatmapHelper.formatCompactExpense(0L))
        assertEquals("0.01", CalendarHeatmapHelper.formatCompactExpense(1L))
        assertEquals("0.09", CalendarHeatmapHelper.formatCompactExpense(9L))
        assertEquals("0.5", CalendarHeatmapHelper.formatCompactExpense(50L))
        assertEquals("9.5", CalendarHeatmapHelper.formatCompactExpense(9_50L))
        assertEquals("25", CalendarHeatmapHelper.formatCompactExpense(25_00L))
        assertEquals("128", CalendarHeatmapHelper.formatCompactExpense(128_90L))
        assertEquals("1.2w", CalendarHeatmapHelper.formatCompactExpense(12_000_00L))
    }
}
