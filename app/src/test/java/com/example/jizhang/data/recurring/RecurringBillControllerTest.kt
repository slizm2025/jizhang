package com.example.jizhang.data.recurring

import androidx.room.Room
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.repo.CategoryRepo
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
    private val today = LocalDate.now(DateRange.zoneId)
    private val bill = RecurringBill(title = "日付", amountCents = 1000, ledgerId = 1, categoryId = 2,
        frequency = RecurrenceFrequency.DAILY, nextDueEpochDay = today.toEpochDay())

    @Before fun setUp() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        AppDatabase.seedDatabase(db)
        prefs = UserPreferences(context)
        prefs.saveRecurringBills(emptyList())
        controller = RecurringBillController(prefs, RecordRepo(db, db.recordDao(), db.recordTagDao(), db.tagDao()),
            LedgerRepo(db.ledgerDao()), CategoryRepo(db.categoryDao()))
    }

    @After fun close() = db.close()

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
}
