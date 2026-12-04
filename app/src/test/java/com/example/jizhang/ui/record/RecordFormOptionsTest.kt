package com.example.jizhang.ui.record

import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.RecordType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordFormOptionsTest {
    private val expense = CategoryEntity(id = 10, parentId = null, name = "expense", icon = "", colorArgb = 0, type = RecordType.EXPENSE)
    private val child = expense.copy(id = 11, parentId = 10)
    private val income = expense.copy(id = 20, type = RecordType.INCOME)

    @Test fun excludeUsesExistingExpenseCategoriesWithoutChangingTheirIdsOrTypes() {
        val all = listOf(expense, child, income)
        val selectable = RecordFormOptions.categories(all, RecordType.EXCLUDE)
        assertEquals(listOf(expense, child), selectable)
        assertEquals(child, RecordFormOptions.defaultCategory(selectable))
        assertTrue(selectable.all { it.type == RecordType.EXPENSE })
    }

    @Test fun backupCategoriesWithExcludeTypeRemainSelectable() {
        val legacy = expense.copy(id = 30, type = RecordType.EXCLUDE)
        assertTrue(RecordFormOptions.categories(listOf(expense, legacy), RecordType.EXCLUDE).contains(legacy))
    }

    @Test fun editingRetainsHiddenCategoryAndParentButNotOtherHiddenCategories() {
        val hiddenParent = expense.copy(hidden = true)
        val hiddenChild = child.copy(hidden = true)
        val unrelated = child.copy(id = 12, hidden = true)
        val all = listOf(hiddenParent, hiddenChild, unrelated, income)
        assertEquals(listOf(hiddenParent, hiddenChild), RecordFormOptions.categories(all, RecordType.EXPENSE, 11))
        assertFalse(RecordFormOptions.categories(all, RecordType.EXPENSE).contains(hiddenChild))
    }

    @Test fun legacyExcludeRecordKeepsItsIncomeCategory() {
        val selectable = RecordFormOptions.categories(listOf(expense, child, income), RecordType.EXCLUDE, 20)
        assertTrue(selectable.contains(income))
    }

    @Test fun noChildrenDefaultsToPrimaryWithoutChangingCategory() {
        assertEquals(expense, RecordFormOptions.defaultCategory(listOf(expense)))
    }
}
