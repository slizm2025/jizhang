package com.example.jizhang.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.jizhang.data.db.entity.AccountEntity
import kotlinx.coroutines.flow.Flow

data class AccountWithBalance(
    @Embedded val account: AccountEntity,
    val balanceCents: Long,
    val futureDeltaCents: Long = 0L,
    val futureEntryCount: Int = 0
) {
    val hasFutureEntries: Boolean get() = futureEntryCount > 0
}

data class AccountSumRow(
    val accountId: Long?,          // null 表示未关联账户
    val accountName: String?,
    val accountIcon: String?,
    val colorArgb: Int?,
    val totalCents: Long,
    val cnt: Int
)

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts WHERE archived = 0 ORDER BY sortOrder ASC, id ASC")
    fun getActiveAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY archived ASC, sortOrder ASC, id ASC")
    fun getAllAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getAccountById(id: Long): AccountEntity?

    @Query("SELECT * FROM accounts WHERE archived = 0 ORDER BY sortOrder ASC, id ASC LIMIT 1")
    suspend fun getFirstActiveAccount(): AccountEntity?

    @Query(
        """
        SELECT (SELECT COUNT(*) FROM accounts)
            + (SELECT COUNT(*) FROM records)
            + (SELECT COUNT(*) FROM account_transfers)
            + (SELECT COUNT(*) FROM account_adjustments)
        """
    )
    fun observeBalanceTablesChanged(): Flow<Int>

    @Query(
        """
        SELECT a.*,
            (
                a.initialBalanceCents
                + COALESCE((SELECT SUM(CASE WHEN r.type = 1 THEN r.amountCents WHEN r.type = 0 THEN -r.amountCents ELSE 0 END) FROM records r WHERE r.accountId = a.id AND r.occurredAt <= :asOf), 0)
                + COALESCE((SELECT SUM(t.amountCents) FROM account_transfers t WHERE t.toAccountId = a.id AND t.occurredAt <= :asOf), 0)
                - COALESCE((SELECT SUM(t.amountCents + t.feeCents) FROM account_transfers t WHERE t.fromAccountId = a.id AND t.occurredAt <= :asOf), 0)
                + COALESCE((SELECT SUM(j.deltaCents) FROM account_adjustments j WHERE j.accountId = a.id AND j.occurredAt <= :asOf), 0)
            ) AS balanceCents,
            (
                COALESCE((SELECT SUM(CASE WHEN r.type = 1 THEN r.amountCents WHEN r.type = 0 THEN -r.amountCents ELSE 0 END) FROM records r WHERE r.accountId = a.id AND r.occurredAt > :asOf), 0)
                + COALESCE((SELECT SUM(t.amountCents) FROM account_transfers t WHERE t.toAccountId = a.id AND t.occurredAt > :asOf), 0)
                - COALESCE((SELECT SUM(t.amountCents + t.feeCents) FROM account_transfers t WHERE t.fromAccountId = a.id AND t.occurredAt > :asOf), 0)
                + COALESCE((SELECT SUM(j.deltaCents) FROM account_adjustments j WHERE j.accountId = a.id AND j.occurredAt > :asOf), 0)
            ) AS futureDeltaCents,
            (
                (SELECT COUNT(*) FROM records r WHERE r.accountId = a.id AND r.type IN (0, 1) AND r.occurredAt > :asOf)
                + (SELECT COUNT(*) FROM account_transfers t WHERE (t.toAccountId = a.id OR t.fromAccountId = a.id) AND t.occurredAt > :asOf)
                + (SELECT COUNT(*) FROM account_adjustments j WHERE j.accountId = a.id AND j.occurredAt > :asOf)
            ) AS futureEntryCount
        FROM accounts a
        ORDER BY a.archived ASC, a.sortOrder ASC, a.id ASC
        """
    )
    suspend fun getAllAccountsWithBalanceSync(asOf: Long): List<AccountWithBalance>

    @Query(
        """
        SELECT a.*,
            (
                a.initialBalanceCents
                + COALESCE((SELECT SUM(CASE WHEN r.type = 1 THEN r.amountCents WHEN r.type = 0 THEN -r.amountCents ELSE 0 END) FROM records r WHERE r.accountId = a.id AND r.occurredAt <= :asOf), 0)
                + COALESCE((SELECT SUM(t.amountCents) FROM account_transfers t WHERE t.toAccountId = a.id AND t.occurredAt <= :asOf), 0)
                - COALESCE((SELECT SUM(t.amountCents + t.feeCents) FROM account_transfers t WHERE t.fromAccountId = a.id AND t.occurredAt <= :asOf), 0)
                + COALESCE((SELECT SUM(j.deltaCents) FROM account_adjustments j WHERE j.accountId = a.id AND j.occurredAt <= :asOf), 0)
            ) AS balanceCents,
            (
                COALESCE((SELECT SUM(CASE WHEN r.type = 1 THEN r.amountCents WHEN r.type = 0 THEN -r.amountCents ELSE 0 END) FROM records r WHERE r.accountId = a.id AND r.occurredAt > :asOf), 0)
                + COALESCE((SELECT SUM(t.amountCents) FROM account_transfers t WHERE t.toAccountId = a.id AND t.occurredAt > :asOf), 0)
                - COALESCE((SELECT SUM(t.amountCents + t.feeCents) FROM account_transfers t WHERE t.fromAccountId = a.id AND t.occurredAt > :asOf), 0)
                + COALESCE((SELECT SUM(j.deltaCents) FROM account_adjustments j WHERE j.accountId = a.id AND j.occurredAt > :asOf), 0)
            ) AS futureDeltaCents,
            (
                (SELECT COUNT(*) FROM records r WHERE r.accountId = a.id AND r.type IN (0, 1) AND r.occurredAt > :asOf)
                + (SELECT COUNT(*) FROM account_transfers t WHERE (t.toAccountId = a.id OR t.fromAccountId = a.id) AND t.occurredAt > :asOf)
                + (SELECT COUNT(*) FROM account_adjustments j WHERE j.accountId = a.id AND j.occurredAt > :asOf)
            ) AS futureEntryCount
        FROM accounts a
        WHERE a.id = :accountId
        LIMIT 1
        """
    )
    suspend fun getAccountWithBalanceSync(accountId: Long, asOf: Long): AccountWithBalance?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(account: AccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(accounts: List<AccountEntity>): List<Long>

    @Update
    suspend fun update(account: AccountEntity)

    @Delete
    suspend fun delete(account: AccountEntity)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM accounts")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM accounts WHERE archived = 0")
    suspend fun countActive(): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM accounts")
    suspend fun maxSortOrder(): Int
}
