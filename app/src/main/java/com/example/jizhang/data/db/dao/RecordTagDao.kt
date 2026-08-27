package com.example.jizhang.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.jizhang.data.db.entity.RecordTagEntity

@Dao
interface RecordTagDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(recordTag: RecordTagEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(recordTags: List<RecordTagEntity>)

    @Query("DELETE FROM record_tags WHERE recordId = :recordId")
    suspend fun deleteByRecordId(recordId: Long)

    @Query("DELETE FROM record_tags WHERE tagId = :tagId")
    suspend fun deleteByTagId(tagId: Long)

    @Query("SELECT * FROM record_tags")
    suspend fun getAllRecordTags(): List<RecordTagEntity>

    @Query("DELETE FROM record_tags")
    suspend fun deleteAll()
}
