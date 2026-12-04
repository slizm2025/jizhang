package com.example.jizhang.util

import java.util.Locale
import org.junit.Assert.assertEquals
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
            assertEquals(123456L, Money.parseToCents(Money.formatCentsPlain(123456)))
        } finally {
            Locale.setDefault(previous)
        }
    }
}
