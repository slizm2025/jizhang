package com.example.jizhang.data.repo

import androidx.room.withTransaction
import com.example.jizhang.data.backup.BackupRestore
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.recurring.PaymentTotals
import com.example.jizhang.data.recurring.totalsByBill
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.dao.RecordDao
import com.example.jizhang.data.db.dao.RecordTagDao
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.dao.TagDao
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordTagEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.db.entity.TagEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

sealed interface RecordUpdateResult {
    data object Updated : RecordUpdateResult
    data object NotFound : RecordUpdateResult
    data class Conflict(val current: RecordEntity) : RecordUpdateResult
}

class RecordRepo(
    private val database: AppDatabase,
    private val recordDao: RecordDao,
    private val recordTagDao: RecordTagDao,
    private val tagDao: TagDao,
    private val userPreferences: UserPreferences? = null
) {
    val allTags: Flow<List<TagEntity>> = tagDao.getAllTags()

    fun recurringExpense(from: Long, to: Long) = recordDao.recurringExpense(from, to)

    val postedTotals = recordDao.postedPayments().map { it.totalsByBill() }

    private suspend fun freezeRecurringHistoryIfNeeded(existing: RecordEntity) {
        val billId = existing.recurringOccurrence?.substringBeforeLast(':')
        if (billId != null && userPreferences != null) {
            val bills = userPreferences.recurringBills.first()
            val bill = bills.find { it.id == billId }
            if (bill != null && bill.unlinkedHistory == null) {
                // Freeze pre-occurrence history before the first edit changes the linked portion.
                // Uses suspend query instead of Room Flow and runs outside SQLite write transaction.
                val posted = recordDao.postedPaymentsSync().totalsByBill()[billId to bill.type] ?: PaymentTotals()
                val count = (bill.recordedCount - posted.count).coerceAtLeast(0)
                val cents = if (count > 0) (bill.recordedTotalCents - posted.cents).coerceAtLeast(0L) else 0L
                userPreferences.saveRecurringBills(bills.map {
                    if (it.id == billId) it.copy(unlinkedHistory = PaymentTotals(count, cents)) else it
                })
            }
        }
    }

    suspend fun deleteRecord(id: Long, expected: RecordWithCategoryAndTags? = null): Boolean = BackupRestore.withExclusiveAccess {
        val preExisting = recordDao.getRecordById(id) ?: return@withExclusiveAccess false
        if (expected != null && (expected.id != id || expected.updatedAt != preExisting.updatedAt ||
                expected.createdAt != preExisting.createdAt || expected.amountCents != preExisting.amountCents ||
                expected.type != preExisting.type || expected.ledgerId != preExisting.ledgerId ||
                expected.categoryId != preExisting.categoryId || expected.accountId != preExisting.accountId ||
                expected.occurredAt != preExisting.occurredAt || expected.note != preExisting.note)) return@withExclusiveAccess false
        freezeRecurringHistoryIfNeeded(preExisting)
        database.withTransaction {
            if (recordDao.getRecordById(id) != preExisting) return@withTransaction false
            recordTagDao.deleteByRecordId(id)
            recordDao.deleteById(id)
            true
        }
    }

    data class PostOccurrenceResult(
        val record: RecordEntity,
        val inserted: Boolean
    )

    suspend fun postOccurrence(
        bill: com.example.jizhang.data.recurring.RecurringBill,
        due: Long,
        ledgerId: Long,
        categoryId: Long,
        occurredAt: Long,
        note: String,
        automatic: Boolean,
        accountId: Long? = null
    ): RecordEntity = checkNotNull(postOccurrenceWithStatus(
        bill = bill,
        due = due,
        ledgerId = ledgerId,
        categoryId = categoryId,
        occurredAt = occurredAt,
        note = note,
        automatic = automatic,
        accountId = accountId
    )) { "入账账户或分类已不可用" }.record

    suspend fun postOccurrenceWithStatus(
        bill: com.example.jizhang.data.recurring.RecurringBill,
        due: Long,
        ledgerId: Long,
        categoryId: Long,
        occurredAt: Long,
        note: String,
        automatic: Boolean,
        accountId: Long? = null
    ): PostOccurrenceResult? = BackupRestore.withExclusiveAccess {
        database.withTransaction {
            val key = "${bill.id}:$due"
            recordDao.getOccurrence(key)?.let { return@withTransaction PostOccurrenceResult(it, inserted = false) }
            val ledger = database.ledgerDao().getLedgerById(ledgerId)
            if (ledger == null || ledger.archived) return@withTransaction null
            if (accountId != null && database.accountDao().getAccountById(accountId)?.archived != false) return@withTransaction null
            val category = database.categoryDao().getCategoryById(categoryId)
            if (category == null || category.hidden || category.type != bill.type) return@withTransaction null
            val now = System.currentTimeMillis()
            val record = RecordEntity(
                ledgerId = ledgerId,
                categoryId = categoryId,
                amountCents = bill.amountCents,
                type = bill.type,
                occurredAt = occurredAt,
                note = note,
                createdAt = now,
                updatedAt = now,
                recurringOccurrence = key,
                recurringAuto = automatic,
                accountId = accountId
            )
            PostOccurrenceResult(record.copy(id = recordDao.insert(record)), inserted = true)
        }
    }

    fun getRecordsByRange(from: Long, to: Long, ledgerId: Long?, accountId: Long? = null): Flow<List<RecordWithCategoryAndTags>> =
        recordDao.getRecordsByRange(from, to, ledgerId, accountId)

    fun getRecordsByAccount(accountId: Long): Flow<List<RecordWithCategoryAndTags>> =
        recordDao.getRecordsByAccount(accountId)

    suspend fun getRecordById(id: Long): RecordEntity? =
        recordDao.getRecordById(id)

    fun getTagsForRecord(recordId: Long): Flow<List<TagEntity>> =
        tagDao.getTagsForRecord(recordId)

    suspend fun getTagsForRecordSync(recordId: Long): List<TagEntity> =
        tagDao.getTagsForRecordSync(recordId)

    suspend fun insertRecord(
        ledgerId: Long,
        categoryId: Long,
        amountCents: Long,
        type: Int,
        occurredAt: Long,
        note: String,
        imagePath: String?,
        tagIds: List<Long>,
        accountId: Long? = null
    ): Long = BackupRestore.withExclusiveAccess {
        require(amountCents > 0L) { "金额必须大于 0" }
        require(type in RecordType.EXPENSE..RecordType.EXCLUDE) { "收支类型无效" }
        database.withTransaction {
            requireNotNull(database.ledgerDao().getLedgerById(ledgerId)) { "账本不存在" }
            val category = requireNotNull(database.categoryDao().getCategoryById(categoryId)) { "分类不存在" }
            require(RecordType.acceptsCategory(type, category.type)) { "分类与收支类型不匹配" }
            if (accountId != null) {
                requireNotNull(database.accountDao().getAccountById(accountId)) { "账户不存在" }
            }
            val now = System.currentTimeMillis()
            val record = RecordEntity(
                ledgerId = ledgerId,
                categoryId = categoryId,
                amountCents = amountCents,
                type = type,
                occurredAt = occurredAt,
                note = note,
                imagePath = imagePath,
                createdAt = now,
                updatedAt = now,
                accountId = accountId
            )
            val recordId = recordDao.insert(record)
            val distinctTagIds = tagIds.distinct()
            if (distinctTagIds.isNotEmpty()) {
                val recordTags = distinctTagIds.map { RecordTagEntity(recordId = recordId, tagId = it) }
                recordTagDao.insertAll(recordTags)
            }
            recordId
        }
    }

    suspend fun updateRecord(
        recordId: Long,
        ledgerId: Long,
        categoryId: Long,
        amountCents: Long,
        type: Int,
        occurredAt: Long,
        note: String,
        imagePath: String?,
        tagIds: List<Long>,
        accountId: Long? = null,
        preserveExistingAccount: Boolean = false,
        expectedOriginal: RecordEntity? = null,
        expectedTagIds: Set<Long>? = null
    ): RecordUpdateResult = BackupRestore.withExclusiveAccess {
        require(amountCents > 0L) { "金额必须大于 0" }
        require(type in RecordType.EXPENSE..RecordType.EXCLUDE) { "收支类型无效" }
        val preExisting = recordDao.getRecordById(recordId) ?: return@withExclusiveAccess RecordUpdateResult.NotFound
        if (expectedOriginal != null && preExisting != expectedOriginal) {
            return@withExclusiveAccess RecordUpdateResult.Conflict(preExisting)
        }
        if (expectedTagIds != null) {
            val currentTagIds = tagDao.getTagsForRecordSync(recordId).mapTo(HashSet()) { it.id }
            if (currentTagIds != expectedTagIds) {
                return@withExclusiveAccess RecordUpdateResult.Conflict(preExisting)
            }
        }
        freezeRecurringHistoryIfNeeded(preExisting)
        database.withTransaction {
            val existing = recordDao.getRecordById(recordId) ?: return@withTransaction RecordUpdateResult.NotFound
            if (expectedOriginal != null && existing != expectedOriginal) {
                return@withTransaction RecordUpdateResult.Conflict(existing)
            }
            if (expectedTagIds != null) {
                val currentTagIds = tagDao.getTagsForRecordSync(recordId).mapTo(HashSet()) { it.id }
                if (currentTagIds != expectedTagIds) {
                    return@withTransaction RecordUpdateResult.Conflict(existing)
                }
            }
            requireNotNull(database.ledgerDao().getLedgerById(ledgerId)) { "账本不存在" }
            val category = requireNotNull(database.categoryDao().getCategoryById(categoryId)) { "分类不存在" }
            val categoryCompatible = RecordType.acceptsCategory(type, category.type) ||
                (type == RecordType.EXCLUDE && existing.categoryId == categoryId)
            require(categoryCompatible) { "分类与收支类型不匹配" }
            val resolvedAccountId = if (preserveExistingAccount) existing.accountId else accountId
            if (resolvedAccountId != null) {
                requireNotNull(database.accountDao().getAccountById(resolvedAccountId)) { "账户不存在" }
            }
            val updated = existing.copy(
                ledgerId = ledgerId,
                categoryId = categoryId,
                amountCents = amountCents,
                type = type,
                occurredAt = occurredAt,
                note = note,
                imagePath = imagePath,
                accountId = resolvedAccountId,
                updatedAt = System.currentTimeMillis()
            )
            recordDao.update(updated)

            recordTagDao.deleteByRecordId(recordId)
            val distinctTagIds = tagIds.distinct()
            if (distinctTagIds.isNotEmpty()) {
                val recordTags = distinctTagIds.map { RecordTagEntity(recordId = recordId, tagId = it) }
                recordTagDao.insertAll(recordTags)
            }
            RecordUpdateResult.Updated
        }
    }

    suspend fun createTag(name: String, colorArgb: Int): Long = BackupRestore.withExclusiveAccess {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "标签名称不能为空" }
        val tag = TagEntity(
            name = trimmed,
            colorArgb = colorArgb,
            sortOrder = 0,
            createdAt = System.currentTimeMillis()
        )
        tagDao.insert(tag)
    }

    suspend fun deleteTag(tag: TagEntity) = BackupRestore.withExclusiveAccess {
        database.withTransaction {
            recordTagDao.deleteByTagId(tag.id)
            tagDao.delete(tag)
        }
    }

    fun searchRecords(
        ledgerId: Long?,
        categoryId: Long?,
        tagId: Long?,
        type: Int?,
        minAmount: Long?,
        maxAmount: Long?,
        from: Long?,
        to: Long?,
        keyword: String?,
        accountId: Long? = null
    ): Flow<List<RecordWithCategoryAndTags>> =
        recordDao.searchRecords(
            ledgerId = ledgerId,
            categoryId = categoryId,
            tagId = tagId,
            type = type,
            minAmount = minAmount,
            maxAmount = maxAmount,
            from = from,
            to = to,
            keyword = escapeLikeKeyword(keyword),
            accountId = accountId
        )

    companion object {
        internal fun escapeLikeKeyword(keyword: String?): String? {
            val trimmed = keyword?.trim()?.ifEmpty { null } ?: return null
            return trimmed
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
        }
    }
}
