package com.example.jizhang.util

import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyCompatibilityTest {
    @Test fun historicalCentsRoundTripWithoutPrecisionLoss() {
        for (cents in listOf(0L, 1L, 1234L, 99999999999L, 9007199254740993L, Long.MAX_VALUE)) {
            assertEquals(cents, Money.parseToCents(Money.formatCentsPlain(cents)))
        }
    }

    @Test fun editingFormatDoesNotDependOnDeviceLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            assertEquals("1234.56", Money.formatCentsPlain(123456))
            assertEquals("1,234.56", Money.formatCents(123456))
            assertEquals(123456L, Money.parseToCents(Money.formatCentsPlain(123456)))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test fun negativeSubYuanMalformedAndOverflowInputsAreHandledSafely() {
        assertEquals(-50L, Money.parseToCents("-0.50"))
        assertEquals(-50L, Money.parseToCents("-.50"))
        assertEquals(-5L, Money.parseToCents("-0.05"))
        assertEquals(50L, Money.parseToCents(".5"))
        assertEquals(1234L, Money.parseToCents("12.349"))

        assertNull(Money.parseToCentsOrNull(""))
        assertNull(Money.parseToCentsOrNull("."))
        assertNull(Money.parseToCentsOrNull("-"))
        assertNull(Money.parseToCentsOrNull("-."))
        assertNull(Money.parseToCentsOrNull("NaN"))
        assertNull(Money.parseToCentsOrNull("Infinity"))
        assertNull(Money.parseToCentsOrNull("abc.50"))
        assertNull(Money.parseToCentsOrNull("12.-5"))
        assertNull(Money.parseToCentsOrNull("1.2.3"))
        assertNull(Money.parseToCentsOrNull("99999999999999999"))
        assertEquals(0L, Money.parseToCents("99999999999999999"))
    }

    @Test fun commaSeparatedAmountsAcceptValidThousandsAndRejectDecimalCommas() {
        assertEquals(123456L, Money.parseToCentsOrNull("1,234.56"))
        assertEquals(1234567800L, Money.parseToCentsOrNull("12,345,678"))
        assertEquals(-123450L, Money.parseToCentsOrNull("-1,234.50"))

        assertNull(Money.parseToCentsOrNull("12,50"))
        assertNull(Money.parseToCentsOrNull("1,23.45"))
        assertNull(Money.parseToCentsOrNull("1234,567"))
        assertNull(Money.parseToCentsOrNull(",500"))
        assertNull(Money.parseToCentsOrNull("12.3,4"))
        assertEquals(0L, Money.parseToCents("12,50"))
    }

    @Test fun concurrentFormatCentsIsThreadSafe() {
        val executor = Executors.newFixedThreadPool(8)
        try {
            val tasks = (1..200).map { i ->
                Callable {
                    val cents = i * 123_456L
                    Money.formatCents(cents)
                }
            }
            val results = executor.invokeAll(tasks).map { it.get() }
            assertEquals("1,234.56", results.first())
            assertEquals("246,912.00", results.last())
        } finally {
            executor.shutdownNow()
        }
    }
}
