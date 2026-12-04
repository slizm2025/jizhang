package com.example.jizhang.data.backup

import androidx.room.withTransaction
import com.example.jizhang.BuildConfig
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.BudgetEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject

object JsonBackup {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun createBackupDto(
        database: AppDatabase,
        userPreferences: UserPreferences? = null
    ): BackupDto {
        val profile = userPreferences?.userProfile?.first()
        val recurring = userPreferences?.recurringBills?.first()
        val durables = userPreferences?.durableItems?.first()
        return database.withTransaction {
            val ledgers = database.ledgerDao().getAllLedgers().first()
            val categories = database.categoryDao().getAllCategories().first()
            val tags = database.tagDao().getAllTags().first()
            val records = database.recordDao().getAllRecords().first()
            val recordTags = database.recordTagDao().getAllRecordTags()
            val budgets = database.budgetDao().getAllBudgets().first()

            BackupDto(
                schemaVersion = 1,
                exportedAt = System.currentTimeMillis(),
                appVersion = BuildConfig.VERSION_NAME,
                ledgers = ledgers,
                categories = categories,
                tags = tags,
                records = records,
                recordTags = recordTags,
                budgets = budgets,
                userProfile = profile,
                recurringBills = recurring,
                durableItems = durables
            )
        }
    }

    suspend fun createBackupJson(
        database: AppDatabase,
        userPreferences: UserPreferences? = null
    ): String {
        val dto = createBackupDto(database, userPreferences)
        return withContext(Dispatchers.Default) { json.encodeToString(dto) }
    }

    suspend fun encodeDto(dto: BackupDto): String = withContext(Dispatchers.Default) {
        json.encodeToString(dto)
    }

    suspend fun restoreFromJson(
        database: AppDatabase,
        jsonStr: String,
        userPreferences: UserPreferences? = null
    ): Result<Unit> {
        return try {
            val dto = parseBackup(jsonStr)
            restoreBackup(database, dto, userPreferences)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal suspend fun parseBackup(jsonStr: String): BackupDto = withContext(Dispatchers.Default) {
        val normalized = normalizeBudgetsIfLegacy(json.parseToJsonElement(jsonStr))
        val dto = json.decodeFromJsonElement<BackupDto>(normalized)
        require(dto.schemaVersion == 1) {
            "不支持的备份版本: ${dto.schemaVersion}，当前支持版本为 1"
        }
        validateBackupIntegrity(dto)
        dto
    }

    private fun validateBackupIntegrity(dto: BackupDto) {
        val completelyEmpty = dto.ledgers.isEmpty() &&
            dto.categories.isEmpty() &&
            dto.tags.isEmpty() &&
            dto.records.isEmpty() &&
            dto.budgets.isEmpty() &&
            dto.recurringBills.isNullOrEmpty() &&
            dto.durableItems.isNullOrEmpty()
        require(!completelyEmpty) { "备份文件为空，无法恢复" }
        require(dto.ledgers.all { it.id > 0L }) { "备份文件包含无效的账本 ID" }
        require(dto.categories.all { it.id > 0L }) { "备份文件包含无效的分类 ID" }
        require(dto.tags.all { it.id > 0L }) { "备份文件包含无效的标签 ID" }
        require(dto.records.all { it.id > 0L }) { "备份文件包含无效的流水 ID" }

        val ledgerIds = dto.ledgers.mapTo(HashSet(dto.ledgers.size)) { it.id }
        val categoryIds = dto.categories.mapTo(HashSet(dto.categories.size)) { it.id }
        for (record in dto.records) {
            require(record.ledgerId in ledgerIds) {
                "备份文件数据不完整：流水 #${record.id} 引用了不存在的账本 #${record.ledgerId}"
            }
            require(record.categoryId in categoryIds) {
                "备份文件数据不完整：流水 #${record.id} 引用了不存在的分类 #${record.categoryId}"
            }
        }
    }

    internal suspend fun restoreBackup(
        database: AppDatabase,
        dto: BackupDto,
        userPreferences: UserPreferences? = null
    ) {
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
        userPreferences?.restoreSettings(dto.userProfile, dto.recurringBills, dto.durableItems)
    }

    /**
     * 仅当 budgets 中存在 JsonNull 或 missing 的 ledgerId / categoryId 时，
     * 替换为 JsonPrimitive(0)，其余字段不动，并使用 BudgetEntity 严格反序列化后
     * 按 Triple(ledgerId, categoryId, yearMonth) 分组保留 max(id) 去重。
     * 若不存在任何 legacy null/missing，则原封不动返回 rootElement。
     */
    private fun normalizeBudgetsIfLegacy(rootElement: JsonElement): JsonElement {
        val rootObj = rootElement as? JsonObject ?: return rootElement
        val budgetsArray = rootObj["budgets"] as? JsonArray ?: return rootElement

        var hasLegacyNull = false
        for (budgetElem in budgetsArray) {
            val bObj = budgetElem as? JsonObject ?: continue
            val ledgerVal = bObj["ledgerId"]
            val categoryVal = bObj["categoryId"]
            if (ledgerVal == null || ledgerVal is JsonNull || categoryVal == null || categoryVal is JsonNull) {
                hasLegacyNull = true
                break
            }
        }

        if (!hasLegacyNull) {
            return rootElement
        }

        // 仅将 JsonNull / missing 替换为 JsonPrimitive(0)，其余字段原值不动
        // 然后使用 json.decodeFromJsonElement<BudgetEntity> 严格校验
        val parsedBudgets = budgetsArray.map { budgetElem ->
            val bObj = budgetElem.jsonObject
            val updatedMap = bObj.toMutableMap()
            val ledgerVal = updatedMap["ledgerId"]
            if (ledgerVal == null || ledgerVal is JsonNull) {
                updatedMap["ledgerId"] = JsonPrimitive(0)
            }
            val categoryVal = updatedMap["categoryId"]
            if (categoryVal == null || categoryVal is JsonNull) {
                updatedMap["categoryId"] = JsonPrimitive(0)
            }
            json.decodeFromJsonElement<BudgetEntity>(JsonObject(updatedMap))
        }

        val deduplicatedBudgets = parsedBudgets
            .groupBy { Triple(it.ledgerId, it.categoryId, it.yearMonth) }
            .values
            .map { group -> group.maxByOrNull { it.id } ?: group.first() }

        val newRootMap = rootObj.toMutableMap()
        newRootMap["budgets"] = json.encodeToJsonElement(
            kotlinx.serialization.builtins.ListSerializer(BudgetEntity.serializer()),
            deduplicatedBudgets
        )
        return JsonObject(newRootMap)
    }
}
