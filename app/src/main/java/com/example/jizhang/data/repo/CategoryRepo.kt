package com.example.jizhang.data.repo

import com.example.jizhang.data.db.dao.CategoryDao
import com.example.jizhang.data.db.entity.CategoryEntity
import kotlinx.coroutines.flow.Flow

class CategoryRepo(private val categoryDao: CategoryDao) {
    val allActiveCategories: Flow<List<CategoryEntity>> = categoryDao.getAllActiveCategories()
    val allCategories: Flow<List<CategoryEntity>> = categoryDao.getAllCategories()

    fun getPrimaryCategories(type: Int): Flow<List<CategoryEntity>> =
        categoryDao.getPrimaryCategories(type)

    fun getSubCategories(parentId: Long): Flow<List<CategoryEntity>> =
        categoryDao.getSubCategories(parentId)

    fun getCategoriesByType(type: Int): Flow<List<CategoryEntity>> =
        categoryDao.getCategoriesByType(type)

    suspend fun getCategoryById(id: Long): CategoryEntity? =
        categoryDao.getCategoryById(id)

    suspend fun addCategory(
        parentId: Long?,
        name: String,
        icon: String,
        colorArgb: Int,
        type: Int,
        sortOrder: Int = 0
    ): Long {
        val cat = CategoryEntity(
            parentId = parentId,
            name = name,
            icon = icon,
            colorArgb = colorArgb,
            type = type,
            sortOrder = sortOrder,
            hidden = false,
            isPreset = false
        )
        return categoryDao.insert(cat)
    }

    suspend fun updateCategory(category: CategoryEntity) {
        categoryDao.update(category)
    }

    // 软删除决策：只置 hidden = true，不物理删除
    suspend fun hideCategory(id: Long) {
        categoryDao.hideCategoryAndChildren(id)
    }
}
