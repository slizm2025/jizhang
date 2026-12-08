package com.example.jizhang.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.migration.Migration
import com.example.jizhang.data.backup.BackupRestore
import com.example.jizhang.data.db.dao.AccountAdjustmentDao
import com.example.jizhang.data.db.dao.AccountDao
import com.example.jizhang.data.db.dao.AccountTransferDao
import com.example.jizhang.data.db.dao.BudgetDao
import com.example.jizhang.data.db.dao.CategoryDao
import com.example.jizhang.data.db.dao.LedgerDao
import com.example.jizhang.data.db.dao.RecordDao
import com.example.jizhang.data.db.dao.RecordTagDao
import com.example.jizhang.data.db.dao.TagDao
import com.example.jizhang.data.db.entity.AccountAdjustmentEntity
import com.example.jizhang.data.db.entity.AccountEntity
import com.example.jizhang.data.db.entity.AccountTransferEntity
import com.example.jizhang.data.db.entity.BudgetEntity
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordTagEntity
import com.example.jizhang.data.db.entity.TagEntity
import com.example.jizhang.data.preset.PresetAccounts
import com.example.jizhang.data.preset.PresetCategories

@Database(
    entities = [
        LedgerEntity::class,
        CategoryEntity::class,
        RecordEntity::class,
        TagEntity::class,
        RecordTagEntity::class,
        BudgetEntity::class,
        AccountEntity::class,
        AccountTransferEntity::class,
        AccountAdjustmentEntity::class
    ],
    version = 5,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao
    abstract fun categoryDao(): CategoryDao
    abstract fun recordDao(): RecordDao
    abstract fun tagDao(): TagDao
    abstract fun recordTagDao(): RecordTagDao
    abstract fun budgetDao(): BudgetDao
    abstract fun accountDao(): AccountDao
    abstract fun accountTransferDao(): AccountTransferDao
    abstract fun accountAdjustmentDao(): AccountAdjustmentDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    DELETE FROM budgets
                    WHERE id NOT IN (
                        SELECT MAX(id) FROM budgets
                        GROUP BY COALESCE(ledgerId, 0), categoryId, yearMonth
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE TABLE budgets_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        ledgerId INTEGER NOT NULL,
                        categoryId INTEGER,
                        yearMonth INTEGER NOT NULL,
                        amountCents INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("""
                    INSERT INTO budgets_new(id, ledgerId, categoryId, yearMonth, amountCents)
                    SELECT id, COALESCE(ledgerId, 0), categoryId, yearMonth, amountCents FROM budgets
                """.trimIndent())
                db.execSQL("DROP TABLE budgets")
                db.execSQL("ALTER TABLE budgets_new RENAME TO budgets")
                db.execSQL("CREATE UNIQUE INDEX index_budgets_ledgerId_categoryId_yearMonth ON budgets(ledgerId, categoryId, yearMonth)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE records ADD COLUMN recurringOccurrence TEXT")
                db.execSQL("ALTER TABLE records ADD COLUMN recurringAuto INTEGER")
                db.execSQL("CREATE UNIQUE INDEX index_records_recurringOccurrence ON records(recurringOccurrence)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE records ADD COLUMN accountId INTEGER")
                db.execSQL("CREATE INDEX index_records_accountId_occurredAt ON records(accountId, occurredAt)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS accounts (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        icon TEXT NOT NULL,
                        colorArgb INTEGER NOT NULL,
                        initialBalanceCents INTEGER NOT NULL,
                        includeInTotal INTEGER NOT NULL,
                        archived INTEGER NOT NULL,
                        sortOrder INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                """.trimIndent())

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS account_transfers (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        fromAccountId INTEGER NOT NULL,
                        toAccountId INTEGER NOT NULL,
                        amountCents INTEGER NOT NULL,
                        feeCents INTEGER NOT NULL,
                        occurredAt INTEGER NOT NULL,
                        note TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX index_account_transfers_fromAccountId ON account_transfers(fromAccountId)")
                db.execSQL("CREATE INDEX index_account_transfers_toAccountId ON account_transfers(toAccountId)")
                db.execSQL("CREATE INDEX index_account_transfers_occurredAt ON account_transfers(occurredAt)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS account_adjustments (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        accountId INTEGER NOT NULL,
                        deltaCents INTEGER NOT NULL,
                        occurredAt INTEGER NOT NULL,
                        note TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX index_account_adjustments_accountId_occurredAt ON account_adjustments(accountId, occurredAt)")

                val now = System.currentTimeMillis()
                val presets = PresetAccounts.getDefaultAccounts(now)
                for (acct in presets) {
                    db.execSQL(
                        "INSERT INTO accounts (name, icon, colorArgb, initialBalanceCents, includeInTotal, archived, sortOrder, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                        arrayOf(
                            acct.name,
                            acct.icon,
                            acct.colorArgb,
                            acct.initialBalanceCents,
                            if (acct.includeInTotal) 1 else 0,
                            if (acct.archived) 1 else 0,
                            acct.sortOrder,
                            acct.createdAt
                        )
                    )
                }
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    DELETE FROM budgets
                    WHERE id NOT IN (
                        SELECT MAX(id) FROM budgets
                        GROUP BY ledgerId, COALESCE(categoryId, 0), yearMonth
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE TABLE budgets_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        ledgerId INTEGER NOT NULL,
                        categoryId INTEGER NOT NULL,
                        yearMonth INTEGER NOT NULL,
                        amountCents INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("""
                    INSERT INTO budgets_new(id, ledgerId, categoryId, yearMonth, amountCents)
                    SELECT id, ledgerId, COALESCE(categoryId, 0), yearMonth, amountCents FROM budgets
                """.trimIndent())
                db.execSQL("DROP TABLE budgets")
                db.execSQL("ALTER TABLE budgets_new RENAME TO budgets")
                db.execSQL("CREATE UNIQUE INDEX index_budgets_ledgerId_categoryId_yearMonth ON budgets(ledgerId, categoryId, yearMonth)")
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE?.let { return@synchronized it }
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "jizhang.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        seedNewDatabase(db)
                    }
                }).build()
                INSTANCE = instance
                instance
            }
        }

        private fun seedNewDatabase(db: SupportSQLiteDatabase) {
            for (l in PresetCategories.getDefaultLedgers()) db.execSQL(
                "INSERT INTO ledgers(name,icon,colorArgb,archived,sortOrder,createdAt) VALUES(?,?,?,0,?,?)",
                arrayOf(l.name, l.icon, l.colorArgb, l.sortOrder, l.createdAt))
            for (t in PresetCategories.getDefaultTags()) db.execSQL(
                "INSERT INTO tags(name,colorArgb,sortOrder,createdAt) VALUES(?,?,?,?)", arrayOf(t.name, t.colorArgb, t.sortOrder, t.createdAt))
            for (a in PresetAccounts.getDefaultAccounts()) db.execSQL(
                "INSERT INTO accounts(name,icon,colorArgb,initialBalanceCents,includeInTotal,archived,sortOrder,createdAt) VALUES(?,?,?,?,?,?,?,?)",
                arrayOf(a.name, a.icon, a.colorArgb, a.initialBalanceCents, if (a.includeInTotal) 1 else 0, if (a.archived) 1 else 0, a.sortOrder, a.createdAt))
            db.compileStatement("INSERT INTO categories(parentId,name,icon,colorArgb,type,sortOrder,hidden,isPreset) VALUES(?,?,?,?,?,?,0,1)").use { stmt ->
                for (p in PresetCategories.presetExpenseCategories + PresetCategories.presetIncomeCategories) {
                    stmt.bindNull(1)
                    stmt.bindString(2, p.name)
                    stmt.bindString(3, p.icon)
                    stmt.bindLong(4, p.colorArgb.toLong())
                    stmt.bindLong(5, p.type.toLong())
                    stmt.bindLong(6, p.sortOrder.toLong())
                    val parent = stmt.executeInsert()
                    p.subCategories.forEachIndexed { index, sub ->
                        stmt.bindLong(1, parent)
                        stmt.bindString(2, sub.name)
                        stmt.bindString(3, sub.icon)
                        stmt.bindLong(6, index.toLong())
                        stmt.executeInsert()
                    }
                }
            }
        }

        suspend fun seedDatabase(database: AppDatabase) = BackupRestore.withExclusiveAccess {
            database.withTransaction {
            val ledgerDao = database.ledgerDao()
            val categoryDao = database.categoryDao()
            val tagDao = database.tagDao()
            val accountDao = database.accountDao()

            if (ledgerDao.count() == 0) {
                ledgerDao.insertAll(PresetCategories.getDefaultLedgers())
            }

            if (accountDao.count() == 0) {
                accountDao.insertAll(PresetAccounts.getDefaultAccounts())
            }

            if (tagDao.count() == 0) {
                tagDao.insertAll(PresetCategories.getDefaultTags())
            }

            if (categoryDao.count() == 0) {
                val allPresets = PresetCategories.presetExpenseCategories + PresetCategories.presetIncomeCategories
                for (preset in allPresets) {
                    val primaryEntity = CategoryEntity(
                        parentId = null,
                        name = preset.name,
                        icon = preset.icon,
                        colorArgb = preset.colorArgb,
                        type = preset.type,
                        sortOrder = preset.sortOrder,
                        hidden = false,
                        isPreset = true
                    )
                    val parentId = categoryDao.insert(primaryEntity)
                    val subEntities = preset.subCategories.mapIndexed { index, sub ->
                        CategoryEntity(
                            parentId = parentId,
                            name = sub.name,
                            icon = sub.icon,
                            colorArgb = preset.colorArgb,
                            type = preset.type,
                            sortOrder = index,
                            hidden = false,
                            isPreset = true
                        )
                    }
                    categoryDao.insertAll(subEntities)
                }
            }
            }
        }
    }
}
