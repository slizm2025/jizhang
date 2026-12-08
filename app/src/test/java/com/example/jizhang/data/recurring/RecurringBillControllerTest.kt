package com.example.jizhang.data.recurring

import androidx.room.Room
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.AccountRepo
import com.example.jizhang.data.backup.JsonBackup
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.RecordRepo
import com.example.jizhang.util.DateRange
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class RecurringBillControllerTest {
    private lateinit var db: AppDatabase
    private lateinit var prefs: UserPreferences
    private lateinit var controller: RecurringBillController
    private lateinit var records: RecordRepo
    private lateinit var accounts: AccountRepo
    private lateinit var categories: CategoryRepo
    private val today = LocalDate.now(DateRange.zoneId)
    private val bill = RecurringBill(title = "日付", amountCents = 1000, ledgerId = 1, categoryId = 2,
        frequency = RecurrenceFrequency.DAILY, nextDueEpochDay = today.toEpochDay())

    @Before fun setUp() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        AppDatabase.seedDatabase(db)
        prefs = UserPreferences(context)
        prefs.setAccountModeEnabled(false)
        prefs.saveRecurringBills(emptyList())
        records = RecordRepo(db, db.recordDao(), db.recordTagDao(), db.tagDao(), prefs)
        accounts = AccountRepo(db, db.accountDao(), db.accountTransferDao(), db.accountAdjustmentDao(), db.recordDao())
        categories = CategoryRepo(db.categoryDao(), db.recordDao(), db, prefs)
        controller = RecurringBillController(prefs, records, LedgerRepo(db.ledgerDao()), categories, accounts)
    }

    @After fun close() = db.close()

    @Test fun staleEditDoesNotRecreateDeletedBill() = runBlocking {
        controller.upsertBill(bill)
        controller.deleteBill(bill.id)
        val failure = runCatching { controller.upsertBill(bill, originalDue = bill.nextDueEpochDay) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(controller.bills.first().isEmpty())
        assertEquals(0, controller.processDueAutoBills(today))
    }

    @Test fun archivedAccountHoldsDueDateUntilAccountIsReplaced() = runBlocking {
        val active = accounts.activeAccounts.first()
        prefs.setAccountModeEnabled(true)
        controller.upsertBill(bill.copy(accountId = active.first().id))
        assertTrue(accounts.archiveAccountGuarded(active.first().id, true))
        assertEquals(0, controller.processDueAutoBills(today))
        assertFalse(controller.confirmBillOnce(bill.id, today))
        assertEquals(bill.nextDueEpochDay, controller.bills.first().single().nextDueEpochDay)
        assertEquals(0, db.recordDao().count())
        controller.upsertBill(bill.copy(accountId = active.last().id))
        assertEquals(1, controller.processDueAutoBills(today))
        assertEquals(active.last().id, db.recordDao().getAllRecords().first().single().accountId)
    }

    @Test fun migrationRetargetsFuturePaymentsAndHiddenCategoryHoldsThem() = runBlocking {
        val source = categories.getCategoryById(bill.categoryId)!!
        val target = categories.addCategory(source.parentId, "迁移目标", "", 0, source.type)
        controller.upsertBill(bill)
        assertEquals(0, categories.migrateRecordsAndHideSubCategory(source.id, target))
        assertEquals(target, controller.bills.first().single().categoryId)
        assertEquals(1, controller.processDueAutoBills(today))
        assertEquals(target, db.recordDao().getAllRecords().first().single().categoryId)
        categories.hideCategory(target)
        assertEquals(0, controller.processDueAutoBills(today.plusDays(1)))
        assertFalse(controller.confirmBillOnce(bill.id, today.plusDays(1)))
    }

    @Test fun editingAndDeletingLinkedRecordsPreservesUnlinkedHistoryAcrossRestore() = runBlocking {
        // Two payments predate occurrence keys. The third has an editable record.
        controller.upsertBill(bill)
        controller.processDueAutoBills(today)
        val payment = db.recordDao().getAllRecords().first().single()
        prefs.saveRecurringBills(listOf(bill.copy(recordedCount = 3, recordedTotalCents = 5000)))
        records.updateRecord(payment.id, payment.ledgerId, payment.categoryId, 700, payment.type,
            payment.occurredAt, payment.note, null, emptyList())
        assertEquals(4700L, controller.bills.first().single().recordedTotalCents)
        val backup = JsonBackup.createBackupDto(db, prefs)
        assertEquals(4700L, backup.recurringBills!!.single().recordedTotalCents)
        JsonBackup.restoreFromJson(db, JsonBackup.encodeDto(backup), prefs).getOrThrow()
        records.deleteRecord(payment.id)
        val result = controller.bills.first().single()
        assertEquals(2, result.recordedCount)
        assertEquals(4000L, result.recordedTotalCents)
        assertEquals(0L, controller.monthlyPaid(today).first())
    }

    @Test fun deletingOnlyPaymentClearsNewSubscriptionTotals() = runBlocking {
        controller.upsertBill(bill)
        assertEquals(1, controller.processDueAutoBills(today))
        records.deleteRecord(db.recordDao().getAllRecords().first().single().id)

        val saved = controller.bills.first().single()
        assertEquals(0, saved.recordedCount)
        assertEquals(0L, saved.recordedTotalCents)
        assertEquals(0L, controller.monthlyPaid(today).first())
        assertEquals(0, controller.processDueAutoBills(today))
    }

    @Test fun catchUpAcrossBatchBoundaryAndResumeWithOldCursor() = runBlocking {
        val overdue = bill.copy(nextDueEpochDay = today.minusDays(13).toEpochDay())
        controller.upsertBill(overdue)
        assertEquals(14, controller.processDueAutoBills(today))
        // Simulate interruption after Room committed but before DataStore advanced the cursor.
        prefs.saveRecurringBills(listOf(overdue))
        controller.processDueAutoBills(today)
        val records = db.recordDao().getAllRecords().first()
        assertEquals(14, records.size)
        assertEquals(14, records.map { it.recurringOccurrence }.distinct().size)
        val saved = controller.bills.first().single()
        assertEquals(today.plusDays(1).toEpochDay(), saved.nextDueEpochDay)
        assertEquals(14, saved.recordedCount)
        assertEquals(14000L, saved.recordedTotalCents)
        assertEquals(0, controller.processDueAutoBills(today))
    }

    @Test fun actualPaymentsSurvivePriceChangesAndRepeatedActions() = runBlocking {
        controller.upsertBill(bill)
        assertTrue(controller.confirmBillOnce(bill.id, today, bill.nextDueEpochDay))
        assertFalse(controller.confirmBillOnce(bill.id, today, bill.nextDueEpochDay))
        controller.upsertBill(bill.copy(amountCents = 2000), originalDue = bill.nextDueEpochDay)
        val due = controller.bills.first().single().nextDueEpochDay
        assertEquals(today.plusDays(1).toEpochDay(), due)
        assertTrue(controller.skipCurrentCycle(bill.id, due))
        assertFalse(controller.skipCurrentCycle(bill.id, due))
        assertEquals(1000L, controller.monthlyPaid(today).first())
        assertEquals(1000L, controller.bills.first().single().recordedTotalCents)
    }

    @Test fun editingAfterFebruaryPreservesMonthEndAnchor() = runBlocking {
        val due = LocalDate.of(2027, 2, 28).toEpochDay()
        val monthly = bill.copy(frequency = RecurrenceFrequency.MONTHLY, nextDueEpochDay = due, anchorDayOfMonth = 31)
        controller.upsertBill(monthly)
        controller.upsertBill(monthly.copy(title = "改名", anchorDayOfMonth = 28), originalDue = due)
        assertTrue(controller.skipCurrentCycle(monthly.id, due))
        assertEquals(LocalDate.of(2027, 3, 31).toEpochDay(), controller.bills.first().single().nextDueEpochDay)
    }

    @Test fun processDueAutoBillsCapsSingleRunAtSafetyLimit() = runBlocking {
        val ancient = bill.copy(nextDueEpochDay = today.minusDays(500).toEpochDay())
        controller.upsertBill(ancient)
        val posted = controller.processDueAutoBills(today)
        assertEquals(365, posted)
        assertEquals(365, db.recordDao().getAllRecords().first().size)
    }

    @Test fun resumingPausedAutoBillSkipsPausedPeriodWithoutBackPosting() = runBlocking {
        val pausedOld = bill.copy(
            enabled = false,
            frequency = RecurrenceFrequency.DAILY,
            nextDueEpochDay = today.minusDays(60).toEpochDay()
        )
        controller.upsertBill(pausedOld)
        controller.toggleEnabled(pausedOld.id, enabled = true, today = today)

        val resumed = controller.bills.first().single()
        assertTrue(resumed.enabled)
        assertEquals(today.toEpochDay(), resumed.nextDueEpochDay)
        // 仅入账今天这 1 笔，绝不补扣暂停期间的 60 笔
        assertEquals(1, controller.processDueAutoBills(today))
        assertEquals(1, db.recordDao().getAllRecords().first().size)
    }

    @Test fun rewindingNextDueOntoAlreadyCountedCycleDoesNotDoubleCount() = runBlocking {
        controller.upsertBill(bill)
        assertEquals(1, controller.processDueAutoBills(today))
        val afterFirst = controller.bills.first().single()
        assertEquals(1, afterFirst.recordedCount)
        assertEquals(1000L, afterFirst.recordedTotalCents)

        // 模拟把 nextDueEpochDay 调回今天（已计数并已入账的周期）
        prefs.saveRecurringBills(listOf(afterFirst.copy(nextDueEpochDay = today.toEpochDay())))
        assertEquals(0, controller.processDueAutoBills(today))

        val afterReplay = controller.bills.first().single()
        assertEquals(1, afterReplay.recordedCount)
        assertEquals(1000L, afterReplay.recordedTotalCents)
        assertEquals(1, db.recordDao().getAllRecords().first().size)
    }

    @Test fun archivedLedgerBlocksPostingWithoutMigratingBillToAnotherLedger() = runBlocking {
        val originalLedgerId = bill.ledgerId
        val otherLedgerId = db.ledgerDao().insert(
            com.example.jizhang.data.db.entity.LedgerEntity(name = "备用账本", icon = "📘", colorArgb = -2, createdAt = 2L)
        )
        controller.upsertBill(bill)

        // 归档原账本
        val originalLedger = db.ledgerDao().getLedgerById(originalLedgerId)!!
        db.ledgerDao().update(originalLedger.copy(archived = true))

        assertEquals(0, controller.processDueAutoBills(today))
        assertFalse(controller.confirmBillOnce(bill.id, today))
        assertEquals(0, db.recordDao().count())
        // 订阅的 ledgerId 必须保持原值，绝不能被永久改写到备用账本
        assertEquals(originalLedgerId, controller.bills.first().single().ledgerId)

        // 用户显式迁移到备用账本后才允许恢复入账
        controller.upsertBill(bill.copy(ledgerId = otherLedgerId))
        assertEquals(1, controller.processDueAutoBills(today))
        assertEquals(otherLedgerId, db.recordDao().getAllRecords().first().single().ledgerId)
    }

    @Test fun enablingAccountModeBlocksLegacyUnassignedAccountSubscriptionUntilBound() = runBlocking {
        // 关闭账户模式时创建未绑定账户的旧订阅
        prefs.setAccountModeEnabled(false)
        controller.upsertBill(bill.copy(accountId = null))

        // 开启账户模式后，自动入账和手动确认都必须拦截，不能生成无账户流水
        prefs.setAccountModeEnabled(true)
        assertEquals(0, controller.processDueAutoBills(today))
        assertFalse(controller.confirmBillOnce(bill.id, today))
        assertEquals(0, db.recordDao().count())

        // 绑定活跃账户后即可正常入账
        val acctId = accounts.activeAccounts.first().first().id
        controller.upsertBill(bill.copy(accountId = acctId))
        assertEquals(1, controller.processDueAutoBills(today))
        assertEquals(acctId, db.recordDao().getAllRecords().first().single().accountId)
    }
}
