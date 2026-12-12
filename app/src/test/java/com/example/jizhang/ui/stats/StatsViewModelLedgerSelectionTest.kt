package com.example.jizhang.ui.stats

import android.content.Context
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.StatsRepo
import com.example.jizhang.util.DateRange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.YearMonth
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StatsViewModelLedgerSelectionTest {
    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var preferences: UserPreferences
    private lateinit var ledgerRepo: LedgerRepo
    private lateinit var statsRepo: StatsRepo
    private val store = ViewModelStore()

    private val testYm = YearMonth.now(DateRange.zoneId)
    private val monthStart = DateRange.getMonthRange(testYm).first
    private val testOccurredAt = monthStart + 3600_000L

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        context = RuntimeEnvironment.getApplication()
        preferences = UserPreferences(context)
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        ledgerRepo = LedgerRepo(db.ledgerDao())
        statsRepo = StatsRepo(db.recordDao())

        db.categoryDao().insert(
            CategoryEntity(
                id = 10,
                parentId = null,
                name = "餐饮",
                icon = "",
                colorArgb = 0,
                type = RecordType.EXPENSE
            )
        )

        db.ledgerDao().insertAll(
            listOf(
                LedgerEntity(id = 1L, name = "已归档", icon = "", colorArgb = 0, archived = true, createdAt = 1),
                LedgerEntity(id = 2L, name = "活动A", icon = "", colorArgb = 0, archived = false, createdAt = 2),
                LedgerEntity(id = 3L, name = "活动B", icon = "", colorArgb = 0, archived = false, createdAt = 3)
            )
        )

        // 记录：归档账本 1000 分，活动A账本 2000 分，活动B账本 4000 分
        db.recordDao().insert(
            RecordEntity(
                id = 101L,
                ledgerId = 1L,
                categoryId = 10L,
                amountCents = 1000L,
                type = RecordType.EXPENSE,
                occurredAt = testOccurredAt,
                note = "归档账本消费",
                createdAt = testOccurredAt,
                updatedAt = testOccurredAt
            )
        )
        db.recordDao().insert(
            RecordEntity(
                id = 102L,
                ledgerId = 2L,
                categoryId = 10L,
                amountCents = 2000L,
                type = RecordType.EXPENSE,
                occurredAt = testOccurredAt,
                note = "活动A消费",
                createdAt = testOccurredAt,
                updatedAt = testOccurredAt
            )
        )
        db.recordDao().insert(
            RecordEntity(
                id = 103L,
                ledgerId = 3L,
                categoryId = 10L,
                amountCents = 4000L,
                type = RecordType.EXPENSE,
                occurredAt = testOccurredAt,
                note = "活动B消费",
                createdAt = testOccurredAt,
                updatedAt = testOccurredAt
            )
        )
        Unit
    }

    @After
    fun tearDown() {
        store.clear()
        // 等待 viewModelScope 取消时在 Dispatchers.Default 上收尾的协程释放对 Main Dispatcher 的引用，再 resetMain
        Thread.sleep(30)
        if (::db.isInitialized) {
            db.close()
        }
        Dispatchers.resetMain()
    }

    private fun createViewModel(): StatsViewModel {
        val vm = StatsViewModel(
            statsRepo = statsRepo,
            ledgerRepo = ledgerRepo,
            userPreferences = preferences
        )
        store.put("stats", vm)
        return vm
    }

    @Test fun everyDayInAWeekUsesTheSameIsoWeekLastYear() = runBlocking {
        val template = db.recordDao().getRecordById(102)!!
        suspend fun add(day: String, cents: Long) {
            db.recordDao().insert(template.copy(id = 0, occurredAt = DateRange.getDayRange(LocalDate.parse(day)).first, amountCents = cents))
        }
        add("2025-03-01", 5000)
        add("2025-03-05", 10000)
        add("2026-03-04", 20000)
        val vm = createViewModel()
        vm.selectGranularity(TimeGranularity.WEEK)
        for (day in listOf("2026-03-02", "2026-03-08")) {
            val date = LocalDate.parse(day)
            vm.selectDate(date)
            val state = withTimeout(10000) { vm.uiState.first {
                it.granularity == TimeGranularity.WEEK && it.selectedDate == date && it.behaviorInsights?.yoyBaseline != null
            } }
            assertEquals(10000L, state.behaviorInsights!!.yoyBaseline!!.baselineExpenseCents)
        }
    }

    @Test
    fun archivedSavedIdFallbackToFirstActiveLedger() = runBlocking {
        preferences.setCurrentLedgerId(1L) // 归档账本 id
        val vm = createViewModel()

        val state = withTimeout(10000) {
            vm.uiState.first { it.currentLedgerId == 2L && it.totalAmountCents == 2000L }
        }
        assertEquals(2L, state.currentLedgerId)
        assertEquals(2000L, state.totalAmountCents)
        assertEquals(2000L, state.comparison.currentPeriodExpense)
    }

    @Test
    fun nullLedgerQueriesAllIncludingArchivedHistory() = runBlocking {
        preferences.setCurrentLedgerId(null)
        val vm = createViewModel()

        val state = withTimeout(10000) {
            vm.uiState.first { it.currentLedgerId == null && it.totalAmountCents == 7000L }
        }
        assertNull(state.currentLedgerId)
        // 全部账本汇总包含 归档 1000 + 活动A 2000 + 活动B 4000 = 7000
        assertEquals(7000L, state.totalAmountCents)
        assertEquals(7000L, state.comparison.currentPeriodExpense)
    }

    @Test
    fun archivingCurrentActiveLedgerDynamicallyFallbacksToNextActiveLedger() = runBlocking {
        preferences.setCurrentLedgerId(2L) // 初始为活动A
        val vm = createViewModel()

        val stateBefore = withTimeout(10000) {
            vm.uiState.first { it.currentLedgerId == 2L && it.totalAmountCents == 2000L }
        }
        assertEquals(2L, stateBefore.currentLedgerId)
        assertEquals(2000L, stateBefore.totalAmountCents)

        // 归档当前活动账本 A
        ledgerRepo.archiveLedger(2L, true)

        // 动态回退到下一个活动账本 B (id = 3L)
        val stateAfter = withTimeout(10000) {
            vm.uiState.first { it.currentLedgerId == 3L && it.totalAmountCents == 4000L }
        }
        assertEquals(3L, stateAfter.currentLedgerId)
        assertEquals(4000L, stateAfter.totalAmountCents)
        assertEquals(4000L, stateAfter.comparison.currentPeriodExpense)
    }

    @Test fun resumeRefreshesCurrentDayTotalsAndRelabelsHistoryWithoutMovingIt() = runBlocking {
        preferences.setCurrentLedgerId(2L)
        val vm = createViewModel()
        val first = testYm.atDay(1)
        vm.refreshDate(first.minusDays(1))
        vm.selectGranularity(TimeGranularity.DAY)
        vm.refreshDate(first)
        val current = withTimeout(10000) {
            vm.uiState.first { it.granularity == TimeGranularity.DAY && it.periodExpenseCents == 2000L }
        }
        assertEquals(DateRange.getDayRange(first), current.dateRangeFrom to current.dateRangeTo)
        assertEquals(DateRange.formatDayDisplay(first, first), current.displayDateText)
        vm.refreshDate(first.plusDays(1))
        val next = withTimeout(10000) { vm.uiState.first { it.selectedDate == first.plusDays(1) } }
        assertEquals(0L, next.periodExpenseCents)
        vm.selectDate(first)
        withTimeout(10000) { vm.uiState.first { it.displayDateText.startsWith("昨天 ") } }
        vm.refreshDate(first.plusDays(2))
        val past = withTimeout(10000) {
            vm.uiState.first { it.displayDateText == DateRange.formatDayDisplay(first, first.plusDays(2)) }
        }
        assertEquals(first, past.selectedDate)
        assertEquals(2000L, past.periodExpenseCents)
    }

    @Test fun resumeRollsCurrentWeekMonthAndYearAcrossBoundaries() = runBlocking {
        val vm = createViewModel()
        val lastDay = LocalDate.of(2023, 12, 31)
        val next = lastDay.plusDays(1)
        for ((gran, expected) in listOf(
            TimeGranularity.WEEK to DateRange.getWeekRange(next),
            TimeGranularity.MONTH to DateRange.getMonthRange(YearMonth.from(next)),
            TimeGranularity.YEAR to DateRange.getYearRange(next.year)
        )) {
            vm.selectGranularity(gran)
            vm.refreshDate(lastDay)
            vm.selectDate(lastDay.minusDays(1))
            vm.refreshDate(next)
            val state = withTimeout(10000) {
                vm.uiState.first { it.granularity == gran && it.selectedDate == next }
            }
            assertEquals(expected, state.dateRangeFrom to state.dateRangeTo)
            assertEquals(YearMonth.from(next), state.selectedYearMonth)
            assertEquals(next.year, state.selectedYear)
        }
    }

    @Test
    fun quickFilterChangesKeepInsightsAndTotalsOnTheFinalSelection() = runBlocking {
        preferences.setCurrentLedgerId(2L)
        val vm = createViewModel()
        withTimeout(10000) { vm.uiState.first { it.behaviorInsights?.totalExpenseCents == 2000L } }
        vm.selectGranularity(TimeGranularity.WEEK)
        vm.selectGranularity(TimeGranularity.YEAR)
        vm.selectType(RecordType.INCOME)
        assertEquals(TimeGranularity.YEAR, vm.selectedGranularity.value)
        assertEquals(RecordType.INCOME, vm.selectedType.value)

        vm.selectYear(testYm.year - 1)
        val final = withTimeout(10000) {
            vm.uiState.first {
                it.granularity == TimeGranularity.YEAR && it.selectedType == RecordType.INCOME &&
                    it.selectedYear == testYm.year - 1
            }
        }
        assertEquals(0L, final.periodExpenseCents)
        assertNull(final.behaviorInsights)
        vm.selectType(RecordType.EXPENSE)
        val expense = withTimeout(10000) {
            vm.uiState.first { it.selectedType == RecordType.EXPENSE && it.behaviorInsights != null }
        }
        assertEquals(testYm.year - 1, expense.selectedYear)
        assertEquals(0L, expense.behaviorInsights!!.totalExpenseCents)
    }

    @Test
    fun yearGranularityPopulatesTwelveMonthsBreakdown() = runBlocking {
        preferences.setCurrentLedgerId(2L)
        val vm = createViewModel()
        vm.selectGranularity(TimeGranularity.YEAR)
        vm.selectYear(testYm.year)

        val state = withTimeout(10000) {
            vm.uiState.first {
                it.granularity == TimeGranularity.YEAR &&
                    it.yearMonthlyBreakdown.size == 12 &&
                    it.periodExpenseCents == 2000L
            }
        }
        assertEquals(12, state.yearMonthlyBreakdown.size)
        val targetMonthRow = state.yearMonthlyBreakdown[testYm.monthValue - 1]
        assertEquals(testYm.monthValue, targetMonthRow.monthNumber)
        assertEquals(2000L, targetMonthRow.expenseCents)
        assertEquals(0L, targetMonthRow.incomeCents)
    }

    @Test
    fun unrelatedDataStoreWriteDoesNotResetUserSelectedLedger() = runBlocking {
        preferences.setCurrentLedgerId(2L)
        val vm = createViewModel()

        withTimeout(10000) {
            vm.uiState.first { it.currentLedgerId == 2L && it.totalAmountCents == 2000L }
        }

        // 用户在统计页切换到「全部账本」
        vm.selectLedger(null)
        withTimeout(10000) {
            vm.uiState.first { it.currentLedgerId == null && it.totalAmountCents == 7000L }
        }

        // 后台写入无关的 DataStore 键值（如上次备份时间、更新检查时间）
        preferences.setLastBackupTime(1_700_000_000_000L)
        preferences.setLastUpdateCheckTime(1_700_000_000_123L)

        // 统计页所选账本不应被重置回 2L
        val stateAfter = withTimeout(10000) {
            vm.uiState.first { it.currentLedgerId == null && it.totalAmountCents == 7000L }
        }
        assertNull(stateAfter.currentLedgerId)
        assertEquals(7000L, stateAfter.totalAmountCents)
    }
}
