package com.example.jizhang.ui.budget

import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.repo.BudgetRepo
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.StatsRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class BudgetViewModelTest {
    private lateinit var db: AppDatabase
    private lateinit var prefs: UserPreferences
    private val store = ViewModelStore()

    @Before fun setUp() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        prefs = UserPreferences(context)
        prefs.setCurrentLedgerId(null)
        db.ledgerDao().insert(LedgerEntity(id = 10, name = "日常", icon = "📒", colorArgb = -1, createdAt = 1L))
        Unit
    }

    @After fun tearDown() {
        store.clear()
        db.close()
        Dispatchers.resetMain()
    }

    @Test fun deletingLedgerTotalBudgetRestoresInheritingGlobalBudget() = runBlocking {
        val vm = BudgetViewModel(
            budgetRepo = BudgetRepo(db.budgetDao()),
            statsRepo = StatsRepo(db.recordDao()),
            categoryRepo = CategoryRepo(db.categoryDao()),
            userPreferences = prefs,
            ledgerRepo = LedgerRepo(db.ledgerDao())
        )
        store.put("budget", vm)

        // 1. 设置全局总预算 ¥3,000
        vm.setBudget(categoryId = 0L, amountCents = 3000_00L, ledgerId = 0L)
        val globalState = withTimeout(5000) { vm.uiState.first { it.totalBudgetCents == 3000_00L } }
        assertEquals(0L, globalState.totalBudgetLedgerId)
        assertNotNull(globalState.totalBudgetId)
        assertTrue(globalState.hasGlobalTotalBudget)

        // 2. 切到账本 #10 -> 继承全局 ¥3,000，再设置账本覆盖总预算 ¥1,500
        vm.selectLedger(10L)
        val inherited = withTimeout(5000) { vm.uiState.first { it.currentLedgerId == 10L && it.totalBudgetCents == 3000_00L } }
        assertEquals(0L, inherited.totalBudgetLedgerId)

        vm.setBudget(categoryId = 0L, amountCents = 1500_00L, ledgerId = 10L)
        val overridden = withTimeout(5000) { vm.uiState.first { it.totalBudgetCents == 1500_00L && it.totalBudgetLedgerId == 10L } }
        val overrideBudgetId = checkNotNull(overridden.totalBudgetId)
        assertTrue(overridden.hasGlobalTotalBudget)

        // 3. 删除账本覆盖总预算 -> 立即恢复继承全局 ¥3,000
        vm.deleteBudget(overrideBudgetId)
        val reverted = withTimeout(5000) { vm.uiState.first { it.totalBudgetCents == 3000_00L && it.totalBudgetLedgerId == 0L } }
        assertEquals(10L, reverted.currentLedgerId)
        assertEquals(0L, reverted.totalBudgetLedgerId)
    }
}
