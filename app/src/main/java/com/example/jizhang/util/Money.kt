package com.example.jizhang.util

import java.text.DecimalFormat
import java.math.BigDecimal

/**
 * 强制约定：任何金额的显示与解析必须经过 util/Money.kt，禁止在 UI 层散落 /100.0。
 * 内部存储一律为以「分」为单位的 Long 正整数。
 */
object Money {
    private val decimalFormat = DecimalFormat("#,##0.00")

    /**
     * 分转元字符串显示（带千分位），如 123456L -> "1,234.56"
     */
    fun formatCents(cents: Long): String {
        return decimalFormat.format(BigDecimal.valueOf(cents, 2))
    }

    /**
     * 分转纯元字符串（无千分位，用于输入编辑等），如 123456L -> "1234.56"
     */
    fun formatCentsPlain(cents: Long): String {
        return BigDecimal.valueOf(cents, 2).toPlainString()
    }

    /**
     * 元字符串转分为单位的 Long，如 "12.34" -> 1234L, "12" -> 1200L
     * 避免浮点误差，通过字符串拆分整数和小数部分
     */
    fun parseToCents(yuanStr: String): Long {
        val trimmed = yuanStr.trim().replace(",", "")
        if (trimmed.isEmpty()) return 0L

        return try {
            val parts = trimmed.split(".")
            val integerPart = parts[0].toLongOrNull() ?: 0L
            val fractionPart = if (parts.size > 1) {
                val frac = parts[1]
                when {
                    frac.isEmpty() -> 0L
                    frac.length == 1 -> (frac + "0").take(2).toLongOrNull() ?: 0L
                    else -> frac.take(2).toLongOrNull() ?: 0L
                }
            } else {
                0L
            }
            if (integerPart < 0) {
                -(Math.abs(integerPart) * 100 + fractionPart)
            } else {
                integerPart * 100 + fractionPart
            }
        } catch (e: Exception) {
            0L
        }
    }
}
