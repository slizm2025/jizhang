package com.example.jizhang.data.repo

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.example.jizhang.data.datastore.dataStore
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import com.example.jizhang.data.backup.CsvExport
import com.example.jizhang.data.backup.JsonBackup
import com.example.jizhang.data.backup.hasUserData
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.dao.AccountWithBalance
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.profile.UserIdentityMode
import com.example.jizhang.data.profile.UserProfile
import com.example.jizhang.ui.common.AccountIconCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class AccountSystemTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var accountRepo: AccountRepo
    private lateinit var recordRepo: RecordRepo
    private val migrationDbName = "test_migration_v4_v5.db"

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        runBlocking { context.dataStore.edit { it.clear() } }
        context.deleteDatabase(migrationDbName)
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        accountRepo = AccountRepo(
            database = db,
            accountDao = db.accountDao(),
            transferDao = db.accountTransferDao(),
            adjustmentDao = db.accountAdjustmentDao(),
            recordDao = db.recordDao()
        )
        recordRepo = RecordRepo(
            database = db,
            recordDao = db.recordDao(),
            recordTagDao = db.recordTagDao(),
            tagDao = db.tagDao()
        )
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(migrationDbName)
    }

    private suspend fun seedLedgerAndCategories(): Pair<Long, Pair<Long, Long>> {
        val ledgerId = db.ledgerDao().insert(
            LedgerEntity(name = "日常", icon = "art:ledger_daily", colorArgb = -1, createdAt = 1000L)
        )
        val expCatId = db.categoryDao().insert(
            CategoryEntity(parentId = null, name = "餐饮", icon = "art:food", colorArgb = -1, type = RecordType.EXPENSE, sortOrder = 0)
        )
        val incCatId = db.categoryDao().insert(
            CategoryEntity(parentId = null, name = "工资", icon = "art:salary", colorArgb = -2, type = RecordType.INCOME, sortOrder = 0)
        )
        return ledgerId to (expCatId to incCatId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun observedBalanceIncludesDueExpenseWithoutDatabaseChangeOrResume() = runTest {
        val (ledger, cats) = seedLedgerAndCategories()
        val start = 1_000_000L
        val repo = AccountRepo(db, db.accountDao(), db.accountTransferDao(), db.accountAdjustmentDao(), db.recordDao(),
            nowProvider = { start + testScheduler.currentTime })
        val account = repo.createAccount("银行卡", "", -1, initialBalanceCents = 200_00)
        recordRepo.insertRecord(ledger, cats.first, 100_00, RecordType.EXPENSE, start + 30_000,
            "预记支出", null, emptyList(), account)

        val emissions = Channel<AccountWithBalance>(Channel.UNLIMITED)
        backgroundScope.launch {
            repo.allAccountsWithBalance.collect { emissions.send(it.single()) }
        }
        suspend fun nextBalance() = withContext(Dispatchers.Default) { withTimeout(5000) { emissions.receive() } }
        val before = nextBalance()
        assertEquals(200_00L, before.balanceCents)
        assertEquals(1, before.futureEntryCount)

        testScheduler.advanceTimeBy(60_000L)
        testScheduler.runCurrent()
        val after = nextBalance()
        assertEquals(100_00L, after.balanceCents)
        assertEquals(0, after.futureEntryCount)
    }

    @Test
    fun staleTransferCannotBeDeletedUntilReopened() = runBlocking {
        val from = accountRepo.createAccount("A", "", -1, 1000_00L)
        val to = accountRepo.createAccount("B", "", -1)
        val id = accountRepo.createTransfer(from, to, 100_00L, occurredAt = 1L)
        val opened = accountRepo.getTransfersForAccount(from).first().single()
        val original = checkNotNull(accountRepo.getTransferById(id))
        db.accountTransferDao().update(original.copy(amountCents = 800_00L))
        val error = runCatching { accountRepo.deleteTransfer(opened) }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertEquals(200_00L, accountRepo.getAccountWithBalanceAt(from, 1L)?.balanceCents)
        assertEquals(800_00L, accountRepo.getAccountWithBalanceAt(to, 1L)?.balanceCents)
        accountRepo.deleteTransfer(accountRepo.getTransfersForAccount(from).first().single())
        assertNull(accountRepo.getTransferById(id))
        assertEquals(1000_00L, accountRepo.getAccountWithBalanceAt(from, 1L)?.balanceCents)
        assertEquals(0L, accountRepo.getAccountWithBalanceAt(to, 1L)?.balanceCents)
    }

    @Test
    fun balanceFormulaCombinesInitialRecordsTransfersFeeAndCalibrationAcrossLedgers() = runBlocking {
        val (ledger1, cats) = seedLedgerAndCategories()
        val (expCatId, incCatId) = cats
        val ledger2 = db.ledgerDao().insert(
            LedgerEntity(name = "旅行", icon = "art:ledger_travel", colorArgb = -2, createdAt = 1000L)
        )

        val wechatId = accountRepo.createAccount("微信", "acct:wechat", -1, initialBalanceCents = 1000_00L)
        val bankId = accountRepo.createAccount("银行卡", "acct:bank_card", -2, initialBalanceCents = 5000_00L)

        // 跨两个账本记支/收/不计入
        recordRepo.insertRecord(ledger1, expCatId, 25_00L, RecordType.EXPENSE, 1000L, "午饭", null, emptyList(), accountId = wechatId)
        recordRepo.insertRecord(ledger2, expCatId, 100_00L, RecordType.EXPENSE, 1100L, "门票", null, emptyList(), accountId = wechatId)
        recordRepo.insertRecord(ledger1, incCatId, 200_00L, RecordType.INCOME, 1200L, "红包", null, emptyList(), accountId = wechatId)
        // 不计入统计不影响余额
        recordRepo.insertRecord(ledger1, expCatId, 999_00L, RecordType.EXCLUDE, 1300L, "不计入", null, emptyList(), accountId = wechatId)

        // 银行卡 -> 微信 转账 500 元，手续费 1 元（银行卡扣 501，微信加 500）
        accountRepo.createTransfer(
            fromAccountId = bankId,
            toAccountId = wechatId,
            amountCents = 500_00L,
            feeCents = 1_00L,
            occurredAt = 1400L,
            note = "充值"
        )

        // 预期余额：
        // 微信 = 1000 - 25 - 100 + 200 + 500 = 1575.00
        // 银行卡 = 5000 - 501 = 4499.00
        var map = accountRepo.allAccountsWithBalance.first().associate { it.account.id to it.balanceCents }
        assertEquals(1575_00L, map[wechatId])
        assertEquals(4499_00L, map[bankId])

        // 校准微信到 1550.00 -> 应写入 delta = -25.00
        val delta = accountRepo.calibrateBalance(wechatId, 1550_00L, note = "对账")
        assertEquals(-25_00L, delta)
        map = accountRepo.allAccountsWithBalance.first().associate { it.account.id to it.balanceCents }
        assertEquals(1550_00L, map[wechatId])

        // 相同金额再次校准返回 0，不新增记录
        assertEquals(0L, accountRepo.calibrateBalance(wechatId, 1550_00L))
        val adjustments = accountRepo.getAdjustmentsForAccount(wechatId).first()
        assertEquals(1, adjustments.size)

        // 撤销校准 -> 余额回到 1575.00
        accountRepo.deleteAdjustment(adjustments.first().id)
        map = accountRepo.allAccountsWithBalance.first().associate { it.account.id to it.balanceCents }
        assertEquals(1575_00L, map[wechatId])
    }

    @Test
    fun guardedArchiveAndConditionalDeleteProtectHistoryAndLastActiveAccount() = runBlocking {
        val (ledgerId, cats) = seedLedgerAndCategories()
        val acct1 = accountRepo.createAccount("微信", "acct:wechat", -1)
        val acct2 = accountRepo.createAccount("现金", "acct:cash", -2)

        recordRepo.insertRecord(ledgerId, cats.first, 10_00L, RecordType.EXPENSE, 1000L, "测试", null, emptyList(), accountId = acct1)

        // acct1 有流水引用 -> 不允许删除，允许归档（此时还有 acct2 活跃）
        assertEquals(AccountDeleteResult.HAS_REFERENCES, accountRepo.deleteAccountIfUnused(acct1))
        assertTrue(accountRepo.archiveAccountGuarded(acct1, archived = true))

        // acct2 是最后一个活跃账户 -> 既不能归档也不能删除
        assertFalse(accountRepo.archiveAccountGuarded(acct2, archived = true))
        assertEquals(AccountDeleteResult.LAST_ACTIVE_ACCOUNT, accountRepo.deleteAccountIfUnused(acct2))

        // 恢复 acct1 后，无引用的 acct2 可以直接删除
        assertTrue(accountRepo.archiveAccountGuarded(acct1, archived = false))
        assertEquals(AccountDeleteResult.DELETED, accountRepo.deleteAccountIfUnused(acct2))
        assertEquals(1, db.accountDao().count())
    }

    @Test
    fun backupRoundTripAndLegacyRestoreAndAdaptiveCsv() = runBlocking {
        val prefs = UserPreferences(context)
        prefs.restoreSettings(profile = null, bills = emptyList(), items = emptyList())
        prefs.setAccountModeEnabled(true)
        val (ledgerId, cats) = seedLedgerAndCategories()
        val acct1 = accountRepo.createAccount("微信", "acct:wechat", -1, initialBalanceCents = 200_00L)
        val acct2 = accountRepo.createAccount("银行卡", "acct:bank_card", -2, initialBalanceCents = 3000_00L)

        recordRepo.insertRecord(ledgerId, cats.first, 35_50L, RecordType.EXPENSE, 1700000000000L, "咖啡", null, emptyList(), accountId = acct1)
        accountRepo.createTransfer(acct2, acct1, 100_00L, feeCents = 10L, occurredAt = 1700000500000L, note = "转零钱")
        accountRepo.calibrateBalance(acct1, 260_00L, note = "对账")

        // CSV 在开启账户模式时应包含「账户」列和转账行
        val csvWithAccounts = CsvExport.exportToCsv(db, prefs)
        assertTrue(csvWithAccounts.contains("日期,时间,账本,账户,一级分类,二级分类,类型,金额(元),备注,标签"))
        assertTrue(csvWithAccounts.contains("银行卡→微信"))
        assertTrue(csvWithAccounts.contains("手续费 ¥0.10"))

        // 备份 JSON 全量往返
        val dto = JsonBackup.createBackupDto(db, prefs)
        assertTrue(dto.hasUserData())
        assertEquals(true, dto.accountModeEnabled)
        assertEquals(2, dto.accounts?.size)
        assertEquals(1, dto.accountTransfers?.size)
        assertEquals(1, dto.accountAdjustments?.size)

        val jsonStr = JsonBackup.encodeDto(dto)
        val restoreDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            prefs.setAccountModeEnabled(false)
            val result = JsonBackup.restoreFromJson(restoreDb, jsonStr, prefs)
            result.getOrThrow()
            assertEquals(true, prefs.accountModeEnabled.first())
            assertEquals(2, restoreDb.accountDao().count())
            assertEquals(1, restoreDb.accountTransferDao().count())
            assertEquals(1, restoreDb.accountAdjustmentDao().count())
            val restoredRecord = restoreDb.recordDao().getAllRecords().first().single()
            assertEquals(acct1, restoredRecord.accountId)
            val balances = restoreDb.accountDao().getAllAccountsWithBalanceSync(Long.MAX_VALUE)
                .associate { it.account.id to it.balanceCents }
            assertEquals(mapOf(acct1 to 260_00L, acct2 to 2899_90L), balances)

            // 模拟旧版 v1 备份（去掉 account 字段与 record.accountId）-> 无损恢复并自动关闭账户模式 + 补齐 4 个预置账户
            val legacyObj = JSONObject(jsonStr).apply {
                remove("accountModeEnabled")
                remove("accounts")
                remove("accountTransfers")
                remove("accountAdjustments")
                val recs = getJSONArray("records")
                for (i in 0 until recs.length()) {
                    recs.getJSONObject(i).remove("accountId")
                }
            }
            val legacyRes = JsonBackup.restoreFromJson(restoreDb, legacyObj.toString(), prefs)
            assertTrue(legacyRes.isSuccess)
            assertEquals(false, prefs.accountModeEnabled.first())
            assertEquals(4, restoreDb.accountDao().count())
            assertNull(restoreDb.recordDao().getAllRecords().first().single().accountId)

            // 未开启账户模式且无账户关联/转账时，CSV 保持原 9 列
            val csvLegacy = CsvExport.exportToCsv(restoreDb, prefs)
            assertTrue(csvLegacy.contains("日期,时间,账本,一级分类,二级分类,类型,金额(元),备注,标签"))
            assertFalse(csvLegacy.contains("日期,时间,账本,账户,"))
        } finally {
            restoreDb.close()
        }
    }

    @Test
    fun migrationFromV4ToV5PreservesRecordsAndSeedsPresetAccounts() = runBlocking {
        val dbFile = context.getDatabasePath(migrationDbName)
        dbFile.parentFile?.mkdirs()

        val schemaStream = javaClass.classLoader!!.getResourceAsStream("com.example.jizhang.data.db.AppDatabase/4.json")!!
        val schemaJson = JSONObject(schemaStream.bufferedReader().use { it.readText() })
        val dbObj = schemaJson.getJSONObject("database")
        val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        val entities = dbObj.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val e = entities.getJSONObject(i)
            val tableName = e.getString("tableName")
            rawDb.execSQL(e.getString("createSql").replace("`\${TABLE_NAME}`", "`$tableName`"))
            val indices = e.optJSONArray("indices")
            if (indices != null) {
                for (j in 0 until indices.length()) {
                    rawDb.execSQL(indices.getJSONObject(j).getString("createSql").replace("`\${TABLE_NAME}`", "`$tableName`"))
                }
            }
        }
        rawDb.version = 4
        rawDb.execSQL("INSERT INTO ledgers VALUES (1, '日常', 'art:ledger_daily', -1, 0, 0, 1000)")
        rawDb.execSQL("INSERT INTO categories VALUES (10, NULL, '餐饮', 'art:food', -1, 0, 0, 0, 1)")
        rawDb.execSQL("INSERT INTO records VALUES (100, 1, 10, 2850, 0, 1700000000000, '老流水', NULL, 1000, 1000, NULL, NULL)")
        rawDb.close()

        val upgraded = Room.databaseBuilder(context, AppDatabase::class.java, migrationDbName)
            .addMigrations(AppDatabase.MIGRATION_4_5)
            .build()
        try {
            val recs = upgraded.recordDao().getAllRecords().first()
            assertEquals(1, recs.size)
            assertEquals(2850L, recs[0].amountCents)
            assertNull(recs[0].accountId)

            val accounts = upgraded.accountDao().getAllAccounts().first()
            assertEquals(4, accounts.size)
            assertEquals(listOf("微信", "支付宝", "银行卡", "现金"), accounts.map { it.name })
        } finally {
            upgraded.close()
        }
    }

    @Test
    fun duplicateIconKeysAndSingleCharBadgeDistinguishMultipleBankCards() {
        val accounts = listOf(
            "acct:wechat" to "微信",
            "acct:alipay" to "支付宝",
            "acct:bank_card" to "招商银行",
            "acct:bank_card" to "工商银行",
            "acct:cash" to "现金"
        )
        val dupKeys = AccountIconCatalog.duplicateIconKeys(accounts)
        assertEquals(setOf("acct:bank_card"), dupKeys)
        assertEquals("招", AccountIconCatalog.badgeInitial("招商银行"))
        assertEquals("工", AccountIconCatalog.badgeInitial(" 工商银行 "))
        assertNull(AccountIconCatalog.badgeInitial("   "))

        // 选用 5 种不同配色的银行卡图标时，各自独立不触发重复图标角标
        val distinctBankCards = listOf(
            "acct:bank_card" to "农行",
            "acct:bank_card_coral" to "招行",
            "acct:bank_card_teal" to "建行",
            "acct:bank_card_amber" to "工行",
            "acct:bank_card_violet" to "光大"
        )
        assertTrue(AccountIconCatalog.duplicateIconKeys(distinctBankCards).isEmpty())
        assertEquals(16, AccountIconCatalog.allEntries.size)
    }

    @Test
    fun disablingIdentityModeResetsModeToUnsetWhilePreservingConfig() = runBlocking {
        val prefs = UserPreferences(context)
        val configured = UserProfile(
            mode = UserIdentityMode.CAREER,
            monthlyAllowanceCents = 2500_00L,
            grossSalaryCents = 15000_00L,
            salaryDayOfMonth = 15
        )
        prefs.saveUserProfile(configured)
        assertEquals(UserIdentityMode.CAREER, prefs.userProfile.first().mode)

        // 手动关闭身份模式后，mode 回到 UNSET，其余已填金额配置完整保留
        val current = prefs.userProfile.first()
        prefs.saveUserProfile(current.copy(mode = UserIdentityMode.UNSET))

        val afterDisable = prefs.userProfile.first()
        assertEquals(UserIdentityMode.UNSET, afterDisable.mode)
        assertEquals(15000_00L, afterDisable.grossSalaryCents)
        assertEquals(2500_00L, afterDisable.monthlyAllowanceCents)
        assertEquals(15, afterDisable.salaryDayOfMonth)
    }

    @Test
    fun futureExpenseExcludedFromDisplayBalanceAndCalibrationWithoutBogusAdjustment() = runBlocking {
        val (ledgerId, cats) = seedLedgerAndCategories()
        val acctId = accountRepo.createAccount("工资卡", "acct:bank_card", -1, initialBalanceCents = 1000_00L)
        val now = System.currentTimeMillis()
        val tomorrow = now + 86_400_000L

        // 预记明天支出 ¥200
        recordRepo.insertRecord(
            ledgerId = ledgerId,
            categoryId = cats.first,
            amountCents = 200_00L,
            type = RecordType.EXPENSE,
            occurredAt = tomorrow,
            note = "明日预定扣款",
            imagePath = null,
            tagIds = emptyList(),
            accountId = acctId
        )

        // 今天展示的当前余额仍为 ¥1,000，且标注存在 1 笔未来预记 (-¥200)
        val todayBalance = accountRepo.allAccountsWithBalance.first().single { it.account.id == acctId }
        assertEquals(1000_00L, todayBalance.balanceCents)
        assertEquals(-200_00L, todayBalance.futureDeltaCents)
        assertEquals(1, todayBalance.futureEntryCount)
        assertTrue(todayBalance.hasFutureEntries)

        // 今天按真实余额 ¥1,000 校准 -> 差额为 0，绝不写入 +¥200 的虚假调整
        assertEquals(0L, accountRepo.calibrateBalance(acctId, 1000_00L, occurredAt = now))
        assertTrue(accountRepo.getAdjustmentsForAccount(acctId).first().isEmpty())

        // 今天按真实余额 ¥950 校准 -> 仅写入 -¥50 调整，明天扣款后账户自然为 ¥750
        assertEquals(-50_00L, accountRepo.calibrateBalance(acctId, 950_00L, occurredAt = now))
        val tomorrowAfterDue = accountRepo.getAccountWithBalanceAt(acctId, asOf = tomorrow + 1000L)!!
        assertEquals(750_00L, tomorrowAfterDue.balanceCents)
        assertEquals(0, tomorrowAfterDue.futureEntryCount)
    }

    @Test
    fun updatingRecordAmountAndRefreshingBalancesAfterClockAdvancesReflectImmediately() = runBlocking {
        val (ledgerId, cats) = seedLedgerAndCategories()
        var currentNow = 1_700_000_000_000L
        val clockRepo = AccountRepo(
            db,
            db.accountDao(),
            db.accountTransferDao(),
            db.accountAdjustmentDao(),
            db.recordDao(),
            nowProvider = { currentNow }
        )
        val acctId = clockRepo.createAccount("微信", "acct:wechat", -1, initialBalanceCents = 1000_00L)

        // 插入一笔当前支出 ¥100 与一笔未来预记支出 ¥300
        val recId = recordRepo.insertRecord(
            ledgerId = ledgerId,
            categoryId = cats.first,
            amountCents = 100_00L,
            type = RecordType.EXPENSE,
            occurredAt = currentNow - 1000L,
            note = "当下支出",
            imagePath = null,
            tagIds = emptyList(),
            accountId = acctId
        )
        recordRepo.insertRecord(
            ledgerId = ledgerId,
            categoryId = cats.first,
            amountCents = 300_00L,
            type = RecordType.EXPENSE,
            occurredAt = currentNow + 3_600_000L,
            note = "1小时后扣款",
            imagePath = null,
            tagIds = emptyList(),
            accountId = acctId
        )

        val initial = clockRepo.allAccountsWithBalance.first().single { it.account.id == acctId }
        assertEquals(900_00L, initial.balanceCents)
        assertEquals(-300_00L, initial.futureDeltaCents)
        assertEquals(1, initial.futureEntryCount)

        // 仅修改既有流水金额（总行数不变）：余额必须同步刷新为 ¥750
        recordRepo.updateRecord(
            recordId = recId,
            ledgerId = ledgerId,
            categoryId = cats.first,
            amountCents = 250_00L,
            type = RecordType.EXPENSE,
            occurredAt = currentNow - 1000L,
            note = "改大金额",
            imagePath = null,
            tagIds = emptyList(),
            accountId = acctId
        )
        val afterUpdate = clockRepo.allAccountsWithBalance.first().single { it.account.id == acctId }
        assertEquals(750_00L, afterUpdate.balanceCents)

        // 时间推进越过未来预记并触发 refreshBalances() -> 扣款自动计入当前余额（¥450）
        currentNow += 7_200_000L
        clockRepo.refreshBalances()
        val afterClockAdvance = clockRepo.allAccountsWithBalance.first().single { it.account.id == acctId }
        assertEquals(450_00L, afterClockAdvance.balanceCents)
        assertEquals(0L, afterClockAdvance.futureDeltaCents)
        assertEquals(0, afterClockAdvance.futureEntryCount)
    }
}
