package com.example.jizhang.data.repo

import androidx.room.withTransaction
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.dao.AccountAdjustmentDao
import com.example.jizhang.data.db.dao.AccountDao
import com.example.jizhang.data.db.dao.AccountTransferDao
import com.example.jizhang.data.db.dao.AccountWithBalance
import com.example.jizhang.data.db.dao.RecordDao
import com.example.jizhang.data.db.dao.TransferWithAccountNames
import com.example.jizhang.data.db.entity.AccountAdjustmentEntity
import com.example.jizhang.data.db.entity.AccountEntity
import com.example.jizhang.data.db.entity.AccountTransferEntity
import com.example.jizhang.di.ServiceLocator
import kotlinx.coroutines.flow.Flow

enum class AccountDeleteResult {
    DELETED,
    HAS_REFERENCES,
    LAST_ACTIVE_ACCOUNT,
    NOT_FOUND
}

class AccountRepo(
    private val database: AppDatabase,
    private val accountDao: AccountDao,
    private val transferDao: AccountTransferDao,
    private val adjustmentDao: AccountAdjustmentDao,
    private val recordDao: RecordDao
) {
    val activeAccounts: Flow<List<AccountEntity>> = accountDao.getActiveAccounts()
    val allAccounts: Flow<List<AccountEntity>> = accountDao.getAllAccounts()
    val allAccountsWithBalance: Flow<List<AccountWithBalance>> = accountDao.getAllAccountsWithBalance()

    fun observeAccountWithBalance(accountId: Long): Flow<AccountWithBalance?> =
        accountDao.observeAccountWithBalance(accountId)

    fun getTransfersByRange(from: Long, to: Long): Flow<List<TransferWithAccountNames>> =
        transferDao.getTransfersByRange(from, to)

    fun getTransfersForAccount(accountId: Long): Flow<List<TransferWithAccountNames>> =
        transferDao.getTransfersForAccount(accountId)

    fun getAdjustmentsForAccount(accountId: Long): Flow<List<AccountAdjustmentEntity>> =
        adjustmentDao.getAdjustmentsForAccount(accountId)

    suspend fun getAccountById(id: Long): AccountEntity? = accountDao.getAccountById(id)

    suspend fun getFirstActiveAccount(): AccountEntity? = accountDao.getFirstActiveAccount()

    suspend fun getTransferById(id: Long): AccountTransferEntity? = transferDao.getById(id)

    suspend fun createAccount(
        name: String,
        icon: String,
        colorArgb: Int,
        initialBalanceCents: Long = 0L,
        includeInTotal: Boolean = true
    ): Long {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "账户名称不能为空" }
        val id = database.withTransaction {
            val nextOrder = accountDao.maxSortOrder() + 1
            accountDao.insert(
                AccountEntity(
                    name = trimmed,
                    icon = icon,
                    colorArgb = colorArgb,
                    initialBalanceCents = initialBalanceCents,
                    includeInTotal = includeInTotal,
                    archived = false,
                    sortOrder = nextOrder,
                    createdAt = System.currentTimeMillis()
                )
            )
        }
        ServiceLocator.notifyCloudDataChangedIfInitialized()
        return id
    }

    suspend fun updateAccount(account: AccountEntity) {
        val trimmed = account.name.trim()
        require(trimmed.isNotEmpty()) { "账户名称不能为空" }
        accountDao.update(account.copy(name = trimmed))
        ServiceLocator.notifyCloudDataChangedIfInitialized()
    }

    /**
     * 事务内原子检查「至少保留一个未归档账户」，防止快速连点归档全部账户。
     */
    suspend fun archiveAccountGuarded(id: Long, archived: Boolean): Boolean {
        val changed = database.withTransaction {
            val existing = accountDao.getAccountById(id)
            if (existing == null || (archived && !existing.archived && accountDao.countActive() <= 1)) {
                false
            } else {
                accountDao.update(existing.copy(archived = archived))
                true
            }
        }
        if (changed) {
            ServiceLocator.notifyCloudDataChangedIfInitialized()
        }
        return changed
    }

    /**
     * 条件物理删除：仅当账户无任何流水、转账或校准记录，且不是最后一个活跃账户时允许删除。
     */
    suspend fun deleteAccountIfUnused(id: Long): AccountDeleteResult {
        val result = database.withTransaction {
            val existing = accountDao.getAccountById(id) ?: return@withTransaction AccountDeleteResult.NOT_FOUND
            if (!existing.archived && accountDao.countActive() <= 1) {
                return@withTransaction AccountDeleteResult.LAST_ACTIVE_ACCOUNT
            }
            val hasRecords = recordDao.countRecordsByAccountId(id) > 0
            val hasTransfers = transferDao.countByAccountId(id) > 0
            val hasAdjustments = adjustmentDao.countByAccountId(id) > 0
            if (hasRecords || hasTransfers || hasAdjustments) {
                return@withTransaction AccountDeleteResult.HAS_REFERENCES
            }
            accountDao.deleteById(id)
            AccountDeleteResult.DELETED
        }
        if (result == AccountDeleteResult.DELETED) {
            ServiceLocator.notifyCloudDataChangedIfInitialized()
        }
        return result
    }

    suspend fun hasReferences(accountId: Long): Boolean = database.withTransaction {
        recordDao.countRecordsByAccountId(accountId) > 0 ||
            transferDao.countByAccountId(accountId) > 0 ||
            adjustmentDao.countByAccountId(accountId) > 0
    }

    suspend fun createTransfer(
        fromAccountId: Long,
        toAccountId: Long,
        amountCents: Long,
        feeCents: Long = 0L,
        occurredAt: Long = System.currentTimeMillis(),
        note: String = ""
    ): Long {
        require(fromAccountId != toAccountId) { "转出与转入账户不能相同" }
        require(amountCents > 0L) { "转账金额必须大于 0" }
        require(feeCents >= 0L) { "手续费不能为负数" }
        val id = database.withTransaction {
            requireNotNull(accountDao.getAccountById(fromAccountId)) { "转出账户不存在" }
            requireNotNull(accountDao.getAccountById(toAccountId)) { "转入账户不存在" }
            val now = System.currentTimeMillis()
            transferDao.insert(
                AccountTransferEntity(
                    fromAccountId = fromAccountId,
                    toAccountId = toAccountId,
                    amountCents = amountCents,
                    feeCents = feeCents,
                    occurredAt = occurredAt,
                    note = note.trim(),
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        ServiceLocator.notifyCloudDataChangedIfInitialized()
        return id
    }

    suspend fun updateTransfer(
        transferId: Long,
        fromAccountId: Long,
        toAccountId: Long,
        amountCents: Long,
        feeCents: Long = 0L,
        occurredAt: Long,
        note: String = ""
    ) {
        require(fromAccountId != toAccountId) { "转出与转入账户不能相同" }
        require(amountCents > 0L) { "转账金额必须大于 0" }
        require(feeCents >= 0L) { "手续费不能为负数" }
        database.withTransaction {
            val existing = transferDao.getById(transferId) ?: return@withTransaction
            requireNotNull(accountDao.getAccountById(fromAccountId)) { "转出账户不存在" }
            requireNotNull(accountDao.getAccountById(toAccountId)) { "转入账户不存在" }
            transferDao.update(
                existing.copy(
                    fromAccountId = fromAccountId,
                    toAccountId = toAccountId,
                    amountCents = amountCents,
                    feeCents = feeCents,
                    occurredAt = occurredAt,
                    note = note.trim(),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        ServiceLocator.notifyCloudDataChangedIfInitialized()
    }

    suspend fun deleteTransfer(transferId: Long) {
        transferDao.deleteById(transferId)
        ServiceLocator.notifyCloudDataChangedIfInitialized()
    }

    /**
     * 余额对账校准：事务内计算当前实时余额与目标实际余额的差额，非零时写入一条可追溯、可撤销的校准记录。
     * 返回实际写入的 deltaCents（0 表示无需校准）。
     */
    suspend fun calibrateBalance(
        accountId: Long,
        targetBalanceCents: Long,
        occurredAt: Long = System.currentTimeMillis(),
        note: String = ""
    ): Long {
        val delta = database.withTransaction {
            val current = accountDao.getAccountWithBalanceSync(accountId)
                ?: throw IllegalArgumentException("账户不存在")
            val diff = targetBalanceCents - current.balanceCents
            if (diff == 0L) return@withTransaction 0L
            adjustmentDao.insert(
                AccountAdjustmentEntity(
                    accountId = accountId,
                    deltaCents = diff,
                    occurredAt = occurredAt,
                    note = note.trim().ifEmpty { "余额校准" },
                    createdAt = System.currentTimeMillis()
                )
            )
            diff
        }
        if (delta != 0L) {
            ServiceLocator.notifyCloudDataChangedIfInitialized()
        }
        return delta
    }

    suspend fun deleteAdjustment(adjustmentId: Long) {
        adjustmentDao.deleteById(adjustmentId)
        ServiceLocator.notifyCloudDataChangedIfInitialized()
    }
}
