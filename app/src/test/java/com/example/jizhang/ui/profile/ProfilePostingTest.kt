package com.example.jizhang.ui.profile

import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.room.withTransaction
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.profile.UserIdentityMode
import com.example.jizhang.data.profile.UserProfile
import com.example.jizhang.data.repo.AccountRepo
import com.example.jizhang.data.repo.BudgetRepo
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.RecordRepo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class ProfilePostingTest {
    private val store = ViewModelStore()
    private lateinit var db: AppDatabase
    private lateinit var prefs: UserPreferences
    private val saved = UserProfile(mode = UserIdentityMode.CAREER, grossSalaryCents = 1_800_000L)

    @Before fun setup() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        AppDatabase.seedDatabase(db)
        prefs = UserPreferences(context)
        prefs.saveUserProfile(saved)
        prefs.setAccountModeEnabled(true)
    }

    @After fun close() {
        store.clear()
        db.close()
        Dispatchers.resetMain()
    }

    private fun viewModel(savePostedProfile: suspend (UserProfile) -> Unit = prefs::saveUserProfile) = ProfileViewModel(prefs, RecordRepo(db, db.recordDao(), db.recordTagDao(), db.tagDao()),
        CategoryRepo(db.categoryDao()), LedgerRepo(db.ledgerDao()), BudgetRepo(db.budgetDao()),
        AccountRepo(db, db.accountDao(), db.accountTransferDao(), db.accountAdjustmentDao(), db.recordDao()),
        savePostedProfile = savePostedProfile
    ).also { store.put("profile", it) }

    @Test fun failedProfileSaveStillReportsPostedIncome() = runBlocking {
        val vm = viewModel { throw java.io.IOException("write failed") }
        withTimeout(7000) { vm.uiState.first { it.isLoaded } }
        val message = async(start = CoroutineStart.UNDISPATCHED) { vm.message.first() }
        vm.recordCurrentMonthIncome(vm.uiState.value.salaryBreakdown.netSalaryCents)
        val result = withTimeout(7000) { message.await() }
        assertTrue(result, result.startsWith("已入账") && result.contains("无需再次入账"))
        assertTrue(vm.uiState.value.hasRecordedThisMonth)
        assertEquals(vm.uiState.value.salaryBreakdown.netSalaryCents, db.recordDao().getAllRecords().first().single().amountCents)
        assertEquals(saved, prefs.userProfile.first())
    }

    @Test fun loadingProfileCannotPostDefaultsOrOverwriteSavedSettings() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val readBarrier = launch(Dispatchers.IO) { db.withTransaction { started.complete(Unit); release.await() } }
        started.await()
        val vm = viewModel()
        try {
            assertFalse(vm.uiState.value.isLoaded)
            vm.saveProfile()
            vm.syncAllowanceToMonthlyBudget()
            vm.recordCurrentMonthIncome()
        } finally { release.complete(Unit) }
        readBarrier.join()
        withTimeout(7000) { vm.uiState.first { it.isLoaded } }
        assertEquals(saved, prefs.userProfile.first())
        assertEquals(0, db.recordDao().count())
        assertEquals(0, db.budgetDao().count())
        val posted = async(start = CoroutineStart.UNDISPATCHED) { vm.message.first() }
        val actual = vm.uiState.value.salaryBreakdown.netSalaryCents - 20_000L
        vm.recordCurrentMonthIncome(actual)
        withTimeout(7000) { posted.await() }
        val row = db.recordDao().getAllRecords().first().single()
        assertEquals(actual, row.amountCents)
        assertNotNull(row.accountId)
    }

    @Test fun unconfirmedSalaryDoesNotPost() = runBlocking {
        val vm = viewModel()
        withTimeout(7000) { vm.uiState.first { it.isLoaded } }
        val message = async(start = CoroutineStart.UNDISPATCHED) { vm.message.first() }
        vm.recordCurrentMonthIncome()
        assertEquals("请确认实际到账工资", withTimeout(7000) { message.await() })
        assertEquals(0, db.recordDao().count())
    }

    @Test fun missingSalaryCategoryRequiresAnExplicitCorrection() = runBlocking {
        val salary = db.categoryDao().getCategoriesByType(RecordType.INCOME).first().single { it.name == "工资" }
        db.categoryDao().hideCategoryAndChildren(salary.id)
        val vm = viewModel()
        withTimeout(7000) { vm.uiState.first { it.isLoaded } }
        val message = async(start = CoroutineStart.UNDISPATCHED) { vm.message.first() }
        vm.recordCurrentMonthIncome(500_000L)
        assertTrue(withTimeout(7000) { message.await() }.contains("工资收入分类"))
        assertEquals(0, db.recordDao().count())
        assertEquals(saved, prefs.userProfile.first())
    }

    @Test fun archivedDefaultIncomeAccountBlocksPostingWithoutSilentlyFallingBackToAnotherAccount() = runBlocking {
        val accounts = db.accountDao().getActiveAccounts().first()
        val salaryCard = accounts.first()
        val otherAccount = accounts.last()
        assertNotEquals(salaryCard.id, otherAccount.id)

        // 先将工资卡配置为默认入账账户，再归档工资卡
        prefs.saveUserProfile(saved.copy(defaultIncomeAccountId = salaryCard.id))
        db.accountDao().update(salaryCard.copy(archived = true))

        val vm = viewModel()
        val loaded = withTimeout(7000) { vm.uiState.first { it.isLoaded } }
        assertNull("Archived salary card must not silently switch to another account", loaded.defaultIncomeAccountId)
        assertTrue(loaded.configuredAccountArchived)

        val errMsg = async(start = CoroutineStart.UNDISPATCHED) { vm.message.first() }
        vm.recordCurrentMonthIncome()
        assertTrue(withTimeout(7000) { errMsg.await() }.contains("归档"))
        assertEquals(0, db.recordDao().count())
        assertEquals(salaryCard.id, prefs.userProfile.first().defaultIncomeAccountId)

        // 用户显式改选其他账户后才能入账
        vm.selectIncomeAccount(otherAccount.id)
        val okMsg = async(start = CoroutineStart.UNDISPATCHED) { vm.message.first() }
        vm.recordCurrentMonthIncome(500_000L)
        assertTrue(withTimeout(7000) { okMsg.await() }.contains("已入账"))
        val posted = db.recordDao().getAllRecords().first().single()
        assertEquals(otherAccount.id, posted.accountId)
    }
}
