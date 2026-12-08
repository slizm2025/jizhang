package com.example.jizhang.data.repo

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.TagEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecordRepoTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: RecordRepo

    private var defaultLedgerId: Long = 0
    private var defaultCategoryId: Long = 0
    private var incomeCategoryId: Long = 0
    private var tag1Id: Long = 0
    private var tag2Id: Long = 0

    @Before
    fun setUp() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        repo = RecordRepo(
            database = db,
            recordDao = db.recordDao(),
            recordTagDao = db.recordTagDao(),
            tagDao = db.tagDao()
        )

        val now = System.currentTimeMillis()
        defaultLedgerId = db.ledgerDao().insert(
            LedgerEntity(
                name = "日常",
                icon = "📒",
                colorArgb = 0xFF4CAF50.toInt(),
                archived = false,
                sortOrder = 0,
                createdAt = now
            )
        )
        defaultCategoryId = db.categoryDao().insert(
            CategoryEntity(
                parentId = null,
                name = "餐饮",
                icon = "🍜",
                colorArgb = 0xFFFF9800.toInt(),
                type = 0,
                sortOrder = 0,
                hidden = false,
                isPreset = false
            )
        )
        incomeCategoryId = db.categoryDao().insert(
            CategoryEntity(
                parentId = null,
                name = "工资",
                icon = "💰",
                colorArgb = 0xFF4CAF50.toInt(),
                type = 1,
                sortOrder = 0,
                hidden = false,
                isPreset = false
            )
        )
        tag1Id = repo.createTag("餐饮标签1", 0x111111)
        tag2Id = repo.createTag("餐饮标签2", 0x222222)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun insertRecord_withNonExistentTagId_rollsBackRecordAndTags() = runBlocking {
        val nonExistentTagId = 999999L
        val initialRecordCount = db.recordDao().count()
        val initialRecordTags = db.recordTagDao().getAllRecordTags()

        try {
            repo.insertRecord(
                ledgerId = defaultLedgerId,
                categoryId = defaultCategoryId,
                amountCents = 1500L,
                type = 0,
                occurredAt = 1000L,
                note = "外键异常测试",
                imagePath = "/images/receipt.jpg",
                tagIds = listOf(tag1Id, nonExistentTagId)
            )
            fail("Expected SQLiteConstraintException when referencing non-existent tagId")
        } catch (e: SQLiteConstraintException) {
            // expected
        }

        assertEquals(initialRecordCount, db.recordDao().count())
        assertEquals(initialRecordTags, db.recordTagDao().getAllRecordTags())
    }

    @Test
    fun updateRecord_withNonExistentTagId_rollsBackAndRetainsOriginalRecordAndTags() = runBlocking {
        val originalRecordId = repo.insertRecord(
            ledgerId = defaultLedgerId,
            categoryId = defaultCategoryId,
            amountCents = 2000L,
            type = 0,
            occurredAt = 1234567L,
            note = "原始记录",
            imagePath = "/original/path.png",
            tagIds = listOf(tag1Id)
        )

        val originalRecord = db.recordDao().getRecordById(originalRecordId)
        assertNotNull(originalRecord)
        val originalTags = repo.getTagsForRecordSync(originalRecordId)
        assertEquals(listOf(tag1Id), originalTags.map { it.id })

        val nonExistentTagId = 888888L
        try {
            repo.updateRecord(
                recordId = originalRecordId,
                ledgerId = defaultLedgerId,
                categoryId = incomeCategoryId,
                amountCents = 9999L,
                type = 1,
                occurredAt = 7654321L,
                note = "应当回滚的更新",
                imagePath = "/new/path.png",
                tagIds = listOf(nonExistentTagId)
            )
            fail("Expected SQLiteConstraintException on invalid tagId during update")
        } catch (e: SQLiteConstraintException) {
            // expected
        }

        val afterRollbackRecord = db.recordDao().getRecordById(originalRecordId)
        assertNotNull(afterRollbackRecord)
        assertEquals(originalRecord!!.id, afterRollbackRecord!!.id)
        assertEquals(originalRecord.amountCents, afterRollbackRecord.amountCents)
        assertEquals(originalRecord.occurredAt, afterRollbackRecord.occurredAt)
        assertEquals(originalRecord.createdAt, afterRollbackRecord.createdAt)
        assertEquals(originalRecord.updatedAt, afterRollbackRecord.updatedAt)
        assertEquals(originalRecord.note, afterRollbackRecord.note)
        assertEquals(originalRecord.imagePath, afterRollbackRecord.imagePath)

        val afterRollbackTags = repo.getTagsForRecordSync(originalRecordId)
        assertEquals(listOf(tag1Id), afterRollbackTags.map { it.id })
    }

    @Test
    fun updateRecord_success_preservesIdAndCreatedAt_updatesOtherFieldsAndTags() = runBlocking {
        val originalRecordId = repo.insertRecord(
            ledgerId = defaultLedgerId,
            categoryId = defaultCategoryId,
            amountCents = 3000L,
            type = 0,
            occurredAt = 1000L,
            note = "原始备注",
            imagePath = "/original.png",
            tagIds = listOf(tag1Id)
        )

        val beforeUpdate = db.recordDao().getRecordById(originalRecordId)!!

        val newOccurredAt = 5000L
        val newImagePath = "/updated.png"
        repo.updateRecord(
            recordId = originalRecordId,
            ledgerId = defaultLedgerId,
            categoryId = incomeCategoryId,
            amountCents = 4500L,
            type = 1,
            occurredAt = newOccurredAt,
            note = "已更新备注",
            imagePath = newImagePath,
            tagIds = listOf(tag2Id, tag2Id) // 重复 tagId 测试 distinct
        )

        val afterUpdate = db.recordDao().getRecordById(originalRecordId)!!

        assertEquals(originalRecordId, afterUpdate.id)
        assertEquals(beforeUpdate.createdAt, afterUpdate.createdAt)
        assertEquals(newOccurredAt, afterUpdate.occurredAt)
        assertEquals(newImagePath, afterUpdate.imagePath)
        assertEquals(4500L, afterUpdate.amountCents)
        assertEquals(1, afterUpdate.type)
        assertEquals(incomeCategoryId, afterUpdate.categoryId)
        assertEquals("已更新备注", afterUpdate.note)
        assertTrue(afterUpdate.updatedAt >= beforeUpdate.updatedAt)

        val currentTags = repo.getTagsForRecordSync(originalRecordId)
        assertEquals(1, currentTags.size)
        assertEquals(tag2Id, currentTags[0].id)
    }

    @Test
    fun deleteRecord_inTransaction_removesBothRecordAndRecordTags() = runBlocking {
        val recordId = repo.insertRecord(
            ledgerId = defaultLedgerId,
            categoryId = defaultCategoryId,
            amountCents = 1200L,
            type = 0,
            occurredAt = 1000L,
            note = "待删除记录",
            imagePath = null,
            tagIds = listOf(tag1Id, tag2Id)
        )

        assertEquals(2, repo.getTagsForRecordSync(recordId).size)

        repo.deleteRecord(recordId)

        assertNull(db.recordDao().getRecordById(recordId))
        assertTrue(repo.getTagsForRecordSync(recordId).isEmpty())
    }

    @Test
    fun deleteTag_inTransaction_removesTagAndRecordTagRelations() = runBlocking {
        val tempTag = TagEntity(
            name = "临时标签",
            colorArgb = 0x333333,
            sortOrder = 0,
            createdAt = System.currentTimeMillis()
        )
        val tempTagId = db.tagDao().insert(tempTag)
        val tagEntity = db.tagDao().getTagById(tempTagId)!!

        val recordId = repo.insertRecord(
            ledgerId = defaultLedgerId,
            categoryId = defaultCategoryId,
            amountCents = 800L,
            type = 0,
            occurredAt = 2000L,
            note = "标签删除测试",
            imagePath = null,
            tagIds = listOf(tempTagId)
        )

        assertEquals(1, repo.getTagsForRecordSync(recordId).size)

        repo.deleteTag(tagEntity)

        assertNull(db.tagDao().getTagById(tempTagId))
        assertTrue(repo.getTagsForRecordSync(recordId).isEmpty())
    }

    @Test
    fun updateRecord_withOptimisticLock_detectsExternalModificationAndDeletion() = runBlocking {
        val recordId = repo.insertRecord(
            ledgerId = defaultLedgerId,
            categoryId = defaultCategoryId,
            amountCents = 2000L,
            type = 0,
            occurredAt = 1000L,
            note = "原备注",
            imagePath = null,
            tagIds = listOf(tag1Id)
        )
        val snapshot = db.recordDao().getRecordById(recordId)!!

        // 模拟云同步在后台修改了金额
        val synced = snapshot.copy(amountCents = 8800L, updatedAt = snapshot.updatedAt + 500L)
        db.recordDao().update(synced)

        // 用户在旧快照基础上只改备注 -> 必须返回 Conflict 且绝不覆盖同步后的金额
        val conflict = repo.updateRecord(
            recordId = recordId,
            ledgerId = defaultLedgerId,
            categoryId = defaultCategoryId,
            amountCents = 2000L,
            type = 0,
            occurredAt = 1000L,
            note = "新备注",
            imagePath = null,
            tagIds = listOf(tag1Id),
            expectedOriginal = snapshot,
            expectedTagIds = setOf(tag1Id)
        )
        assertTrue(conflict is RecordUpdateResult.Conflict)
        val afterConflict = db.recordDao().getRecordById(recordId)!!
        assertEquals(8800L, afterConflict.amountCents)
        assertEquals("原备注", afterConflict.note)

        // 删除后再次更新 -> 返回 NotFound
        repo.deleteRecord(recordId)
        val missing = repo.updateRecord(
            recordId = recordId,
            ledgerId = defaultLedgerId,
            categoryId = defaultCategoryId,
            amountCents = 8800L,
            type = 0,
            occurredAt = 1000L,
            note = "删除后保存",
            imagePath = null,
            tagIds = listOf(tag1Id),
            expectedOriginal = afterConflict,
            expectedTagIds = setOf(tag1Id)
        )
        assertEquals(RecordUpdateResult.NotFound, missing)
    }

    @Test
    fun insertAndUpdateRecord_rejectsInvalidAmountAndCategoryTypeMismatch() = runBlocking {
        try {
            repo.insertRecord(
                ledgerId = defaultLedgerId,
                categoryId = defaultCategoryId,
                amountCents = 0L,
                type = 0,
                occurredAt = 1000L,
                note = "",
                imagePath = null,
                tagIds = emptyList()
            )
            fail("Expected IllegalArgumentException for zero amount")
        } catch (_: IllegalArgumentException) {
            // expected
        }

        try {
            repo.insertRecord(
                ledgerId = defaultLedgerId,
                categoryId = defaultCategoryId, // EXPENSE category
                amountCents = 1000L,
                type = 1, // INCOME
                occurredAt = 1000L,
                note = "",
                imagePath = null,
                tagIds = emptyList()
            )
            fail("Expected IllegalArgumentException for INCOME record using EXPENSE category")
        } catch (_: IllegalArgumentException) {
            // expected
        }

        val recordId = repo.insertRecord(
            ledgerId = defaultLedgerId,
            categoryId = defaultCategoryId,
            amountCents = 1000L,
            type = 0,
            occurredAt = 1000L,
            note = "合法支出",
            imagePath = null,
            tagIds = emptyList()
        )

        try {
            repo.updateRecord(
                recordId = recordId,
                ledgerId = defaultLedgerId,
                categoryId = defaultCategoryId, // still EXPENSE category
                amountCents = 1000L,
                type = 1, // switched to INCOME without switching category
                occurredAt = 1000L,
                note = "非法类型",
                imagePath = null,
                tagIds = emptyList()
            )
            fail("Expected IllegalArgumentException for mismatched update")
        } catch (_: IllegalArgumentException) {
            // expected
        }

        val untouched = db.recordDao().getRecordById(recordId)!!
        assertEquals(0, untouched.type)
        assertEquals("合法支出", untouched.note)
    }

    @Test
    fun recordDaoInsert_abortsOnDuplicatePrimaryKeyInsteadOfCascadingReplace() = runBlocking {
        val recordId = repo.insertRecord(
            ledgerId = defaultLedgerId,
            categoryId = defaultCategoryId,
            amountCents = 1000L,
            type = 0,
            occurredAt = 1000L,
            note = "原始记录",
            imagePath = null,
            tagIds = listOf(tag1Id)
        )
        val existing = db.recordDao().getRecordById(recordId)!!
        try {
            db.recordDao().insert(existing.copy(note = "冲突覆写"))
            fail("Expected SQLiteConstraintException when inserting duplicate record primary key")
        } catch (_: SQLiteConstraintException) {
            // expected: OnConflictStrategy.ABORT prevents silent DELETE+INSERT & tag cascade wipe
        }
        assertEquals("原始记录", db.recordDao().getRecordById(recordId)!!.note)
        assertEquals(listOf(tag1Id), repo.getTagsForRecordSync(recordId).map { it.id })
    }
}