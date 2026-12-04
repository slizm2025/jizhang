package com.example.jizhang.ui.record

import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordTagEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.db.entity.TagEntity
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.RecordRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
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

    @After fun tearDown() {
        store.clear()
        db.close()
        Dispatchers.resetMain()
    }

    private fun createViewModel(): RecordViewModel {
        val vm = RecordViewModel(
            RecordRepo(db, db.recordDao(), db.recordTagDao(), db.tagDao()),
            LedgerRepo(db.ledgerDao()), CategoryRepo(db.categoryDao()), preferences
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
}
