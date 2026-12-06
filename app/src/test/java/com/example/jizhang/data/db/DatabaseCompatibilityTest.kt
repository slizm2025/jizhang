package com.example.jizhang.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import com.example.jizhang.data.backup.JsonBackup
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.entity.BudgetEntity
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordTagEntity
import com.example.jizhang.data.db.entity.TagEntity
import com.example.jizhang.data.durable.DurableItem
import com.example.jizhang.data.profile.UserIdentityMode
import com.example.jizhang.data.profile.UserProfile
import com.example.jizhang.data.recurring.RecurringBill
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class DatabaseCompatibilityTest {

    private lateinit var context: Context
    private val dbName = "test_compat.db"

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(dbName)
    }

    private fun readSchemaJson(version: Int): JSONObject {
        val resourcePath = "com.example.jizhang.data.db.AppDatabase/$version.json"
        val inputStream = javaClass.classLoader?.getResourceAsStream(resourcePath)
            ?: throw IllegalStateException("Resource not found: $resourcePath")
        val content = inputStream.bufferedReader().use { it.readText() }
        return JSONObject(content)
    }

    private fun createDatabaseFromSchema(dbFile: File, version: Int): SQLiteDatabase {
        if (dbFile.exists()) {
            dbFile.delete()
        }
        val db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        val schemaObj = readSchemaJson(version)
        val dbObj = schemaObj.getJSONObject("database")

        val entities = dbObj.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val tableName = entity.getString("tableName")
            val createSql = entity.getString("createSql").replace("`\${TABLE_NAME}`", "`$tableName`")
            db.execSQL(createSql)

            val indices = entity.optJSONArray("indices")
            if (indices != null) {
                for (j in 0 until indices.length()) {
                    val index = indices.getJSONObject(j)
                    val indexSql = index.getString("createSql").replace("`\${TABLE_NAME}`", "`$tableName`")
                    db.execSQL(indexSql)
                }
            }
        }

        val setupQueries = dbObj.optJSONArray("setupQueries")
        if (setupQueries != null) {
            for (i in 0 until setupQueries.length()) {
                db.execSQL(setupQueries.getString(i))
            }
        }

        db.version = version
        return db
    }

    @Test
    fun testMigrationFromV1ToV3WithDataIntegrity() = runBlocking {
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // 1. 在 v1 结构下灌入历史数据
        val dbV1 = createDatabaseFromSchema(dbFile, 1)

        // 插入账本（包含归档与非归档）
        dbV1.execSQL("INSERT INTO ledgers (id, name, icon, colorArgb, archived, sortOrder, createdAt) VALUES (1, '默认账本', '💰', -1, 0, 0, 1000)")
        dbV1.execSQL("INSERT INTO ledgers (id, name, icon, colorArgb, archived, sortOrder, createdAt) VALUES (2, '装修归档', '🏠', -2, 1, 1, 2000)")

        // 插入分类（包括隐藏与预设）
        dbV1.execSQL("INSERT INTO categories (id, parentId, name, icon, colorArgb, type, sortOrder, hidden, isPreset) VALUES (10, NULL, '餐饮', '🍔', -3, 0, 0, 0, 1)")
        dbV1.execSQL("INSERT INTO categories (id, parentId, name, icon, colorArgb, type, sortOrder, hidden, isPreset) VALUES (11, 10, '午餐', '🍱', -3, 0, 0, 0, 1)")
        dbV1.execSQL("INSERT INTO categories (id, parentId, name, icon, colorArgb, type, sortOrder, hidden, isPreset) VALUES (20, NULL, '隐藏分类', '🔒', -4, 0, 1, 1, 0)")

        // 插入标签
        dbV1.execSQL("INSERT INTO tags (id, name, colorArgb, sortOrder, createdAt) VALUES (100, '报销', -5, 0, 1000)")
        dbV1.execSQL("INSERT INTO tags (id, name, colorArgb, sortOrder, createdAt) VALUES (101, '出差', -6, 1, 1000)")

        // 插入记录（含 EXCLUDE = 2 类型，imagePath，大额 Long 金额）
        val largeAmount = 9876543210123L
        dbV1.execSQL(
            "INSERT INTO records (id, ledgerId, categoryId, amountCents, type, occurredAt, note, imagePath, createdAt, updatedAt) " +
                    "VALUES (1000, 1, 11, $largeAmount, 0, 1700000000000, '普通支出', '/images/rec1.jpg', 1700000000000, 1700000000000)"
        )
        dbV1.execSQL(
            "INSERT INTO records (id, ledgerId, categoryId, amountCents, type, occurredAt, note, imagePath, createdAt, updatedAt) " +
                    "VALUES (1001, 2, 20, 50000, 2, 1700000001000, '不计入统计记录', NULL, 1700000001000, 1700000001000)"
        )

        // 插入标签关联
        dbV1.execSQL("INSERT INTO record_tags (recordId, tagId) VALUES (1000, 100)")
        dbV1.execSQL("INSERT INTO record_tags (recordId, tagId) VALUES (1000, 101)")

        // 插入 v1 预算：
        // v1 中 ledgerId 与 categoryId 均为 nullable
        // 预算1: ledgerId = null (跨账本), categoryId = null (总预算) -> v3 迁移后应转化为 0, 0
        dbV1.execSQL("INSERT INTO budgets (id, ledgerId, categoryId, yearMonth, amountCents) VALUES (1, NULL, NULL, 202608, 100000)")
        // 预算2: ledgerId = 1, categoryId = null -> v3 迁移后应转化为 1, 0
        dbV1.execSQL("INSERT INTO budgets (id, ledgerId, categoryId, yearMonth, amountCents) VALUES (2, 1, NULL, 202608, 50000)")
        // 预算3: ledgerId = 1, categoryId = 11 -> v3 迁移后应为 1, 11
        dbV1.execSQL("INSERT INTO budgets (id, ledgerId, categoryId, yearMonth, amountCents) VALUES (3, 1, 11, 202608, 20000)")

        dbV1.close()

        // 2. 使用 Room 打开数据库，执行 MIGRATION_1_2, MIGRATION_2_3 升至 v3
        val appDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5)
            .build()

        // 3. 验证历史数据完整保留与 ID 关系
        val ledgers = appDb.ledgerDao().getAllLedgers().first()
        assertEquals(2, ledgers.size)
        val ledger1 = ledgers.find { it.id == 1L }!!
        assertEquals("默认账本", ledger1.name)
        assertEquals(false, ledger1.archived)
        val ledger2 = ledgers.find { it.id == 2L }!!
        assertEquals("装修归档", ledger2.name)
        assertEquals(true, ledger2.archived)

        val categories = appDb.categoryDao().getAllCategories().first()
        assertEquals(3, categories.size)
        val hiddenCat = categories.find { it.id == 20L }!!
        assertEquals(true, hiddenCat.hidden)
        val subCat = categories.find { it.id == 11L }!!
        assertEquals(10L, subCat.parentId)

        val tags = appDb.tagDao().getAllTags().first()
        assertEquals(2, tags.size)

        val records = appDb.recordDao().getAllRecords().first()
        assertEquals(2, records.size)
        val rec1 = records.find { it.id == 1000L }!!
        assertEquals(largeAmount, rec1.amountCents)
        assertEquals("/images/rec1.jpg", rec1.imagePath)
        assertEquals(0, rec1.type)

        val rec2 = records.find { it.id == 1001L }!!
        assertEquals(2, rec2.type) // EXCLUDE

        val recordTags = appDb.recordTagDao().getAllRecordTags()
        assertEquals(2, recordTags.size)
        assertTrue(recordTags.any { it.recordId == 1000L && it.tagId == 100L })
        assertTrue(recordTags.any { it.recordId == 1000L && it.tagId == 101L })

        // 验证预算哨兵转换：ledgerId null -> 0, categoryId null -> 0
        val budgets = appDb.budgetDao().getAllBudgets().first()
        assertEquals(3, budgets.size)
        val bGlobal = budgets.find { it.id == 1L }!!
        assertEquals(0L, bGlobal.ledgerId)
        assertEquals(0L, bGlobal.categoryId)
        assertEquals(202608, bGlobal.yearMonth)
        assertEquals(100000L, bGlobal.amountCents)

        val bLedger = budgets.find { it.id == 2L }!!
        assertEquals(1L, bLedger.ledgerId)
        assertEquals(0L, bLedger.categoryId)

        val bCategory = budgets.find { it.id == 3L }!!
        assertEquals(1L, bCategory.ledgerId)
        assertEquals(11L, bCategory.categoryId)

        appDb.close()
    }

    @Test
    fun testMigrationFromV2ToV3WithDataIntegrity() = runBlocking {
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // 1. 在 v2 结构下灌入数据（v2 中 ledgerId NOT NULL, categoryId nullable）
        val dbV2 = createDatabaseFromSchema(dbFile, 2)

        dbV2.execSQL("INSERT INTO ledgers (id, name, icon, colorArgb, archived, sortOrder, createdAt) VALUES (1, '个人账本', '💰', -1, 0, 0, 1000)")
        dbV2.execSQL("INSERT INTO categories (id, parentId, name, icon, colorArgb, type, sortOrder, hidden, isPreset) VALUES (10, NULL, '餐饮', '🍔', -3, 0, 0, 0, 1)")
        dbV2.execSQL("INSERT INTO tags (id, name, colorArgb, sortOrder, createdAt) VALUES (50, '标签1', -1, 0, 1000)")
        dbV2.execSQL("INSERT INTO records (id, ledgerId, categoryId, amountCents, type, occurredAt, note, imagePath, createdAt, updatedAt) VALUES (500, 1, 10, 8888, 0, 1000, '备注', 'img/test.png', 1000, 1000)")
        dbV2.execSQL("INSERT INTO record_tags (recordId, tagId) VALUES (500, 50)")

        // v2 预算：ledgerId 已经为 0，categoryId 仍可能为 NULL
        dbV2.execSQL("INSERT INTO budgets (id, ledgerId, categoryId, yearMonth, amountCents) VALUES (1, 0, NULL, 202609, 300000)")
        dbV2.execSQL("INSERT INTO budgets (id, ledgerId, categoryId, yearMonth, amountCents) VALUES (2, 1, 10, 202609, 60000)")

        dbV2.close()

        // 2. 打开 v3
        val appDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5)
            .build()

        val budgets = appDb.budgetDao().getAllBudgets().first()
        assertEquals(2, budgets.size)
        val b1 = budgets.find { it.id == 1L }!!
        assertEquals(0L, b1.ledgerId)
        assertEquals(0L, b1.categoryId) // categoryId NULL 转换为 0

        val b2 = budgets.find { it.id == 2L }!!
        assertEquals(1L, b2.ledgerId)
        assertEquals(10L, b2.categoryId)

        appDb.close()
    }

    @Test
    fun v3UpgradePreservesExistingDataAndSettings() = runBlocking {
        val prefs = UserPreferences(context)
        val profile = UserProfile(mode = UserIdentityMode.STUDENT, monthlyAllowanceCents = 187_600)
        val recurring = RecurringBill(id = "rent", title = "房租", amountCents = 130_000, ledgerId = 42,
            categoryId = 12, nextDueEpochDay = 21_100, recordedCount = 3, recordedTotalCents = 400_000)
        val durable = DurableItem(id = "camera", name = "相机", purchasePriceCents = 450_000,
            purchaseEpochDay = 20_000, useCount = 18, extraCostCents = 5_000)
        prefs.restoreSettings(profile, listOf(recurring), listOf(durable))
        prefs.setCurrentLedgerId(42L)

        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        createDatabaseFromSchema(dbFile, 3).use { db ->
            db.execSQL("INSERT INTO ledgers VALUES (42, '家用', 'A', -1, 0, 3, 50)")
            db.execSQL("INSERT INTO ledgers VALUES (43, '旧账本', 'B', -2, 1, 4, 51)")
            db.execSQL("INSERT INTO categories VALUES (11, NULL, '生活', 'C', -3, 0, 2, 0, 1)")
            db.execSQL("INSERT INTO categories VALUES (12, 11, '隐藏子分类', 'D', -4, 0, 7, 1, 0)")
            db.execSQL("INSERT INTO tags VALUES (9, '报销', -9, 3, 60)")
            db.execSQL("INSERT INTO records VALUES (70, 42, 12, 130000, 0, 1000, '房租 [周期自动]', 'receipts/old.jpg', 1010, 1020)")
            db.execSQL("INSERT INTO records VALUES (71, 43, 12, 50, 2, 1100, '归档流水', NULL, 1110, 1120)")
            db.execSQL("INSERT INTO record_tags VALUES (70, 9)")
            db.execSQL("INSERT INTO budgets VALUES (7, 0, 11, 202612, 320000)")
            db.execSQL("INSERT INTO budgets VALUES (8, 42, 0, 202612, 240000)")
        }

        val upgraded = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5).build()
        try {
            val backup = JsonBackup.createBackupDto(upgraded, prefs)
            assertEquals(listOf(LedgerEntity(42, "家用", "A", -1, false, 3, 50),
                LedgerEntity(43, "旧账本", "B", -2, true, 4, 51)), backup.ledgers)
            assertEquals(listOf(CategoryEntity(11, null, "生活", "C", -3, 0, 2, false, true),
                CategoryEntity(12, 11, "隐藏子分类", "D", -4, 0, 7, true, false)), backup.categories)
            assertEquals(listOf(TagEntity(9, "报销", -9, 3, 60)), backup.tags)
            assertEquals(listOf(
                RecordEntity(70, 42, 12, 130_000, 0, 1000, "房租 [周期自动]", "receipts/old.jpg", 1010, 1020),
                RecordEntity(71, 43, 12, 50, 2, 1100, "归档流水", null, 1110, 1120)
            ), backup.records.sortedBy { it.id })
            assertEquals(listOf(RecordTagEntity(70, 9)), backup.recordTags)
            assertEquals(listOf(BudgetEntity(7, 0, 11, 202612, 320_000),
                BudgetEntity(8, 42, 0, 202612, 240_000)), backup.budgets.sortedBy { it.id })
            assertEquals(profile, backup.userProfile)
            assertEquals(listOf(recurring), backup.recurringBills)
            assertEquals(listOf(durable), backup.durableItems)
            assertEquals(42L, prefs.currentLedgerId.first())
            assertEquals(130_000L, upgraded.recordDao().recurringExpense(0, 2000).first())
        } finally {
            upgraded.close()
        }
    }

    @Test
    fun testJsonBackupRoundTripFullFidelity() = runBlocking {
        val appDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        // 准备丰富的数据集：归档账本、隐藏分类、EXCLUDE记录(type=2)、图片路径、大额Long金额、标签关联
        val ledgerActive = LedgerEntity(id = 1, name = "日常生活", icon = "💳", colorArgb = 0xFF123456.toInt(), archived = false, sortOrder = 0, createdAt = 1000L)
        val ledgerArchived = LedgerEntity(id = 2, name = "旧年旅行", icon = "✈️", colorArgb = 0xFF654321.toInt(), archived = true, sortOrder = 1, createdAt = 2000L)
        appDb.ledgerDao().insertAll(listOf(ledgerActive, ledgerArchived))

        val parentCat = CategoryEntity(id = 10, parentId = null, name = "餐饮支出", icon = "🍽️", colorArgb = -100, type = 0, sortOrder = 0, hidden = false, isPreset = true)
        val subCat = CategoryEntity(id = 11, parentId = 10, name = "外卖夜宵", icon = "🍜", colorArgb = -100, type = 0, sortOrder = 1, hidden = false, isPreset = false)
        val hiddenCat = CategoryEntity(id = 20, parentId = null, name = "私密隐蔽", icon = "🤐", colorArgb = -200, type = 1, sortOrder = 2, hidden = true, isPreset = false)
        appDb.categoryDao().insertAll(listOf(parentCat, subCat, hiddenCat))

        val tagA = TagEntity(id = 101, name = "工作报销", colorArgb = -300, sortOrder = 0, createdAt = 1000L)
        val tagB = TagEntity(id = 102, name = "冲动消费", colorArgb = -400, sortOrder = 1, createdAt = 1100L)
        appDb.tagDao().insertAll(listOf(tagA, tagB))

        val largeAmount = 9999999999999L
        val rec1 = RecordEntity(
            id = 1001,
            ledgerId = 1,
            categoryId = 11,
            amountCents = largeAmount,
            type = 0,
            occurredAt = 1700000000000L,
            note = "豪华大餐",
            imagePath = "receipts/dinner_2026.jpg",
            createdAt = 1700000000000L,
            updatedAt = 1700000000000L
        )
        val rec2 = RecordEntity(
            id = 1002,
            ledgerId = 2,
            categoryId = 20,
            amountCents = 88888L,
            type = 2, // EXCLUDE 不计入统计
            occurredAt = 1700000100000L,
            note = "不计入流水",
            imagePath = null,
            createdAt = 1700000100000L,
            updatedAt = 1700000100000L
        )
        appDb.recordDao().insertAll(listOf(rec1, rec2))

        val rt1 = RecordTagEntity(recordId = 1001, tagId = 101)
        val rt2 = RecordTagEntity(recordId = 1001, tagId = 102)
        appDb.recordTagDao().insertAll(listOf(rt1, rt2))

        val budgetTotal = BudgetEntity(id = 1, ledgerId = 0, categoryId = 0, yearMonth = 202610, amountCents = 500000L)
        val budgetCat = BudgetEntity(id = 2, ledgerId = 1, categoryId = 11, yearMonth = 202610, amountCents = 150000L)
        appDb.budgetDao().insertAll(listOf(budgetTotal, budgetCat))

        // 执行导出 JSON
        val backupJson = JsonBackup.createBackupJson(appDb)
        assertNotNull(backupJson)
        assertTrue(backupJson.contains("豪华大餐"))
        assertTrue(backupJson.contains("9999999999999"))
        assertTrue(backupJson.contains("receipts/dinner_2026.jpg"))

        // 创建新数据库并进行恢复
        val restoreDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val restoreResult = JsonBackup.restoreFromJson(restoreDb, backupJson)
        assertTrue(restoreResult.isSuccess)

        // 逐项断言恢复后的保真度
        val restoredLedgers = restoreDb.ledgerDao().getAllLedgers().first()
        assertEquals(2, restoredLedgers.size)
        assertEquals(ledgerActive, restoredLedgers.find { it.id == 1L })
        assertEquals(ledgerArchived, restoredLedgers.find { it.id == 2L })

        val restoredCategories = restoreDb.categoryDao().getAllCategories().first()
        assertEquals(3, restoredCategories.size)
        assertEquals(parentCat, restoredCategories.find { it.id == 10L })
        assertEquals(subCat, restoredCategories.find { it.id == 11L })
        assertEquals(hiddenCat, restoredCategories.find { it.id == 20L })
        assertEquals(true, restoredCategories.find { it.id == 20L }?.hidden)

        val restoredTags = restoreDb.tagDao().getAllTags().first()
        assertEquals(2, restoredTags.size)
        assertEquals(tagA, restoredTags.find { it.id == 101L })
        assertEquals(tagB, restoredTags.find { it.id == 102L })

        val restoredRecords = restoreDb.recordDao().getAllRecords().first()
        assertEquals(2, restoredRecords.size)
        val restoredRec1 = restoredRecords.find { it.id == 1001L }!!
        assertEquals(largeAmount, restoredRec1.amountCents)
        assertEquals("receipts/dinner_2026.jpg", restoredRec1.imagePath)
        assertEquals(0, restoredRec1.type)

        val restoredRec2 = restoredRecords.find { it.id == 1002L }!!
        assertEquals(2, restoredRec2.type) // EXCLUDE 保留
        assertEquals(null, restoredRec2.imagePath)

        val restoredRecordTags = restoreDb.recordTagDao().getAllRecordTags()
        assertEquals(2, restoredRecordTags.size)
        assertTrue(restoredRecordTags.contains(rt1))
        assertTrue(restoredRecordTags.contains(rt2))

        val restoredBudgets = restoreDb.budgetDao().getAllBudgets().first()
        assertEquals(2, restoredBudgets.size)
        assertEquals(budgetTotal, restoredBudgets.find { it.id == 1L })
        assertEquals(budgetCat, restoredBudgets.find { it.id == 2L })

        appDb.close()
        restoreDb.close()
    }

    @Test
    fun testJsonBackupRestoreWithLegacyNullableBudgetsAndDeduplication() = runBlocking {
        val appDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        // 准备已有数据（验证现有流水保真）
        val ledger = LedgerEntity(id = 1, name = "默认账本", icon = "💰", colorArgb = -1, archived = false, sortOrder = 0, createdAt = 1000L)
        appDb.ledgerDao().insertAll(listOf(ledger))

        val cat = CategoryEntity(id = 10, parentId = null, name = "餐饮", icon = "🍔", colorArgb = -2, type = 0, sortOrder = 0, hidden = false, isPreset = true)
        appDb.categoryDao().insertAll(listOf(cat))

        val tag = TagEntity(id = 100, name = "标签", colorArgb = -3, sortOrder = 0, createdAt = 1000L)
        appDb.tagDao().insertAll(listOf(tag))

        val record = RecordEntity(
            id = 501,
            ledgerId = 1,
            categoryId = 10,
            amountCents = 1234567890123L,
            type = 0,
            occurredAt = 1700000000000L,
            note = "保真流水记录",
            imagePath = "/data/img.png",
            createdAt = 1700000000000L,
            updatedAt = 1700000000000L
        )
        appDb.recordDao().insertAll(listOf(record))
        appDb.recordTagDao().insertAll(listOf(RecordTagEntity(501, 100)))

        // 构造基础 JSON
        val exportedJson = JsonBackup.createBackupJson(appDb)
        val jsonRoot = JSONObject(exportedJson)

        // 用 org.json 将 budgets 替换为旧版含 null 的历史结构与重复项
        // 覆盖用例：
        // 1. id: 1, ledgerId: null, categoryId: null, yearMonth: 202608, amountCents: 100000
        // 2. id: 2, 同 key (null, null, 202608), amountCents: 200000 (更新，重复应保留最大 id: 2)
        // 3. id: 3, ledgerId: 1, categoryId: null, yearMonth: 202608, amountCents: 300000 (v1/v2 nullable 分类预算，转换后 categoryId=0)
        val legacyBudgets = JSONArray()

        val b1 = JSONObject().apply {
            put("id", 1L)
            put("ledgerId", JSONObject.NULL)
            put("categoryId", JSONObject.NULL)
            put("yearMonth", 202608)
            put("amountCents", 100000L)
        }
        val b2 = JSONObject().apply {
            put("id", 2L)
            put("ledgerId", JSONObject.NULL)
            put("categoryId", JSONObject.NULL)
            put("yearMonth", 202608)
            put("amountCents", 200000L)
        }
        val b3 = JSONObject().apply {
            put("id", 3L)
            put("ledgerId", 1L)
            put("categoryId", JSONObject.NULL)
            put("yearMonth", 202608)
            put("amountCents", 300000L)
        }

        legacyBudgets.put(b1)
        legacyBudgets.put(b2)
        legacyBudgets.put(b3)

        jsonRoot.put("budgets", legacyBudgets)
        val modifiedJsonStr = jsonRoot.toString()

        // 执行恢复
        val restoreDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val restoreResult = JsonBackup.restoreFromJson(restoreDb, modifiedJsonStr)
        assertTrue(restoreResult.isSuccess)

        // 验证流水等现有数据保真
        val restoredRecords = restoreDb.recordDao().getAllRecords().first()
        assertEquals(1, restoredRecords.size)
        val resRecord = restoredRecords[0]
        assertEquals(501L, resRecord.id)
        assertEquals(1234567890123L, resRecord.amountCents)
        assertEquals("/data/img.png", resRecord.imagePath)
        assertEquals("保真流水记录", resRecord.note)

        val restoredTags = restoreDb.recordTagDao().getAllRecordTags()
        assertEquals(1, restoredTags.size)
        assertEquals(501L, restoredTags[0].recordId)
        assertEquals(100L, restoredTags[0].tagId)

        // 验证预算转换与去重：
        // b1 (id:1) 与 b2 (id:2) 同为 ledgerId=0, categoryId=0, 202608 -> 重复保留最大 id (id:2, amount: 200000)
        // b3 (id:3) ledgerId=1, categoryId=0, 202608 -> 转换为 ledgerId=1, categoryId=0, amount: 300000
        val budgets = restoreDb.budgetDao().getAllBudgets().first()
        assertEquals(2, budgets.size)

        val totalBudget = budgets.find { it.ledgerId == 0L && it.categoryId == 0L }
        assertNotNull(totalBudget)
        assertEquals(2L, totalBudget?.id)
        assertEquals(200000L, totalBudget?.amountCents)

        val ledgerBudget = budgets.find { it.ledgerId == 1L && it.categoryId == 0L }
        assertNotNull(ledgerBudget)
        assertEquals(3L, ledgerBudget?.id)
        assertEquals(300000L, ledgerBudget?.amountCents)

        appDb.close()
        restoreDb.close()
    }
}
