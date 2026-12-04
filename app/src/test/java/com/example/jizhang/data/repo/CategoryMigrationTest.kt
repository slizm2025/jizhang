package com.example.jizhang.data.repo

import androidx.room.Room
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CategoryMigrationTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: CategoryRepo
    private var ledgerId: Long = 0L

    @Before
    fun setUp() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = CategoryRepo(
            categoryDao = db.categoryDao(),
            recordDao = db.recordDao(),
            database = db
        )
        ledgerId = db.ledgerDao().insert(
            LedgerEntity(
                name = "日常",
                icon = "art:ledger_daily",
                colorArgb = 0xFF266A46.toInt(),
                archived = false,
                sortOrder = 0,
                createdAt = 1_000L
            )
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun migrateRecordsAndHideSubCategory_transfersRecordsAtomicallyAndHidesSource() = runBlocking {
        val foodId = repo.addCategory(null, "餐饮", "art:food", 0xFFE39F42.toInt(), RecordType.EXPENSE)
        val nightId = repo.addCategory(foodId, "夜宵烧烤", "art:bbq_night", 0xFFE39F42.toInt(), RecordType.EXPENSE)
        val dinnerId = repo.addCategory(foodId, "晚餐", "art:dinner", 0xFFE39F42.toInt(), RecordType.EXPENSE)
        val breakfastId = repo.addCategory(foodId, "早餐", "art:breakfast", 0xFFE39F42.toInt(), RecordType.EXPENSE)

        val now = System.currentTimeMillis()
        db.recordDao().insert(RecordEntity(ledgerId = ledgerId, categoryId = nightId, amountCents = 5800, type = RecordType.EXPENSE, occurredAt = now, note = "烧烤", createdAt = now, updatedAt = now))
        db.recordDao().insert(RecordEntity(ledgerId = ledgerId, categoryId = nightId, amountCents = 3200, type = RecordType.EXPENSE, occurredAt = now, note = "烤冷面", createdAt = now, updatedAt = now))
        db.recordDao().insert(RecordEntity(ledgerId = ledgerId, categoryId = breakfastId, amountCents = 1200, type = RecordType.EXPENSE, occurredAt = now, note = "豆浆油条", createdAt = now, updatedAt = now))

        assertEquals(2, repo.countRecordsForCategory(nightId))
        assertEquals(0, repo.countRecordsForCategory(dinnerId))

        val migrated = repo.migrateRecordsAndHideSubCategory(sourceCategoryId = nightId, targetCategoryId = dinnerId)

        assertEquals(2, migrated)
        assertEquals(0, repo.countRecordsForCategory(nightId))
        assertEquals(2, repo.countRecordsForCategory(dinnerId))
        assertEquals(1, repo.countRecordsForCategory(breakfastId))

        val sourceAfter = repo.getCategoryById(nightId)
        assertTrue("Source subcategory should be hidden", sourceAfter?.hidden == true)

        val activeSubs = repo.getSubCategories(foodId).first()
        assertEquals(listOf("晚餐", "早餐"), activeSubs.map { it.name })
    }

    @Test
    fun migrateRecordsAndHideSubCategory_rejectsCrossTypeAndInvalidTargets() = runBlocking {
        val foodId = repo.addCategory(null, "餐饮", "art:food", 0xFFE39F42.toInt(), RecordType.EXPENSE)
        val breakfastId = repo.addCategory(foodId, "早餐", "art:breakfast", 0xFFE39F42.toInt(), RecordType.EXPENSE)

        val incomeId = repo.addCategory(null, "收入", "art:income", 0xFF266A46.toInt(), RecordType.INCOME)
        val salaryId = repo.addCategory(incomeId, "工资", "art:salary", 0xFF266A46.toInt(), RecordType.INCOME)

        val now = System.currentTimeMillis()
        db.recordDao().insert(RecordEntity(ledgerId = ledgerId, categoryId = breakfastId, amountCents = 1500, type = RecordType.EXPENSE, occurredAt = now, note = "包子", createdAt = now, updatedAt = now))

        // 不允许支出二级分类转移到收入二级分类
        var crossTypeThrew = false
        try {
            repo.migrateRecordsAndHideSubCategory(breakfastId, salaryId)
        } catch (_: IllegalArgumentException) {
            crossTypeThrew = true
        }
        assertTrue("Cross-type migration must be rejected", crossTypeThrew)

        // 不允许转移到自身
        var sameIdThrew = false
        try {
            repo.migrateRecordsAndHideSubCategory(breakfastId, breakfastId)
        } catch (_: IllegalArgumentException) {
            sameIdThrew = true
        }
        assertTrue("Self migration must be rejected", sameIdThrew)

        // 原数据完好未动
        assertEquals(1, repo.countRecordsForCategory(breakfastId))
        assertEquals(false, repo.getCategoryById(breakfastId)?.hidden)
    }
}
