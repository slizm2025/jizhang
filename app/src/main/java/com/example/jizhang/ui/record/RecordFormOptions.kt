package com.example.jizhang.ui.record

import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.RecordType

internal object RecordFormOptions {
    fun categories(
        all: List<CategoryEntity>,
        type: Int,
        retainedCategoryId: Long? = null
    ): List<CategoryEntity> {
        val retained = all.find { it.id == retainedCategoryId }
        return all.filter { category ->
            val matchesType = category.type == type ||
                (type == RecordType.EXCLUDE && category.type == RecordType.EXPENSE)
            (!category.hidden && matchesType) ||
                category.id == retained?.id || category.id == retained?.parentId
        }
    }

    fun defaultCategory(categories: List<CategoryEntity>): CategoryEntity? {
        val primary = categories.firstOrNull { it.parentId == null }
        return categories.firstOrNull { it.parentId == primary?.id && it.parentId != null }
            ?: primary ?: categories.firstOrNull()
    }
}
