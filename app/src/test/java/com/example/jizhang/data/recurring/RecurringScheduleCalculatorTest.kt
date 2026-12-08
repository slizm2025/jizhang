package com.example.jizhang.data.recurring

import com.example.jizhang.data.db.entity.RecordType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class RecurringScheduleCalculatorTest {

    @Test fun longPausedScheduleKeepsItsPhase() {
        val first = LocalDate.of(2010, 1, 1)
        val bill = RecurringBill(title = "rent", amountCents = 100, ledgerId = 1, categoryId = 1,
            frequency = RecurrenceFrequency.DAILY, interval = 2, nextDueEpochDay = first.toEpochDay())
        val start = first.plusDays(10001)
        assertEquals(listOf(start.plusDays(1), start.plusDays(3)),
            RecurringScheduleCalculator.occurrencesInWindow(bill, start, start.plusDays(4)))
    }

    @Test
    fun advanceDate_preservesMonthEndAnchorAcrossShortMonths() {
        val jan31 = LocalDate.of(2026, 1, 31)
        val feb = RecurringScheduleCalculator.advanceDate(jan31, RecurrenceFrequency.MONTHLY, 1, anchorDayOfMonth = 31)
        assertEquals(LocalDate.of(2026, 2, 28), feb)

        val mar = RecurringScheduleCalculator.advanceDate(feb, RecurrenceFrequency.MONTHLY, 1, anchorDayOfMonth = 31)
        assertEquals(LocalDate.of(2026, 3, 31), mar)

        val apr = RecurringScheduleCalculator.advanceDate(mar, RecurrenceFrequency.MONTHLY, 1, anchorDayOfMonth = 31)
        assertEquals(LocalDate.of(2026, 4, 30), apr)
    }

    @Test
    fun advanceDate_handlesLeapYearYearlyAndMultiInterval() {
        val feb29 = LocalDate.of(2024, 2, 29)
        val nextYear = RecurringScheduleCalculator.advanceDate(feb29, RecurrenceFrequency.YEARLY, 1, anchorDayOfMonth = 29)
        assertEquals(LocalDate.of(2025, 2, 28), nextYear)

        val nextLeap = RecurringScheduleCalculator.advanceDate(feb29, RecurrenceFrequency.YEARLY, 4, anchorDayOfMonth = 29)
        assertEquals(LocalDate.of(2028, 2, 29), nextLeap)

        val biWeekly = RecurringScheduleCalculator.advanceDate(LocalDate.of(2026, 12, 1), RecurrenceFrequency.WEEKLY, 2)
        assertEquals(LocalDate.of(2026, 12, 15), biWeekly)
    }

    @Test
    fun monthlyNormalizedCents_normalizesAllFrequencies() {
        // 每年 ¥120.00 -> 每月 ¥10.00
        assertEquals(10_00L, RecurringScheduleCalculator.monthlyNormalizedCents(120_00L, RecurrenceFrequency.YEARLY, 1))
        // 每 3 个月 ¥90.00 -> 每月 ¥30.00
        assertEquals(30_00L, RecurringScheduleCalculator.monthlyNormalizedCents(90_00L, RecurrenceFrequency.MONTHLY, 3))
        // 每日 ¥10.00 -> 每月 ¥300.00
        assertEquals(300_00L, RecurringScheduleCalculator.monthlyNormalizedCents(10_00L, RecurrenceFrequency.DAILY, 1))
        // 每周 ¥70.00 -> 约 4.348 周/月 -> 约 ¥304.38
        val weeklyMonthly = RecurringScheduleCalculator.monthlyNormalizedCents(70_00L, RecurrenceFrequency.WEEKLY, 1)
        assertEquals(304_38L, weeklyMonthly)
    }

    @Test
    fun calculateSummary_computesMonthlyCostUpcoming30DaysAndPendingCount() {
        val today = LocalDate.of(2026, 12, 4)
        val bills = listOf(
            // 月付 AI 订阅，3天后到期
            RecurringBill(
                id = "ai",
                title = "Claude Pro",
                type = RecordType.EXPENSE,
                amountCents = 145_00L,
                ledgerId = 1L,
                categoryId = 10L,
                frequency = RecurrenceFrequency.MONTHLY,
                nextDueEpochDay = today.plusDays(3).toEpochDay(),
                autoRecord = true,
                enabled = true
            ),
            // 年付 VPS，逾期1天且需手动确认
            RecurringBill(
                id = "vps",
                title = "VPS 年付",
                type = RecordType.EXPENSE,
                amountCents = 120_00L,
                ledgerId = 1L,
                categoryId = 11L,
                frequency = RecurrenceFrequency.YEARLY,
                nextDueEpochDay = today.minusDays(1).toEpochDay(),
                autoRecord = false,
                enabled = true
            ),
            // 月度生活费入账，10天后到账
            RecurringBill(
                id = "allowance",
                title = "生活费",
                type = RecordType.INCOME,
                amountCents = 2000_00L,
                ledgerId = 1L,
                categoryId = 20L,
                frequency = RecurrenceFrequency.MONTHLY,
                nextDueEpochDay = today.plusDays(10).toEpochDay(),
                autoRecord = true,
                enabled = true
            ),
            // 已暂停的订阅，不应计入汇总
            RecurringBill(
                id = "paused",
                title = "已停用服务",
                type = RecordType.EXPENSE,
                amountCents = 99_00L,
                ledgerId = 1L,
                categoryId = 10L,
                frequency = RecurrenceFrequency.MONTHLY,
                nextDueEpochDay = today.plusDays(1).toEpochDay(),
                autoRecord = false,
                enabled = false
            )
        )

        val summary = RecurringScheduleCalculator.calculateSummary(bills, today)
        assertEquals(3, summary.activeCount)
        assertEquals(2, summary.enabledExpenseCount)
        assertEquals(1, summary.enabledIncomeCount)
        // 月均固定支出 = 145 + 120/12 = 155 元
        assertEquals(155_00L, summary.monthlyNormalizedExpenseCents)
        assertEquals(2000_00L, summary.monthlyNormalizedIncomeCents)
        // 未来30天预计支出：AI 在 +3 天发生 1 次（VPS 已逾期在 yesterday，下次在明年）
        assertEquals(145_00L, summary.upcoming30DaysExpenseCents)
        assertEquals(2000_00L, summary.upcoming30DaysIncomeCents)
        assertEquals(1, summary.duePendingCount)
        assertEquals(1, summary.dueSoonCount)
    }

    @Test
    fun formatCountdown_distinguishesPendingAutoAndSoon() {
        val today = LocalDate.of(2026, 12, 4).toEpochDay()
        val overdueManual = RecurringScheduleCalculator.formatCountdown(today - 2, today, autoRecord = false)
        assertEquals(CountdownUrgency.OVERDUE_PENDING, overdueManual.urgency)
        assertEquals("逾期 2 天", overdueManual.text)

        val todayAuto = RecurringScheduleCalculator.formatCountdown(today, today, autoRecord = true)
        assertEquals(CountdownUrgency.DUE_TODAY, todayAuto.urgency)
        assertEquals("今天", todayAuto.text)

        val in5Days = RecurringScheduleCalculator.formatCountdown(today + 5, today, autoRecord = true)
        assertEquals(CountdownUrgency.SOON, in5Days.urgency)
        assertEquals("5 天后", in5Days.text)

        val in20Days = RecurringScheduleCalculator.formatCountdown(today + 20, today, autoRecord = true)
        assertEquals(CountdownUrgency.NORMAL, in20Days.urgency)
        assertEquals("20 天后", in20Days.text)
    }

    @Test
    fun cycleProgressRatio_scalesFromStartToDueDate() {
        val due = LocalDate.of(2026, 12, 31)
        val mid = LocalDate.of(2026, 12, 16)
        val progress = RecurringScheduleCalculator.cycleProgressRatio(
            nextDueEpochDay = due.toEpochDay(),
            todayEpochDay = mid.toEpochDay(),
            frequency = RecurrenceFrequency.MONTHLY,
            interval = 1,
            anchorDayOfMonth = 31
        )
        assertEquals(0.516f, progress, 0.05f)

        val overdueProgress = RecurringScheduleCalculator.cycleProgressRatio(
            nextDueEpochDay = due.toEpochDay(),
            todayEpochDay = due.plusDays(2).toEpochDay(),
            frequency = RecurrenceFrequency.MONTHLY
        )
        assertEquals(1f, overdueProgress, 0.001f)
    }

    @Test
    fun calculateSummary_handlesLongOverdueDailyAndCurrentMonthOverdueManualBills() {
        val today = LocalDate.of(2026, 12, 10)
        // 逾期 70 天的每日手动账单 -> 仍应准确统计近 30 天（30次）与本月剩余（12/1..12/31 共 31 次）
        val longOverdueDaily = RecurringBill(
            id = "daily-overdue",
            title = "每日打卡",
            type = RecordType.EXPENSE,
            amountCents = 10_00L,
            ledgerId = 1L,
            categoryId = 10L,
            frequency = RecurrenceFrequency.DAILY,
            nextDueEpochDay = today.minusDays(70).toEpochDay(),
            autoRecord = false,
            enabled = true
        )
        // 本月 5 号已到期但尚未手动确认的月付账单 -> 必须计入「本月待扣」
        val monthOverdueMonthly = RecurringBill(
            id = "monthly-overdue",
            title = "房租",
            type = RecordType.EXPENSE,
            amountCents = 2000_00L,
            ledgerId = 1L,
            categoryId = 10L,
            frequency = RecurrenceFrequency.MONTHLY,
            nextDueEpochDay = LocalDate.of(2026, 12, 5).toEpochDay(),
            autoRecord = false,
            enabled = true
        )

        val summary = RecurringScheduleCalculator.calculateSummary(
            bills = listOf(longOverdueDaily, monthOverdueMonthly),
            today = today
        )
        // 近 30 天 [12/10, 1/8] 含首尾正好 30 天：daily 30 次 (300元) + monthly 在 1/5 发生 1 次 (2000元) = 2300 元
        assertEquals(2300_00L, summary.upcoming30DaysExpenseCents)
        // 本月待扣 [12/1, 12/31]：daily 31 次 (310元) + monthly 12/5 1 次 (2000元) = 2310 元
        assertEquals(2310_00L, summary.monthRemainingExpenseCents)
    }
}
