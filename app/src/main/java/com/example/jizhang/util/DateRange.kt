package com.example.jizhang.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 强制约定：任何「本月/上月/近 N 月」的时间区间必须经过 util/DateRange.kt，禁止各页面自己算。
 * 统计周期为自然月（1 号 00:00:00 至月末 23:59:59.999 / 下月 1 号 00:00:00 左闭右开）。
 */
object DateRange {
    val zoneId: ZoneId = ZoneId.systemDefault()
    private val ymFormatter = DateTimeFormatter.ofPattern("yyyyMM")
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
     * 格式化 epochMillis 为 "yyyy-MM-dd"
     */
    fun formatDate(epochMillis: Long): String {
        return Instant.ofEpochMilli(epochMillis).atZone(zoneId).format(displayDateFormatter)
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
}
