package com.example.jizhang.util

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * 强制约定：任何「本月/上月/近 N 月」的时间区间必须经过 util/DateRange.kt，禁止各页面自己算。
 * 统计周期为自然月（1 号 00:00:00 至月末 23:59:59.999 / 下月 1 号 00:00:00 左闭右开）。
 */
object DateRange {
    val zoneId: ZoneId get() = ZoneId.systemDefault()
    private val displayYmFormatter = DateTimeFormatter.ofPattern("yyyy年M月")
    private val displayDateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val displayTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * 获取指定 YearMonth 的时间戳区间（左闭右开）[fromMillis, toMillis)
     */
    fun getMonthRange(yearMonth: YearMonth): Pair<Long, Long> {
        val startOfMonth = yearMonth.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val startOfNextMonth = yearMonth.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return Pair(startOfMonth, startOfNextMonth)
    }

    /**
     * 获取指定 yearMonth 整数（如 202608）的时间戳区间
     */
    fun getMonthRange(ymInt: Int): Pair<Long, Long> {
        val year = ymInt / 100
        val month = ymInt % 100
        return getMonthRange(YearMonth.of(year, month))
    }

    /**
     * 当前自然月的区间
     */
    fun currentMonthRange(): Pair<Long, Long> {
        return getMonthRange(YearMonth.now(zoneId))
    }

    /**
     * 将 epochMillis 转换为 YearMonth 整数，例如 1756281600000 -> 202608
     */
    fun toYearMonthInt(epochMillis: Long): Int {
        val date = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
        return date.year * 100 + date.monthValue
    }

    /**
     * 获取当前 YearMonth 整数，例如 202608
     */
    fun currentYearMonthInt(): Int {
        val now = LocalDate.now(zoneId)
        return now.year * 100 + now.monthValue
    }

    /**
     * 获取近 N 个月（包含本月）的 YearMonth 列表，按时间倒序排列（当前月在最上方）
     */
    fun getRecentMonths(n: Int = 12): List<YearMonth> {
        val current = YearMonth.now(zoneId)
        return (0 until n).map { current.minusMonths(it.toLong()) }
    }

    /**
     * 获取指定自然年的时间戳区间（左闭右开）[year-01-01 00:00, (year+1)-01-01 00:00)
     */
    fun getYearRange(year: Int): Pair<Long, Long> {
        val start = LocalDate.of(year, 1, 1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = LocalDate.of(year + 1, 1, 1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return Pair(start, end)
    }

    /**
     * 获取近 N 年（包含今年）的年份列表，按时间倒序排列
     */
    fun getRecentYears(n: Int = 8): List<Int> {
        val currentYear = LocalDate.now(zoneId).year
        return (0 until n).map { currentYear - it }
    }

    /**
     * 格式化年份展示文本，例如 "2026年"
     */
    fun formatYearDisplay(year: Int): String = "${year}年"

    /**
     * 指定自然日的时间戳区间（左闭右开）[当天 00:00, 次日 00:00)
     */
    fun getDayRange(date: LocalDate): Pair<Long, Long> {
        val start = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return Pair(start, end)
    }

    fun todayRange(): Pair<Long, Long> = getDayRange(LocalDate.now(zoneId))

    /**
     * 本周区间，周一为周起点（与 ISO / 国内习惯一致），左闭右开。
     */
    fun currentWeekRange(): Pair<Long, Long> {
        val today = LocalDate.now(zoneId)
        return getWeekRange(today)
    }

    /**
     * 指定日期所属周区间（周一 00:00 至 下周一 00:00，左闭右开）
     */
    fun getWeekRange(anchorDate: LocalDate): Pair<Long, Long> {
        val monday = anchorDate.with(DayOfWeek.MONDAY)
        val start = monday.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = monday.plusWeeks(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return Pair(start, end)
    }

    /**
     * 获取指定日期所在周的 7 天日期列表（周一至周日）
     */
    fun getWeekDays(anchorDate: LocalDate): List<LocalDate> {
        val monday = anchorDate.with(DayOfWeek.MONDAY)
        return (0..6).map { monday.plusDays(it.toLong()) }
    }

    /**
     * 含首尾两天的自定义日期区间，转换为查询用的左闭右开时间戳。
     */
    fun getInclusiveDateRange(fromDate: LocalDate, toDate: LocalDate): Pair<Long, Long> {
        val startDate = minOf(fromDate, toDate)
        val endDate = maxOf(fromDate, toDate)
        val start = startDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = endDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return Pair(start, end)
    }

    fun toLocalDate(epochMillis: Long): LocalDate {
        return Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
    }

    /**
     * 将左闭右开的 toMillis 转为区间内最后一天。
     */
    fun toInclusiveLocalDate(toExclusiveMillis: Long): LocalDate {
        return toLocalDate(toExclusiveMillis - 1)
    }

    fun dayOfWeekShort(epochMillis: Long): String {
        return Instant.ofEpochMilli(epochMillis)
            .atZone(zoneId)
            .dayOfWeek
            .getDisplayName(TextStyle.SHORT, Locale.CHINA)
    }

    /**
     * 格式化 epochMillis 为 "yyyy-MM-dd"
     */
    fun formatDate(epochMillis: Long): String {
        return Instant.ofEpochMilli(epochMillis).atZone(zoneId).format(displayDateFormatter)
    }

    /**
     * 展示左闭右开区间，例如 "2026-03-01 至 2026-03-15"；同一天则只显示一个日期。
     */
    fun formatInclusiveRange(fromMillis: Long, toExclusiveMillis: Long): String {
        val start = formatDate(fromMillis)
        val end = formatDate(toExclusiveMillis - 1)
        return if (start == end) start else "$start 至 $end"
    }

    /**
     * 格式化 epochMillis 为 "HH:mm"
     */
    fun formatTime(epochMillis: Long): String {
        return Instant.ofEpochMilli(epochMillis).atZone(zoneId).format(displayTimeFormatter)
    }

    /**
     * 格式化 YearMonth 为展示文本 "yyyy年M月"
     */
    fun formatYearMonthDisplay(yearMonth: YearMonth): String {
        return yearMonth.format(displayYmFormatter)
    }

    /**
     * 格式化 YearMonthInt (202608) 为展示文本 "2026年8月"
     */
    fun formatYearMonthIntDisplay(ymInt: Int): String {
        val ym = YearMonth.of(ymInt / 100, ymInt % 100)
        return formatYearMonthDisplay(ym)
    }

    /**
     * 格式化单日展示，如 "9月4日 周五"
     */
    fun formatDayDisplay(date: LocalDate): String {
        val today = LocalDate.now(zoneId)
        val prefix = when (date) {
            today -> "今天 "
            today.minusDays(1) -> "昨天 "
            today.plusDays(1) -> "明天 "
            else -> ""
        }
        val dayOfWeekStr = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.CHINA)
        return "$prefix${date.monthValue}月${date.dayOfMonth}日 $dayOfWeekStr"
    }

    /**
     * 格式化周展示，如 "8月31日 - 9月6日"
     */
    fun formatWeekDisplay(anchorDate: LocalDate): String {
        val monday = anchorDate.with(DayOfWeek.MONDAY)
        val sunday = monday.plusDays(6)
        val mStr = if (monday.year == sunday.year) {
            "${monday.monthValue}月${monday.dayOfMonth}日"
        } else {
            "${monday.year}年${monday.monthValue}月${monday.dayOfMonth}日"
        }
        val sStr = "${sunday.monthValue}月${sunday.dayOfMonth}日"
        return "$mStr - $sStr"
    }
}
