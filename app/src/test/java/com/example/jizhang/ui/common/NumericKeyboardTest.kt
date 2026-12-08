package com.example.jizhang.ui.common

import com.example.jizhang.util.Money
import org.junit.Assert.assertEquals
import org.junit.Test

class NumericKeyboardTest {
    @Test fun chainedOperatorsKeepNegativeIntermediateAmount() {
        var input = "0"
        for (key in listOf("1", "0", "-", "2", "0", "+", "3", "0", "ok")) {
            handleKeyPress(key, input, { input = it }, {})
        }
        assertEquals("20", input)
    }

    @Test fun confirmingHistoricalAmountRetainsEveryCent() {
        for (cents in listOf(1L, 123456L, 9007199254740993L, Long.MAX_VALUE)) {
            val confirmed = evaluateSimpleExpression(Money.formatCentsPlain(cents))
            assertEquals(cents, Money.parseToCents(confirmed))
        }
    }

    @Test fun arithmeticUsesDecimalAmounts() {
        assertEquals("0.3", evaluateSimpleExpression("0.1+0.2"))
        assertEquals("1.99", evaluateSimpleExpression("2.00-0.01"))
        assertEquals("0", evaluateSimpleExpression("1-2"))
        assertEquals("10", evaluateSimpleExpression("10+"))
        assertEquals("20", evaluateSimpleExpression("-10+30"))
        assertEquals("15", evaluateSimpleExpression("+15"))
    }
}
