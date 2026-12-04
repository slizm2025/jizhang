package com.example.jizhang.data.repo

import androidx.room.withTransaction
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.dao.RecordDao
import com.example.jizhang.data.db.dao.RecordTagDao
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.dao.TagDao
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordTagEntity
import com.example.jizhang.data.db.entity.TagEntity
import kotlinx.coroutines.flow.Flow

class RecordRepo(
    private val database: AppDatabase,
    private val recordDao: RecordDao,
    private val recordTagDao: RecordTagDao,
    private val tagDao: TagDao
) {
    val allTags: Flow<List<TagEntity>> = tagDao.getAllTags()

    fun recurringExpense(from: Long, to: Long) = recordDao.recurringExpense(from, to)

    suspend fun postOccurrence(bill: com.example.jizhang.data.recurring.RecurringBill, due: Long,
        ledgerId: Long, categoryId: Long, occurredAt: Long, note: String, automatic: Boolean
    ): RecordEntity = database.withTransaction {
        val key = "${bill.id}:$due"
        recordDao.getOccurrence(key)?.let { return@withTransaction it }
        val now = System.currentTimeMillis()
        val record = RecordEntity(ledgerId = ledgerId, categoryId = categoryId, amountCents = bill.amountCents,
            type = bill.type, occurredAt = occurredAt, note = note, createdAt = now, updatedAt = now,
            recurringOccurrence = key, recurringAuto = automatic)
        record.copy(id = recordDao.insert(record))
    }

    fun getRecordsByRange(from: Long, to: Long, ledgerId: Long?): Flow<List<RecordWithCategoryAndTags>> =
        recordDao.getRecordsByRange(from, to, ledgerId)

    suspend fun getRecordById(id: Long): RecordEntity? =
        recordDao.getRecordById(id)

    fun getTagsForRecord(recordId: Long): Flow<List<TagEntity>> =
        tagDao.getTagsForRecord(recordId)

    suspend fun getTagsForRecordSync(recordId: Long): List<TagEntity> =
        tagDao.getTagsForRecordSync(recordId)

    suspend fun insertRecord(
        ledgerId: Long,
        categoryId: Long,
        amountCents: Long,
        type: Int,
        occurredAt: Long,
        note: String,
        imagePath: String?,
        tagIds: List<Long>
    ): Long = database.withTransaction {
        val now = System.currentTimeMillis()
        val record = RecordEntity(
            ledgerId = ledgerId,
            categoryId = categoryId,
            amountCents = amountCents,
            type = type,
            occurredAt = occurredAt,
            note = note,
            imagePath = imagePath,
            createdAt = now,
            updatedAt = now
        )
        val recordId = recordDao.insert(record)
        val distinctTagIds = tagIds.distinct()
        if (distinctTagIds.isNotEmpty()) {
            val recordTags = distinctTagIds.map { RecordTagEntity(recordId = recordId, tagId = it) }
            recordTagDao.insertAll(recordTags)
        }
        recordId
    }

    suspend fun updateRecord(
        recordId: Long,
        ledgerId: Long,
        categoryId: Long,
        amountCents: Long,
        type: Int,
        occurredAt: Long,
        note: String,
        imagePath: String?,
        tagIds: List<Long>
    ) = database.withTransaction {
        val existing = recordDao.getRecordById(recordId) ?: return@withTransaction
        val updated = existing.copy(
            ledgerId = ledgerId,
            categoryId = categoryId,
            amountCents = amountCents,
            type = type,
            occurredAt = occurredAt,
            note = note,
            imagePath = imagePath,
            updatedAt = System.currentTimeMillis()
        )
        recordDao.update(updated)

        recordTagDao.deleteByRecordId(recordId)
        val distinctTagIds = tagIds.distinct()
        if (distinctTagIds.isNotEmpty()) {
            val recordTags = distinctTagIds.map { RecordTagEntity(recordId = recordId, tagId = it) }
            recordTagDao.insertAll(recordTags)
        }
    }

    suspend fun deleteRecord(id: Long) = database.withTransaction {
        recordTagDao.deleteByRecordId(id)
        recordDao.deleteById(id)
    }

    suspend fun createTag(name: String, colorArgb: Int): Long {
        val tag = TagEntity(
            name = name,
            colorArgb = colorArgb,
            sortOrder = 0,
            createdAt = System.currentTimeMillis()
        )
        return tagDao.insert(tag)
    }

    suspend fun deleteTag(tag: TagEntity) = database.withTransaction {
        recordTagDao.deleteByTagId(tag.id)
        tagDao.delete(tag)
    }

    fun searchRecords(
        ledgerId: Long?,
        categoryId: Long?,
        tagId: Long?,
        type: Int?,
        minAmount: Long?,
        maxAmount: Long?,
        from: Long?,
        to: Long?,
        keyword: String?
    ): Flow<List<RecordWithCategoryAndTags>> =
        recordDao.searchRecords(ledgerId, categoryId, tagId, type, minAmount, maxAmount, from, to, keyword)
}
