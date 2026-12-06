package com.example.jizhang.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.jizhang.data.db.entity.AccountAdjustmentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountAdjustmentDao {
    @Query("SELECT * FROM account_adjustments ORDER BY occurredAt DESC, id DESC")
    fun getAllAdjustments(): Flow<List<AccountAdjustmentEntity>>

    @Query("SELECT * FROM account_adjustments WHERE accountId = :accountId ORDER BY occurredAt DESC, id DESC")
    fun getAdjustmentsForAccount(accountId: Long): Flow<List<AccountAdjustmentEntity>>

    @Query("SELECT COUNT(*) FROM account_adjustments WHERE accountId = :accountId")
    suspend fun countByAccountId(accountId: Long): Int

    @Query("SELECT COUNT(*) FROM account_adjustments")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(adjustment: AccountAdjustmentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(adjustments: List<AccountAdjustmentEntity>): List<Long>

    @Delete
    suspend fun delete(adjustment: AccountAdjustmentEntity)

    @Query("DELETE FROM account_adjustments WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM account_adjustments")
    suspend fun deleteAll()
}
