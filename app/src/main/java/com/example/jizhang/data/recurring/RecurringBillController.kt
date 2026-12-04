package com.example.jizhang.data.recurring

import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.RecordRepo
import com.example.jizhang.util.DateRange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalTime

class RecurringBillController(
    private val userPreferences: UserPreferences,
    private val recordRepo: RecordRepo,
    private val ledgerRepo: LedgerRepo,
    private val categoryRepo: CategoryRepo
) {
    companion object {
        private const val MAX_CATCH_UP_PER_BILL = 12
    }

    private val mutex = Mutex()

    val bills: Flow<List<RecurringBill>> = userPreferences.recurringBills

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
        val currentBills = userPreferences.recurringBills.first()
        if (currentBills.isEmpty()) return@withLock 0

        val todayEpoch = today.toEpochDay()
        val hasCandidate = currentBills.any {
            it.enabled && it.autoRecord && it.nextDueEpochDay <= todayEpoch && it.amountCents > 0L
        }
        if (!hasCandidate) return@withLock 0

        val activeLedgers = ledgerRepo.activeLedgers.first()
        val allCategories = categoryRepo.allCategories.first()
        if (activeLedgers.isEmpty() || allCategories.isEmpty()) return@withLock 0

        var insertedCount = 0
        var changed = false

        val updatedBills = currentBills.map { bill ->
            if (!bill.enabled || !bill.autoRecord || bill.nextDueEpochDay > todayEpoch || bill.amountCents <= 0L) {
                bill
            } else {
                val targetLedgerId = resolveLedgerId(bill.ledgerId, activeLedgers)
                val targetCategoryId = resolveCategoryId(bill.categoryId, bill.type, allCategories)
                if (targetLedgerId == null || targetCategoryId == null) {
                    bill
                } else {
                    var cursor = LocalDate.ofEpochDay(bill.nextDueEpochDay)
                    var catchUp = 0
                    var lastTriggered = bill.lastTriggeredEpochDay
                    var addedCount = 0

                    while (!cursor.isAfter(today) && catchUp < MAX_CATCH_UP_PER_BILL) {
                        val occurredAt = computeOccurredAtMillis(cursor, today)
                        val note = buildRecordNote(bill, isAuto = true)
                        recordRepo.insertRecord(
                            ledgerId = targetLedgerId,
                            categoryId = targetCategoryId,
                            amountCents = bill.amountCents,
                            type = bill.type,
                            occurredAt = occurredAt,
                            note = note,
                            imagePath = null,
                            tagIds = emptyList()
                        )
                        insertedCount++
                        addedCount++
                        lastTriggered = cursor.toEpochDay()
                        cursor = RecurringScheduleCalculator.advanceDate(
                            current = cursor,
                            frequency = bill.frequency,
                            interval = bill.interval,
                            anchorDayOfMonth = bill.anchorDayOfMonth
                        )
                        catchUp++
                    }

                    // 如果因设备时钟跨度极大超过上限，直接推进到今天之后的下一个周期，避免下次重复补录过多
                    while (!cursor.isAfter(today)) {
                        cursor = RecurringScheduleCalculator.advanceDate(
                            current = cursor,
                            frequency = bill.frequency,
                            interval = bill.interval,
                            anchorDayOfMonth = bill.anchorDayOfMonth
                        )
                    }

                    changed = true
                    bill.copy(
                        ledgerId = targetLedgerId,
                        categoryId = targetCategoryId,
                        nextDueEpochDay = cursor.toEpochDay(),
                        lastTriggeredEpochDay = lastTriggered,
                        recordedCount = bill.recordedCount + addedCount,
                        recordedTotalCents = bill.recordedTotalCents + bill.amountCents * addedCount
                    )
                }
            }
        }

        if (changed) {
            userPreferences.saveRecurringBills(updatedBills)
            if (insertedCount > 0) {
                _lastAutoInsertedNotice.value = "已自动入账 $insertedCount 笔到期周期账单"
            }
        }
        insertedCount
    }

    /**
     * 手动确认入账一笔周期账单（支持到期确认，也支持用户提前手动记一笔并推进下一周期）。
     */
    suspend fun confirmBillOnce(
        billId: String,
        today: LocalDate = LocalDate.now(DateRange.zoneId)
    ): Boolean = mutex.withLock {
        val currentBills = userPreferences.recurringBills.first()
        val bill = currentBills.find { it.id == billId } ?: return@withLock false
        if (bill.amountCents <= 0L) return@withLock false

        val activeLedgers = ledgerRepo.activeLedgers.first()
        val allCategories = categoryRepo.allCategories.first()
        val targetLedgerId = resolveLedgerId(bill.ledgerId, activeLedgers) ?: return@withLock false
        val targetCategoryId = resolveCategoryId(bill.categoryId, bill.type, allCategories) ?: return@withLock false

        val dueDate = LocalDate.ofEpochDay(bill.nextDueEpochDay)
        val recordDate = if (dueDate.isAfter(today)) today else dueDate
        val occurredAt = computeOccurredAtMillis(recordDate, today)

        recordRepo.insertRecord(
            ledgerId = targetLedgerId,
            categoryId = targetCategoryId,
            amountCents = bill.amountCents,
            type = bill.type,
            occurredAt = occurredAt,
            note = buildRecordNote(bill, isAuto = false),
            imagePath = null,
            tagIds = emptyList()
        )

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
                    lastTriggeredEpochDay = recordDate.toEpochDay(),
                    recordedCount = it.recordedCount + 1,
                    recordedTotalCents = it.recordedTotalCents + it.amountCents
                )
            } else {
                it
            }
        }
        userPreferences.saveRecurringBills(updated)
        true
    }

    /**
     * 跳过本期周期账单（不生成流水，直接把下次到期日推进一个周期）。
     */
    suspend fun skipCurrentCycle(billId: String): Boolean = mutex.withLock {
        val currentBills = userPreferences.recurringBills.first()
        val bill = currentBills.find { it.id == billId } ?: return@withLock false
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

    suspend fun upsertBill(bill: RecurringBill) = mutex.withLock {
        val currentBills = userPreferences.recurringBills.first()
        val exists = currentBills.any { it.id == bill.id }
        val updated = if (exists) {
            currentBills.map { if (it.id == bill.id) bill else it }
        } else {
            currentBills + bill
        }
        userPreferences.saveRecurringBills(updated)
    }

    suspend fun toggleEnabled(billId: String, enabled: Boolean) = mutex.withLock {
        val currentBills = userPreferences.recurringBills.first()
        val updated = currentBills.map {
            if (it.id == billId) it.copy(enabled = enabled) else it
        }
        userPreferences.saveRecurringBills(updated)
    }

    suspend fun deleteBill(billId: String) = mutex.withLock {
        val currentBills = userPreferences.recurringBills.first()
        val updated = currentBills.filterNot { it.id == billId }
        userPreferences.saveRecurringBills(updated)
    }

    private fun resolveLedgerId(preferredId: Long, activeLedgers: List<LedgerEntity>): Long? {
        return activeLedgers.find { it.id == preferredId }?.id
            ?: activeLedgers.firstOrNull()?.id
    }

    private fun resolveCategoryId(
        preferredId: Long,
        type: Int,
        allCategories: List<CategoryEntity>
    ): Long? {
        val preferred = allCategories.find { it.id == preferredId && !it.hidden && it.type == type }
        if (preferred != null) return preferred.id
        return allCategories.firstOrNull { !it.hidden && it.type == type && it.parentId != null }?.id
            ?: allCategories.firstOrNull { !it.hidden && it.type == type }?.id
    }

    private fun computeOccurredAtMillis(date: LocalDate, today: LocalDate): Long {
        return if (date == today) {
            System.currentTimeMillis()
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
