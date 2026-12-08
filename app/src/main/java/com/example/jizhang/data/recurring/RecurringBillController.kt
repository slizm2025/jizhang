package com.example.jizhang.data.recurring

import com.example.jizhang.data.backup.BackupRestore
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.entity.AccountEntity
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.repo.AccountRepo
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.RecordRepo
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.util.DateRange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

class RecurringBillController(
    private val userPreferences: UserPreferences,
    private val recordRepo: RecordRepo,
    private val ledgerRepo: LedgerRepo,
    private val categoryRepo: CategoryRepo,
    private val accountRepo: AccountRepo? = null
) {
    companion object {
        private const val MAX_CATCH_UP_PER_BILL = 12
        private const val MAX_TOTAL_AUTO_POSTS_PER_RUN = 365
    }

    private data class BatchOutcome(
        val newlyInsertedCount: Int,
        val advancedCount: Int,
        val hitPerBillLimit: Boolean
    )

    private val mutex = Mutex()

    val bills: Flow<List<RecurringBill>> = combine(userPreferences.recurringBills, recordRepo.postedTotals) { saved, totals ->
        saved.map { it.withPostedTotals(totals[it.id to it.type]) }
    }

    fun monthlyPaid(today: LocalDate): Flow<Long> {
        val (from, to) = DateRange.getMonthRange(YearMonth.from(today))
        return recordRepo.recurringExpense(from, to)
    }

    private val _lastAutoInsertedNotice = MutableStateFlow<String?>(null)
    val lastAutoInsertedNotice: StateFlow<String?> = _lastAutoInsertedNotice.asStateFlow()

    fun clearAutoInsertedNotice() {
        _lastAutoInsertedNotice.value = null
    }

    /**
     * 检查并自动入账所有「已启用 + 开启自动入账 + 已到期」的周期账单。
     * 返回实际入账的流水笔数。
     */
    suspend fun processDueAutoBills(
        today: LocalDate = LocalDate.now(DateRange.zoneId)
    ): Int = mutex.withLock {
        var totalInserted = 0
        var totalAdvanced = 0
        var shouldContinue: Boolean
        do {
            val remainingBudget = MAX_TOTAL_AUTO_POSTS_PER_RUN - totalAdvanced
            if (remainingBudget <= 0) break
            val outcome = processDueBatch(today, remainingBudget)
            totalInserted += outcome.newlyInsertedCount
            totalAdvanced += outcome.advancedCount
            shouldContinue = outcome.hitPerBillLimit && outcome.advancedCount > 0 && totalAdvanced < MAX_TOTAL_AUTO_POSTS_PER_RUN
        } while (shouldContinue)
        if (totalInserted > 0) {
            _lastAutoInsertedNotice.value = "已自动入账 $totalInserted 笔到期周期账单"
            ServiceLocator.notifyCloudDataChangedIfInitialized()
        }
        totalInserted
    }

    private suspend fun processDueBatch(today: LocalDate, maxPostsInBatch: Int): BatchOutcome =
        BackupRestore.withExclusiveAccess {
            val currentBills = userPreferences.recurringBills.first()
            if (currentBills.isEmpty()) return@withExclusiveAccess BatchOutcome(0, 0, false)

            val todayEpoch = today.toEpochDay()
            val hasCandidate = currentBills.any {
                it.enabled && it.autoRecord && it.nextDueEpochDay <= todayEpoch && it.amountCents > 0L
            }
            if (!hasCandidate) return@withExclusiveAccess BatchOutcome(0, 0, false)

            val activeLedgers = ledgerRepo.activeLedgers.first()
            val allCategories = categoryRepo.allCategories.first()
            if (activeLedgers.isEmpty() || allCategories.isEmpty()) return@withExclusiveAccess BatchOutcome(0, 0, false)
            val accountModeEnabled = userPreferences.accountModeEnabled.first()
            val activeAccounts = if (accountModeEnabled) accountRepo?.activeAccounts?.first().orEmpty() else emptyList()

            var insertedCount = 0
            var advancedCount = 0
            var changed = false
            var hitPerBillLimit = false

            val updatedBills = currentBills.map { bill ->
                if (!bill.enabled || !bill.autoRecord || bill.nextDueEpochDay > todayEpoch || bill.amountCents <= 0L) {
                    bill
                } else {
                    val targetLedgerId = resolveLedgerId(bill.ledgerId, activeLedgers)
                    val targetCategoryId = resolveCategoryId(bill.categoryId, bill.type, allCategories)
                    val targetAccountId = if (accountModeEnabled) resolveAccountId(bill.accountId, activeAccounts) else null
                    if (targetLedgerId == null || targetCategoryId == null ||
                        (accountModeEnabled && targetAccountId == null)) {
                        bill
                    } else {
                        var cursor = LocalDate.ofEpochDay(bill.nextDueEpochDay)
                        var catchUp = 0
                        var lastTriggered = bill.lastTriggeredEpochDay
                        var addedCount = 0
                        var addedAmount = 0L
                        var advancedAny = false

                        while (!cursor.isAfter(today) && catchUp < MAX_CATCH_UP_PER_BILL && advancedCount < maxPostsInBatch) {
                            val cursorEpoch = cursor.toEpochDay()
                            val occurredAt = computeOccurredAtMillis(cursor, today)
                            val note = buildRecordNote(bill, isAuto = true)
                            val res = recordRepo.postOccurrenceWithStatus(
                                bill = bill,
                                due = cursorEpoch,
                                ledgerId = targetLedgerId,
                                categoryId = targetCategoryId,
                                occurredAt = occurredAt,
                                note = note,
                                automatic = true,
                                accountId = targetAccountId
                            ) ?: break
                            val posted = res.record
                            val notYetCounted = res.inserted ||
                                bill.lastTriggeredEpochDay == null ||
                                cursorEpoch > bill.lastTriggeredEpochDay
                            if (res.inserted) {
                                insertedCount++
                            }
                            if (notYetCounted) {
                                addedAmount += posted.amountCents
                                addedCount++
                            }
                            advancedCount++
                            advancedAny = true
                            if (lastTriggered == null || cursorEpoch > lastTriggered) {
                                lastTriggered = cursorEpoch
                            }
                            cursor = RecurringScheduleCalculator.advanceDate(
                                current = cursor,
                                frequency = bill.frequency,
                                interval = bill.interval,
                                anchorDayOfMonth = bill.anchorDayOfMonth
                            )
                            catchUp++
                        }

                        if (!cursor.isAfter(today) && catchUp >= MAX_CATCH_UP_PER_BILL) {
                            hitPerBillLimit = true
                        }

                        if (advancedAny) {
                            changed = true
                            bill.copy(
                                ledgerId = targetLedgerId,
                                categoryId = targetCategoryId,
                                nextDueEpochDay = cursor.toEpochDay(),
                                lastTriggeredEpochDay = lastTriggered,
                                recordedCount = bill.recordedCount + addedCount,
                                recordedTotalCents = bill.recordedTotalCents + addedAmount
                            )
                        } else {
                            bill
                        }
                    }
                }
            }

            if (changed) {
                userPreferences.saveRecurringBills(updatedBills)
            }
            BatchOutcome(insertedCount, advancedCount, hitPerBillLimit)
        }

    /**
     * 手动确认入账一笔周期账单（支持到期确认，也支持用户提前手动记一笔并推进下一周期）。
     */
    suspend fun confirmBillOnce(
        billId: String,
        today: LocalDate = LocalDate.now(DateRange.zoneId),
        expectedDue: Long? = null
    ): Boolean = mutex.withLock {
        val confirmed = BackupRestore.withExclusiveAccess {
            val currentBills = userPreferences.recurringBills.first()
            val bill = currentBills.find { it.id == billId } ?: return@withExclusiveAccess false
            if (bill.amountCents <= 0L || (expectedDue != null && bill.nextDueEpochDay != expectedDue)) return@withExclusiveAccess false

            val activeLedgers = ledgerRepo.activeLedgers.first()
            val allCategories = categoryRepo.allCategories.first()
            val accountModeEnabled = userPreferences.accountModeEnabled.first()
            val activeAccounts = if (accountModeEnabled) accountRepo?.activeAccounts?.first().orEmpty() else emptyList()
            val targetLedgerId = resolveLedgerId(bill.ledgerId, activeLedgers) ?: return@withExclusiveAccess false
            val targetCategoryId = resolveCategoryId(bill.categoryId, bill.type, allCategories) ?: return@withExclusiveAccess false
            val targetAccountId = if (accountModeEnabled) resolveAccountId(bill.accountId, activeAccounts) else null

            if (accountModeEnabled && targetAccountId == null) return@withExclusiveAccess false

            val dueDate = LocalDate.ofEpochDay(bill.nextDueEpochDay)
            val recordDate = if (dueDate.isAfter(today)) today else dueDate
            val occurredAt = computeOccurredAtMillis(recordDate, today)

            val dueEpoch = bill.nextDueEpochDay
            val res = recordRepo.postOccurrenceWithStatus(
                bill = bill,
                due = dueEpoch,
                ledgerId = targetLedgerId,
                categoryId = targetCategoryId,
                occurredAt = occurredAt,
                note = buildRecordNote(bill, isAuto = false),
                automatic = false,
                accountId = targetAccountId
            ) ?: return@withExclusiveAccess false
            val posted = res.record
            val notYetCounted = res.inserted ||
                bill.lastTriggeredEpochDay == null ||
                dueEpoch > bill.lastTriggeredEpochDay

            val nextDate = RecurringScheduleCalculator.advanceDate(
                current = dueDate,
                frequency = bill.frequency,
                interval = bill.interval,
                anchorDayOfMonth = bill.anchorDayOfMonth
            )
            val updated = currentBills.map {
                if (it.id == billId) {
                    it.copy(
                        ledgerId = targetLedgerId,
                        categoryId = targetCategoryId,
                        nextDueEpochDay = nextDate.toEpochDay(),
                        lastTriggeredEpochDay = maxOf(it.lastTriggeredEpochDay ?: dueEpoch, dueEpoch),
                        recordedCount = it.recordedCount + if (notYetCounted) 1 else 0,
                        recordedTotalCents = it.recordedTotalCents + if (notYetCounted) posted.amountCents else 0L
                    )
                } else {
                    it
                }
            }
            userPreferences.saveRecurringBills(updated)
            true
        }
        if (confirmed) ServiceLocator.notifyCloudDataChangedIfInitialized()
        confirmed
    }

    /**
     * 跳过本期周期账单（不生成流水，直接把下次到期日推进一个周期）。
     */
    suspend fun skipCurrentCycle(billId: String, expectedDue: Long): Boolean = mutex.withLock {
        val skipped = BackupRestore.withExclusiveAccess {
            val currentBills = userPreferences.recurringBills.first()
            val bill = currentBills.find { it.id == billId } ?: return@withExclusiveAccess false
            if (bill.nextDueEpochDay != expectedDue) return@withExclusiveAccess false
            val dueDate = LocalDate.ofEpochDay(bill.nextDueEpochDay)
            val nextDate = RecurringScheduleCalculator.advanceDate(
                current = dueDate,
                frequency = bill.frequency,
                interval = bill.interval,
                anchorDayOfMonth = bill.anchorDayOfMonth
            )
            val updated = currentBills.map {
                if (it.id == billId) it.copy(nextDueEpochDay = nextDate.toEpochDay()) else it
            }
            userPreferences.saveRecurringBills(updated)
            true
        }
        if (skipped) ServiceLocator.notifyCloudDataChangedIfInitialized()
        skipped
    }

    suspend fun upsertBill(bill: RecurringBill, originalDue: Long? = null) = mutex.withLock {
        BackupRestore.withExclusiveAccess {
            val currentBills = userPreferences.recurringBills.first()
            val exists = currentBills.any { it.id == bill.id }
            require(originalDue == null || exists) { "周期账单已删除，请重新打开列表" }
            val updated = if (exists) {
                currentBills.map { current ->
                    if (current.id != bill.id) current else {
                        if (current.type != bill.type) {
                            require(current.recordedCount == 0 && current.recordedTotalCents == 0L &&
                                current.lastTriggeredEpochDay == null && current.unlinkedHistory.let { it == null || it == PaymentTotals() } &&
                                recordRepo.postedTotals.first().keys.none { it.first == bill.id }) {
                                "已有历史入账的周期账单不能修改收支类型，请新建账单"
                            }
                        }
                        val keepSchedule = originalDue == bill.nextDueEpochDay
                        bill.copy(
                            nextDueEpochDay = if (keepSchedule) current.nextDueEpochDay else bill.nextDueEpochDay,
                            anchorDayOfMonth = if (keepSchedule) current.anchorDayOfMonth else bill.anchorDayOfMonth,
                            recordedCount = current.recordedCount,
                            unlinkedHistory = current.unlinkedHistory,
                            recordedTotalCents = current.recordedTotalCents,
                            lastTriggeredEpochDay = current.lastTriggeredEpochDay
                        )
                    }
                }
            } else {
                currentBills + bill.copy(unlinkedHistory = PaymentTotals(bill.recordedCount, bill.recordedTotalCents))
            }
            userPreferences.saveRecurringBills(updated)
        }
        ServiceLocator.notifyCloudDataChangedIfInitialized()
    }

    suspend fun toggleEnabled(
        billId: String,
        enabled: Boolean,
        today: LocalDate = LocalDate.now(DateRange.zoneId)
    ) = mutex.withLock {
        BackupRestore.withExclusiveAccess {
            val currentBills = userPreferences.recurringBills.first()
            val todayEpoch = today.toEpochDay()
            val updated = currentBills.map { bill ->
                if (bill.id != billId) {
                    bill
                } else if (enabled && !bill.enabled && bill.nextDueEpochDay < todayEpoch) {
                    // 恢复长期暂停的周期账单时，跳过暂停期间已错过的历史周期，避免瞬间补扣大量旧账单
                    val cursor = RecurringScheduleCalculator.firstDueOnOrAfter(bill, today)
                    bill.copy(enabled = true, nextDueEpochDay = cursor.toEpochDay())
                } else {
                    bill.copy(enabled = enabled)
                }
            }
            userPreferences.saveRecurringBills(updated)
        }
        ServiceLocator.notifyCloudDataChangedIfInitialized()
    }

    suspend fun deleteBill(billId: String) = mutex.withLock {
        BackupRestore.withExclusiveAccess {
            val currentBills = userPreferences.recurringBills.first()
            val updated = currentBills.filterNot { it.id == billId }
            userPreferences.saveRecurringBills(updated)
        }
        ServiceLocator.notifyCloudDataChangedIfInitialized()
    }

    private fun resolveLedgerId(preferredId: Long, activeLedgers: List<LedgerEntity>): Long? {
        return activeLedgers.find { it.id == preferredId }?.id
    }

    private fun resolveAccountId(preferredId: Long?, activeAccounts: List<AccountEntity>): Long? {
        if (preferredId == null) return null
        return activeAccounts.find { it.id == preferredId }?.id
    }

    private fun resolveCategoryId(
        preferredId: Long,
        type: Int,
        allCategories: List<CategoryEntity>
    ): Long? {
        return allCategories.find { it.id == preferredId && !it.hidden && it.type == type }?.id
    }

    private fun computeOccurredAtMillis(date: LocalDate, today: LocalDate): Long {
        val now = java.time.ZonedDateTime.now(DateRange.zoneId)
        return if (date == today && date == now.toLocalDate()) {
            now.toInstant().toEpochMilli()
        } else {
            date.atTime(LocalTime.of(9, 0)).atZone(DateRange.zoneId).toInstant().toEpochMilli()
        }
    }

    private fun buildRecordNote(bill: RecurringBill, isAuto: Boolean): String {
        val tag = if (isAuto) "[周期自动]" else "[周期账单]"
        val titlePart = bill.title.trim()
        val notePart = bill.note.trim()
        return when {
            titlePart.isNotEmpty() && notePart.isNotEmpty() -> "$titlePart · $notePart $tag"
            titlePart.isNotEmpty() -> "$titlePart $tag"
            notePart.isNotEmpty() -> "$notePart $tag"
            else -> tag
        }
    }
}
