package com.example.jizhang.ui.list

import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.util.DateRange
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

enum class SpendHeatLevel {
    FUTURE,
    ZERO_SPEND,
    LOW,
    MEDIUM,
    HIGH,
    PEAK
}

data class CalendarDayCell(
    val date: LocalDate,
    val dayOfMonth: Int,
    val expenseCents: Long,
    val incomeCents: Long,
    val recordCount: Int,
    val isToday: Boolean,
    val isFuture: Boolean,
    val heatLevel: SpendHeatLevel
)

data class CalendarMonthGrid(
    val yearMonth: YearMonth,
    val referenceDate: LocalDate,
    val weeks: List<List<CalendarDayCell?>>,
    val zeroSpendDaysCount: Int,
    val zeroSpendStreakDays: Int,
    val longestZeroSpendStreak: Int,
    val spendDaysCount: Int,
    val maxDailyExpenseCents: Long,
    val recordsByDate: Map<LocalDate, List<RecordWithCategoryAndTags>>
)

object CalendarHeatmapHelper {
    internal fun dayIndexAt(x: Float, width: Float, days: Int): Int? {
        if (width <= 0 || days <= 0) return null
        return (x.coerceIn(0f, width).toDouble() * days / width).toInt().coerceAtMost(days - 1)
    }


    // 避免某月最高单日仅消费几元时也被染成最高热度，设定 ¥20 的基准门槛
    private const val HEAT_PEAK_FLOOR_CENTS = 2_000L

    fun buildMonthGrid(
        yearMonth: YearMonth,
        records: List<RecordWithCategoryAndTags>,
        today: LocalDate = LocalDate.now(DateRange.zoneId)
    ): CalendarMonthGrid {
        val recordsByDate = records.groupBy { DateRange.toLocalDate(it.occurredAt) }

        val dailyExpense = mutableMapOf<LocalDate, Long>()
        val dailyIncome = mutableMapOf<LocalDate, Long>()
        var maxDailyExpense = 0L

        for ((date, dayRecords) in recordsByDate) {
            if (YearMonth.from(date) != yearMonth) continue
            var exp = 0L
            var inc = 0L
            for (r in dayRecords) {
                if (r.type == RecordType.EXPENSE) exp += r.amountCents
                if (r.type == RecordType.INCOME) inc += r.amountCents
            }
            dailyExpense[date] = exp
            dailyIncome[date] = inc
            if (exp > maxDailyExpense) maxDailyExpense = exp
        }

        val effectivePeak = maxOf(maxDailyExpense, HEAT_PEAK_FLOOR_CENTS)
        val firstDay = yearMonth.atDay(1)
        val daysInMonth = yearMonth.lengthOfMonth()
        // 周一为第一列：Monday=1 -> leadingEmpty=0, Sunday=7 -> leadingEmpty=6
        val leadingEmpty = firstDay.dayOfWeek.value - 1

        val flatCells = mutableListOf<CalendarDayCell?>()
        repeat(leadingEmpty) { flatCells.add(null) }

        var zeroSpendDays = 0
        var spendDays = 0
        var runningStreak = 0
        var maxStreak = 0
        var streakAtToday = 0

        for (day in 1..daysInMonth) {
            val date = yearMonth.atDay(day)
            val exp = dailyExpense[date] ?: 0L
            val inc = dailyIncome[date] ?: 0L
            val count = recordsByDate[date]?.size ?: 0
            val isFuture = date.isAfter(today)
            val isToday = date == today

            val level = computeHeatLevel(
                expenseCents = exp,
                isFuture = isFuture,
                effectivePeakCents = effectivePeak
            )
            if (level == SpendHeatLevel.ZERO_SPEND) {
                zeroSpendDays++
                runningStreak++
                if (runningStreak > maxStreak) maxStreak = runningStreak
                if (isToday) streakAtToday = runningStreak
            } else {
                if (!isFuture) {
                    runningStreak = 0
                }
                if (exp > 0L) {
                    spendDays++
                }
            }

            flatCells.add(
                CalendarDayCell(
                    date = date,
                    dayOfMonth = day,
                    expenseCents = exp,
                    incomeCents = inc,
                    recordCount = count,
                    isToday = isToday,
                    isFuture = isFuture,
                    heatLevel = level
                )
            )
        }

        while (flatCells.size % 7 != 0) {
            flatCells.add(null)
        }

        return CalendarMonthGrid(
            yearMonth = yearMonth,
            referenceDate = today,
            weeks = flatCells.chunked(7),
            zeroSpendDaysCount = zeroSpendDays,
            zeroSpendStreakDays = streakAtToday,
            longestZeroSpendStreak = maxStreak,
            spendDaysCount = spendDays,
            maxDailyExpenseCents = maxDailyExpense,
            recordsByDate = recordsByDate
        )
    }

    fun computeHeatLevel(
        expenseCents: Long,
        isFuture: Boolean,
        effectivePeakCents: Long
    ): SpendHeatLevel {
        if (expenseCents <= 0L) {
            return if (isFuture) SpendHeatLevel.FUTURE else SpendHeatLevel.ZERO_SPEND
        }
        val peak = effectivePeakCents.coerceAtLeast(1L).toDouble()
        val ratio = expenseCents.toDouble() / peak
        return when {
            ratio <= 0.25 -> SpendHeatLevel.LOW
            ratio <= 0.55 -> SpendHeatLevel.MEDIUM
            ratio <= 0.85 -> SpendHeatLevel.HIGH
            else -> SpendHeatLevel.PEAK
        }
    }

    /**
     * 日历小格内的紧凑金额展示（去掉 ¥ 符号与冗余尾零，防止 7 列折行）
     */
    fun formatCompactExpense(cents: Long): String {
        if (cents <= 0L) return ""
        return when {
            cents >= 1_000_000L -> {
                val wan = cents / 1_000_000.0
                String.format(Locale.US, "%.1fw", wan)
            }
            cents >= 10_000L -> "${cents / 100L}"
            cents % 100L == 0L -> "${cents / 100L}"
            else -> {
                val yuan = cents / 100L
                val rem = cents % 100L
                val tenths = rem / 10L
                when {
                    yuan == 0L && tenths == 0L -> "0.0$rem"
                    tenths == 0L -> "$yuan"
                    else -> "$yuan.$tenths"
                }
            }
        }
    }

    /**
     * 选择切换到某月时的默认选中日期：当月选今天，历史/未来月选最近有流水的日期或 1 号。
     */
    fun defaultSelectedDate(
        yearMonth: YearMonth,
        recordsByDate: Map<LocalDate, List<RecordWithCategoryAndTags>>,
        today: LocalDate = LocalDate.now(DateRange.zoneId)
    ): LocalDate {
        if (YearMonth.from(today) == yearMonth) return today
        val latestRecordDate = recordsByDate.keys
            .filter { YearMonth.from(it) == yearMonth }
            .maxOrNull()
        return latestRecordDate ?: yearMonth.atDay(1)
    }
}
