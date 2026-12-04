package com.example.jizhang.util

import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.entity.RecordType
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordSortOrderTest {

    private fun sampleRecord(id: Long, amountCents: Long, occurredAt: Long) = RecordWithCategoryAndTags(
        id = id,
        ledgerId = 1L,
        categoryId = 1L,
        amountCents = amountCents,
        type = RecordType.EXPENSE,
        occurredAt = occurredAt,
        note = "",
        imagePath = null,
        createdAt = occurredAt,
        updatedAt = occurredAt,
        categoryName = "午餐",
        categoryIcon = "🍱",
        categoryColor = 0xFF4CAF50.toInt(),
        parentCategoryId = null,
        parentCategoryName = null
    )

    @Test
    fun sortsByAmountDescendingAndAscendingWithTimeTieBreaker() {
        val r1 = sampleRecord(id = 1L, amountCents = 2500L, occurredAt = 1000L)
        val r2 = sampleRecord(id = 2L, amountCents = 9900L, occurredAt = 500L)
        val r3 = sampleRecord(id = 3L, amountCents = 2500L, occurredAt = 2000L)
        val r4 = sampleRecord(id = 4L, amountCents = 1200L, occurredAt = 3000L)
        val input = listOf(r1, r2, r3, r4)

        val desc = RecordSortOrder.sortRecords(input, RecordSortOrder.AMOUNT_DESC)
        assertEquals(listOf(2L, 3L, 1L, 4L), desc.map { it.id })

        val asc = RecordSortOrder.sortRecords(input, RecordSortOrder.AMOUNT_ASC)
        assertEquals(listOf(4L, 3L, 1L, 2L), asc.map { it.id })

        val byTime = RecordSortOrder.sortRecords(input, RecordSortOrder.TIME_DESC)
        assertEquals(listOf(4L, 3L, 1L, 2L), byTime.map { it.id })
    }

    @Test
    fun dateRangeYearCoversExactNaturalYear() {
        val (from, to) = DateRange.getYearRange(2026)
        assertEquals("2026-01-01", DateRange.formatDate(from))
        assertEquals("2026-12-31", DateRange.formatDate(to - 1))
        assertEquals("2026年", DateRange.formatYearDisplay(2026))
    }
}
