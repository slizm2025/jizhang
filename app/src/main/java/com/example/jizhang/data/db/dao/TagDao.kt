package com.example.jizhang.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.jizhang.data.db.entity.TagEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TagDao {
    @Query("SELECT * FROM tags ORDER BY sortOrder ASC, id ASC")
    fun getAllTags(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags WHERE id = :id LIMIT 1")
    suspend fun getTagById(id: Long): TagEntity?

    @Query("""
        SELECT t.* FROM tags t
        JOIN record_tags rt ON rt.tagId = t.id
        WHERE rt.recordId = :recordId
    """)
    fun getTagsForRecord(recordId: Long): Flow<List<TagEntity>>

    @Query("""
        SELECT t.* FROM tags t
        JOIN record_tags rt ON rt.tagId = t.id
        WHERE rt.recordId = :recordId
    """)
    suspend fun getTagsForRecordSync(recordId: Long): List<TagEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tag: TagEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tags: List<TagEntity>): List<Long>

    @Update
    suspend fun update(tag: TagEntity)

    @Delete
    suspend fun delete(tag: TagEntity)

    @Query("DELETE FROM tags")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM tags")
    suspend fun count(): Int
}
