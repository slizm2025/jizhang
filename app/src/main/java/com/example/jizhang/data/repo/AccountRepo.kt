package com.example.jizhang.data.repo

import androidx.room.withTransaction
import com.example.jizhang.data.backup.BackupRestore
import com.example.jizhang.data.datastore.UserPreferences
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update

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
    private val recordDao: RecordDao,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val userPreferences: UserPreferences? = null
) {
    private val balanceRefreshTick = MutableStateFlow(0L)

    fun refreshBalances() {
        balanceRefreshTick.update { it + 1L }
    }

    val activeAccounts: Flow<List<AccountEntity>> = accountDao.getActiveAccounts()
    val allAccounts: Flow<List<AccountEntity>> = accountDao.getAllAccounts()
    @OptIn(ExperimentalCoroutinesApi::class)
    val allAccountsWithBalance: Flow<List<AccountWithBalance>> =
        combine(accountDao.observeBalanceTablesChanged(), balanceRefreshTick) { _, _ -> Unit }
            .transformLatest {
                var balances = accountDao.getAllAccountsWithBalanceSync(nowProvider())
                emit(balances)
                while (balances.any { it.hasFutureEntries }) {
                    delay(60_000L)
                    balances = accountDao.getAllAccountsWithBalanceSync(nowProvider())
                    emit(balances)
                }
            }

    fun observeAccountWithBalance(accountId: Long): Flow<AccountWithBalance?> =
        allAccountsWithBalance.map { balances ->
            balances.find { it.account.id == accountId }
        }

    suspend fun getAccountWithBalanceAt(accountId: Long, asOf: Long): AccountWithBalance? =
        accountDao.getAccountWithBalanceSync(accountId, asOf)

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
        val id = BackupRestore.withExclusiveAccess {
            database.withTransaction {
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
        }
        ServiceLocator.notifyCloudDataChangedIfInitialized()
        return id
    }

    suspend fun updateAccount(account: AccountEntity) {
        val trimmed = account.name.trim()
        require(trimmed.isNotEmpty()) { "账户名称不能为空" }
        BackupRestore.withExclusiveAccess {
            database.withTransaction {
                val existing = accountDao.getAccountById(account.id)
                    ?: throw IllegalArgumentException("账户不存在")
                if (account.archived && !existing.archived && accountDao.countActive() <= 1) {
                    throw IllegalStateException("至少需要保留一个活跃账户")
                }
                accountDao.update(account.copy(name = trimmed))
            }
        }
        ServiceLocator.notifyCloudDataChangedIfInitialized()
    }

    /**
     * 事务内原子检查「至少保留一个未归档账户」，防止快速连点归档全部账户。
     */
    suspend fun archiveAccountGuarded(id: Long, archived: Boolean): Boolean {
        val changed = BackupRestore.withExclusiveAccess {
            database.withTransaction {
                val existing = accountDao.getAccountById(id)
                if (existing == null || (archived && !existing.archived && accountDao.countActive() <= 1)) {
                    false
                } else {
                    accountDao.update(existing.copy(archived = archived))
                    true
                }
            }
        }
        if (changed) {
            ServiceLocator.notifyCloudDataChangedIfInitialized()
        }
        return changed
    }

    /**
     * 条件物理删除：仅当账户无任何流水、转账、校准记录及周期账单/默认入账账户引用，且不是最后一个活跃账户时允许删除。
     */
    suspend fun deleteAccountIfUnused(id: Long): AccountDeleteResult {
        val result = BackupRestore.withExclusiveAccess {
            val hasPrefRefs = hasPreferenceReferences(id)
            database.withTransaction {
                val existing = accountDao.getAccountById(id) ?: return@withTransaction AccountDeleteResult.NOT_FOUND
                if (!existing.archived && accountDao.countActive() <= 1) {
                    return@withTransaction AccountDeleteResult.LAST_ACTIVE_ACCOUNT
                }
                val hasRecords = recordDao.countRecordsByAccountId(id) > 0
                val hasTransfers = transferDao.countByAccountId(id) > 0
                val hasAdjustments = adjustmentDao.countByAccountId(id) > 0
                if (hasRecords || hasTransfers || hasAdjustments || hasPrefRefs) {
                    return@withTransaction AccountDeleteResult.HAS_REFERENCES
                }
                accountDao.deleteById(id)
                AccountDeleteResult.DELETED
            }
        }
        if (result == AccountDeleteResult.DELETED) {
            ServiceLocator.notifyCloudDataChangedIfInitialized()
        }
        return result
    }

    suspend fun hasReferences(accountId: Long): Boolean = BackupRestore.withExclusiveAccess {
        if (hasPreferenceReferences(accountId)) return@withExclusiveAccess true
        database.withTransaction {
            recordDao.countRecordsByAccountId(accountId) > 0 ||
                transferDao.countByAccountId(accountId) > 0 ||
                adjustmentDao.countByAccountId(accountId) > 0
        }
    }

    private suspend fun hasPreferenceReferences(accountId: Long): Boolean {
        val prefs = userPreferences ?: return false
        val billsReferenced = prefs.recurringBills.first().any { it.accountId == accountId }
        if (billsReferenced) return true
        val profileReferenced = prefs.userProfile.first().defaultIncomeAccountId == accountId
        return profileReferenced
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
        try {
            Math.addExact(amountCents, feeCents)
        } catch (_: ArithmeticException) {
            throw IllegalArgumentException("转账金额与手续费之和超出上限")
        }
        val id = BackupRestore.withExclusiveAccess {
            database.withTransaction {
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
        }
        ServiceLocator.notifyCloudDataChangedIfInitialized()
        return id
    }

    suspend fun saveTransfer(
        transferId: Long?, fromAccountId: Long, toAccountId: Long, amountCents: Long,
        feeCents: Long, occurredAt: Long, note: String, expected: TransferWithAccountNames? = null
    ) {
        if (transferId == null) {
            createTransfer(fromAccountId, toAccountId, amountCents, feeCents, occurredAt, note)
        } else {
            updateTransfer(transferId, fromAccountId, toAccountId, amountCents, feeCents, occurredAt, note, expected)
        }
    }

    suspend fun updateTransfer(
        transferId: Long,
        fromAccountId: Long,
        toAccountId: Long,
        amountCents: Long,
        feeCents: Long = 0L,
        occurredAt: Long,
        note: String = "",
        expected: TransferWithAccountNames? = null
    ) {
        require(fromAccountId != toAccountId) { "转出与转入账户不能相同" }
        require(amountCents > 0L) { "转账金额必须大于 0" }
        require(feeCents >= 0L) { "手续费不能为负数" }
        try {
            Math.addExact(amountCents, feeCents)
        } catch (_: ArithmeticException) {
            throw IllegalArgumentException("转账金额与手续费之和超出上限")
        }
        BackupRestore.withExclusiveAccess {
            database.withTransaction {
                val existing = checkNotNull(transferDao.getById(transferId)) { "转账记录已不存在" }
                check(expected == null || expected.matches(existing)) { "转账已变更，请重新打开后编辑" }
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
        }
        ServiceLocator.notifyCloudDataChangedIfInitialized()
    }

    private fun TransferWithAccountNames.matches(row: AccountTransferEntity): Boolean =
        id == row.id && updatedAt == row.updatedAt && createdAt == row.createdAt &&
            fromAccountId == row.fromAccountId && toAccountId == row.toAccountId &&
            amountCents == row.amountCents && feeCents == row.feeCents &&
            occurredAt == row.occurredAt && note == row.note

    suspend fun deleteTransfer(expected: TransferWithAccountNames) {
        BackupRestore.withExclusiveAccess {
            database.withTransaction {
                val existing = checkNotNull(transferDao.getById(expected.id)) { "转账记录已不存在" }
                check(expected.matches(existing)) { "转账已变更，请重新打开后删除" }
                transferDao.deleteById(expected.id)
            }
        }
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
        val delta = BackupRestore.withExclusiveAccess {
            database.withTransaction {
                val current = accountDao.getAccountWithBalanceSync(accountId, occurredAt)
                    ?: throw IllegalArgumentException("账户不存在")
                val diff = try {
                    Math.subtractExact(targetBalanceCents, current.balanceCents)
                } catch (_: ArithmeticException) {
                    throw IllegalArgumentException("余额差额超出计算上限")
                }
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
        }
        if (delta != 0L) {
            ServiceLocator.notifyCloudDataChangedIfInitialized()
        }
        return delta
    }

    suspend fun deleteAdjustment(adjustmentId: Long) {
        BackupRestore.withExclusiveAccess {
            adjustmentDao.deleteById(adjustmentId)
        }
        ServiceLocator.notifyCloudDataChangedIfInitialized()
    }
}
