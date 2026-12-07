package com.example.jizhang.data.stats

import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.util.DateRange
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToLong

data class LatteContributor(
    val label: String,
    val count: Int,
    val totalCents: Long
)

data class LatteFactorInsight(
    val thresholdCents: Long,
    val count: Int,
    val totalCents: Long,
    val sharePercent: Float,
    val topContributors: List<LatteContributor>
)

data class TimeSlotBucket(
    val label: String,
    val rangeHint: String,
    val count: Int,
    val totalCents: Long,
    val sharePercent: Float,
    val isLateNight: Boolean = false
)

data class TimePatternInsight(
    val weekdayTotalCents: Long,
    val weekdayDays: Int,
    val weekdayDailyAvgCents: Long,
    val weekendTotalCents: Long,
    val weekendDays: Int,
    val weekendDailyAvgCents: Long,
    val weekendVsWeekdayPercent: Double?,
    val buckets: List<TimeSlotBucket>,
    val lateNightCount: Int,
    val lateNightTotalCents: Long,
    val lateNightSharePercent: Float
)

data class FrequentNoteItem(
    val keyword: String,
    val count: Int,
    val totalCents: Long,
    val avgCents: Long,
    val topCategoryName: String
)

data class YoYBaselineInsight(
    val baselineLabel: String,
    val isYoY: Boolean,
    val currentExpenseCents: Long,
    val baselineExpenseCents: Long,
    val deltaCents: Long,
    val growthPercent: Double?
)

data class BehaviorInsights(
    val totalExpenseCount: Int,
    val totalExpenseCents: Long,
    val latte: LatteFactorInsight,
    val timePattern: TimePatternInsight,
    val topNotes: List<FrequentNoteItem>,
    val yoyBaseline: YoYBaselineInsight?
)

/**
 * 纯本地消费行为洞察引擎（零联网、无需 AI Key、100% 确定性纯函数）。
 *
 * 涵盖四个核心维度：
 * 1. 拿铁因子雷达（高频小额漏水）
 * 2. 消费时段画像（工作日 vs 周末日均对比 + 四时段分布 + 深夜 22:00–02:00 冲动消费）
 * 3. 高频备注 / 店铺排行 Top 5
 * 4. 去年同期同比（若尚无去年数据，优雅降级为近 3 个月均值基线）
 */
object BehaviorInsightsCalculator {

    val LATTE_THRESHOLD_OPTIONS = listOf(2000L, 3000L, 5000L) // ¥20 / ¥30 / ¥50

    fun analyze(
        records: List<RecordWithCategoryAndTags>,
        periodFromMillis: Long,
        periodToMillis: Long,
        latteThresholdCents: Long = 3000L,
        samePeriodLastYearExpenseCents: Long = 0L,
        yoyLabel: String = "去年同月",
        recent3MonthAvgExpenseCents: Long = 0L,
        today: LocalDate = LocalDate.now(DateRange.zoneId),
        zoneId: ZoneId = DateRange.zoneId
    ): BehaviorInsights {
        val expenses = records.filter { it.type == RecordType.EXPENSE && it.amountCents > 0L }
        val totalExpenseCents = expenses.sumOf { it.amountCents }

        val latte = computeLatteFactor(expenses, totalExpenseCents, latteThresholdCents)
        val timePattern = computeTimePattern(
            expenses = expenses,
            totalExpenseCents = totalExpenseCents,
            periodFromMillis = periodFromMillis,
            periodToMillis = periodToMillis,
            today = today,
            zoneId = zoneId
        )
        val topNotes = computeFrequentNotes(expenses)
        val yoyBaseline = computeYoYBaseline(
            currentExpenseCents = totalExpenseCents,
            samePeriodLastYearExpenseCents = samePeriodLastYearExpenseCents,
            yoyLabel = yoyLabel,
            recent3MonthAvgExpenseCents = recent3MonthAvgExpenseCents
        )

        return BehaviorInsights(
            totalExpenseCount = expenses.size,
            totalExpenseCents = totalExpenseCents,
            latte = latte,
            timePattern = timePattern,
            topNotes = topNotes,
            yoyBaseline = yoyBaseline
        )
    }

    private fun computeLatteFactor(
        expenses: List<RecordWithCategoryAndTags>,
        totalExpenseCents: Long,
        thresholdCents: Long
    ): LatteFactorInsight {
        val smalls = expenses.filter { it.amountCents <= thresholdCents }
        val smallTotal = smalls.sumOf { it.amountCents }
        val share = if (totalExpenseCents > 0L) {
            (smallTotal.toFloat() / totalExpenseCents.toFloat()) * 100f
        } else 0f

        val grouped = smalls.groupBy { rec ->
            val trimmedNote = normalizeKeyword(rec.note)
            if (trimmedNote.isNotEmpty()) trimmedNote.lowercase() else "cat:${rec.categoryName}"
        }.values.map { list ->
            val displayLabel = list
                .map { normalizeKeyword(it.note) }
                .filter { it.isNotEmpty() }
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key
                ?: list.first().categoryName
            LatteContributor(
                label = displayLabel,
                count = list.size,
                totalCents = list.sumOf { it.amountCents }
            )
        }.sortedWith(compareByDescending<LatteContributor> { it.totalCents }.thenByDescending { it.count })
            .take(3)

        return LatteFactorInsight(
            thresholdCents = thresholdCents,
            count = smalls.size,
            totalCents = smallTotal,
            sharePercent = share,
            topContributors = grouped
        )
    }

    private fun computeTimePattern(
        expenses: List<RecordWithCategoryAndTags>,
        totalExpenseCents: Long,
        periodFromMillis: Long,
        periodToMillis: Long,
        today: LocalDate,
        zoneId: ZoneId
    ): TimePatternInsight {
        var weekdayTotal = 0L
        var weekendTotal = 0L

        var morningCount = 0; var morningCents = 0L
        var noonCount = 0; var noonCents = 0L
        var eveningCount = 0; var eveningCents = 0L
        var nightCount = 0; var nightCents = 0L

        var lateNightImpulseCount = 0
        var lateNightImpulseCents = 0L
        var validTimeTotalCents = 0L
        val observedWeekdayDates = HashSet<LocalDate>()
        val observedWeekendDates = HashSet<LocalDate>()

        for (rec in expenses) {
            val zdt = Instant.ofEpochMilli(rec.occurredAt).atZone(zoneId)
            val dow = zdt.dayOfWeek
            if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) {
                weekendTotal += rec.amountCents
                observedWeekendDates.add(zdt.toLocalDate())
            } else {
                weekdayTotal += rec.amountCents
                observedWeekdayDates.add(zdt.toLocalDate())
            }

            // 过滤周期自动入账，防止房租/订阅被误判为「深夜冲动消费」
            if (rec.recurringAuto ?: isLegacyAutoEntry(rec.note)) {
                continue
            }

            validTimeTotalCents += rec.amountCents
            val hour = zdt.hour
            when {
                hour in 5..10 -> {
                    morningCount++
                    morningCents += rec.amountCents
                }
                hour in 11..16 -> {
                    noonCount++
                    noonCents += rec.amountCents
                }
                hour in 17..21 -> {
                    eveningCount++
                    eveningCents += rec.amountCents
                }
                else -> {
                    nightCount++
                    nightCents += rec.amountCents
                }
            }

            // 深夜冲动消费雷达：22:00 ~ 次日 02:00
            if (hour >= 22 || hour < 2) {
                lateNightImpulseCount++
                lateNightImpulseCents += rec.amountCents
            }
        }

        // 计算周期内截至今日已历经的工作日与周末天数；若当月提前记了未来周末/工作日账单，至少按实际记账天数兜底避免「0天·¥0/天」
        val (elapsedWeekdays, elapsedWeekends) = countElapsedWeekdaysAndWeekends(
            periodFromMillis = periodFromMillis,
            periodToMillis = periodToMillis,
            today = today,
            zoneId = zoneId
        )
        val weekdayDays = maxOf(elapsedWeekdays, observedWeekdayDates.size)
        val weekendDays = maxOf(elapsedWeekends, observedWeekendDates.size)

        val weekdayDailyAvg = if (weekdayDays > 0) (weekdayTotal.toDouble() / weekdayDays).roundToLong() else 0L
        val weekendDailyAvg = if (weekendDays > 0) (weekendTotal.toDouble() / weekendDays).roundToLong() else 0L
        val ratioPct = if (weekdayDailyAvg > 0L && weekendDays > 0) {
            ((weekendDailyAvg - weekdayDailyAvg).toDouble() / weekdayDailyAvg.toDouble()) * 100.0
        } else null

        val denom = validTimeTotalCents.coerceAtLeast(1L).toFloat()
        val buckets = listOf(
            TimeSlotBucket("早间", "05–11", morningCount, morningCents, if (validTimeTotalCents > 0L) morningCents / denom * 100f else 0f),
            TimeSlotBucket("午间", "11–17", noonCount, noonCents, if (validTimeTotalCents > 0L) noonCents / denom * 100f else 0f),
            TimeSlotBucket("晚间", "17–22", eveningCount, eveningCents, if (validTimeTotalCents > 0L) eveningCents / denom * 100f else 0f),
            TimeSlotBucket("深夜", "22–05", nightCount, nightCents, if (validTimeTotalCents > 0L) nightCents / denom * 100f else 0f, isLateNight = true)
        )

        // 与四时段分布图统一分母口径（剔除周期自动入账后的有效消费总额）
        val lateShare = if (validTimeTotalCents > 0L) {
            (lateNightImpulseCents.toFloat() / validTimeTotalCents.toFloat()) * 100f
        } else 0f

        return TimePatternInsight(
            weekdayTotalCents = weekdayTotal,
            weekdayDays = weekdayDays,
            weekdayDailyAvgCents = weekdayDailyAvg,
            weekendTotalCents = weekendTotal,
            weekendDays = weekendDays,
            weekendDailyAvgCents = weekendDailyAvg,
            weekendVsWeekdayPercent = ratioPct,
            buckets = buckets,
            lateNightCount = lateNightImpulseCount,
            lateNightTotalCents = lateNightImpulseCents,
            lateNightSharePercent = lateShare
        )
    }

    private fun isLegacyAutoEntry(note: String): Boolean {
        val trimmed = note.trim()
        val isRecurringAutoTag = trimmed.startsWith("[周期]") || trimmed.startsWith("[自动]") || trimmed.startsWith("周期自动")
        return isRecurringAutoTag || trimmed.endsWith("[周期自动]") || trimmed.endsWith("[周期账单]")
    }

    internal fun countElapsedWeekdaysAndWeekends(
        periodFromMillis: Long,
        periodToMillis: Long,
        today: LocalDate,
        zoneId: ZoneId
    ): Pair<Int, Int> {
        if (periodToMillis <= periodFromMillis) return 0 to 0
        val startDate = Instant.ofEpochMilli(periodFromMillis).atZone(zoneId).toLocalDate()
        val rawEndDate = Instant.ofEpochMilli(periodToMillis - 1L).atZone(zoneId).toLocalDate()
        val effectiveEnd = if (rawEndDate.isAfter(today) && !startDate.isAfter(today)) {
            today
        } else {
            rawEndDate
        }
        if (effectiveEnd.isBefore(startDate)) return 0 to 0

        var weekdays = 0
        var weekends = 0
        var cursor = startDate
        while (!cursor.isAfter(effectiveEnd)) {
            if (cursor.dayOfWeek == DayOfWeek.SATURDAY || cursor.dayOfWeek == DayOfWeek.SUNDAY) {
                weekends++
            } else {
                weekdays++
            }
            cursor = cursor.plusDays(1)
        }
        return weekdays to weekends
    }

    private fun computeFrequentNotes(expenses: List<RecordWithCategoryAndTags>): List<FrequentNoteItem> {
        val withNotes = expenses.mapNotNull { rec ->
            val cleaned = normalizeKeyword(rec.note)
            if (cleaned.isEmpty()) null else cleaned to rec
        }
        if (withNotes.isEmpty()) return emptyList()

        return withNotes
            .groupBy { (cleaned, _) -> cleaned.lowercase() }
            .values
            .map { group ->
                val displayKeyword = group
                    .groupingBy { it.first }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
                    ?: group.first().first
                val count = group.size
                val totalCents = group.sumOf { it.second.amountCents }
                val avgCents = (totalCents.toDouble() / count.toDouble()).roundToLong()
                val topCategory = group
                    .groupingBy { it.second.categoryName }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
                    .orEmpty()
                FrequentNoteItem(
                    keyword = displayKeyword,
                    count = count,
                    totalCents = totalCents,
                    avgCents = avgCents,
                    topCategoryName = topCategory
                )
            }
            .sortedWith(compareByDescending<FrequentNoteItem> { it.count }.thenByDescending { it.totalCents })
            .take(5)
    }

    private fun computeYoYBaseline(
        currentExpenseCents: Long,
        samePeriodLastYearExpenseCents: Long,
        yoyLabel: String,
        recent3MonthAvgExpenseCents: Long
    ): YoYBaselineInsight? {
        return when {
            samePeriodLastYearExpenseCents > 0L -> {
                val delta = currentExpenseCents - samePeriodLastYearExpenseCents
                val pct = (delta.toDouble() / samePeriodLastYearExpenseCents.toDouble()) * 100.0
                YoYBaselineInsight(
                    baselineLabel = yoyLabel,
                    isYoY = true,
                    currentExpenseCents = currentExpenseCents,
                    baselineExpenseCents = samePeriodLastYearExpenseCents,
                    deltaCents = delta,
                    growthPercent = pct
                )
            }
            recent3MonthAvgExpenseCents > 0L -> {
                val delta = currentExpenseCents - recent3MonthAvgExpenseCents
                val pct = (delta.toDouble() / recent3MonthAvgExpenseCents.toDouble()) * 100.0
                YoYBaselineInsight(
                    baselineLabel = "近3月均值",
                    isYoY = false,
                    currentExpenseCents = currentExpenseCents,
                    baselineExpenseCents = recent3MonthAvgExpenseCents,
                    deltaCents = delta,
                    growthPercent = pct
                )
            }
            else -> null
        }
    }

    internal fun normalizeKeyword(raw: String): String {
        return raw.trim().replace(Regex("\\s+"), " ")
    }
}
