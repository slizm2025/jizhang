package com.example.jizhang.util

import com.example.jizhang.data.db.entity.LedgerEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LedgerSelectionTest {
    private val active = LedgerEntity(id = 7, name = "active", icon = "", colorArgb = 0, createdAt = 1)
    private val archived = active.copy(id = 3, archived = true)

    @Test fun overviewKeepsAllLedgersSelection() {
        assertNull(LedgerSelection.forOverview(null, listOf(active)))
    }

    @Test fun overviewRetainsExistingLedgerId() {
        assertEquals(7L, LedgerSelection.forOverview(7, listOf(active)))
    }

    @Test fun missingAndArchivedLedgerUseSameFallbackForOverviewAndNewRecord() {
        for (saved in listOf(3L, 999L)) {
            val ledgers = listOf(archived, active)
            assertEquals(7L, LedgerSelection.forOverview(saved, ledgers))
            assertEquals(7L, LedgerSelection.forNewRecord(saved, ledgers))
        }
    }

    @Test fun newRecordNeedsConcreteActiveLedgerEvenInAllLedgersView() {
        assertEquals(7L, LedgerSelection.forNewRecord(null, listOf(archived, active)))
        assertEquals(0L, LedgerSelection.forNewRecord(3, listOf(archived)))
        assertNull(LedgerSelection.forOverview(3, listOf(archived)))
    }
}
