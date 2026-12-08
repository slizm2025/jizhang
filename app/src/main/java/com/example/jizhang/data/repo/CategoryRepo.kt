package com.example.jizhang.data.repo

import androidx.room.withTransaction
import com.example.jizhang.data.backup.BackupRestore
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.dao.CategoryDao
import com.example.jizhang.data.db.dao.RecordDao
import com.example.jizhang.data.db.entity.CategoryEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class CategoryRepo(
    private val categoryDao: CategoryDao,
    private val recordDao: RecordDao? = null,
    private val database: AppDatabase? = null,
    private val userPreferences: UserPreferences? = null
) {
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
        sortOrder: Int? = null
    ): Long {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "分类名称不能为空" }
        return BackupRestore.withExclusiveAccess {
            val op: suspend () -> Long = {
                if (parentId != null) {
                    val parent = requireNotNull(categoryDao.getCategoryById(parentId)) { "父分类不存在" }
                    require(parent.parentId == null) { "仅支持二级分类层级" }
                    require(parent.type == type) { "子分类类型必须与父分类一致" }
                }
                val nextSortOrder = sortOrder ?: (categoryDao.getMaxSortOrder(parentId, type) + 1)
                val cat = CategoryEntity(
                    parentId = parentId,
                    name = trimmed,
                    icon = icon,
                    colorArgb = colorArgb,
                    type = type,
                    sortOrder = nextSortOrder,
                    hidden = false,
                    isPreset = false
                )
                categoryDao.insert(cat)
            }
            val db = database
            if (db != null) db.withTransaction { op() } else op()
        }
    }

    suspend fun updateCategory(category: CategoryEntity) {
        val trimmed = category.name.trim()
        require(trimmed.isNotEmpty()) { "分类名称不能为空" }
        BackupRestore.withExclusiveAccess {
            val op: suspend () -> Unit = {
                categoryDao.update(category.copy(name = trimmed))
            }
            val db = database
            if (db != null) db.withTransaction { op() } else op()
        }
    }

    suspend fun updateCategoryOrders(ordered: List<CategoryEntity>) {
        if (ordered.isEmpty()) return
        BackupRestore.withExclusiveAccess {
            val updated = ordered.mapIndexed { index, entity ->
                entity.copy(sortOrder = index)
            }
            val db = database
            if (db != null) db.withTransaction { categoryDao.updateAll(updated) }
            else categoryDao.updateAll(updated)
        }
    }

    // 软删除决策：只置 hidden = true，不物理删除；若为该类型最后一个活跃一级分类则拒绝隐藏
    suspend fun hideCategory(id: Long) {
        BackupRestore.withExclusiveAccess {
            val op: suspend () -> Unit = {
                val target = categoryDao.getCategoryById(id)
                if (target != null && target.parentId == null && !target.hidden) {
                    require(categoryDao.countActivePrimaryByType(target.type) > 1) {
                        "至少需要保留一个可用的一级分类"
                    }
                }
                categoryDao.hideCategoryAndChildren(id)
            }
            val db = database
            if (db != null) db.withTransaction { op() } else op()
        }
    }

    suspend fun countRecordsForCategory(categoryId: Long): Int {
        return recordDao?.countRecordsByCategoryId(categoryId) ?: 0
    }

    /**
     * 将源二级分类下的所有历史流水原子性转移至目标二级分类，再隐藏源二级分类。
     * 返回实际迁移的记录条数。
     */
    suspend fun migrateRecordsAndHideSubCategory(
        sourceCategoryId: Long,
        targetCategoryId: Long
    ): Int {
        require(sourceCategoryId != targetCategoryId) { "目标分类不能与原分类相同" }
        val rDao = requireNotNull(recordDao) { "缺少 RecordDao，无法迁移分类记录" }

        val performMigration: suspend () -> Int = {
            val source = categoryDao.getCategoryById(sourceCategoryId)
            val target = categoryDao.getCategoryById(targetCategoryId)
            require(source != null && source.parentId != null) { "仅支持迁移二级分类的历史记录" }
            require(target != null && target.parentId != null && !target.hidden) { "目标必须是未隐藏的有效二级分类" }
            require(source.type == target.type) { "只能在相同收支类型的二级分类之间转移记录" }

            val migratedCount = rDao.migrateRecordsCategory(
                sourceCategoryId = sourceCategoryId,
                targetCategoryId = targetCategoryId,
                updatedAt = System.currentTimeMillis()
            )
            categoryDao.hideCategoryAndChildren(sourceCategoryId)
            migratedCount
        }

        val db = database
        return BackupRestore.withExclusiveAccess {
            val count = if (db != null) db.withTransaction { performMigration() } else performMigration()
            userPreferences?.let { prefs ->
                val bills = prefs.recurringBills.first()
                if (bills.any { it.categoryId == sourceCategoryId }) {
                    prefs.saveRecurringBills(bills.map { bill ->
                        if (bill.categoryId == sourceCategoryId) bill.copy(categoryId = targetCategoryId) else bill
                    })
                }
            }
            count
        }
    }
}
