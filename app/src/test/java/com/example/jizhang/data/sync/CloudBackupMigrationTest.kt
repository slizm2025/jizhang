package com.example.jizhang.data.sync

import androidx.room.Room
import androidx.datastore.preferences.core.edit
import com.example.jizhang.data.backup.BackupDto
import com.example.jizhang.data.backup.JsonBackup
import com.example.jizhang.data.backup.hasUserData
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.datastore.dataStore
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.AccountEntity
import com.example.jizhang.data.db.entity.AccountTransferEntity
import com.example.jizhang.data.db.entity.BudgetEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.durable.DurableItem
import com.example.jizhang.data.durable.DurableItemController
import com.example.jizhang.data.sync.WebDavSyncController.Companion.ENCRYPTED_DATA_FILE_NAME
import com.example.jizhang.data.sync.WebDavSyncController.Companion.META_FILE_NAME
import com.example.jizhang.data.sync.WebDavSyncController.Companion.PLAIN_DATA_FILE_NAME
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class CloudBackupMigrationTest {
    private val files = mutableMapOf<String, ByteArray>()
    private var failDelete = false
    private var failMetaPut = false
    private var corruptRead = false
    private var beforeDataRead: suspend () -> Unit = {}
    private var beforeMetaPut: suspend () -> Unit = {}
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var controller: WebDavSyncController
    private lateinit var prefs: UserPreferences
    private lateinit var db: AppDatabase
    private val config = WebDavConfig(serverUrl = "https://test.invalid", username = "user", password = "test")
    private val encrypted = config.copy(encryptEnabled = true, encryptPassphrase = "test-passphrase")
    private val item = DurableItem(name = "耳机", purchasePriceCents = 5000, purchaseEpochDay = 1)
    private val transport = object : WebDavTransport {
        override suspend fun testConnection(config: WebDavConfig) = Result.success("ok")
        override suspend fun ensureDirectory(config: WebDavConfig) = Result.success(Unit)
        override suspend fun getFile(config: WebDavConfig, fileName: String): Result<ByteArray?> {
            if (fileName.endsWith(".json.gz")) beforeDataRead()
            return Result.success(if (corruptRead && fileName.endsWith(".enc")) byteArrayOf(0) else files[fileName])
        }
        override suspend fun putFile(config: WebDavConfig, fileName: String, content: ByteArray, contentType: String) = runCatching {
            if (fileName == META_FILE_NAME) {
                beforeMetaPut()
                check(!failMetaPut) { "模拟 sync_meta.json 写入中断" }
            }
            files[fileName] = content
        }
        override suspend fun deleteFile(config: WebDavConfig, fileName: String) = runCatching {
            check(!failDelete)
            files.remove(fileName)
            Unit
        }
    }

    @Before fun setUp() = runBlocking {
        LocalSecretCipher.testKeyOverride = javax.crypto.KeyGenerator.getInstance("AES").generateKey()
        val context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        AppDatabase.seedDatabase(db)
        context.dataStore.edit { it.clear() }
        prefs = UserPreferences(context)
        prefs.saveWebDavConfig(config)
        prefs.saveWebDavSyncState(WebDavSyncState())
        controller = WebDavSyncController(context, db, prefs, transport = transport, scope = scope)
    }

    @After fun close() {
        LocalSecretCipher.testKeyOverride = null
        scope.cancel()
        db.close()
    }

    private fun remoteMeta() = Json.decodeFromString<RemoteSyncMeta>(files.getValue(META_FILE_NAME).decodeToString())

    @Test fun remotePassphraseChangeRequiresDecryptionBeforeAdvancingCursor() = runBlocking {
        prefs.saveWebDavConfig(encrypted)
        controller.performSync().getOrThrow()
        val oldState = prefs.webDavSyncState.first()
        val rotated = encrypted.copy(encryptPassphrase = "new-passphrase")
        controller.saveConfig(rotated)
        controller.performSync().getOrThrow()
        val newRevision = remoteMeta().revision
        assertTrue(newRevision > oldState.lastSyncedRevision)

        // Another device has the same ledger, but still has its previous cursor and passphrase.
        prefs.saveWebDavConfig(encrypted)
        prefs.saveWebDavSyncState(oldState)
        assertTrue(controller.performSync().isFailure)
        assertEquals(oldState.lastSyncedRevision, prefs.webDavSyncState.first().lastSyncedRevision)
        controller.saveConfig(rotated.copy(encryptPassphrase = "mistyped"))
        assertTrue(controller.performSync().isFailure)
        assertEquals(newRevision, remoteMeta().revision)
        assertEquals(oldState.lastSyncedRevision, prefs.webDavSyncState.first().lastSyncedRevision)
        controller.saveConfig(rotated)
        controller.performSync().getOrThrow()
        assertEquals(newRevision, prefs.webDavSyncState.first().lastSyncedRevision)
        assertEquals(newRevision, remoteMeta().revision)
    }

    @Test fun restoreSkipsCorruptLocalSettingsButNormalBackupDoesNot() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        prefs.saveDurableItems(listOf(item))
        val backup = JsonBackup.createBackupJson(db, prefs)
        context.dataStore.edit { it[UserPreferences.KEY_DURABLE_ITEMS_JSON] = "{corrupt" }
        assertTrue(runCatching { JsonBackup.createBackupJson(db, prefs) }.isFailure)
        val outcome = com.example.jizhang.data.backup.BackupRestore.fromJson(context, db, backup, prefs).getOrThrow()
        assertTrue(outcome.cleanupWarning.orEmpty().contains("耐用品"))
        assertEquals(listOf(item), prefs.durableItems.first())
    }

    @Test fun lostMetaPutAcknowledgementKeepsReferencedPayload() = runBlocking {
        val uncertain = object : WebDavTransport by transport {
            override suspend fun putFileConditional(config: WebDavConfig, fileName: String, content: ByteArray,
                contentType: String, expectedEtag: String?, createOnly: Boolean): Result<Unit> {
                files[fileName] = content
                return Result.failure(java.io.IOException("ack lost"))
            }
        }
        val sync = WebDavSyncController(RuntimeEnvironment.getApplication(), db, prefs, transport = uncertain, scope = scope)
        assertTrue(sync.performSync().isFailure)
        assertTrue(files.containsKey(remoteMeta().resolvedDataFileName()))
        assertEquals(0L, prefs.webDavSyncState.first().lastSyncedRevision)
    }

    @Test fun newExpenseDuringDownloadPreservesLocalDataAndSyncCursor() = runBlocking {
        controller.performSync().getOrThrow()
        val cursor = prefs.webDavSyncState.first()
        val expense = com.example.jizhang.data.db.entity.RecordEntity(
            id = 1, ledgerId = 1, categoryId = 2, amountCents = 3000, type = 0,
            occurredAt = 1, createdAt = 1, updatedAt = 1
        )
        val remote = JsonBackup.createBackupDto(db, prefs).copy(records = listOf(expense.copy(amountCents = 5000)))
        val meta = remoteMeta().copy(revision = cursor.lastSyncedRevision + 1, contentSha256 = SyncCrypto.canonicalBackupHash(remote), recordCount = 1, dataFileName = PLAIN_DATA_FILE_NAME)
        files[META_FILE_NAME] = Json.encodeToString(RemoteSyncMeta.serializer(), meta).encodeToByteArray()
        files[PLAIN_DATA_FILE_NAME] = SyncCrypto.gzipCompress(JsonBackup.encodeDto(remote))
        beforeDataRead = { db.recordDao().insert(expense) }
        controller.performSync().getOrThrow()
        assertTrue(controller.uiState.value.showConflictDialog)
        assertEquals(cursor, prefs.webDavSyncState.first())
        assertEquals(expense, db.recordDao().getAllRecords().first().single())
        beforeDataRead = {}
        controller.performSync(ForceSyncDirection.DOWNLOAD).getOrThrow()
        assertEquals(5000L, db.recordDao().getAllRecords().first().single().amountCents)
    }

    @Test fun downloadsLegacyCloudBackupWithOriginalDigest() = runBlocking {
        // Canonical wire format as generated before the two recurring record fields existed.
        val canonical = """{"schemaVersion":1,"exportedAt":0,"appVersion":"","ledgers":[{"id":1,"name":"旧账本","icon":"A","colorArgb":-1,"archived":false,"sortOrder":0,"createdAt":1}],"categories":[{"id":2,"parentId":null,"name":"旧分类","icon":"B","colorArgb":-1,"type":0,"sortOrder":0,"hidden":false,"isPreset":false}],"tags":[],"records":[{"id":3,"ledgerId":1,"categoryId":2,"amountCents":98765,"type":0,"occurredAt":4,"note":"旧流水","imagePath":null,"createdAt":5,"updatedAt":6}],"recordTags":[],"budgets":[],"userProfile":null,"recurringBills":null,"durableItems":null}"""
        val legacy = canonical.replace("\"exportedAt\":0,\"appVersion\":\"\"", "\"exportedAt\":17,\"appVersion\":\"1.6.1\"")
        val digest = SyncCrypto.sha256Hex(canonical.encodeToByteArray())
        files[META_FILE_NAME] = Json.encodeToString(RemoteSyncMeta.serializer(), RemoteSyncMeta(
            revision = 1, updatedAt = 17, deviceName = "old phone", contentSha256 = digest, recordCount = 1
        )).encodeToByteArray()
        files[PLAIN_DATA_FILE_NAME] = SyncCrypto.gzipCompress(legacy)
        controller.performSync().getOrThrow()
        val restored = db.recordDao().getAllRecords().first().single()
        assertEquals(98765L, restored.amountCents)
        assertEquals("旧流水", restored.note)
        assertNull(restored.recurringOccurrence)
        assertNull(restored.recurringAuto)
    }

    @Test fun downloadsLegacyCloudBackupWithAccountAndTransferExportOrder() = runBlocking {
        val active = AccountEntity(id = 2, name = "现金", icon = "", colorArgb = -1, createdAt = 1)
        val archived = active.copy(id = 1, name = "银行卡", archived = true)
        val first = AccountTransferEntity(
            id = 1, fromAccountId = 1, toAccountId = 2, amountCents = 100, feeCents = 0,
            occurredAt = 2, createdAt = 2, updatedAt = 2
        )
        val second = first.copy(id = 2, amountCents = 250, occurredAt = 3, createdAt = 3, updatedAt = 3)
        val backup = BackupDto(
            exportedAt = 12, appVersion = "1.7.0",
            ledgers = listOf(LedgerEntity(id = 1, name = "日常", icon = "", colorArgb = -1, createdAt = 1)),
            categories = emptyList(), tags = emptyList(), records = emptyList(),
            recordTags = emptyList(), budgets = emptyList(),
            accounts = listOf(active, archived), accountTransfers = listOf(second, first)
        )
        // Old clients hashed account-related lists in the order they exported them.
        val legacyJson = Json.parseToJsonElement(JsonBackup.encodeDto(backup.copy(exportedAt = 0, appVersion = "")))
            .toString()
        val meta = RemoteSyncMeta(
            revision = 1, updatedAt = 12, contentSha256 = SyncCrypto.sha256Hex(legacyJson.encodeToByteArray())
        )
        files[META_FILE_NAME] = Json.encodeToString(RemoteSyncMeta.serializer(), meta).encodeToByteArray()
        files[PLAIN_DATA_FILE_NAME] = SyncCrypto.gzipCompress(JsonBackup.encodeDto(backup))

        controller.performSync().getOrThrow()

        assertEquals(listOf(active, archived), db.accountDao().getAllAccounts().first())
        assertEquals(listOf(second, first), db.accountTransferDao().getAllTransfers().first())
    }

    @Test fun migrationRetainsPlainBackupOnVerificationFailureAndRetriesCleanup() = runBlocking {
        controller.performSync().getOrThrow()
        val original = remoteMeta()
        val originalPlainFile = original.resolvedDataFileName()
        prefs.saveWebDavConfig(encrypted)
        corruptRead = true
        assertTrue(controller.performSync().isFailure)
        assertEquals(original, remoteMeta())
        assertTrue(originalPlainFile in files)
        corruptRead = false
        failDelete = true
        assertTrue(controller.performSync().isFailure)
        val published = remoteMeta()
        assertTrue(published.encrypted)
        assertEquals(original.contentSha256, published.contentSha256)
        failDelete = false
        controller.performSync().getOrThrow()
        assertFalse(originalPlainFile in files)
        assertEquals(published, remoteMeta())
        assertEquals(true, prefs.webDavSyncState.first().remoteEncrypted)
    }

    @Test fun firstDownloadRestoresRemoteContentsAndMigratesToEncryption() = runBlocking {
        prefs.saveDurableItems(listOf(item))
        controller.performSync().getOrThrow()
        val plainFile = remoteMeta().resolvedDataFileName()
        val hash = remoteMeta().contentSha256
        prefs.saveDurableItems(emptyList())
        prefs.saveWebDavSyncState(WebDavSyncState())
        prefs.saveWebDavConfig(encrypted)
        controller.performSync().getOrThrow()
        assertEquals(listOf(item), prefs.durableItems.first())
        assertTrue(remoteMeta().encrypted)
        assertEquals(hash, remoteMeta().contentSha256)
        assertFalse(plainFile in files)
    }

    @Test fun firstSyncProtectsCustomizedDeviceWithNoTransactions() = runBlocking {
        val seed = JsonBackup.createBackupDto(db, prefs)
        assertFalse(seed.hasUserData())
        assertTrue(seed.copy(ledgers = seed.ledgers.drop(1)).hasUserData())
        assertTrue(seed.copy(categories = seed.categories.map { it.copy(sortOrder = 99) }).hasUserData())
        assertTrue(seed.copy(budgets = listOf(BudgetEntity(yearMonth = 202612, amountCents = 1000))).hasUserData())
        controller.performSync().getOrThrow()
        prefs.saveWebDavSyncState(WebDavSyncState())
        prefs.saveDurableItems(listOf(item))
        controller.performSync().getOrThrow()
        assertTrue(controller.uiState.value.showConflictDialog)
        assertEquals(listOf(item), prefs.durableItems.first())
    }

    @Test fun rapidUseCountUpdatesPersistInBackup() = runBlocking {
        val items = DurableItemController(prefs)
        items.upsertItem(item)
        coroutineScope { repeat(20) { launch(Dispatchers.Default) { items.incrementUseCount(item.id) } } }
        assertEquals(21, JsonBackup.createBackupDto(db, prefs).durableItems!!.single().useCount)
    }

    @Test fun localEditAfterFailedPlainCleanupDoesNotTriggerFalseConflict() = runBlocking {
        controller.performSync().getOrThrow()
        val originalPlainFile = remoteMeta().resolvedDataFileName()
        prefs.saveWebDavConfig(encrypted)
        failDelete = true
        assertTrue(controller.performSync().isFailure)
        assertTrue(originalPlainFile in files)
        assertEquals(false, prefs.webDavSyncState.first().remoteEncrypted)

        // 用户在明文清理重试前新增数据，下次同步不应误判双端冲突，且应完成明文清理
        prefs.saveDurableItems(listOf(item))
        failDelete = false
        controller.performSync().getOrThrow()
        assertFalse(controller.uiState.value.showConflictDialog)
        assertFalse(originalPlainFile in files)
        assertEquals(true, prefs.webDavSyncState.first().remoteEncrypted)
    }

    @Test fun updateDurableItemsRecoversFromBlankOrCorruptJson() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        context.dataStore.edit { it[UserPreferences.KEY_DURABLE_ITEMS_JSON] = "   " }
        prefs.updateDurableItems { it.add(item) }
        assertEquals(listOf(item), prefs.durableItems.first())

        context.dataStore.edit { it[UserPreferences.KEY_DURABLE_ITEMS_JSON] = "{corrupt" }
        prefs.updateDurableItems { it.add(item) }
        assertEquals(listOf(item), prefs.durableItems.first())
    }

    @Test fun restoringLegacyBackupResetsStaleRecurringBillsAndDurableItems() = runBlocking {
        prefs.saveDurableItems(listOf(item))
        prefs.saveRecurringBills(
            listOf(
                com.example.jizhang.data.recurring.RecurringBill(
                    id = "stale-bill",
                    title = "旧订阅",
                    ledgerId = 999L,
                    categoryId = 999L,
                    amountCents = 1900L,
                    type = 0,
                    nextDueEpochDay = 100L,
                    anchorDayOfMonth = 1
                )
            )
        )
        val canonical = """{"schemaVersion":1,"exportedAt":0,"appVersion":"","ledgers":[{"id":1,"name":"旧账本","icon":"A","colorArgb":-1,"archived":false,"sortOrder":0,"createdAt":1}],"categories":[{"id":2,"parentId":null,"name":"旧分类","icon":"B","colorArgb":-1,"type":0,"sortOrder":0,"hidden":false,"isPreset":false}],"tags":[],"records":[],"recordTags":[],"budgets":[],"userProfile":null,"recurringBills":null,"durableItems":null}"""
        com.example.jizhang.data.backup.BackupRestore.fromJson(
            RuntimeEnvironment.getApplication(),
            db,
            canonical,
            prefs
        ).getOrThrow()

        assertTrue(prefs.durableItems.first().isEmpty())
        assertTrue(prefs.recurringBills.first().isEmpty())
    }

    @Test fun localSecretCipherEncryptsCredentialsAtRestAndReadsLegacyPlaintext() = runBlocking {
        val keyGen = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }
        LocalSecretCipher.testKeyOverride = keyGen.generateKey()
        try {
            val context = RuntimeEnvironment.getApplication()
            prefs.saveWebDavConfig(encrypted)
            val rawStored = context.dataStore.data.first()[UserPreferences.KEY_WEBDAV_CONFIG_JSON].orEmpty()
            assertFalse("Password must not be stored in plaintext", rawStored.contains("\"test\""))
            assertFalse("Passphrase must not be stored in plaintext", rawStored.contains("test-passphrase"))
            assertTrue(rawStored.contains(LocalSecretCipher.PREFIX))

            val restored = prefs.webDavConfig.first()
            assertEquals("test", restored.password)
            assertEquals("test-passphrase", restored.encryptPassphrase)

            // 兼容旧版明文存储自动读取
            val legacyPlain = """{"provider":"WEBDAV","serverUrl":"https://test.invalid","username":"u","password":"legacy-pwd","encryptEnabled":true,"encryptPassphrase":"legacy-pass"}"""
            context.dataStore.edit { it[UserPreferences.KEY_WEBDAV_CONFIG_JSON] = legacyPlain }
            val migrated = prefs.webDavConfig.first()
            assertEquals("legacy-pwd", migrated.password)
            assertEquals("legacy-pass", migrated.encryptPassphrase)
        } finally {
            LocalSecretCipher.testKeyOverride = null
        }
    }

    @Test fun debouncedNotifyDuringActiveUploadNeverCancelsInFlightSyncAndQueuesFollowUp() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val firstPutEntered = CompletableDeferred<Unit>()
        val releaseFirstPut = CompletableDeferred<Unit>()
        var metaPutCount = 0
        var dataPutCancelled = false

        val slowTransport = object : WebDavTransport {
            override suspend fun testConnection(config: WebDavConfig) = Result.success("ok")
            override suspend fun ensureDirectory(config: WebDavConfig) = Result.success(Unit)
            override suspend fun getFile(config: WebDavConfig, fileName: String) = Result.success(files[fileName])
            override suspend fun putFile(config: WebDavConfig, fileName: String, content: ByteArray, contentType: String): Result<Unit> {
                if (fileName.endsWith(".json.gz") && !firstPutEntered.isCompleted) {
                    firstPutEntered.complete(Unit)
                    try {
                        releaseFirstPut.await()
                    } catch (e: CancellationException) {
                        dataPutCancelled = true
                        throw e
                    }
                }
                if (fileName == META_FILE_NAME) metaPutCount++
                files[fileName] = content
                return Result.success(Unit)
            }
            override suspend fun deleteFile(config: WebDavConfig, fileName: String) = Result.success(Unit)
        }

        prefs.saveWebDavConfig(config.copy(autoSyncEnabled = true, syncWifiOnly = false))
        val fastDebounceController = WebDavSyncController(
            appContext = context,
            database = db,
            userPreferences = prefs,
            transport = slowTransport,
            scope = scope,
            debounceDelayMs = 40L
        )

        // 第 1 次改动触发自动同步，并在数据上传阶段挂起
        fastDebounceController.notifyLocalDataChanged()
        withTimeout(5000) { firstPutEntered.await() }

        // 上传中途再次写入本地数据并触发防抖通知
        prefs.saveDurableItems(listOf(item))
        fastDebounceController.notifyLocalDataChanged()
        delay(120L)

        // 放行第 1 次上传，验证未被取消且自动补跑第 2 次同步包含最新耐用品数据
        releaseFirstPut.complete(Unit)
        withTimeout(5000) {
            while (metaPutCount < 2) {
                delay(20L)
            }
        }
        assertFalse("In-flight sync must not be cancelled by subsequent debounce", dataPutCancelled)
        assertEquals(2L, remoteMeta().revision)
    }

    @Test fun backupRestoreRejectsOrphanedRecordCategoryAndEmptyBackup() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val emptyBackup = """{"schemaVersion":1,"exportedAt":0,"appVersion":"","ledgers":[],"categories":[],"tags":[],"records":[],"recordTags":[],"budgets":[]}"""
        assertTrue(com.example.jizhang.data.backup.BackupRestore.fromJson(context, db, emptyBackup, prefs).isFailure)

        val orphanRecord = """{"schemaVersion":1,"exportedAt":0,"appVersion":"","ledgers":[{"id":1,"name":"日常","icon":"A","colorArgb":-1,"archived":false,"sortOrder":0,"createdAt":1}],"categories":[],"tags":[],"records":[{"id":3,"ledgerId":1,"categoryId":999,"amountCents":100,"type":0,"occurredAt":4,"note":"orphan","imagePath":null,"createdAt":5,"updatedAt":6}],"recordTags":[],"budgets":[]}"""
        assertTrue(com.example.jizhang.data.backup.BackupRestore.fromJson(context, db, orphanRecord, prefs).isFailure)
    }

    @Test fun interruptedUploadPreservesPreviousCloudBackupAndAllowsRestore() = runBlocking {
        // 第 1 次成功同步（rev 1，包含 item）
        prefs.saveDurableItems(listOf(item))
        controller.performSync().getOrThrow()
        val rev1Meta = remoteMeta()
        val rev1DataFile = rev1Meta.resolvedDataFileName()
        assertTrue(rev1DataFile in files)

        // 修改本地数据后发起第 2 次同步，在写 sync_meta.json 时模拟中断
        prefs.saveDurableItems(listOf(item, item.copy(id = "item-2", name = "键盘")))
        failMetaPut = true
        assertTrue(controller.performSync().isFailure)
        failMetaPut = false

        // 上一份成功的云备份及其数据文件必须完好无损，且可无错下载恢复
        assertEquals(rev1Meta, remoteMeta())
        assertTrue(rev1DataFile in files)
        controller.performSync(ForceSyncDirection.DOWNLOAD).getOrThrow()
        assertEquals(listOf(item), prefs.durableItems.first())
    }

    @Test fun concurrentRemotePublishDetectedByPreCheckOrIfMatchAndPreservesBothBackups() = runBlocking {
        // 初始同步 rev 1
        controller.performSync().getOrThrow()
        val rev1Meta = remoteMeta()
        val rev1File = rev1Meta.resolvedDataFileName()

        // 模拟另一台设备在本地上传数据文件之后、发布 sync_meta.json 之前抢先发布了 rev 2
        val peerItem = DurableItem(id = "peer-1", name = "平板", purchasePriceCents = 300_000, purchaseEpochDay = 2)
        val peerDto = JsonBackup.createBackupDto(db, prefs).copy(durableItems = listOf(peerItem))
        val peerFile = WebDavSyncController.buildVersionedDataFileName(2, false, "peer1234")
        val peerMeta = rev1Meta.copy(
            revision = 2,
            contentSha256 = SyncCrypto.canonicalBackupHash(peerDto),
            dataFileName = peerFile
        )

        // 本机修改为本地物品
        prefs.saveDurableItems(listOf(item))
        var injected = false
        beforeMetaPut = {
            if (!injected) {
                injected = true
                files[peerFile] = SyncCrypto.gzipCompress(JsonBackup.encodeDto(peerDto))
                files[META_FILE_NAME] = Json.encodeToString(RemoteSyncMeta.serializer(), peerMeta).encodeToByteArray()
            }
        }

        // 若后端走 412 If-Match 冲突或写后回读核对，均应检测为冲突而非静默覆盖对方 rev 2
        val casTransport = object : WebDavTransport by transport {
            override suspend fun getFileWithVersion(config: WebDavConfig, fileName: String): Result<RemoteFileContent?> {
                val bytes = files[fileName] ?: return Result.success(null)
                val tag = if (fileName == META_FILE_NAME) "\"${SyncCrypto.sha256Hex(bytes)}\"" else null
                return Result.success(RemoteFileContent(bytes, tag))
            }
            override suspend fun putFileConditional(
                config: WebDavConfig,
                fileName: String,
                content: ByteArray,
                contentType: String,
                expectedEtag: String?,
                createOnly: Boolean
            ): Result<Unit> {
                if (fileName == META_FILE_NAME) {
                    beforeMetaPut()
                    val currentBytes = files[fileName]
                    val currentTag = currentBytes?.let { "\"${SyncCrypto.sha256Hex(it)}\"" }
                    if (expectedEtag != null && currentTag != expectedEtag) {
                        return Result.failure(RemotePreconditionFailedException("HTTP 412"))
                    }
                }
                return transport.putFile(config, fileName, content, contentType)
            }
        }
        val casController = WebDavSyncController(RuntimeEnvironment.getApplication(), db, prefs, transport = casTransport, scope = scope)
        casController.performSync().getOrThrow()

        assertTrue(casController.uiState.value.showConflictDialog)
        assertEquals(peerMeta, remoteMeta())
        assertTrue(peerFile in files)
        assertTrue(rev1File in files)
        // 本地未错误推进游标
        assertEquals(1L, prefs.webDavSyncState.first().lastSyncedRevision)
    }

    @Test fun downloadThenFailedEncryptionMigrationPersistsRestoredCursorAndAvoidsFalseConflict() = runBlocking {
        // 远端已有明文 rev 1（包含 item）
        prefs.saveDurableItems(listOf(item))
        controller.performSync().getOrThrow()
        val rev1Meta = remoteMeta()
        val rev1PlainFile = rev1Meta.resolvedDataFileName()

        // 模拟新设备开启加密并首次拉取，但加密迁移阶段的 sync_meta.json 发布因网络中断失败
        prefs.saveDurableItems(emptyList())
        prefs.saveWebDavSyncState(WebDavSyncState())
        prefs.saveWebDavConfig(encrypted)
        failMetaPut = true
        assertTrue(controller.performSync().isFailure)
        failMetaPut = false

        // 本地已恢复为 rev 1，且游标也必须已落盘为 rev 1（而非停留在 0）
        assertEquals(listOf(item), prefs.durableItems.first())
        val savedCursor = prefs.webDavSyncState.first()
        assertEquals(rev1Meta.revision, savedCursor.lastSyncedRevision)
        assertEquals(false, savedCursor.remoteEncrypted)

        // 用户在下次同步前新增本地修改 -> 下次同步应顺利上传并完成加密迁移，绝不误报冲突
        val updatedItems = listOf(item, item.copy(id = "item-2", name = "显示器"))
        prefs.saveDurableItems(updatedItems)
        controller.performSync().getOrThrow()
        assertFalse(controller.uiState.value.showConflictDialog)
        assertTrue(remoteMeta().encrypted)
        assertFalse(rev1PlainFile in files)
        assertEquals(true, prefs.webDavSyncState.first().remoteEncrypted)
    }
}
