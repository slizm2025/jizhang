package com.example.jizhang.ui.record

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.AccountEntity
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordTagEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.db.entity.TagEntity
import com.example.jizhang.data.recurring.RecurringBill
import com.example.jizhang.data.repo.AccountRepo
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.RecordRepo
import com.example.jizhang.data.repo.StatsRepo
import com.example.jizhang.ui.list.HomeTimelineEntry
import com.example.jizhang.ui.list.ListViewMode
import com.example.jizhang.ui.list.ListViewModel
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.RecordSortOrder
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecordViewModelCompatibilityTest {
    private lateinit var db: AppDatabase
    private lateinit var preferences: UserPreferences
    private val store = ViewModelStore()

    @Before fun setUp() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val context = RuntimeEnvironment.getApplication()
        preferences = UserPreferences(context)
        preferences.setAccountModeEnabled(false)
        preferences.setCurrentLedgerId(3)
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        db.ledgerDao().insertAll(listOf(
            LedgerEntity(3, "archived", "", 0, archived = true, createdAt = 1),
            LedgerEntity(7, "active", "", 0, createdAt = 1)
        ))
        db.categoryDao().insertAll(listOf(
            CategoryEntity(10, null, "hidden parent", "", 0, RecordType.EXPENSE, hidden = true),
            CategoryEntity(11, 10, "hidden child", "", 0, RecordType.EXPENSE, hidden = true),
            CategoryEntity(20, null, "active", "", 0, RecordType.EXPENSE)
        ))
        db.tagDao().insert(TagEntity(5, "legacy tag", 0, createdAt = 1))
        Unit
    }

    @After fun tearDown() = runBlocking {
        val jobs = store.keys().mapNotNull { store[it]?.viewModelScope?.coroutineContext?.get(Job) }
        store.clear()
        jobs.joinAll()
        db.close()
        Dispatchers.resetMain()
    }

    private fun createViewModel(): RecordViewModel {
        val vm = RecordViewModel(
            RecordRepo(db, db.recordDao(), db.recordTagDao(), db.tagDao()),
            LedgerRepo(db.ledgerDao()),
            CategoryRepo(db.categoryDao()),
            preferences,
            AccountRepo(db, db.accountDao(), db.accountTransferDao(), db.accountAdjustmentDao(), db.recordDao())
        )
        store.put("record", vm)
        return vm
    }

    private suspend fun awaitReady(vm: RecordViewModel): RecordUiState =
        withTimeout(10000) { vm.uiState.first { !it.isLoading } }

    @Test fun newRecordUsesActiveLedgerWhenSavedPreferenceWasArchived() = runBlocking {
        val vm = createViewModel()
        assertEquals(7L, awaitReady(vm).selectedLedgerId)
        vm.setAmountInput("12.34")
        vm.saveRecord()
        withTimeout(10000) { vm.uiState.first { it.isSaved } }
        assertEquals(7L, db.recordDao().getAllRecords().first().single().ledgerId)
    }

    @Test fun legacyRecordEditKeepsArchivedLedgerHiddenCategoryImageAndExactAmount() = runBlocking {
        val original = RecordEntity(
            id = 42, ledgerId = 3, categoryId = 11, amountCents = Long.MAX_VALUE,
            type = RecordType.EXPENSE, occurredAt = 123456789,
            note = "legacy", imagePath = "receipts/old.jpg", createdAt = 100, updatedAt = 100
        )
        db.recordDao().insert(original)
        db.recordTagDao().insertAll(listOf(RecordTagEntity(42, 5)))
        val vm = createViewModel()
        vm.loadRecordForEdit(42)
        val state = awaitReady(vm)
        assertEquals(3L, state.selectedLedgerId)
        assertEquals(11L, state.selectedCategoryId)
        assertTrue(state.ledgers.any { it.id == 3L && it.archived })
        assertTrue(state.categories.any { it.id == 10L && it.hidden })
        assertTrue(state.categories.any { it.id == 11L && it.hidden })
        vm.setNote("edited")
        vm.saveRecord()
        withTimeout(10000) { vm.uiState.first { it.isSaved } }
        val actual = db.recordDao().getRecordById(42)!!
        assertEquals(original.copy(note = "edited", updatedAt = actual.updatedAt), actual)
        assertEquals(listOf(5L), db.tagDao().getTagsForRecordSync(42).map { it.id })
    }

    @Test fun excludeCanUseExistingCategoryAndRemainsExcludedFromSummary() = runBlocking {
        val vm = createViewModel()
        awaitReady(vm)
        vm.setType(RecordType.EXCLUDE)
        assertEquals(20L, awaitReady(vm).selectedCategoryId)
        vm.setAmountInput("1.23")
        vm.saveRecord()
        withTimeout(10000) { vm.uiState.first { it.isSaved } }
        val record = db.recordDao().getAllRecords().first().single()
        assertEquals(RecordType.EXCLUDE, record.type)
        assertEquals(20L, record.categoryId)
        val summary = db.recordDao().getSummaryByRange(0, Long.MAX_VALUE, null).first()!!
        assertEquals(0L, summary.expenseCents)
        assertEquals(0L, summary.incomeCents)
    }

    @Test fun reenteringEditWithSameIdPreservesDraftThroughSave() = runBlocking {
        val vm = createViewModel()
        db.recordDao().insert(RecordEntity(id = 42, ledgerId = 7, categoryId = 20,
            amountCents = 100, type = RecordType.EXPENSE, occurredAt = 1, createdAt = 1, updatedAt = 1))
        vm.loadRecordForEdit(42)
        awaitReady(vm)
        vm.setAmountInput("23.45")
        vm.setNote("draft")
        vm.loadRecordForEdit(42)
        assertEquals("draft", awaitReady(vm).note)
        vm.setNote("finished")
        vm.saveRecord()
        withTimeout(10000) { vm.uiState.first { it.isSaved } }
        val saved = db.recordDao().getRecordById(42)!!
        assertEquals(2345L, saved.amountCents)
        assertEquals("finished", saved.note)
    }

    private fun createListViewModel() = ListViewModel(
        RecordRepo(db, db.recordDao(), db.recordTagDao(), db.tagDao()),
        LedgerRepo(db.ledgerDao()), StatsRepo(db.recordDao()), preferences,
        AccountRepo(db, db.accountDao(), db.accountTransferDao(), db.accountAdjustmentDao(), db.recordDao()),
        CategoryRepo(db.categoryDao())
    ).also { store.put("list", it) }

    @Test fun resumeRefreshesCalendarAndMonthWithoutDatabaseChanges() = runBlocking {
        val list = createListViewModel()
        list.selectViewMode(ListViewMode.CALENDAR)
        val before = LocalDate.of(2026, 12, 30)
        list.refreshDate(before)
        withTimeout(5000) { list.uiState.first { it.calendarGrid?.referenceDate == before } }

        val lastDay = before.plusDays(1)
        list.refreshDate(lastDay)
        val refreshed = withTimeout(5000) { list.uiState.first { it.calendarGrid?.referenceDate == lastDay } }
        assertEquals(YearMonth.from(lastDay), refreshed.currentYearMonth)
        list.selectCalendarDate(lastDay)
        val nextYear = lastDay.plusDays(1)
        list.refreshDate(nextYear)
        val january = withTimeout(5000) { list.uiState.first { it.calendarGrid?.referenceDate == nextYear } }
        assertEquals(YearMonth.from(nextYear), january.currentYearMonth)
        assertNull(list.selectedCalendarDate.value)
    }

    @Test fun listFollowsNewMonthAfterLeavingCalendarWithPastDaySelected() = runBlocking {
        val list = createListViewModel()
        val before = LocalDate.of(2026, 12, 31)
        list.refreshDate(before)
        list.selectViewMode(ListViewMode.CALENDAR)
        list.selectCalendarDate(before.minusDays(3))
        list.selectViewMode(ListViewMode.LIST)
        val after = before.plusDays(1)
        list.refreshDate(after)
        assertNull(list.selectedCalendarDate.value)
        withTimeout(5000) { list.uiState.first { it.currentYearMonth == YearMonth.from(after) } }
        Unit
    }

    @Test fun resumeKeepsExplicitPastDayAndMonth() = runBlocking {
        val list = createListViewModel()
        list.selectViewMode(ListViewMode.CALENDAR)
        val today = LocalDate.of(2026, 12, 31)
        list.refreshDate(today)
        list.selectCalendarDate(today.minusDays(2))
        list.refreshDate(today.plusDays(1))
        val previous = withTimeout(5000) { list.uiState.first { it.calendarGrid?.referenceDate == today.plusDays(1) } }
        assertEquals(today.minusDays(2), list.selectedCalendarDate.value)
        assertEquals(YearMonth.from(today), previous.currentYearMonth)

        val history = YearMonth.of(2024, 5)
        list.selectYearMonth(history)
        list.refreshDate(today.plusDays(2))
        val historical = withTimeout(5000) { list.uiState.first { it.calendarGrid?.referenceDate == today.plusDays(2) } }
        assertEquals(history, historical.currentYearMonth)
        assertNull(list.selectedCalendarDate.value)
    }

    @Test fun calendarSelectionSurvivesBackdatedSaveAndResetsOnMonthChange() = runBlocking {
        val list = createListViewModel()
        val day = LocalDate.now(DateRange.zoneId).minusDays(1)
        list.selectViewMode(ListViewMode.CALENDAR)
        list.selectCalendarDate(day)
        val vm = createViewModel()
        awaitReady(vm)
        vm.setInitialDateEpochDay(day.toEpochDay())
        val changedTime = day.atTime(9, 30).atZone(DateRange.zoneId).toInstant().toEpochMilli()
        vm.setOccurredAt(changedTime)
        vm.setInitialDateEpochDay(day.toEpochDay())
        vm.setAmountInput("1.25")
        vm.saveRecord()
        val refreshed = withTimeout(10000) { list.uiState.first { it.sortedRecords.isNotEmpty() } }
        assertEquals(changedTime, refreshed.sortedRecords.single().occurredAt)
        assertEquals(ListViewMode.CALENDAR, refreshed.viewMode)
        assertEquals(day, list.selectedCalendarDate.value)
        list.selectYearMonth(YearMonth.from(day).minusMonths(1))
        assertEquals(null, list.selectedCalendarDate.value)
    }

    @Test fun editingStaleOrDeletedRecordPreservesDraftAndReportsConflict() = runBlocking {
        val original = RecordEntity(
            id = 88, ledgerId = 7, categoryId = 20, amountCents = 1500L,
            type = RecordType.EXPENSE, occurredAt = 1000L, note = "午饭", createdAt = 100, updatedAt = 100
        )
        db.recordDao().insert(original)
        val vm = createViewModel()
        vm.loadRecordForEdit(88)
        awaitReady(vm)

        // 后台云同步更新了该笔流水金额
        db.recordDao().update(original.copy(amountCents = 9900L, updatedAt = 200))

        // 用户只改备注并保存 -> 触发冲突，不退出页面，保留用户输入，且不覆盖云端金额
        vm.setNote("我新写的备注")
        val conflictMsg = async(start = CoroutineStart.UNDISPATCHED) { vm.message.first() }
        vm.saveRecord()
        assertTrue(withTimeout(5000) { conflictMsg.await() }.contains("修改"))
        assertFalse(vm.uiState.value.isSaved)
        assertEquals(RecordEditConflict.ModifiedExternally, vm.uiState.value.editConflict)
        assertEquals("我新写的备注", vm.uiState.value.note)
        assertEquals(9900L, db.recordDao().getRecordById(88)!!.amountCents)

        // 删除后保存 -> 触发 Deleted，不按保存成功退出
        db.recordDao().deleteById(88)
        val deletedMsg = async(start = CoroutineStart.UNDISPATCHED) { vm.message.first() }
        vm.saveRecord()
        assertTrue(withTimeout(5000) { deletedMsg.await() }.contains("删除"))
        assertFalse(vm.uiState.value.isSaved)
        assertEquals(RecordEditConflict.Deleted, vm.uiState.value.editConflict)
        assertEquals("我新写的备注", vm.uiState.value.note)
    }

    @Test fun editingExcludeRecordConvertedToExpenseRequiresAccountInAccountMode() = runBlocking {
        preferences.setAccountModeEnabled(true)
        val acctId = db.accountDao().insert(
            AccountEntity(name = "微信", icon = "acct:wechat", colorArgb = -1, createdAt = 1)
        )
        val excludeRec = RecordEntity(
            id = 91, ledgerId = 7, categoryId = 20, amountCents = 5000L,
            type = RecordType.EXCLUDE, occurredAt = 1000L, note = "不计入", accountId = null,
            createdAt = 100, updatedAt = 100
        )
        db.recordDao().insert(excludeRec)

        val vm = createViewModel()
        vm.loadRecordForEdit(91)
        val loaded = awaitReady(vm)
        assertFalse("EXCLUDE record must not inherit legacy unassigned account exemption", loaded.editingLegacyUnassignedAccount)
        assertNull(loaded.selectedAccountId)

        // 切回支出后自动预选默认活跃账户，且若手动清空账户也无法绕过校验
        vm.setType(RecordType.EXPENSE)
        val switched = withTimeout(5000) { vm.uiState.first { !it.isLoading && it.type == RecordType.EXPENSE } }
        assertEquals(acctId, switched.selectedAccountId)

        vm.setAccountId(null)
        val errMsg = async(start = CoroutineStart.UNDISPATCHED) { vm.message.first() }
        vm.saveRecord()
        assertTrue(withTimeout(5000) { errMsg.await() }.contains("账户"))
        assertFalse(vm.uiState.value.isSaved)

        vm.setAccountId(acctId)
        vm.saveRecord()
        withTimeout(5000) { vm.uiState.first { it.isSaved } }
        assertEquals(acctId, db.recordDao().getRecordById(91)!!.accountId)
    }

    @Test fun homeFlagsDueAutoBillWhenItsAccountIsArchived() = runBlocking {
        preferences.setAccountModeEnabled(true)
        val accountRepo = AccountRepo(db, db.accountDao(), db.accountTransferDao(), db.accountAdjustmentDao(), db.recordDao())
        val billAccount = accountRepo.createAccount("银行卡", "", -1)
        accountRepo.createAccount("现金", "", -1)
        val today = LocalDate.now(DateRange.zoneId).toEpochDay()
        preferences.saveRecurringBills(listOf(
            RecurringBill(title = "房租", amountCents = 100_00, ledgerId = 7, categoryId = 20,
                accountId = billAccount, nextDueEpochDay = today)
        ))
        val list = ListViewModel(
            RecordRepo(db, db.recordDao(), db.recordTagDao(), db.tagDao()),
            LedgerRepo(db.ledgerDao()), StatsRepo(db.recordDao()), preferences, accountRepo, CategoryRepo(db.categoryDao())
        )
        store.put("list", list)

        val initial = withTimeout(5000) { list.uiState.first { it.activeRecurringCount == 1 } }
        assertEquals(0, initial.pendingRecurringCount)

        assertTrue(accountRepo.archiveAccountGuarded(billAccount, true))
        val archived = withTimeout(5000) { list.uiState.first { it.activeAccountsWithBalance.size == 1 } }
        assertEquals(1, archived.pendingRecurringCount)
    }

    @Test fun amountSortingInMixedModeIncludesTransfersAndSetOccurredDateTimeUpdatesTime() = runBlocking {
        preferences.setAccountModeEnabled(true)
        preferences.setCurrentLedgerId(null)
        val accountRepo = AccountRepo(db, db.accountDao(), db.accountTransferDao(), db.accountAdjustmentDao(), db.recordDao())
        val a1 = accountRepo.createAccount("微信", "acct:wechat", -1)
        val a2 = accountRepo.createAccount("银行卡", "acct:bank_card", -2)

        val now = System.currentTimeMillis()
        // 仅一笔转账（无普通流水）时，金额排序下仍必须显示转账而不是空状态
        accountRepo.createTransfer(a1, a2, amountCents = 500_00L, feeCents = 0L, occurredAt = now, note = "充值")

        val list = ListViewModel(
            RecordRepo(db, db.recordDao(), db.recordTagDao(), db.tagDao()),
            LedgerRepo(db.ledgerDao()),
            StatsRepo(db.recordDao()),
            preferences,
            accountRepo,
            CategoryRepo(db.categoryDao())
        )
        store.put("list_mixed", list)
        list.selectSortOrder(RecordSortOrder.AMOUNT_DESC)

        val onlyTransferState = withTimeout(5000) {
            list.uiState.first { it.sortOrder == RecordSortOrder.AMOUNT_DESC && it.sortedTimelineEntries.isNotEmpty() }
        }
        assertEquals(1, onlyTransferState.sortedTimelineEntries.size)
        assertEquals(1, onlyTransferState.visibleEntryCount)
        assertEquals(0L, onlyTransferState.monthExpenseCents)
        assertEquals(0L, onlyTransferState.monthIncomeCents)
        assertTrue(onlyTransferState.sortedTimelineEntries.single() is HomeTimelineEntry.TransferEntry)

        // 再加入一笔更大金额和一笔更小金额的普通流水，验证金额降序与升序混排正确
        db.recordDao().insert(RecordEntity(id = 201, ledgerId = 7, categoryId = 20, amountCents = 1000_00L, type = RecordType.EXPENSE, occurredAt = now, accountId = a1, createdAt = now, updatedAt = now))
        db.recordDao().insert(RecordEntity(id = 202, ledgerId = 7, categoryId = 20, amountCents = 100_00L, type = RecordType.EXPENSE, occurredAt = now, accountId = a1, createdAt = now, updatedAt = now))

        val descState = withTimeout(5000) { list.uiState.first { it.sortedTimelineEntries.size == 3 } }
        assertEquals(listOf(1000_00L, 500_00L, 100_00L), descState.sortedTimelineEntries.map { it.amountCents })

        list.selectSortOrder(RecordSortOrder.AMOUNT_ASC)
        val ascState = withTimeout(5000) {
            list.uiState.first { it.sortOrder == RecordSortOrder.AMOUNT_ASC && it.sortedTimelineEntries.size == 3 }
        }
        assertEquals(listOf(100_00L, 500_00L, 1000_00L), ascState.sortedTimelineEntries.map { it.amountCents })

        list.selectSortOrder(RecordSortOrder.TIME_DESC)
        val byTime = withTimeout(5000) { list.uiState.first { it.mixedDayGroups.isNotEmpty() } }
        assertEquals(3, byTime.visibleEntryCount)
        list.selectViewMode(ListViewMode.CALENDAR)
        val calendar = withTimeout(5000) { list.uiState.first { it.calendarGrid != null } }
        assertEquals(2, calendar.visibleEntryCount)

        // 验证 setOccurredDateTime 允许为补记历史消费设置非午间时段
        val vm = createViewModel()
        awaitReady(vm)
        val histDate = LocalDate.of(2026, 11, 15)
        vm.setOccurredDateTime(histDate, LocalTime.of(21, 45))
        val zdt = java.time.Instant.ofEpochMilli(vm.uiState.value.occurredAt).atZone(DateRange.zoneId)
        assertEquals(histDate, zdt.toLocalDate())
        assertEquals(21, zdt.hour)
        assertEquals(45, zdt.minute)
    }
}
