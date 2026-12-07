package com.example.jizhang.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.jizhang.data.db.entity.AccountTransferEntity
import kotlinx.coroutines.flow.Flow

data class TransferWithAccountNames(
    val id: Long,
    val fromAccountId: Long,
    val toAccountId: Long,
    val amountCents: Long,
    val feeCents: Long,
    val occurredAt: Long,
    val note: String,
    val createdAt: Long,
    val updatedAt: Long,
    val fromAccountName: String,
    val fromAccountIcon: String,
    val toAccountName: String,
    val toAccountIcon: String
)

@Dao
interface AccountTransferDao {
    @Query("SELECT * FROM account_transfers ORDER BY occurredAt DESC, id DESC")
    fun getAllTransfers(): Flow<List<AccountTransferEntity>>

    @Query("SELECT * FROM account_transfers WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AccountTransferEntity?

    @Query(
        """
        SELECT t.id, t.fromAccountId, t.toAccountId, t.amountCents, t.feeCents,
               t.occurredAt, t.note, t.createdAt, t.updatedAt,
               COALESCE(fa.name, '未知账户') AS fromAccountName,
               COALESCE(fa.icon, 'acct:e_wallet') AS fromAccountIcon,
               COALESCE(ta.name, '未知账户') AS toAccountName,
               COALESCE(ta.icon, 'acct:e_wallet') AS toAccountIcon
        FROM account_transfers t
        LEFT JOIN accounts fa ON fa.id = t.fromAccountId
        LEFT JOIN accounts ta ON ta.id = t.toAccountId
        WHERE t.occurredAt >= :from AND t.occurredAt < :to
        ORDER BY t.occurredAt DESC, t.id DESC
        """
    )
    fun getTransfersByRange(from: Long, to: Long): Flow<List<TransferWithAccountNames>>

    @Query(
        """
        SELECT t.id, t.fromAccountId, t.toAccountId, t.amountCents, t.feeCents,
               t.occurredAt, t.note, t.createdAt, t.updatedAt,
               COALESCE(fa.name, '未知账户') AS fromAccountName,
               COALESCE(fa.icon, 'acct:e_wallet') AS fromAccountIcon,
               COALESCE(ta.name, '未知账户') AS toAccountName,
               COALESCE(ta.icon, 'acct:e_wallet') AS toAccountIcon
        FROM account_transfers t
        LEFT JOIN accounts fa ON fa.id = t.fromAccountId
        LEFT JOIN accounts ta ON ta.id = t.toAccountId
        WHERE t.fromAccountId = :accountId OR t.toAccountId = :accountId
        ORDER BY t.occurredAt DESC, t.id DESC
        """
    )
    fun getTransfersForAccount(accountId: Long): Flow<List<TransferWithAccountNames>>

    @Query("SELECT COUNT(*) FROM account_transfers WHERE fromAccountId = :accountId OR toAccountId = :accountId")
    suspend fun countByAccountId(accountId: Long): Int

    @Query("SELECT COUNT(*) FROM account_transfers")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transfer: AccountTransferEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(transfers: List<AccountTransferEntity>): List<Long>

    @Update
    suspend fun update(transfer: AccountTransferEntity)

    @Delete
    suspend fun delete(transfer: AccountTransferEntity)

    @Query("DELETE FROM account_transfers WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM account_transfers")
    suspend fun deleteAll()
}
