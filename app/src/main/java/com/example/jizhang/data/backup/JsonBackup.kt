package com.example.jizhang.data.backup

import androidx.room.withTransaction
import com.example.jizhang.BuildConfig
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.BudgetEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.recurring.PostedPayment
import com.example.jizhang.data.recurring.totalsByBill
import com.example.jizhang.data.recurring.withPostedTotals
import com.example.jizhang.data.preset.PresetAccounts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.jsonObject
import java.io.InputStream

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
        val accountModeEnabled = userPreferences?.accountModeEnabled?.first()
        return database.withTransaction {
            val ledgers = database.ledgerDao().getAllLedgers().first()
            val categories = database.categoryDao().getAllCategories().first()
            val tags = database.tagDao().getAllTags().first()
            val records = database.recordDao().getAllRecords().first()
            val posted = records.mapNotNull { record ->
                record.recurringOccurrence?.takeIf { record.type != RecordType.EXCLUDE }?.let { PostedPayment(it, record.amountCents) }
            }.totalsByBill()
            val recordTags = database.recordTagDao().getAllRecordTags()
            val budgets = database.budgetDao().getAllBudgets().first()
            val accounts = database.accountDao().getAllAccounts().first()
            val transfers = database.accountTransferDao().getAllTransfers().first()
            val adjustments = database.accountAdjustmentDao().getAllAdjustments().first()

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
                recurringBills = recurring?.map { it.withPostedTotals(posted[it.id]) },
                durableItems = durables,
                accountModeEnabled = accountModeEnabled,
                accounts = accounts,
                accountTransfers = transfers,
                accountAdjustments = adjustments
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
        decodeAndValidate(normalized)
    }

    internal const val MAX_STREAM_BACKUP_BYTES = 100L * 1024 * 1024

    @OptIn(ExperimentalSerializationApi::class)
    internal suspend fun parseBackupStream(inputStream: InputStream): BackupDto = withContext(Dispatchers.IO) {
        val bounded = BoundedInputStream(inputStream, MAX_STREAM_BACKUP_BYTES)
        val pushback = java.io.PushbackInputStream(bounded, 3)
        val bom = ByteArray(3)
        val n = pushback.read(bom)
        if (n > 0) {
            val isBom = n == 3 &&
                (bom[0].toInt() and 0xFF) == 0xEF &&
                (bom[1].toInt() and 0xFF) == 0xBB &&
                (bom[2].toInt() and 0xFF) == 0xBF
            if (!isBom) {
                pushback.unread(bom, 0, n)
            }
        }
        val element = json.decodeFromStream<JsonElement>(pushback)
        withContext(Dispatchers.Default) {
            val normalized = normalizeBudgetsIfLegacy(element)
            decodeAndValidate(normalized)
        }
    }

    private class BoundedInputStream(
        private val delegate: InputStream,
        private val maxBytes: Long
    ) : InputStream() {
        private var readTotal = 0L

        private fun checkLimit(added: Int) {
            if (added <= 0) return
            readTotal += added
            if (readTotal > maxBytes) {
                throw IllegalArgumentException("备份文件过大（超过 ${maxBytes / (1024 * 1024)} MB 上限）")
            }
        }

        override fun read(): Int {
            val b = delegate.read()
            if (b != -1) checkLimit(1)
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = delegate.read(b, off, len)
            if (n > 0) checkLimit(n)
            return n
        }

        override fun close() = delegate.close()
    }

    private fun decodeAndValidate(normalized: JsonElement): BackupDto {
        val dto = json.decodeFromJsonElement<BackupDto>(normalized)
        require(dto.schemaVersion == 1) {
            "不支持的备份版本: ${dto.schemaVersion}，当前支持版本为 1"
        }
        validateBackupIntegrity(dto)
        return dto
    }

    private fun validateBackupIntegrity(dto: BackupDto) {
        val accounts = dto.accounts.orEmpty()
        val transfers = dto.accountTransfers.orEmpty()
        val adjustments = dto.accountAdjustments.orEmpty()
        val completelyEmpty = dto.ledgers.isEmpty() &&
            dto.categories.isEmpty() &&
            dto.tags.isEmpty() &&
            dto.records.isEmpty() &&
            dto.budgets.isEmpty() &&
            dto.recurringBills.isNullOrEmpty() &&
            dto.durableItems.isNullOrEmpty() &&
            accounts.isEmpty() &&
            transfers.isEmpty() &&
            adjustments.isEmpty()
        require(!completelyEmpty) { "备份文件为空，无法恢复" }
        require(dto.ledgers.all { it.id > 0L }) { "备份文件包含无效的账本 ID" }
        require(dto.categories.all { it.id > 0L }) { "备份文件包含无效的分类 ID" }
        require(dto.tags.all { it.id > 0L }) { "备份文件包含无效的标签 ID" }
        require(dto.records.all { it.id > 0L }) { "备份文件包含无效的流水 ID" }
        require(accounts.all { it.id > 0L }) { "备份文件包含无效的账户 ID" }
        require(transfers.all { it.id > 0L }) { "备份文件包含无效的转账 ID" }
        require(adjustments.all { it.id > 0L }) { "备份文件包含无效的校准 ID" }

        val ledgerIds = dto.ledgers.mapTo(HashSet(dto.ledgers.size)) { it.id }
        val categoryIds = dto.categories.mapTo(HashSet(dto.categories.size)) { it.id }
        val accountIds = accounts.mapTo(HashSet(accounts.size)) { it.id }
        val recordIds = HashSet<Long>()
        val occurrences = HashSet<String>()
        for (record in dto.records) {
            require(recordIds.add(record.id)) { "备份中有重复流水 ID：#${record.id}" }
            require(record.recurringOccurrence == null || occurrences.add(record.recurringOccurrence)) {
                "流水 #${record.id} 的周期入账标识重复"
            }
            require(record.amountCents > 0L) { "流水 #${record.id} 的金额必须大于零" }
            require(record.type in RecordType.EXPENSE..RecordType.EXCLUDE) { "流水 #${record.id} 的收支类型无效" }
            require(record.ledgerId in ledgerIds) {
                "备份文件数据不完整：流水 #${record.id} 引用了不存在的账本 #${record.ledgerId}"
            }
            require(record.categoryId in categoryIds) {
                "备份文件数据不完整：流水 #${record.id} 引用了不存在的分类 #${record.categoryId}"
            }
            if (record.accountId != null) {
                require(record.accountId in accountIds) {
                    "备份文件数据不完整：流水 #${record.id} 引用了不存在的账户 #${record.accountId}"
                }
            }
        }
        for (transfer in transfers) {
            require(transfer.fromAccountId in accountIds && transfer.toAccountId in accountIds) {
                "备份文件数据不完整：转账 #${transfer.id} 引用了不存在的账户"
            }
            require(transfer.fromAccountId != transfer.toAccountId) {
                "备份文件数据异常：转账 #${transfer.id} 的转出与转入账户相同"
            }
            require(transfer.amountCents > 0L && transfer.feeCents >= 0L) {
                "备份文件数据异常：转账 #${transfer.id} 的金额或手续费无效"
            }
        }
        for (adj in adjustments) {
            require(adj.accountId in accountIds) {
                "备份文件数据不完整：余额校准 #${adj.id} 引用了不存在的账户 #${adj.accountId}"
            }
            require(adj.deltaCents != 0L) {
                "备份文件数据异常：余额校准 #${adj.id} 差额不能为 0"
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
            val adjustmentDao = database.accountAdjustmentDao()
            val transferDao = database.accountTransferDao()
            val accountDao = database.accountDao()

            recordTagDao.deleteAll()
            recordDao.deleteAll()
            budgetDao.deleteAll()
            tagDao.deleteAll()
            categoryDao.deleteAll()
            ledgerDao.deleteAll()
            adjustmentDao.deleteAll()
            transferDao.deleteAll()
            accountDao.deleteAll()

            ledgerDao.insertAll(dto.ledgers)
            categoryDao.insertAll(dto.categories)
            tagDao.insertAll(dto.tags)
            val accountsToRestore = dto.accounts?.takeIf { it.isNotEmpty() }
                ?: PresetAccounts.getDefaultAccounts()
            accountDao.insertAll(accountsToRestore)
            budgetDao.insertAll(dto.budgets)
            recordDao.insertAll(dto.records)
            recordTagDao.insertAll(dto.recordTags)
            dto.accountTransfers?.takeIf { it.isNotEmpty() }?.let { transferDao.insertAll(it) }
            dto.accountAdjustments?.takeIf { it.isNotEmpty() }?.let { adjustmentDao.insertAll(it) }
        }
        userPreferences?.restoreSettings(
            dto.userProfile,
            dto.recurringBills,
            dto.durableItems,
            dto.accountModeEnabled
        )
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
