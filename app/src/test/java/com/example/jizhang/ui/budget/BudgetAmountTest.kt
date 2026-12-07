package com.example.jizhang.ui.budget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetAmountTest {
    @Test fun oneCentOverBudgetTriggersWarningEvenWhenFloatRatioRoundsToOne() {
        assertFalse(isOverBudget(20_000_000L, 20_000_000L))
        assertTrue(isOverBudget(20_000_001L, 20_000_000L))
    }
}
