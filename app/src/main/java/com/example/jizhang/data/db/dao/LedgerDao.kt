package com.example.jizhang.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.jizhang.data.db.entity.LedgerEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {
    @Query("SELECT * FROM ledgers WHERE archived = 0 ORDER BY sortOrder ASC, id ASC")
    fun getAllActiveLedgers(): Flow<List<LedgerEntity>>

    @Query("SELECT * FROM ledgers ORDER BY sortOrder ASC, id ASC")
    fun getAllLedgers(): Flow<List<LedgerEntity>>

    @Query("SELECT * FROM ledgers WHERE id = :id LIMIT 1")
    suspend fun getLedgerById(id: Long): LedgerEntity?

    @Query("SELECT * FROM ledgers WHERE archived = 0 ORDER BY sortOrder ASC, id ASC LIMIT 1")
    suspend fun getFirstActiveLedger(): LedgerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(ledger: LedgerEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(ledgers: List<LedgerEntity>): List<Long>

    @Update
    suspend fun update(ledger: LedgerEntity)

    @Delete
    suspend fun delete(ledger: LedgerEntity)

    @Query("DELETE FROM ledgers")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM ledgers")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM ledgers WHERE archived = 0")
    suspend fun countActive(): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM ledgers")
    suspend fun maxSortOrder(): Int
}
