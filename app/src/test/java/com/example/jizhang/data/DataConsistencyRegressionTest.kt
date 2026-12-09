package com.example.jizhang.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import com.example.jizhang.data.backup.BackupRestore
import com.example.jizhang.data.backup.BackupSnapshots
import com.example.jizhang.data.backup.CsvExport
import com.example.jizhang.data.backup.JsonBackup
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.datastore.dataStore
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.AccountAdjustmentEntity
import com.example.jizhang.data.db.entity.AccountEntity
import com.example.jizhang.data.db.entity.AccountTransferEntity
import com.example.jizhang.data.db.entity.BudgetEntity
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordTagEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.durable.DurableItem
import com.example.jizhang.data.profile.UserIdentityMode
import com.example.jizhang.data.profile.UserProfile
import com.example.jizhang.data.recurring.RecurrenceFrequency
import com.example.jizhang.data.recurring.RecurringBill
import com.example.jizhang.data.recurring.RecurringBillController
import com.example.jizhang.data.repo.AccountDeleteResult
import com.example.jizhang.data.repo.AccountRepo
import com.example.jizhang.data.repo.BudgetRepo
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.RecordRepo
import com.example.jizhang.data.repo.StatsRepo
import com.example.jizhang.data.sync.ForceSyncDirection
import com.example.jizhang.data.sync.LocalSecretCipher
import com.example.jizhang.data.sync.RemoteSyncMeta
import com.example.jizhang.data.sync.SyncCrypto
import com.example.jizhang.data.sync.WebDavConfig
import com.example.jizhang.data.sync.WebDavSyncController
import com.example.jizhang.data.sync.WebDavSyncController.Companion.META_FILE_NAME
import com.example.jizhang.data.sync.WebDavSyncController.Companion.PLAIN_DATA_FILE_NAME
import com.example.jizhang.data.sync.WebDavSyncState
import com.example.jizhang.data.sync.WebDavTransport
import com.example.jizhang.ui.account.AccountDetailViewModel
import com.example.jizhang.ui.profile.ProfileViewModel
import com.example.jizhang.ui.record.RecordViewModel
import com.example.jizhang.util.DateRange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.TimeZone
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class DataConsistencyRegressionTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var prefs: UserPreferences
    private lateinit var recordRepo: RecordRepo
    private lateinit var accountRepo: AccountRepo
    private lateinit var ledgerRepo: LedgerRepo
    private lateinit var categoryRepo: CategoryRepo
    private lateinit var budgetRepo: BudgetRepo
    private val store = ViewModelStore()
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        LocalSecretCipher.testKeyOverride = javax.crypto.KeyGenerator.getInstance("AES").generateKey()
        context = RuntimeEnvironment.getApplication()
        BackupSnapshots.getSnapshotDir(context).deleteRecursively()
        context.dataStore.edit { it.clear() }
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        AppDatabase.seedDatabase(db)
        prefs = UserPreferences(context)
        recordRepo = RecordRepo(db, db.recordDao(), db.recordTagDao(), db.tagDao(), prefs)
        accountRepo = AccountRepo(db, db.accountDao(), db.accountTransferDao(), db.accountAdjustmentDao(), db.recordDao(), userPreferences = prefs)
        ledgerRepo = LedgerRepo(db.ledgerDao(), db)
        categoryRepo = CategoryRepo(db.categoryDao(), db.recordDao(), db, prefs)
        budgetRepo = BudgetRepo(db.budgetDao(), db)
    }

    @After
    fun tearDown() = runBlocking {
        syncScope.coroutineContext[Job]?.cancelAndJoin()
        store.clear()
        LocalSecretCipher.testKeyOverride = null
        context.dataStore.edit { it.clear() }
        BackupSnapshots.getSnapshotDir(context).deleteRecursively()
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun backupRestore_serializesConcurrentWritesAndCleansStalePreferences() = runBlocking {
        val ledger = db.ledgerDao().getAllLedgers().first().first()
        val expCat = db.categoryDao().getAllCategories().first().first { it.type == RecordType.EXPENSE }
        val acct = db.accountDao().getAllAccounts().first().first()

        // 构造一个仅含新账本 ID=500、新账户 ID=600 的目标备份
        val targetDto = JsonBackup.createBackupDto(db, prefs).copy(
            ledgers = listOf(LedgerEntity(id = 500L, name = "新账本", icon = "📒", colorArgb = -1, createdAt = 1L)),
            categories = listOf(CategoryEntity(id = 501L, parentId = null, name = "餐饮", icon = "🍜", colorArgb = -1, type = RecordType.EXPENSE)),
            accounts = listOf(AccountEntity(id = 600L, name = "新微信", icon = "acct:wechat", colorArgb = -1, createdAt = 1L)),
            records = listOf(
                RecordEntity(
                    id = 502L, ledgerId = 500L, categoryId = 501L,
                    amountCents = 8800L, type = RecordType.EXPENSE, occurredAt = 1000L,
                    note = "恢复后的记录", accountId = 600L, createdAt = 1000L, updatedAt = 1000L
                )
            ),
            recordTags = emptyList(),
            tags = emptyList(),
            budgets = emptyList(),
            accountTransfers = emptyList(),
            accountAdjustments = emptyList()
        )
        val targetJson = JsonBackup.encodeDto(targetDto)

        // 预先写入旧的偏好指向 ledger.id / acct.id（不在恢复目标中）
        prefs.setCurrentLedgerId(ledger.id)
        prefs.setLastUsedAccountId(acct.id)

        // 并发发起多笔旧 ID 写入与全量恢复：在共享独占锁下绝不交错破坏事务完整性
        val restoreResult = coroutineScope {
            val restoreJob = async(Dispatchers.IO) {
                BackupRestore.fromJson(context, db, targetJson, prefs)
            }
            val writeJobs = List(5) { idx ->
                async(Dispatchers.IO) {
                    runCatching {
                        recordRepo.insertRecord(
                            ledgerId = ledger.id,
                            categoryId = expCat.id,
                            amountCents = 100L + idx,
                            type = RecordType.EXPENSE,
                            occurredAt = 2000L + idx,
                            note = "并发写入$idx",
                            imagePath = null,
                            tagIds = emptyList(),
                            accountId = acct.id
                        )
                    }
                }
            }
            writeJobs.forEach { it.await() }
            restoreJob.await()
        }
        assertTrue(restoreResult.isSuccess)
        // 恢复完成后，库中所有记录的外键与账本都一致，且旧偏好已清理
        assertEquals(listOf(500L), db.ledgerDao().getAllLedgers().first().map { it.id })
        assertEquals(listOf(502L), db.recordDao().getAllRecords().first().map { it.id })
        assertNull(prefs.currentLedgerId.first())
        assertNull(prefs.lastUsedAccountId.first())
    }

    @Test
    fun backupValidation_rejectsCorruptEntitiesDuplicatesHierarchyAndDanglingRefsBeforeSnapshot() = runBlocking {
        val base = JsonBackup.createBackupDto(db, prefs)
        val ledger = base.ledgers.first()
        val expCat = base.categories.first { it.type == RecordType.EXPENSE && it.parentId == null }
        val incCat = base.categories.first { it.type == RecordType.INCOME && it.parentId == null }
        val acct1 = base.accounts!!.first()
        val acct2 = base.accounts!![1]

        val invalidDtos = listOf(
            // 1. 仅含耐用品但 ledgers 为空
            base.copy(
                ledgers = emptyList(),
                categories = emptyList(),
                records = emptyList(),
                durableItems = listOf(DurableItem(name = "耳机", purchasePriceCents = 1000, purchaseEpochDay = 1))
            ),
            // 2. 重复账本 ID
            base.copy(ledgers = listOf(ledger, ledger.copy(name = "重复"))),
            // 3. 分类自引用成环
            base.copy(categories = listOf(expCat.copy(parentId = expCat.id))),
            // 4. 分类层级超过二级
            base.copy(
                categories = listOf(
                    expCat,
                    CategoryEntity(id = 9001L, parentId = expCat.id, name = "二级", icon = "", colorArgb = 0, type = RecordType.EXPENSE),
                    CategoryEntity(id = 9002L, parentId = 9001L, name = "三级", icon = "", colorArgb = 0, type = RecordType.EXPENSE)
                )
            ),
            // 5. 子分类与父分类类型不一致
            base.copy(
                categories = listOf(
                    expCat,
                    CategoryEntity(id = 9003L, parentId = expCat.id, name = "错类型", icon = "", colorArgb = 0, type = RecordType.INCOME)
                )
            ),
            // 6. 预算月份非法
            base.copy(budgets = listOf(BudgetEntity(id = 1L, ledgerId = ledger.id, categoryId = 0L, yearMonth = 202613, amountCents = 1000L))),
            // 7. 预算金额非正
            base.copy(budgets = listOf(BudgetEntity(id = 1L, ledgerId = ledger.id, categoryId = 0L, yearMonth = 202610, amountCents = 0L))),
            // 8. 重复预算复合键
            base.copy(
                budgets = listOf(
                    BudgetEntity(id = 1L, ledgerId = ledger.id, categoryId = 0L, yearMonth = 202610, amountCents = 1000L),
                    BudgetEntity(id = 2L, ledgerId = ledger.id, categoryId = 0L, yearMonth = 202610, amountCents = 2000L)
                )
            ),
            // 9. INCOME 流水使用 EXPENSE 分类
            base.copy(
                records = listOf(
                    RecordEntity(id = 10L, ledgerId = ledger.id, categoryId = expCat.id, amountCents = 100L, type = RecordType.INCOME, occurredAt = 1L, createdAt = 1L, updatedAt = 1L)
                )
            ),
            // 10. 悬空 recordTags（必须在创建快照前即拦截）
            base.copy(
                records = listOf(
                    RecordEntity(id = 10L, ledgerId = ledger.id, categoryId = expCat.id, amountCents = 100L, type = RecordType.EXPENSE, occurredAt = 1L, createdAt = 1L, updatedAt = 1L)
                ),
                recordTags = listOf(RecordTagEntity(recordId = 10L, tagId = 99999L))
            ),
            // 11. 转账金额 + 手续费 Long 溢出
            base.copy(
                accountTransfers = listOf(
                    AccountTransferEntity(id = 1L, fromAccountId = acct1.id, toAccountId = acct2.id, amountCents = Long.MAX_VALUE, feeCents = 1L, occurredAt = 1L, createdAt = 1L, updatedAt = 1L)
                )
            ),
            // 12. 重复账户 ID
            base.copy(accounts = listOf(acct1, acct1.copy(name = "重名同ID"))),
            // 13. 周期账单引用不匹配类型的分类
            base.copy(
                recurringBills = listOf(
                    RecurringBill(
                        id = "bad-bill", title = "错误周期", type = RecordType.INCOME,
                        amountCents = 1000L, ledgerId = ledger.id, categoryId = expCat.id,
                        frequency = RecurrenceFrequency.MONTHLY, nextDueEpochDay = 100L, anchorDayOfMonth = 1
                    )
                )
            ),
            // 14. 校准差额为 0
            base.copy(
                accountAdjustments = listOf(
                    AccountAdjustmentEntity(id = 1L, accountId = acct1.id, deltaCents = 0L, occurredAt = 1L, createdAt = 1L)
                )
            )
        )

        for ((index, dto) in invalidDtos.withIndex()) {
            val result = BackupRestore.fromJson(context, db, JsonBackup.encodeDto(dto), prefs)
            assertTrue("Case #$index should be rejected", result.isFailure)
            assertTrue("Case #$index must not create a pre-restore snapshot", BackupSnapshots.listSnapshots(context).isEmpty())
        }

        // EXCLUDE 记录引用 INCOME 分类允许通过（保持历史兼容）
        val validExclude = base.copy(
            records = listOf(
                RecordEntity(id = 11L, ledgerId = ledger.id, categoryId = incCat.id, amountCents = 100L, type = RecordType.EXCLUDE, occurredAt = 1L, createdAt = 1L, updatedAt = 1L)
            )
        )
        assertTrue(BackupRestore.fromJson(context, db, JsonBackup.encodeDto(validExclude), prefs).isSuccess)
    }

    @Test
    fun canonicalHash_isInvariantToAccountTransferAndAdjustmentOrder() {
        val acct1 = AccountEntity(id = 1L, name = "微信", icon = "acct:wechat", colorArgb = -1, createdAt = 1L)
        val acct2 = AccountEntity(id = 2L, name = "银行卡", icon = "acct:bank_card", colorArgb = -2, createdAt = 2L)
        val tr1 = AccountTransferEntity(id = 10L, fromAccountId = 1L, toAccountId = 2L, amountCents = 100L, feeCents = 0L, occurredAt = 1L, createdAt = 1L, updatedAt = 1L)
        val tr2 = AccountTransferEntity(id = 11L, fromAccountId = 2L, toAccountId = 1L, amountCents = 200L, feeCents = 5L, occurredAt = 2L, createdAt = 2L, updatedAt = 2L)
        val adj1 = AccountAdjustmentEntity(id = 20L, accountId = 1L, deltaCents = 50L, occurredAt = 1L, createdAt = 1L)
        val adj2 = AccountAdjustmentEntity(id = 21L, accountId = 2L, deltaCents = -30L, occurredAt = 2L, createdAt = 2L)

        val dto1 = runBlocking { JsonBackup.createBackupDto(db, prefs) }.copy(
            accounts = listOf(acct1, acct2),
            accountTransfers = listOf(tr1, tr2),
            accountAdjustments = listOf(adj1, adj2)
        )
        val dto2 = dto1.copy(
            accounts = listOf(acct2, acct1),
            accountTransfers = listOf(tr2, tr1),
            accountAdjustments = listOf(adj2, adj1)
        )

        assertEquals(SyncCrypto.canonicalBackupHash(dto1), SyncCrypto.canonicalBackupHash(dto2))
    }

    @Test
    fun legacyCloudBackupDownload_doesNotTriggerFalseConflictOnSubsequentSync() = runBlocking {
        val files = mutableMapOf<String, ByteArray>()
        var cleanupCalls = 0
        val transport = object : WebDavTransport {
            override suspend fun testConnection(config: WebDavConfig) = Result.success("ok")
            override suspend fun ensureDirectory(config: WebDavConfig) = Result.success(Unit)
            override suspend fun getFile(config: WebDavConfig, fileName: String) = Result.success(files[fileName])
            override suspend fun putFile(config: WebDavConfig, fileName: String, content: ByteArray, contentType: String) = runCatching {
                files[fileName] = content
            }
            override suspend fun deleteFile(config: WebDavConfig, fileName: String) = runCatching {
                files.remove(fileName)
                Unit
            }
            override suspend fun cleanupDuplicateFiles(config: WebDavConfig, fileName: String, expectedEtag: String?): Result<Unit> {
                cleanupCalls++
                return Result.success(Unit)
            }
        }

        val cfg = WebDavConfig(serverUrl = "https://test.invalid", username = "u", password = "p")
        prefs.saveWebDavConfig(cfg)
        prefs.saveWebDavSyncState(WebDavSyncState())
        val controller = WebDavSyncController(context, db, prefs, transport = transport, scope = syncScope)

        // 旧版云备份（不含 accounts/accountModeEnabled），恢复后本地会自动补齐 4 个预置账户，导致 afterHash != legacy digest
        val legacyCanonical = """{"schemaVersion":1,"exportedAt":0,"appVersion":"","ledgers":[{"id":1,"name":"旧账本","icon":"A","colorArgb":-1,"archived":false,"sortOrder":0,"createdAt":1}],"categories":[{"id":2,"parentId":null,"name":"旧分类","icon":"B","colorArgb":-1,"type":0,"sortOrder":0,"hidden":false,"isPreset":false}],"tags":[],"records":[{"id":3,"ledgerId":1,"categoryId":2,"amountCents":98765,"type":0,"occurredAt":4,"note":"旧流水","imagePath":null,"createdAt":5,"updatedAt":6}],"recordTags":[],"budgets":[],"userProfile":null,"recurringBills":null,"durableItems":null}"""
        val legacyDigest = SyncCrypto.sha256Hex(legacyCanonical.encodeToByteArray())
        files[META_FILE_NAME] = Json.encodeToString(
            RemoteSyncMeta.serializer(),
            RemoteSyncMeta(revision = 1, updatedAt = 17, deviceName = "old phone", contentSha256 = legacyDigest, recordCount = 1)
        ).encodeToByteArray()
        files[PLAIN_DATA_FILE_NAME] = SyncCrypto.gzipCompress(legacyCanonical)

        // 第 1 次同步：下载旧版备份
        controller.performSync().getOrThrow()
        assertEquals(4, db.accountDao().count())
        assertEquals(legacyDigest, prefs.webDavSyncState.first().lastSyncedHash)

        // 第 2 次同步：由于锚定的是远端摘要而非新生成的本地摘要，系统识别为“本机已升级、远端未变”并平稳升级上传，绝不误报双端冲突
        controller.performSync().getOrThrow()
        assertFalse("Must not raise false conflict after downloading legacy cloud backup", controller.uiState.value.showConflictDialog)
        val upgradedMeta = Json.decodeFromString<RemoteSyncMeta>(files.getValue(META_FILE_NAME).decodeToString())
        assertEquals(2L, upgradedMeta.revision)

        // 强制下载时应调用 cleanupDuplicateFiles 清理潜在重复元数据
        controller.performSync(ForceSyncDirection.DOWNLOAD).getOrThrow()
        assertEquals(1, cleanupCalls)
    }

    @Test
    fun passphraseRotation_triggersReEncryptionEvenWhenDataIsUnchanged() = runBlocking {
        val files = mutableMapOf<String, ByteArray>()
        val transport = object : WebDavTransport {
            override suspend fun testConnection(config: WebDavConfig) = Result.success("ok")
            override suspend fun ensureDirectory(config: WebDavConfig) = Result.success(Unit)
            override suspend fun getFile(config: WebDavConfig, fileName: String) = Result.success(files[fileName])
            override suspend fun putFile(config: WebDavConfig, fileName: String, content: ByteArray, contentType: String) = runCatching {
                files[fileName] = content
            }
            override suspend fun deleteFile(config: WebDavConfig, fileName: String) = runCatching {
                files.remove(fileName)
                Unit
            }
        }

        val initialCfg = WebDavConfig(
            serverUrl = "https://test.invalid",
            username = "u",
            password = "p",
            encryptEnabled = true,
            encryptPassphrase = "old-passphrase"
        )
        val controller = WebDavSyncController(context, db, prefs, transport = transport, scope = syncScope)
        controller.saveConfig(initialCfg)
        controller.performSync().getOrThrow()

        val rev1Meta = Json.decodeFromString<RemoteSyncMeta>(files.getValue(META_FILE_NAME).decodeToString())
        assertTrue(rev1Meta.encrypted)
        assertEquals(1L, rev1Meta.revision)

        // 仅轮换加密口令，不改动任何业务数据
        controller.saveConfig(initialCfg.copy(encryptPassphrase = "new-passphrase"))
        assertTrue(prefs.webDavSyncState.first().needsPassphraseRotation)

        controller.performSync().getOrThrow()
        val rev2Meta = Json.decodeFromString<RemoteSyncMeta>(files.getValue(META_FILE_NAME).decodeToString())
        assertEquals(2L, rev2Meta.revision)
        assertFalse(prefs.webDavSyncState.first().needsPassphraseRotation)

        val encryptedBytes = files.getValue(rev2Meta.resolvedDataFileName())
        assertTrue(runCatching { SyncCrypto.decryptJson(encryptedBytes, "new-passphrase") }.isSuccess)
        assertTrue(runCatching { SyncCrypto.decryptJson(encryptedBytes, "old-passphrase") }.isFailure)
    }

    @Test
    fun localSecretCipher_failsClosedWhenKeyEncryptionThrows() {
        // 传入不兼容 AES/GCM 的密钥触发加密异常，必须抛出异常而非降级明文返回
        val badKey: SecretKey = SecretKeySpec(byteArrayOf(1, 2, 3), "HmacSHA256")
        LocalSecretCipher.testKeyOverride = badKey
        try {
            LocalSecretCipher.encrypt("super-secret-password")
            fail("Expected IllegalStateException instead of silent plaintext fallback")
        } catch (_: IllegalStateException) {
            // expected
        } finally {
            LocalSecretCipher.testKeyOverride = null
        }
    }

    @Test
    fun accountRepo_blocksDeletingReferencedRecurringOrProfileAccountAndGuardedOverflow() = runBlocking {
        val activeAccounts = db.accountDao().getActiveAccounts().first()
        val acct1 = activeAccounts[0].id
        val acct2 = activeAccounts[1].id
        val ledgerId = db.ledgerDao().getAllLedgers().first().first().id
        val expCatId = db.categoryDao().getAllCategories().first().first { it.type == RecordType.EXPENSE }.id

        // 仅被周期账单引用（尚无入账流水）-> 禁止删除
        prefs.saveRecurringBills(
            listOf(
                RecurringBill(
                    id = "bill-acct1", title = "云主机", amountCents = 5000L,
                    ledgerId = ledgerId, categoryId = expCatId, accountId = acct1,
                    frequency = RecurrenceFrequency.MONTHLY, nextDueEpochDay = 100L, anchorDayOfMonth = 1
                )
            )
        )
        assertEquals(AccountDeleteResult.HAS_REFERENCES, accountRepo.deleteAccountIfUnused(acct1))

        // 仅被用户身份默认入账账户引用 -> 禁止删除
        prefs.saveUserProfile(UserProfile(mode = UserIdentityMode.CAREER, defaultIncomeAccountId = acct2))
        assertEquals(AccountDeleteResult.HAS_REFERENCES, accountRepo.deleteAccountIfUnused(acct2))

        // 转账金额 + 手续费溢出拒绝
        try {
            accountRepo.createTransfer(acct1, acct2, Long.MAX_VALUE, 1L, 1000L, "溢出")
            fail("Expected IllegalArgumentException for transfer sum overflow")
        } catch (_: IllegalArgumentException) {
            // expected
        }

        // 余额校准差额溢出拒绝
        val extremeAcct = accountRepo.createAccount("大额账户", "acct:cash", -1, initialBalanceCents = -100L)
        try {
            accountRepo.calibrateBalance(extremeAcct, Long.MAX_VALUE, note = "溢出")
            fail("Expected IllegalArgumentException for calibration delta overflow")
        } catch (_: IllegalArgumentException) {
            // expected
        }

        // updateAccount 同样禁止归档最后一个活跃账户
        val all = db.accountDao().getActiveAccounts().first()
        all.drop(1).forEach { assertTrue(accountRepo.archiveAccountGuarded(it.id, true)) }
        val lastActive = db.accountDao().getActiveAccounts().first().single()
        try {
            accountRepo.updateAccount(lastActive.copy(archived = true))
            fail("Expected IllegalStateException when archiving last active account via updateAccount")
        } catch (_: IllegalStateException) {
            // expected
        }
    }

    @Test
    fun recurringBill_excludesCrossTypeEditedRecordAndTracksEarlyConfirmDueDayAndRestoreHashParity() = runBlocking {
        val today = LocalDate.now(DateRange.zoneId)
        val ledgerId = db.ledgerDao().getAllLedgers().first().first().id
        val expCatId = db.categoryDao().getAllCategories().first().first { it.type == RecordType.EXPENSE }.id
        val incCatId = db.categoryDao().getAllCategories().first().first { it.type == RecordType.INCOME }.id

        val controller = RecurringBillController(prefs, recordRepo, ledgerRepo, categoryRepo, accountRepo)
        val futureDue = today.plusDays(3)
        val bill = RecurringBill(
            id = "bill-type-check",
            title = "订阅支出",
            type = RecordType.EXPENSE,
            amountCents = 1500L,
            ledgerId = ledgerId,
            categoryId = expCatId,
            frequency = RecurrenceFrequency.MONTHLY,
            nextDueEpochDay = futureDue.toEpochDay(),
            anchorDayOfMonth = futureDue.dayOfMonth
        )
        controller.upsertBill(bill)

        // 提前 3 天手动确认入账 -> lastTriggeredEpochDay 应记录到期日而非今日
        assertTrue(controller.confirmBillOnce(bill.id, today = today))
        val confirmed = controller.bills.first().single()
        assertEquals(futureDue.toEpochDay(), confirmed.lastTriggeredEpochDay)
        assertEquals(1, confirmed.recordedCount)
        assertEquals(1500L, confirmed.recordedTotalCents)

        // BackupRestore.fromJson（传入 expectedLocalHash 时）返回的 restoredHash 必须与 JsonBackup.createBackupDto 计算的规范哈希一致
        val beforeHash = SyncCrypto.canonicalBackupHash(JsonBackup.createBackupDto(db, prefs))
        val backupJson = JsonBackup.createBackupJson(db, prefs)
        val outcome = BackupRestore.fromJson(
            context = context,
            database = db,
            content = backupJson,
            userPreferences = prefs,
            expectedLocalHash = beforeHash
        ).getOrThrow()
        val expectedHash = SyncCrypto.canonicalBackupHash(JsonBackup.createBackupDto(db, prefs))
        assertEquals(expectedHash, outcome.restoredHash)

        // 若用户把该条已入账流水的收支类型改为 INCOME，EXPENSE 订阅累计不得继续把该笔收入算作支出
        val posted = db.recordDao().getAllRecords().first().single()
        recordRepo.updateRecord(
            recordId = posted.id,
            ledgerId = posted.ledgerId,
            categoryId = incCatId,
            amountCents = posted.amountCents,
            type = RecordType.INCOME,
            occurredAt = posted.occurredAt,
            note = posted.note,
            imagePath = null,
            tagIds = emptyList(),
            accountId = posted.accountId
        )
        val afterTypeChange = controller.bills.first().single()
        assertEquals(0, afterTypeChange.recordedCount)
        assertEquals(0L, afterTypeChange.recordedTotalCents)
    }

    @Test
    fun profileViewModel_sameDayIncomeBefore9AmPostsAtCurrentTimeNotFuture() = runBlocking {
        val today = LocalDate.now(DateRange.zoneId)
        val morning8Am = today.atTime(LocalTime.of(8, 0)).atZone(DateRange.zoneId).toInstant().toEpochMilli()
        val clockAccountRepo = AccountRepo(
            db, db.accountDao(), db.accountTransferDao(), db.accountAdjustmentDao(), db.recordDao(),
            userPreferences = prefs,
            nowProvider = { morning8Am }
        )
        val salaryAcct = db.accountDao().getActiveAccounts().first().first()
        prefs.setAccountModeEnabled(true)
        prefs.saveUserProfile(
            UserProfile(
                mode = UserIdentityMode.CAREER,
                grossSalaryCents = 1_500_000L,
                salaryDayOfMonth = today.dayOfMonth,
                defaultIncomeAccountId = salaryAcct.id
            )
        )

        val vm = ProfileViewModel(
            prefs, recordRepo, categoryRepo, ledgerRepo, budgetRepo, clockAccountRepo,
            nowProvider = { morning8Am }
        ).also { store.put("profile_morning", it) }

        withTimeout(5000) { vm.uiState.first { it.isLoaded } }
        val msgDeferred = async(start = CoroutineStart.UNDISPATCHED) { vm.message.first() }
        vm.recordCurrentMonthIncome(vm.uiState.value.salaryBreakdown.netSalaryCents)
        assertTrue(withTimeout(5000) { msgDeferred.await() }.contains("已入账"))

        val posted = db.recordDao().getAllRecords().first().single()
        assertEquals(morning8Am, posted.occurredAt)

        // 08:00 AM 当下余额必须立刻反映该笔工资，不能被误归类为 09:00 AM 未来预记
        val balanceNow = clockAccountRepo.getAccountWithBalanceAt(salaryAcct.id, asOf = morning8Am)!!
        assertEquals(0, balanceNow.futureEntryCount)
        assertEquals(salaryAcct.initialBalanceCents + posted.amountCents, balanceNow.balanceCents)
    }

    @Test
    fun statsRepo_sumByMonthFollowsLocalTimezoneNotUtc() = runBlocking {
        val originalTz = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"))
            val ledgerId = db.ledgerDao().getAllLedgers().first().first().id
            val expCatId = db.categoryDao().getAllCategories().first().first { it.type == RecordType.EXPENSE }.id

            // 2026-03-01 00:30+08:00 对应 UTC 2026-02-28 16:30Z，按本地时区必须归入 202603 而非 202602
            val march1Local = LocalDate.of(2026, 3, 1)
                .atTime(LocalTime.of(0, 30))
                .atZone(DateRange.zoneId)
                .toInstant()
                .toEpochMilli()
            recordRepo.insertRecord(ledgerId, expCatId, 5000L, RecordType.EXPENSE, march1Local, "凌晨消费", null, emptyList())

            val (from, to) = DateRange.getYearRange(2026)
            val monthly = StatsRepo(db.recordDao()).sumByMonth(from, to, ledgerId).first()
            assertEquals(1, monthly.size)
            assertEquals("202603", monthly.single().ym)
            assertEquals(5000L, monthly.single().expenseCents)
        } finally {
            TimeZone.setDefault(originalTz)
        }
    }

    @Test
    fun repoInvariants_budgetLedgerAndCategoryRejectInvalidWrites() = runBlocking {
        val ledgerId = db.ledgerDao().getAllLedgers().first().first().id
        val expPrimary = db.categoryDao().getAllCategories().first().first { it.type == RecordType.EXPENSE && it.parentId == null }
        val expSub = db.categoryDao().getAllCategories().first().first { it.type == RecordType.EXPENSE && it.parentId != null }
        val incPrimary = db.categoryDao().getAllCategories().first().first { it.type == RecordType.INCOME && it.parentId == null }

        // BudgetRepo 校验
        assertTrue(runCatching { budgetRepo.setBudget(ledgerId, 0L, 202613, 1000L) }.isFailure)
        assertTrue(runCatching { budgetRepo.setBudget(ledgerId, 0L, 202610, 0L) }.isFailure)
        assertTrue(runCatching { budgetRepo.setBudget(ledgerId, expSub.id, 202610, 1000L) }.isFailure)
        assertTrue(runCatching { budgetRepo.setBudget(ledgerId, incPrimary.id, 202610, 1000L) }.isFailure)
        budgetRepo.setBudget(ledgerId, expPrimary.id, 202610, 50000L)
        val savedBudget = db.budgetDao().getAllBudgets().first()
            .single { it.ledgerId == ledgerId && it.categoryId == expPrimary.id && it.yearMonth == 202610 }
        assertEquals(50000L, savedBudget.amountCents)

        // LedgerRepo 排序递增与最后活跃账本保护
        val newLedgerId = ledgerRepo.createLedger("旅行", "✈️", -2)
        val created = db.ledgerDao().getLedgerById(newLedgerId)!!
        assertTrue(created.sortOrder > 0)
        assertTrue(ledgerRepo.archiveLedger(newLedgerId, true))
        val remainingActive = db.ledgerDao().getAllActiveLedgers().first()
        remainingActive.drop(1).forEach { assertTrue(ledgerRepo.archiveLedger(it.id, true)) }
        val lastLedger = db.ledgerDao().getAllActiveLedgers().first().single()
        assertFalse(ledgerRepo.archiveLedger(lastLedger.id, true))
        assertTrue(runCatching { ledgerRepo.updateLedger(lastLedger.copy(archived = true)) }.isFailure)

        // CategoryRepo 名称、父层级深度与类型一致性保护
        assertTrue(runCatching { categoryRepo.addCategory(null, "   ", "", 0, RecordType.EXPENSE) }.isFailure)
        assertTrue(runCatching { categoryRepo.addCategory(expSub.id, "三级", "", 0, RecordType.EXPENSE) }.isFailure)
        assertTrue(runCatching { categoryRepo.addCategory(expPrimary.id, "错类型", "", 0, RecordType.INCOME) }.isFailure)
    }

    @Test
    fun csvExport_includesBalanceAdjustmentsWithSignedAmount() = runBlocking {
        val acct = db.accountDao().getActiveAccounts().first().first()
        accountRepo.calibrateBalance(acct.id, acct.initialBalanceCents - 2550L, occurredAt = 1_700_000_000_000L, note = "月度对账")
        val csv = CsvExport.exportToCsv(db, prefs)
        assertTrue(csv.contains("日期,时间,账本,账户,一级分类,二级分类,类型,金额(元),备注,标签"))
        assertTrue(csv.contains("余额校准"))
        assertTrue(csv.contains("-25.50"))
        assertTrue(csv.contains("月度对账"))
    }

    @Test
    fun recordViewModel_clearsAccountWhenSwitchingToExcludeEvenInNonAccountModeAndRejectsOverflow() = runBlocking {
        prefs.setAccountModeEnabled(false)
        val ledgerId = db.ledgerDao().getAllLedgers().first().first().id
        val expCatId = db.categoryDao().getAllCategories().first().first { it.type == RecordType.EXPENSE }.id
        val acctId = db.accountDao().getActiveAccounts().first().first().id

        val recId = recordRepo.insertRecord(
            ledgerId = ledgerId,
            categoryId = expCatId,
            amountCents = 2500L,
            type = RecordType.EXPENSE,
            occurredAt = 1000L,
            note = "原带账户记录",
            imagePath = null,
            tagIds = emptyList(),
            accountId = acctId
        )

        val vm = RecordViewModel(recordRepo, ledgerRepo, categoryRepo, prefs, accountRepo)
            .also { store.put("rec_exclude", it) }
        vm.loadRecordForEdit(recId)
        withTimeout(5000) { vm.uiState.first { !it.isLoading && it.editingRecordId == recId } }

        // 先测试超大溢出金额给出明确提示而非静默保存
        vm.setAmountInput("99999999999999999999")
        val overflowMsg = async(start = CoroutineStart.UNDISPATCHED) { vm.message.first() }
        vm.saveRecord()
        assertTrue(withTimeout(5000) { overflowMsg.await() }.contains("超出"))
        assertFalse(vm.uiState.value.isSaved)

        // 恢复合法金额并切换为 EXCLUDE，即便当前未开启账户模式也必须清除原 accountId
        vm.setAmountInput("25.00")
        vm.setType(RecordType.EXCLUDE)
        withTimeout(5000) { vm.uiState.first { !it.isLoading && it.type == RecordType.EXCLUDE } }
        vm.saveRecord()
        withTimeout(5000) { vm.uiState.first { it.isSaved } }

        val saved = db.recordDao().getRecordById(recId)!!
        assertEquals(RecordType.EXCLUDE, saved.type)
        assertNull("EXCLUDE record must clear stale accountId even when account mode is off", saved.accountId)
    }

    @Test
    fun accountDetailViewModel_excludesFutureEntriesFromMonthlyFlowAndPreservesIsDeleted() = runBlocking {
        val ym = YearMonth.of(2026, 5)
        val midMonth = ym.atDay(15).atTime(LocalTime.NOON).atZone(DateRange.zoneId).toInstant().toEpochMilli()
        val futureInSameMonth = ym.atDay(20).atTime(LocalTime.NOON).atZone(DateRange.zoneId).toInstant().toEpochMilli()
        val pastInSameMonth = ym.atDay(10).atTime(LocalTime.NOON).atZone(DateRange.zoneId).toInstant().toEpochMilli()

        val clockAccountRepo = AccountRepo(
            db, db.accountDao(), db.accountTransferDao(), db.accountAdjustmentDao(), db.recordDao(),
            userPreferences = prefs,
            nowProvider = { midMonth }
        )
        val ledgerId = db.ledgerDao().getAllLedgers().first().first().id
        val expCatId = db.categoryDao().getAllCategories().first().first { it.type == RecordType.EXPENSE }.id
        val incCatId = db.categoryDao().getAllCategories().first().first { it.type == RecordType.INCOME }.id
        val acctId = clockAccountRepo.createAccount("测试卡", "acct:bank_card", -1, initialBalanceCents = 100_00L)

        // 同月已发生支出 ¥20、收入 ¥50
        recordRepo.insertRecord(ledgerId, expCatId, 20_00L, RecordType.EXPENSE, pastInSameMonth, "已发生支出", null, emptyList(), accountId = acctId)
        recordRepo.insertRecord(ledgerId, incCatId, 50_00L, RecordType.INCOME, pastInSameMonth, "已发生收入", null, emptyList(), accountId = acctId)
        // 同月未来预记支出 ¥300、收入 ¥400 -> 不应计入本月截至当前的流入/流出
        recordRepo.insertRecord(ledgerId, expCatId, 300_00L, RecordType.EXPENSE, futureInSameMonth, "未来支出", null, emptyList(), accountId = acctId)
        recordRepo.insertRecord(ledgerId, incCatId, 400_00L, RecordType.INCOME, futureInSameMonth, "未来收入", null, emptyList(), accountId = acctId)

        val vm = AccountDetailViewModel(
            accountId = acctId,
            accountRepo = clockAccountRepo,
            recordRepo = recordRepo,
            nowProvider = { midMonth }
        ).also { store.put("acct_detail", it) }

        val state = withTimeout(5000) { vm.uiState.first { !it.isLoading && it.totalItemCount == 4 } }
        assertEquals(50_00L, state.monthInflowCents)
        assertEquals(20_00L, state.monthOutflowCents)
        assertNotEquals(450_00L, state.monthInflowCents)

        // 删除一个无引用新账户 -> isDeleted 置为 true 且在刷新触发后依然保持 true
        val unusedId = clockAccountRepo.createAccount("临时空卡", "acct:cash", -2)
        val unusedEntity = db.accountDao().getAccountById(unusedId)!!
        val deleteVm = AccountDetailViewModel(
            accountId = unusedId,
            accountRepo = clockAccountRepo,
            recordRepo = recordRepo,
            nowProvider = { midMonth }
        ).also { store.put("acct_delete", it) }
        withTimeout(5000) { deleteVm.uiState.first { !it.isLoading && it.accountWithBalance != null } }

        deleteVm.deleteAccount(unusedEntity)
        withTimeout(5000) { deleteVm.uiState.first { it.isDeleted } }
        deleteVm.refreshBalances()
        assertTrue(deleteVm.uiState.value.isDeleted)
    }
}
