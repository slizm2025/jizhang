package com.example.jizhang.ui.search

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchQueryTimingTest {
    @Test fun openingWithFiltersAndTappingAFilterRunImmediately() {
        val initial = SearchFilter(categoryId = 4, keyword = "coffee")
        assertFalse(initial.shouldDebounceAfter(null))
        assertFalse(initial.copy(tagId = 7).shouldDebounceAfter(initial))
    }

    @Test fun typingDelaysTheQueryAndClearingRunsImmediately() {
        val empty = SearchFilter()
        val first = empty.copy(keyword = "c")
        assertTrue(first.shouldDebounceAfter(empty))
        assertTrue(first.copy(keyword = "coffee").shouldDebounceAfter(first))
        assertTrue(empty.copy(minAmountStr = "12").shouldDebounceAfter(empty))
        assertFalse(empty.shouldDebounceAfter(first))
    }
}
