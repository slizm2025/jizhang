package com.example.jizhang.data.repo

import androidx.room.Room
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.RecordType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CategoryRepoOrderTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: CategoryRepo

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = CategoryRepo(db.categoryDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun updateCategoryOrdersPersistsNewSubCategorySequence() = runBlocking {
        val parentId = repo.addCategory(null, "餐饮", "🍜", 0xFF266A46.toInt(), RecordType.EXPENSE)
        val sub1Id = repo.addCategory(parentId, "早餐", "🥐", 0xFF266A46.toInt(), RecordType.EXPENSE)
        val sub2Id = repo.addCategory(parentId, "午餐", "🍱", 0xFF266A46.toInt(), RecordType.EXPENSE)
        val sub3Id = repo.addCategory(parentId, "晚餐", "🍲", 0xFF266A46.toInt(), RecordType.EXPENSE)

        val initialSubs = repo.getSubCategories(parentId).first()
        assertEquals(listOf(sub1Id, sub2Id, sub3Id), initialSubs.map { it.id })
        assertEquals(listOf(0, 1, 2), initialSubs.map { it.sortOrder })

        // Move "晚餐" to front -> [晚餐, 早餐, 午餐]
        val reordered = listOf(initialSubs[2], initialSubs[0], initialSubs[1])
        repo.updateCategoryOrders(reordered)

        val afterSubs = repo.getSubCategories(parentId).first()
        assertEquals(listOf("晚餐", "早餐", "午餐"), afterSubs.map { it.name })
        assertEquals(listOf(0, 1, 2), afterSubs.map { it.sortOrder })
    }

    @Test
    fun hideCategoryRejectsHidingLastActivePrimaryAndLedgerGuardKeepsLastActiveLedger() = runBlocking {
        val onlyPrimary = repo.addCategory(null, "唯一支出", "🍜", 0xFF266A46.toInt(), RecordType.EXPENSE)
        val hideLast = runCatching { repo.hideCategory(onlyPrimary) }
        org.junit.Assert.assertTrue("禁止隐藏最后一个活跃一级分类", hideLast.isFailure)

        val secondPrimary = repo.addCategory(null, "交通", "🚇", 0xFF266A46.toInt(), RecordType.EXPENSE)
        repo.hideCategory(onlyPrimary)
        org.junit.Assert.assertEquals(listOf(secondPrimary), repo.getPrimaryCategories(RecordType.EXPENSE).first().map { it.id })

        val ledgerRepo = LedgerRepo(db.ledgerDao(), db)
        val l1 = ledgerRepo.createLedger("日常", "📖", 0)
        val l2 = ledgerRepo.createLedger("旅行", "✈️", 0)
        org.junit.Assert.assertTrue(ledgerRepo.archiveLedgerGuarded(l1, true))
        org.junit.Assert.assertFalse("禁止归档最后一个活跃账本", ledgerRepo.archiveLedgerGuarded(l2, true))
        org.junit.Assert.assertEquals(listOf(l2), ledgerRepo.activeLedgers.first().map { it.id })
    }
}
