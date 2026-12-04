package com.example.jizhang.data.stats

import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.entity.RecordType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class BehaviorInsightsCalculatorTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private fun makeRecord(
        id: Long,
        amountCents: Long,
        dateTime: LocalDateTime,
        note: String = "",
        categoryName: String = "餐饮",
        type: Int = RecordType.EXPENSE
    ): RecordWithCategoryAndTags {
        val millis = dateTime.atZone(zone).toInstant().toEpochMilli()
        return RecordWithCategoryAndTags(
            id = id,
            ledgerId = 1L,
            categoryId = 10L,
            amountCents = amountCents,
            type = type,
            occurredAt = millis,
            note = note,
            imagePath = null,
            createdAt = millis,
            updatedAt = millis,
            categoryName = categoryName,
            categoryIcon = "🍜",
            categoryColor = 0xFF34875B.toInt(),
            parentCategoryId = 1L,
            parentCategoryName = "生活"
        )
    }

    @Test
    fun analyze_computesLatteFactorTimePatternFrequentNotesAndExcludesAutoMidnight() {
        // 2026-11-02 (周一) ~ 2026-11-08 (周日): 5个工作日 + 2个周末
        val from = LocalDate.of(2026, 11, 2).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = LocalDate.of(2026, 11, 9).atStartOfDay(zone).toInstant().toEpochMilli()
        val today = LocalDate.of(2026, 11, 8)

        val records = listOf(
            // 工作日早间小额咖啡（拿铁因子）
            makeRecord(1, 1800L, LocalDateTime.of(2026, 11, 2, 8, 30), note = "瑞幸咖啡"),
            makeRecord(2, 2200L, LocalDateTime.of(2026, 11, 3, 9, 10), note = "  瑞幸咖啡  "),
            // 工作日深夜 23:15 冲动消费
            makeRecord(3, 8800L, LocalDateTime.of(2026, 11, 4, 23, 15), note = "烧烤外卖"),
            // 00:00:00 整点自动周期房租 -> 应计入总支出与工作日，但不算深夜冲动消费
            makeRecord(4, 200_000L, LocalDateTime.of(2026, 11, 5, 0, 0, 0), note = "[周期] 房租"),
            // 周末大额聚餐
            makeRecord(5, 30_000L, LocalDateTime.of(2026, 11, 7, 19, 0), note = "朋友火锅"),
            // 收入记录应被过滤
            makeRecord(6, 500_000L, LocalDateTime.of(2026, 11, 5, 10, 0), note = "工资", type = RecordType.INCOME)
        )

        val insights = BehaviorInsightsCalculator.analyze(
            records = records,
            periodFromMillis = from,
            periodToMillis = to,
            latteThresholdCents = 3000L,
            samePeriodLastYearExpenseCents = 200_000L,
            yoyLabel = "去年同周",
            today = today,
            zoneId = zone
        )

        assertEquals(5, insights.totalExpenseCount)
        assertEquals(242_800L, insights.totalExpenseCents)

        // 拿铁因子：仅 #1 (1800) + #2 (2200) = 4000
        assertEquals(2, insights.latte.count)
        assertEquals(4000L, insights.latte.totalCents)
        assertEquals("瑞幸咖啡", insights.latte.topContributors.first().label)

        // 深夜冲动消费：仅 #3 (8800)，自动排除了 00:00:00 房租 #4
        assertEquals(1, insights.timePattern.lateNightCount)
        assertEquals(8800L, insights.timePattern.lateNightTotalCents)
        assertEquals(5, insights.timePattern.weekdayDays)
        assertEquals(2, insights.timePattern.weekendDays)
        assertEquals(30_000L, insights.timePattern.weekendTotalCents)
        assertEquals(15_000L, insights.timePattern.weekendDailyAvgCents)

        // 高频备注：瑞幸咖啡去空白归并后排第 1（2笔）
        assertEquals("瑞幸咖啡", insights.topNotes.first().keyword)
        assertEquals(2, insights.topNotes.first().count)
        assertEquals(4000L, insights.topNotes.first().totalCents)

        // 去年同期同比
        val yoy = insights.yoyBaseline
        assertNotNull(yoy)
        assertTrue(yoy!!.isYoY)
        assertEquals("去年同周", yoy.baselineLabel)
        assertEquals(42_800L, yoy.deltaCents)
    }

    @Test
    fun analyze_fallsBackToRecent3MonthAvgWhenNoLastYearData() {
        val from = LocalDate.of(2026, 12, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = LocalDate.of(2027, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val rec = makeRecord(1, 10_000L, LocalDateTime.of(2026, 12, 2, 12, 30), note = "午饭")

        val insights = BehaviorInsightsCalculator.analyze(
            records = listOf(rec),
            periodFromMillis = from,
            periodToMillis = to,
            samePeriodLastYearExpenseCents = 0L,
            recent3MonthAvgExpenseCents = 20_000L,
            today = LocalDate.of(2026, 12, 4),
            zoneId = zone
        )

        val baseline = insights.yoyBaseline
        assertNotNull(baseline)
        assertFalse(baseline!!.isYoY)
        assertEquals("近3月均值", baseline.baselineLabel)
        assertEquals(-10_000L, baseline.deltaCents)
        assertEquals(-50.0, baseline.growthPercent ?: 0.0, 0.01)
    }

    @Test
    fun analyze_handlesFutureWeekendExpenseAndAlignsLateNightShareDenominator() {
        // 2026-12-01 (周二) ~ 2026-12-31，today = 周五 12/4（尚未历经任何周末），用户提前记了一笔 12/5(周六) 支出
        val from = LocalDate.of(2026, 12, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = LocalDate.of(2027, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val records = listOf(
            makeRecord(1, 50_000L, LocalDateTime.of(2026, 12, 5, 19, 0), note = "周末预约聚餐"),
            makeRecord(2, 50_000L, LocalDateTime.of(2026, 12, 3, 23, 30), note = "夜宵"),
            makeRecord(3, 100_000L, LocalDateTime.of(2026, 12, 1, 0, 0), note = "房租 [周期自动]")
        )

        val insights = BehaviorInsightsCalculator.analyze(
            records = records,
            periodFromMillis = from,
            periodToMillis = to,
            today = LocalDate.of(2026, 12, 4),
            zoneId = zone
        )

        // 周末天数至少为 1，日均不应为 0
        assertEquals(1, insights.timePattern.weekendDays)
        assertEquals(50_000L, insights.timePattern.weekendDailyAvgCents)
        // 剔除自动入账房租后有效消费为 1000 元，夜宵 500 元占比应为 50%（与四时段分母一致）
        assertEquals(50f, insights.timePattern.lateNightSharePercent, 0.1f)
    }
}
