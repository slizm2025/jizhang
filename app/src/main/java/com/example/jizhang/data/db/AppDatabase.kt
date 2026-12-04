package com.example.jizhang.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.migration.Migration
import com.example.jizhang.data.db.dao.BudgetDao
import com.example.jizhang.data.db.dao.CategoryDao
import com.example.jizhang.data.db.dao.LedgerDao
import com.example.jizhang.data.db.dao.RecordDao
import com.example.jizhang.data.db.dao.RecordTagDao
import com.example.jizhang.data.db.dao.TagDao
import com.example.jizhang.data.db.entity.BudgetEntity
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordTagEntity
import com.example.jizhang.data.db.entity.TagEntity
import com.example.jizhang.data.preset.PresetCategories
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        LedgerEntity::class,
        CategoryEntity::class,
        RecordEntity::class,
        TagEntity::class,
        RecordTagEntity::class,
        BudgetEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao
    abstract fun categoryDao(): CategoryDao
    abstract fun recordDao(): RecordDao
    abstract fun tagDao(): TagDao
    abstract fun recordTagDao(): RecordTagDao
    abstract fun budgetDao(): BudgetDao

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
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "jizhang.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        // 首次创建数据库时异步灌入种子数据
                        CoroutineScope(Dispatchers.IO).launch {
                            seedDatabase(getInstance(context))
                        }
                    }
                }).build()
                INSTANCE = instance
                instance
            }
        }

        suspend fun seedDatabase(database: AppDatabase) = database.withTransaction {
            val ledgerDao = database.ledgerDao()
            val categoryDao = database.categoryDao()
            val tagDao = database.tagDao()

            if (ledgerDao.count() == 0) {
                ledgerDao.insertAll(PresetCategories.getDefaultLedgers())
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
