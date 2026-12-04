package com.example.jizhang.data.sync

import androidx.room.Room
import androidx.datastore.preferences.core.edit
import com.example.jizhang.data.backup.JsonBackup
import com.example.jizhang.data.backup.hasUserData
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.datastore.dataStore
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.BudgetEntity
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
    private var corruptRead = false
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
        override suspend fun getFile(config: WebDavConfig, fileName: String): Result<ByteArray?> =
            Result.success(if (corruptRead && fileName == ENCRYPTED_DATA_FILE_NAME) byteArrayOf(0) else files[fileName])
        override suspend fun putFile(config: WebDavConfig, fileName: String, content: ByteArray, contentType: String) =
            Result.success(Unit.also { files[fileName] = content })
        override suspend fun deleteFile(config: WebDavConfig, fileName: String) = runCatching {
            check(!failDelete)
            files.remove(fileName)
            Unit
        }
    }

    @Before fun setUp() = runBlocking {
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
        scope.cancel()
        db.close()
    }

    private fun remoteMeta() = Json.decodeFromString<RemoteSyncMeta>(files.getValue(META_FILE_NAME).decodeToString())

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

    @Test fun migrationRetainsPlainBackupOnVerificationFailureAndRetriesCleanup() = runBlocking {
        controller.performSync().getOrThrow()
        val original = remoteMeta()
        prefs.saveWebDavConfig(encrypted)
        corruptRead = true
        assertTrue(controller.performSync().isFailure)
        assertEquals(original, remoteMeta())
        assertTrue(PLAIN_DATA_FILE_NAME in files)
        corruptRead = false
        failDelete = true
        assertTrue(controller.performSync().isFailure)
        val published = remoteMeta()
        assertTrue(published.encrypted)
        assertEquals(original.contentSha256, published.contentSha256)
        failDelete = false
        controller.performSync().getOrThrow()
        assertFalse(PLAIN_DATA_FILE_NAME in files)
        assertEquals(published, remoteMeta())
        assertEquals(true, prefs.webDavSyncState.first().remoteEncrypted)
    }

    @Test fun firstDownloadRestoresRemoteContentsAndMigratesToEncryption() = runBlocking {
        prefs.saveDurableItems(listOf(item))
        controller.performSync().getOrThrow()
        val hash = remoteMeta().contentSha256
        prefs.saveDurableItems(emptyList())
        prefs.saveWebDavSyncState(WebDavSyncState())
        prefs.saveWebDavConfig(encrypted)
        controller.performSync().getOrThrow()
        assertEquals(listOf(item), prefs.durableItems.first())
        assertTrue(remoteMeta().encrypted)
        assertEquals(hash, remoteMeta().contentSha256)
        assertFalse(PLAIN_DATA_FILE_NAME in files)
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
        prefs.saveWebDavConfig(encrypted)
        failDelete = true
        assertTrue(controller.performSync().isFailure)
        assertTrue(PLAIN_DATA_FILE_NAME in files)
        assertEquals(false, prefs.webDavSyncState.first().remoteEncrypted)

        // 用户在明文清理重试前新增数据，下次同步不应误判双端冲突，且应完成明文清理
        prefs.saveDurableItems(listOf(item))
        failDelete = false
        controller.performSync().getOrThrow()
        assertFalse(controller.uiState.value.showConflictDialog)
        assertFalse(PLAIN_DATA_FILE_NAME in files)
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
}
