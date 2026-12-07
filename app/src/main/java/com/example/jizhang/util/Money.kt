package com.example.jizhang.util

import java.math.BigDecimal
import java.math.BigInteger
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * 强制约定：任何金额的显示与解析必须经过 util/Money.kt，禁止在 UI 层散落 /100.0。
 * 内部存储一律为以「分」为单位的 Long 正整数。
 */
object Money {
    private val MIN_LONG_BIG = BigInteger.valueOf(Long.MIN_VALUE)
    private val MAX_LONG_BIG = BigInteger.valueOf(Long.MAX_VALUE)
    private val HUNDRED_BIG = BigInteger.valueOf(100L)

    // DecimalFormat 非线程安全，按线程隔离并固定 Locale.US 避免部分区域把小数点格式化成逗号
    private val decimalFormat: ThreadLocal<DecimalFormat> = ThreadLocal.withInitial {
        DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))
    }

    /**
     * 分转元字符串显示（带千分位），如 123456L -> "1,234.56"
     */
    fun formatCents(cents: Long): String {
        return decimalFormat.get()!!.format(BigDecimal.valueOf(cents, 2))
    }

    /**
     * 分转纯元字符串（无千分位，用于输入编辑等），如 123456L -> "1234.56"
     */
    fun formatCentsPlain(cents: Long): String {
        return BigDecimal.valueOf(cents, 2).toPlainString()
    }

    private val VALID_THOUSANDS_INT_REGEX = Regex("^\\d{1,3}(,\\d{3})+$")

    /**
     * 严格解析元字符串为分；遇到空串、非法字符、NaN/Infinity、非法逗号位置或超过 Long 范围时返回 null。
     * 小数位超过 2 位时按截断处理（如 "12.349" -> 1234L），正确保留 "-0.50" / "-.50" 的负号。
     * 带千分位逗号时仅接受标准千分位分组（如 "1,234.56"），拒绝 "12,50" 这类欧式小数逗号误解析。
     */
    fun parseToCentsOrNull(yuanStr: String): Long? {
        val trimmed = yuanStr.trim()
        if (trimmed.isEmpty()) return null

        val negative = trimmed.startsWith("-")
        val unsigned = if (negative || trimmed.startsWith("+")) trimmed.substring(1) else trimmed
        if (unsigned.isEmpty()) return null

        val parts = unsigned.split(".")
        if (parts.size > 2) return null

        val rawIntStr = parts[0]
        val fracStr = if (parts.size == 2) parts[1] else ""
        if (rawIntStr.isEmpty() && fracStr.isEmpty()) return null
        if (!fracStr.all { it in '0'..'9' }) return null

        val intStr = if (rawIntStr.contains(",")) {
            if (!VALID_THOUSANDS_INT_REGEX.matches(rawIntStr)) return null
            rawIntStr.replace(",", "")
        } else {
            if (!rawIntStr.all { it in '0'..'9' }) return null
            rawIntStr
        }

        val intBig = if (intStr.isEmpty()) BigInteger.ZERO else BigInteger(intStr)
        val fracBig = if (fracStr.isEmpty()) {
            BigInteger.ZERO
        } else {
            BigInteger(fracStr.take(2).padEnd(2, '0'))
        }

        val absCents = intBig.multiply(HUNDRED_BIG).add(fracBig)
        val signedCents = if (negative) absCents.negate() else absCents
        if (signedCents < MIN_LONG_BIG || signedCents > MAX_LONG_BIG) return null
        return signedCents.longValueExact()
    }

    /**
     * 元字符串转分为单位的 Long，如 "12.34" -> 1234L, "12" -> 1200L。
     * 非法或溢出输入安全返回 0L。
     */
    fun parseToCents(yuanStr: String): Long {
        return parseToCentsOrNull(yuanStr) ?: 0L
    }
}
