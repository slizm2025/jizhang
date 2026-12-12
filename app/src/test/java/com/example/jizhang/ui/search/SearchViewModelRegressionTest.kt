package com.example.jizhang.ui.search

import android.net.Uri
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.RecordRepo
import com.example.jizhang.ui.durable.parseYuanToCents
import com.example.jizhang.ui.nav.Screen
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
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class SearchViewModelRegressionTest {
    private lateinit var db: AppDatabase
    private lateinit var recordRepo: RecordRepo
    private lateinit var ledgerRepo: LedgerRepo
    private lateinit var categoryRepo: CategoryRepo
    private val store = ViewModelStore()

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        recordRepo = RecordRepo(db, db.recordDao(), db.recordTagDao(), db.tagDao())
        ledgerRepo = LedgerRepo(db.ledgerDao())
        categoryRepo = CategoryRepo(db.categoryDao(), db.recordDao(), db)

        db.ledgerDao().insert(LedgerEntity(id = 1L, name = "日常", icon = "", colorArgb = 0, createdAt = 1))
        db.categoryDao().insertAll(
            listOf(
                CategoryEntity(id = 10L, parentId = null, name = "餐饮", icon = "", colorArgb = 0, type = RecordType.EXPENSE),
                CategoryEntity(id = 20L, parentId = null, name = "工资", icon = "", colorArgb = 0, type = RecordType.INCOME)
            )
        )
        db.recordDao().insertAll(
            listOf(
                RecordEntity(id = 1L, ledgerId = 1L, categoryId = 10L, amountCents = 5000L, type = RecordType.EXPENSE, occurredAt = 1000L, note = "打折50%", createdAt = 1, updatedAt = 1),
                RecordEntity(id = 2L, ledgerId = 1L, categoryId = 10L, amountCents = 50000L, type = RecordType.EXPENSE, occurredAt = 2000L, note = "买书500元", createdAt = 1, updatedAt = 1),
                RecordEntity(id = 3L, ledgerId = 1L, categoryId = 20L, amountCents = 100000L, type = RecordType.INCOME, occurredAt = 3000L, note = "月薪", createdAt = 1, updatedAt = 1)
            )
        )
        Unit
    }

    @After
    fun tearDown() {
        store.clear()
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun likeWildcardKeywordIsEscapedInSqlSearch() = runBlocking {
        val hits = recordRepo.searchRecords(
            ledgerId = null,
            categoryId = null,
            tagId = null,
            type = null,
            minAmount = null,
            maxAmount = null,
            from = null,
            to = null,
            keyword = "50%"
        ).first()
        assertEquals(listOf(1L), hits.map { it.id })
    }

    @Test
    fun switchingTypeClearsIncompatibleSelectedCategory() = runBlocking {
        val vm = SearchViewModel(recordRepo, ledgerRepo, categoryRepo)
        store.put("search", vm)
        withTimeout(10000) { vm.uiState.first { it.categories.size == 2 } }

        vm.updateType(RecordType.EXPENSE)
        vm.updatePrimaryCategoryId(10L)
        assertEquals(10L, vm.uiState.value.filter.primaryCategoryId)

        // 切到收入时，原先选中的支出分类应自动清空，避免隐藏但继续生效导致结果恒为空
        vm.updateType(RecordType.INCOME)
        assertNull(vm.uiState.value.filter.primaryCategoryId)
        assertNull(vm.uiState.value.filter.categoryId)
        val final = withTimeout(10000) {
            vm.uiState.first { it.completedQuery?.type == RecordType.INCOME && it.results.size == 1 }
        }
        assertEquals(3L, final.results.single().id)
    }

    @Test fun resumeMovesRelativeDateQueriesButPreservesCustomDatesAndOtherFilters() = runBlocking {
        val vm = SearchViewModel(recordRepo, ledgerRepo, categoryRepo)
        store.put("search", vm)
        val before = LocalDate.of(2026, 5, 31)
        val after = before.plusDays(1)
        val start = DateRange.getDayRange(after).first
        db.recordDao().insert(db.recordDao().getRecordById(1)!!.copy(id = 4L, occurredAt = start))
        vm.updateType(RecordType.EXPENSE)
        for ((preset, range) in listOf(
            DatePreset.TODAY to DateRange.getDayRange(after),
            DatePreset.WEEK to DateRange.getWeekRange(after),
            DatePreset.MONTH to DateRange.getMonthRange(YearMonth.from(after))
        )) {
            vm.updateDatePreset(preset, before)
            vm.refreshDate(after)
            val result = withTimeout(10000) {
                vm.uiState.first { it.completedQuery?.datePreset == preset && it.completedQuery.from == start }
            }
            assertEquals(range.second, result.filter.to)
            assertEquals(RecordType.EXPENSE, result.filter.type)
            assertEquals(listOf(4L), result.results.map { it.id })
        }
        vm.updateCustomDateRange(before, before)
        vm.refreshDate(after)
        val fixed = withTimeout(10000) { vm.uiState.first { it.completedQuery?.datePreset == DatePreset.CUSTOM } }
        assertEquals(DateRange.getDayRange(before), fixed.filter.from to fixed.filter.to)
        assertEquals(0, fixed.results.size)
    }

    @Test fun excludedRecordsKeepTheirExpenseCategoryFilter() = runBlocking {
        db.categoryDao().insert(CategoryEntity(30, null, "交通", "", 0, RecordType.EXPENSE))
        val entry = db.recordDao().getRecordById(1)!!.copy(type = RecordType.EXCLUDE)
        db.recordDao().insertAll(listOf(entry.copy(id = 4), entry.copy(id = 5, categoryId = 30)))
        val vm = SearchViewModel(recordRepo, ledgerRepo, categoryRepo)
        store.put("search", vm)
        withTimeout(10000) { vm.uiState.first { it.categories.size == 3 } }
        vm.updatePrimaryCategoryId(10L)
        vm.updateType(RecordType.EXCLUDE)
        val state = withTimeout(10000) { vm.uiState.first { it.completedQuery?.type == RecordType.EXCLUDE } }
        assertEquals(10L, state.filter.primaryCategoryId)
        assertEquals(listOf(4L), state.results.map { it.id })
    }

    @Test fun noteDrillDownMatchesNormalizedGroupAndEditingRestoresGeneralSearch() = runBlocking {
        val entry = db.recordDao().getRecordById(1)!!
        db.recordDao().insertAll(listOf(entry.copy(id = 4, note = "  TEA   shop  ", amountCents = 1000),
            entry.copy(id = 5, note = "Tea Shop", amountCents = 2000),
            entry.copy(id = 6, note = "tea shop gift", amountCents = 5000)))
        val vm = SearchViewModel(recordRepo, ledgerRepo, categoryRepo, initialKeyword = "tea shop", exactNote = true)
        store.put("search", vm)
        val exact = withTimeout(10000) { vm.uiState.first { it.completedQuery?.exactNote == true } }
        assertEquals(3000L, exact.totalExpenseCents)
        vm.updateKeyword("tea")
        val general = withTimeout(10000) { vm.uiState.first { it.completedQuery?.keyword == "tea" } }
        assertEquals(8000L, general.totalExpenseCents)
    }

    @Test
    fun searchRouteKeywordPreservesPlusAndPercentWithoutDoubleDecode() {
        val route = Screen.Search.createRoute(keyword = "ChatGPT+ 50% off")
        val decoded = Uri.parse("app://$route").getQueryParameter("keyword")
        assertEquals("ChatGPT+ 50% off", decoded)
    }

    @Test
    fun activeFilterCountIgnoresNonNumericAmountDot() {
        assertEquals(0, SearchFilter(minAmountStr = ".").activeFilterCount())
        assertEquals(1, SearchFilter(minAmountStr = "12.5").activeFilterCount())
    }

    @Test
    fun durableAmountParserRejectsNanInfinityNegativeAndOverflowWithoutCrash() {
        assertNull(parseYuanToCents("NaN"))
        assertNull(parseYuanToCents("Infinity"))
        assertNull(parseYuanToCents("-10"))
        assertNull(parseYuanToCents("abc"))
        assertNull(parseYuanToCents("99999999999999"))
        assertEquals(599950L, parseYuanToCents("5,999.50"))
    }
}
