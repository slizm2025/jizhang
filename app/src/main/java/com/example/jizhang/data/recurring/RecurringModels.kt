package com.example.jizhang.data.recurring

import com.example.jizhang.data.db.entity.RecordType
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.math.roundToLong

@Serializable
enum class RecurrenceFrequency(
    val displayLabel: String,
    val unitLabel: String
) {
    DAILY("每日", "天"),
    WEEKLY("每周", "周"),
    MONTHLY("每月", "个月"),
    YEARLY("每年", "年");

    fun describe(interval: Int): String {
        val safe = interval.coerceAtLeast(1)
        return if (safe == 1) {
            displayLabel
        } else {
            "每 $safe $unitLabel"
        }
    }
}

@Serializable
data class RecurringBill(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val type: Int = RecordType.EXPENSE,
    val amountCents: Long,
    val ledgerId: Long,
    val categoryId: Long,
    val frequency: RecurrenceFrequency = RecurrenceFrequency.MONTHLY,
    val interval: Int = 1,
    val nextDueEpochDay: Long,
    val anchorDayOfMonth: Int = LocalDate.ofEpochDay(nextDueEpochDay).dayOfMonth,
    val autoRecord: Boolean = true,
    val note: String = "",
    val enabled: Boolean = true,
    val lastTriggeredEpochDay: Long? = null,
    val recordedCount: Int = 0,
    val recordedTotalCents: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

enum class CountdownUrgency {
    OVERDUE_PENDING,
    DUE_TODAY,
    SOON,
    NORMAL
}

data class CountdownBadge(
    val text: String,
    val urgency: CountdownUrgency
)

data class RecurringSummary(
    val activeCount: Int = 0,
    val enabledExpenseCount: Int = 0,
    val enabledIncomeCount: Int = 0,
    val monthlyNormalizedExpenseCents: Long = 0L,
    val monthlyNormalizedIncomeCents: Long = 0L,
    val upcoming30DaysExpenseCents: Long = 0L,
    val upcoming30DaysIncomeCents: Long = 0L,
    val monthCompletedExpenseCents: Long = 0L,
    val monthRemainingExpenseCents: Long = 0L,
    val duePendingCount: Int = 0,
    val dueSoonCount: Int = 0
)

object RecurringScheduleCalculator {

    private const val DAYS_PER_MONTH_AVG = 30.0
    private const val WEEKS_PER_MONTH_AVG = 365.25 / 12.0 / 7.0

    /**
     * 按周期推进下一次到期日，自动处理月末日期（如 1 月 31 日 -> 2 月 28/29 日 -> 3 月 31 日）与闰年。
     */
    fun advanceDate(
        current: LocalDate,
        frequency: RecurrenceFrequency,
        interval: Int = 1,
        anchorDayOfMonth: Int = current.dayOfMonth
    ): LocalDate {
        val safeInterval = interval.coerceAtLeast(1).toLong()
        val safeAnchor = anchorDayOfMonth.coerceIn(1, 31)
        return when (frequency) {
            RecurrenceFrequency.DAILY -> current.plusDays(safeInterval)
            RecurrenceFrequency.WEEKLY -> current.plusWeeks(safeInterval)
            RecurrenceFrequency.MONTHLY -> {
                val targetYm = YearMonth.from(current).plusMonths(safeInterval)
                targetYm.atDay(safeAnchor.coerceAtMost(targetYm.lengthOfMonth()))
            }
            RecurrenceFrequency.YEARLY -> {
                val targetYear = current.year + safeInterval.toInt()
                val targetYm = YearMonth.of(targetYear, current.month)
                targetYm.atDay(safeAnchor.coerceAtMost(targetYm.lengthOfMonth()))
            }
        }
    }

    /**
     * 反向推算上一个周期起点日期，用于计算周期进度条与本月已发生周期。
     */
    fun retreatDate(
        current: LocalDate,
        frequency: RecurrenceFrequency,
        interval: Int = 1,
        anchorDayOfMonth: Int = current.dayOfMonth
    ): LocalDate {
        val safeInterval = interval.coerceAtLeast(1).toLong()
        val safeAnchor = anchorDayOfMonth.coerceIn(1, 31)
        return when (frequency) {
            RecurrenceFrequency.DAILY -> current.minusDays(safeInterval)
            RecurrenceFrequency.WEEKLY -> current.minusWeeks(safeInterval)
            RecurrenceFrequency.MONTHLY -> {
                val targetYm = YearMonth.from(current).minusMonths(safeInterval)
                targetYm.atDay(safeAnchor.coerceAtMost(targetYm.lengthOfMonth()))
            }
            RecurrenceFrequency.YEARLY -> {
                val targetYear = current.year - safeInterval.toInt()
                val targetYm = YearMonth.of(targetYear, current.month)
                targetYm.atDay(safeAnchor.coerceAtMost(targetYm.lengthOfMonth()))
            }
        }
    }

    /**
     * 计算当前周期已经走过的进度比例 [0f, 1f]，用于卡片底部的续费倒计时进度细条。
     */
    fun cycleProgressRatio(
        nextDueEpochDay: Long,
        todayEpochDay: Long,
        frequency: RecurrenceFrequency,
        interval: Int = 1,
        anchorDayOfMonth: Int = LocalDate.ofEpochDay(nextDueEpochDay).dayOfMonth
    ): Float {
        if (todayEpochDay >= nextDueEpochDay) return 1f
        val nextDue = LocalDate.ofEpochDay(nextDueEpochDay)
        val prevStart = retreatDate(nextDue, frequency, interval, anchorDayOfMonth)
        val totalDays = ChronoUnit.DAYS.between(prevStart, nextDue).coerceAtLeast(1L)
        val elapsedDays = (todayEpochDay - prevStart.toEpochDay()).coerceIn(0L, totalDays)
        return (elapsedDays.toFloat() / totalDays.toFloat()).coerceIn(0.06f, 1f)
    }

    /**
     * 折合月均金额（分）：
     * - 每日：amount * 30 / interval
     * - 每周：amount * 4.348 / interval
     * - 每月：amount / interval
     * - 每年：amount / (12 * interval)
     */
    fun monthlyNormalizedCents(
        amountCents: Long,
        frequency: RecurrenceFrequency,
        interval: Int = 1
    ): Long {
        if (amountCents <= 0L) return 0L
        val safeInterval = interval.coerceAtLeast(1).toDouble()
        val normalized = when (frequency) {
            RecurrenceFrequency.DAILY -> amountCents * DAYS_PER_MONTH_AVG / safeInterval
            RecurrenceFrequency.WEEKLY -> amountCents * WEEKS_PER_MONTH_AVG / safeInterval
            RecurrenceFrequency.MONTHLY -> amountCents / safeInterval
            RecurrenceFrequency.YEARLY -> amountCents / (12.0 * safeInterval)
        }
        return normalized.roundToLong()
    }

    fun daysUntilDue(nextDueEpochDay: Long, todayEpochDay: Long): Long {
        return nextDueEpochDay - todayEpochDay
    }

    fun formatCountdown(
        nextDueEpochDay: Long,
        todayEpochDay: Long,
        autoRecord: Boolean
    ): CountdownBadge {
        val diff = daysUntilDue(nextDueEpochDay, todayEpochDay)
        return when {
            diff < 0L -> CountdownBadge(
                text = "逾期 ${-diff} 天",
                urgency = CountdownUrgency.OVERDUE_PENDING
            )
            diff == 0L -> CountdownBadge(
                text = "今天",
                urgency = CountdownUrgency.DUE_TODAY
            )
            diff <= 7L -> CountdownBadge(
                text = "${diff} 天后",
                urgency = CountdownUrgency.SOON
            )
            else -> CountdownBadge(
                text = "${diff} 天后",
                urgency = CountdownUrgency.NORMAL
            )
        }
    }

    /**
     * 计算某项启用中的周期账单在 [windowStart, windowEndInclusive] 区间内预计发生的到期日列表。
     */
    fun occurrencesInWindow(
        bill: RecurringBill,
        windowStart: LocalDate,
        windowEndInclusive: LocalDate,
        maxOccurrences: Int = 60
    ): List<LocalDate> {
        if (!bill.enabled || windowEndInclusive.isBefore(windowStart)) return emptyList()
        val result = mutableListOf<LocalDate>()
        var cursor = LocalDate.ofEpochDay(bill.nextDueEpochDay)
        var guard = 0
        while (!cursor.isAfter(windowEndInclusive) && guard < maxOccurrences) {
            if (!cursor.isBefore(windowStart)) {
                result.add(cursor)
            }
            cursor = advanceDate(cursor, bill.frequency, bill.interval, bill.anchorDayOfMonth)
            guard++
        }
        return result
    }

    fun calculateSummary(
        bills: List<RecurringBill>,
        today: LocalDate
    ): RecurringSummary {
        val todayEpoch = today.toEpochDay()
        val windowEnd = today.plusDays(30)
        val currentYm = YearMonth.from(today)
        val monthStart = currentYm.atDay(1)
        val monthEnd = currentYm.atEndOfMonth()

        var activeCount = 0
        var enabledExpenseCount = 0
        var enabledIncomeCount = 0
        var monthlyExpense = 0L
        var monthlyIncome = 0L
        var upcoming30Expense = 0L
        var upcoming30Income = 0L
        var monthCompletedExpense = 0L
        var monthRemainingExpense = 0L
        var duePendingCount = 0
        var dueSoonCount = 0

        for (bill in bills) {
            if (!bill.enabled) continue
            activeCount++
            val monthly = monthlyNormalizedCents(bill.amountCents, bill.frequency, bill.interval)
            val occurrences30 = occurrencesInWindow(bill, today, windowEnd).size
            val upcomingAmount = bill.amountCents * occurrences30

            when (bill.type) {
                RecordType.EXPENSE -> {
                    enabledExpenseCount++
                    monthlyExpense += monthly
                    upcoming30Expense += upcomingAmount

                    // 本月待扣：从 today 到月末的到期次数（含今天未扣）
                    val remainingThisMonth = occurrencesInWindow(bill, today, monthEnd).size
                    monthRemainingExpense += bill.amountCents * remainingThisMonth

                    // 本月已走/已扣：若最近触发日在本月，从 nextDue 往回推算本月内已过的周期
                    val lastTriggered = bill.lastTriggeredEpochDay?.let { LocalDate.ofEpochDay(it) }
                    if (lastTriggered != null && !lastTriggered.isBefore(monthStart) && !lastTriggered.isAfter(monthEnd)) {
                        var back = retreatDate(
                            LocalDate.ofEpochDay(bill.nextDueEpochDay),
                            bill.frequency,
                            bill.interval,
                            bill.anchorDayOfMonth
                        )
                        var guard = 0
                        while (!back.isBefore(monthStart) && guard < 31) {
                            if (!back.isAfter(lastTriggered)) {
                                monthCompletedExpense += bill.amountCents
                            }
                            back = retreatDate(back, bill.frequency, bill.interval, bill.anchorDayOfMonth)
                            guard++
                        }
                    }
                }
                RecordType.INCOME -> {
                    enabledIncomeCount++
                    monthlyIncome += monthly
                    upcoming30Income += upcomingAmount
                }
            }

            val days = daysUntilDue(bill.nextDueEpochDay, todayEpoch)
            if (!bill.autoRecord && days <= 0L) {
                duePendingCount++
            }
            if (days in 0L..7L) {
                dueSoonCount++
            }
        }

        return RecurringSummary(
            activeCount = activeCount,
            enabledExpenseCount = enabledExpenseCount,
            enabledIncomeCount = enabledIncomeCount,
            monthlyNormalizedExpenseCents = monthlyExpense,
            monthlyNormalizedIncomeCents = monthlyIncome,
            upcoming30DaysExpenseCents = upcoming30Expense,
            upcoming30DaysIncomeCents = upcoming30Income,
            monthCompletedExpenseCents = monthCompletedExpense,
            monthRemainingExpenseCents = monthRemainingExpense,
            duePendingCount = duePendingCount,
            dueSoonCount = dueSoonCount
        )
    }

    fun sortBillsForDisplay(bills: List<RecurringBill>, todayEpochDay: Long): List<RecurringBill> {
        return bills.sortedWith(
            compareByDescending<RecurringBill> { it.enabled }
                .thenByDescending { it.enabled && !it.autoRecord && it.nextDueEpochDay <= todayEpochDay }
                .thenBy { it.nextDueEpochDay }
                .thenBy { it.title }
        )
    }
}
