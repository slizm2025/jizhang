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
}
