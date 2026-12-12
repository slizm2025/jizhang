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
        userPreferences: UserPreferences? = null,
        onInvalidSetting: ((String) -> Unit)? = null
    ): BackupDto = BackupRestore.withExclusiveAccess {
        val settings = userPreferences?.backupSettings(onInvalidSetting)
        database.withTransaction {
            val ledgers = database.ledgerDao().getAllLedgers().first()
            val categories = database.categoryDao().getAllCategories().first()
            val tags = database.tagDao().getAllTags().first()
            val records = database.recordDao().getAllRecords().first()
            val posted = records.mapNotNull { record ->
                record.recurringOccurrence
                    ?.takeIf { record.type != RecordType.EXCLUDE }
                    ?.let { PostedPayment(it, record.amountCents, record.type) }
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
                userProfile = settings?.profile,
                recurringBills = settings?.bills?.map { it.withPostedTotals(posted[it.id to it.type]) },
                durableItems = settings?.items,
                accountModeEnabled = settings?.accountMode,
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
    ): Result<Unit> = BackupRestore.withExclusiveAccess {
        try {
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
        val normalized = normalizeBudgetsIfLegacy(json.parseToJsonElement(jsonStr.removePrefix("\uFEFF")))
        decodeAndValidate(normalized)
    }

    internal const val MAX_STREAM_BACKUP_BYTES = 100L * 1024 * 1024

    @OptIn(ExperimentalSerializationApi::class)
    internal suspend fun parseBackupStream(inputStream: InputStream): BackupDto = withContext(Dispatchers.IO) {
        val bounded = BoundedInputStream(inputStream, MAX_STREAM_BACKUP_BYTES)
        val pushback = java.io.PushbackInputStream(bounded, 3)
        val bom = ByteArray(3)
        var n = 0
        while (n < bom.size) {
            val byte = pushback.read()
            if (byte < 0) break
            bom[n++] = byte.toByte()
        }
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

    internal fun validateBackupIntegrity(dto: BackupDto) {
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
        require(dto.ledgers.isNotEmpty()) { "备份文件缺少有效账本，无法恢复" }

        val ledgerIds = HashSet<Long>(dto.ledgers.size)
        for (ledger in dto.ledgers) {
            require(ledger.id in 1 until Long.MAX_VALUE) { "备份文件包含无效的账本 ID" }
            require(ledgerIds.add(ledger.id)) { "备份中有重复账本 ID：#${ledger.id}" }
        }

        val categoryMap = HashMap<Long, com.example.jizhang.data.db.entity.CategoryEntity>(dto.categories.size)
        for (category in dto.categories) {
            require(category.id in 1 until Long.MAX_VALUE) { "备份文件包含无效的分类 ID" }
            require(category.type in RecordType.EXPENSE..RecordType.EXCLUDE) { "分类 #${category.id} 的收支类型无效" }
            require(categoryMap.put(category.id, category) == null) { "备份中有重复分类 ID：#${category.id}" }
        }
        for (category in dto.categories) {
            val parentId = category.parentId ?: continue
            require(parentId != category.id) { "备份文件数据异常：分类 #${category.id} 不能以自身为父分类" }
            val parent = requireNotNull(categoryMap[parentId]) {
                "备份文件数据不完整：分类 #${category.id} 引用了不存在的父分类 #$parentId"
            }
            require(parent.parentId == null) { "备份文件数据异常：分类 #${category.id} 层级超过二级限制" }
            require(parent.type == category.type) { "备份文件数据异常：分类 #${category.id} 与父分类类型不一致" }
        }

        val tagIds = HashSet<Long>(dto.tags.size)
        for (tag in dto.tags) {
            require(tag.id in 1 until Long.MAX_VALUE) { "备份文件包含无效的标签 ID" }
            require(tagIds.add(tag.id)) { "备份中有重复标签 ID：#${tag.id}" }
        }

        val accountIds = HashSet<Long>(accounts.size)
        for (account in accounts) {
            require(account.id in 1 until Long.MAX_VALUE) { "备份文件包含无效的账户 ID" }
            require(accountIds.add(account.id)) { "备份中有重复账户 ID：#${account.id}" }
        }

        val budgetIds = HashSet<Long>(dto.budgets.size)
        val durableIds = HashSet<String>()
        for (item in dto.durableItems.orEmpty()) {
            require(item.id.isNotBlank() && durableIds.add(item.id)) { "耐用品 ID 无效或重复" }
            require(item.purchasePriceCents >= 0 && item.extraCostCents >= 0 && item.resalePriceCents >= 0 &&
                item.purchasePriceCents <= Long.MAX_VALUE - item.extraCostCents && item.useCount >= 1) { "耐用品金额或使用次数无效" }
            listOfNotNull(item.purchaseEpochDay, item.warrantyEndEpochDay, item.retiredEpochDay).forEach { java.time.LocalDate.ofEpochDay(it) }
        }
        dto.userProfile?.let { p ->
            require(p.allowanceDayOfMonth in 1..31 && p.salaryDayOfMonth in 1..31) { "档案发放日期无效" }
            require(listOf(p.grossSalaryCents,p.monthlyAllowanceCents,p.socialSecurityBaseCents,p.medicalExtraCents,
                p.specialAdditionalDeductionCents,p.otherDeductionCents).all { it >= 0 }) { "档案金额不能为负数" }
            require(listOf(p.pensionRatePercent,p.medicalRatePercent,p.unemploymentRatePercent,p.housingFundRatePercent).all { it in 0.0..100.0 }) { "档案缴费比例无效" }
        }
        val budgetKeys = HashSet<Triple<Long, Long, Int>>(dto.budgets.size)
        for (budget in dto.budgets) {
            require(budget.id in 1 until Long.MAX_VALUE) { "备份文件包含无效的预算 ID" }
            require(budgetIds.add(budget.id)) { "备份中有重复预算 ID：#${budget.id}" }
            require(budget.amountCents > 0L) { "预算 #${budget.id} 的金额必须大于零" }
            val ymYear = budget.yearMonth / 100
            val ymMonth = budget.yearMonth % 100
            require(ymYear in 1900..9999 && ymMonth in 1..12) { "预算 #${budget.id} 的月份无效：${budget.yearMonth}" }
            require(budget.ledgerId == 0L || budget.ledgerId in ledgerIds) {
                "备份文件数据不完整：预算 #${budget.id} 引用了不存在的账本 #${budget.ledgerId}"
            }
            require(budget.categoryId == 0L || budget.categoryId in categoryMap) {
                "备份文件数据不完整：预算 #${budget.id} 引用了不存在的分类 #${budget.categoryId}"
            }
            require(budgetKeys.add(Triple(budget.ledgerId, budget.categoryId, budget.yearMonth))) {
                "备份中有重复的预算键：账本#${budget.ledgerId}/分类#${budget.categoryId}/月份${budget.yearMonth}"
            }
        }

        val recordIds = HashSet<Long>(dto.records.size)
        val occurrences = HashSet<String>()
        for (record in dto.records) {
            require(record.id in 1 until Long.MAX_VALUE) { "备份文件包含无效的流水 ID" }
            require(recordIds.add(record.id)) { "备份中有重复流水 ID：#${record.id}" }
            require(record.recurringOccurrence == null || occurrences.add(record.recurringOccurrence)) {
                "流水 #${record.id} 的周期入账标识重复"
            }
            require(record.amountCents > 0L) { "流水 #${record.id} 的金额必须大于零" }
            require(record.type in RecordType.EXPENSE..RecordType.EXCLUDE) { "流水 #${record.id} 的收支类型无效" }
            require(record.ledgerId in ledgerIds) {
                "备份文件数据不完整：流水 #${record.id} 引用了不存在的账本 #${record.ledgerId}"
            }
            val category = requireNotNull(categoryMap[record.categoryId]) {
                "备份文件数据不完整：流水 #${record.id} 引用了不存在的分类 #${record.categoryId}"
            }
            if (record.type == RecordType.EXPENSE || record.type == RecordType.INCOME) {
                require(category.type == record.type) {
                    "备份文件数据异常：流水 #${record.id} 的收支类型与分类 #${record.categoryId} 不匹配"
                }
            }
            if (record.accountId != null) {
                require(record.accountId in accountIds) {
                    "备份文件数据不完整：流水 #${record.id} 引用了不存在的账户 #${record.accountId}"
                }
            }
        }

        for (rt in dto.recordTags) {
            require(rt.recordId in recordIds) {
                "备份文件数据不完整：标签关联引用了不存在的流水 #${rt.recordId}"
            }
            require(rt.tagId in tagIds) {
                "备份文件数据不完整：标签关联引用了不存在的标签 #${rt.tagId}"
            }
        }

        val transferIds = HashSet<Long>(transfers.size)
        for (transfer in transfers) {
            require(transfer.id in 1 until Long.MAX_VALUE) { "备份文件包含无效的转账 ID" }
            require(transferIds.add(transfer.id)) { "备份中有重复转账 ID：#${transfer.id}" }
            require(transfer.fromAccountId in accountIds && transfer.toAccountId in accountIds) {
                "备份文件数据不完整：转账 #${transfer.id} 引用了不存在的账户"
            }
            require(transfer.fromAccountId != transfer.toAccountId) {
                "备份文件数据异常：转账 #${transfer.id} 的转出与转入账户相同"
            }
            require(transfer.amountCents > 0L && transfer.feeCents >= 0L) {
                "备份文件数据异常：转账 #${transfer.id} 的金额或手续费无效"
            }
            try {
                Math.addExact(transfer.amountCents, transfer.feeCents)
            } catch (_: ArithmeticException) {
                throw IllegalArgumentException("备份文件数据异常：转账 #${transfer.id} 金额与手续费之和溢出")
            }
        }

        val adjustmentIds = HashSet<Long>(adjustments.size)
        for (adj in adjustments) {
            require(adj.id in 1 until Long.MAX_VALUE) { "备份文件包含无效的校准 ID" }
            require(adjustmentIds.add(adj.id)) { "备份中有重复校准 ID：#${adj.id}" }
            require(adj.accountId in accountIds) {
                "备份文件数据不完整：余额校准 #${adj.id} 引用了不存在的账户 #${adj.accountId}"
            }
            require(adj.deltaCents != 0L) {
                "备份文件数据异常：余额校准 #${adj.id} 差额不能为 0"
            }
        }

        val billIds = HashSet<String>()
        for (bill in dto.recurringBills.orEmpty()) {
            require(bill.id.isNotBlank() && billIds.add(bill.id)) { "备份中有无效或重复的周期账单 ID" }
            require(bill.amountCents > 0L) { "周期账单「${bill.title}」金额必须大于零" }
            require(bill.interval >= 1) { "周期账单「${bill.title}」间隔步长无效" }
            java.time.LocalDate.ofEpochDay(bill.nextDueEpochDay)
            bill.lastTriggeredEpochDay?.let { java.time.LocalDate.ofEpochDay(it) }
            require(bill.unlinkedHistory.let { it == null || (it.count >= 0 && it.cents >= 0) }) { "周期账单历史累计无效" }
            require(bill.anchorDayOfMonth in 1..31) { "周期账单「${bill.title}」基准日无效" }
            require(bill.type in RecordType.EXPENSE..RecordType.INCOME) { "周期账单「${bill.title}」收支类型无效" }
            require(bill.ledgerId in ledgerIds) { "周期账单「${bill.title}」引用了不存在的账本 #${bill.ledgerId}" }
            val billCategory = requireNotNull(categoryMap[bill.categoryId]) {
                "周期账单「${bill.title}」引用了不存在的分类 #${bill.categoryId}"
            }
            require(billCategory.type == bill.type) {
                "周期账单「${bill.title}」的收支类型与分类 #${bill.categoryId} 不匹配"
            }
            require(bill.recordedCount >= 0 && bill.recordedTotalCents >= 0L) {
                "周期账单「${bill.title}」的累计入账统计异常"
            }
            if (bill.accountId != null && accountIds.isNotEmpty()) {
                require(bill.accountId in accountIds) { "周期账单「${bill.title}」引用了不存在的账户 #${bill.accountId}" }
            }
        }
    }

    internal suspend fun restoreBackup(
        database: AppDatabase,
        dto: BackupDto,
        userPreferences: UserPreferences? = null
    ) {
        var activeLedgerIds: Set<Long> = emptySet()
        var activeAccountIds: Set<Long> = emptySet()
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
            database.openHelper.writableDatabase.execSQL(
                "DELETE FROM sqlite_sequence WHERE name IN ('ledgers','categories','tags','accounts','records','budgets','account_transfers','account_adjustments')"
            )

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

            activeLedgerIds = ledgerDao.getAllActiveLedgers().first().mapTo(HashSet()) { it.id }
            activeAccountIds = accountDao.getActiveAccounts().first().mapTo(HashSet()) { it.id }
        }
        userPreferences?.restoreSettings(
            profile = dto.userProfile,
            bills = dto.recurringBills,
            items = dto.durableItems,
            accountModeEnabled = dto.accountModeEnabled,
            validLedgerIds = activeLedgerIds,
            validAccountIds = activeAccountIds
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
