package com.example.jizhang.data.backup

import com.example.jizhang.data.db.AppDatabase
import androidx.room.withTransaction
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object JsonBackup {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun createBackupJson(database: AppDatabase): String {
        val ledgers = database.ledgerDao().getAllLedgers().first()
        val categories = database.categoryDao().getAllCategories().first()
        val tags = database.tagDao().getAllTags().first()
        val records = database.recordDao().getAllRecords().first()
        val recordTags = database.recordTagDao().getAllRecordTags()
        val budgets = database.budgetDao().getAllBudgets().first()

        val dto = BackupDto(
            schemaVersion = 1,
            exportedAt = System.currentTimeMillis(),
            appVersion = "1.0.0",
            ledgers = ledgers,
            categories = categories,
            tags = tags,
            records = records,
            recordTags = recordTags,
            budgets = budgets
        )

        return json.encodeToString(dto)
    }

    suspend fun restoreFromJson(database: AppDatabase, jsonStr: String): Result<Unit> {
        return try {
            val dto = json.decodeFromString<BackupDto>(jsonStr)
            if (dto.schemaVersion != 1) {
                return Result.failure(IllegalArgumentException("不支持的备份版本: ${dto.schemaVersion}，当前支持版本为 1"))
            }

            // 恢复模式：全量覆盖（先清空再写入）
            // 必须整体包在一个事务里：否则中途失败会留下「旧数据已删、新数据未写」的空库。
            database.withTransaction {
                val recordTagDao = database.recordTagDao()
                val recordDao = database.recordDao()
                val budgetDao = database.budgetDao()
                val tagDao = database.tagDao()
                val categoryDao = database.categoryDao()
                val ledgerDao = database.ledgerDao()

                recordTagDao.deleteAll()
                recordDao.deleteAll()
                budgetDao.deleteAll()
                tagDao.deleteAll()
                categoryDao.deleteAll()
                ledgerDao.deleteAll()

                ledgerDao.insertAll(dto.ledgers)
                categoryDao.insertAll(dto.categories)
                tagDao.insertAll(dto.tags)
                budgetDao.insertAll(dto.budgets)
                recordDao.insertAll(dto.records)
                recordTagDao.insertAll(dto.recordTags)
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
