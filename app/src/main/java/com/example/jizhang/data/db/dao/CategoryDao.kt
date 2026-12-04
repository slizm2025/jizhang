package com.example.jizhang.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.jizhang.data.db.entity.CategoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE hidden = 0 ORDER BY sortOrder ASC, id ASC")
    fun getAllActiveCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
    fun getAllCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE parentId IS NULL AND hidden = 0 AND type = :type ORDER BY sortOrder ASC, id ASC")
    fun getPrimaryCategories(type: Int): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE parentId = :parentId AND hidden = 0 ORDER BY sortOrder ASC, id ASC")
    fun getSubCategories(parentId: Long): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getCategoryById(id: Long): CategoryEntity?

    @Query("SELECT * FROM categories WHERE hidden = 0 AND type = :type ORDER BY sortOrder ASC, id ASC")
    fun getCategoriesByType(type: Int): Flow<List<CategoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(category: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(categories: List<CategoryEntity>): List<Long>

    @Update
    suspend fun update(category: CategoryEntity)

    @Update
    suspend fun updateAll(categories: List<CategoryEntity>)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM categories WHERE ((:parentId IS NULL AND parentId IS NULL) OR parentId = :parentId) AND type = :type")
    suspend fun getMaxSortOrder(parentId: Long?, type: Int): Int

    @Query("UPDATE categories SET hidden = 1 WHERE id = :id OR parentId = :id")
    suspend fun hideCategoryAndChildren(id: Long)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM categories WHERE parentId IS NULL AND hidden = 0 AND type = :type")
    suspend fun countActivePrimaryByType(type: Int): Int
}
