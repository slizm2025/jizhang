package com.example.jizhang.di

import android.content.Context
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.durable.DurableItemController
import com.example.jizhang.data.recurring.RecurringBillController
import com.example.jizhang.data.repo.AccountRepo
import com.example.jizhang.data.repo.BudgetRepo
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.RecordRepo
import com.example.jizhang.data.repo.StatsRepo
import com.example.jizhang.data.sync.WebDavSyncController
import com.example.jizhang.data.update.UpdateController

object ServiceLocator {
    private var appContext: Context? = null

    val database: AppDatabase by lazy {
        AppDatabase.getInstance(requireContext())
    }

    val userPreferences: UserPreferences by lazy {
        UserPreferences(requireContext())
    }

    val ledgerRepo: LedgerRepo by lazy {
        LedgerRepo(database.ledgerDao(), database = database)
    }

    val categoryRepo: CategoryRepo by lazy {
        CategoryRepo(
            categoryDao = database.categoryDao(),
            recordDao = database.recordDao(),
            database = database,
            userPreferences = userPreferences
        )
    }

    val recordRepo: RecordRepo by lazy {
        RecordRepo(
            database = database,
            recordDao = database.recordDao(),
            recordTagDao = database.recordTagDao(),
            tagDao = database.tagDao(),
            userPreferences = userPreferences
        )
    }

    val statsRepo: StatsRepo by lazy {
        StatsRepo(database.recordDao())
    }

    val budgetRepo: BudgetRepo by lazy {
        BudgetRepo(database.budgetDao(), database = database)
    }

    val accountRepo: AccountRepo by lazy {
        AccountRepo(
            database = database,
            accountDao = database.accountDao(),
            transferDao = database.accountTransferDao(),
            adjustmentDao = database.accountAdjustmentDao(),
            recordDao = database.recordDao(),
            userPreferences = userPreferences
        )
    }

    val updateController: UpdateController by lazy {
        UpdateController(userPreferences)
    }

    val recurringController: RecurringBillController by lazy {
        RecurringBillController(
            userPreferences = userPreferences,
            recordRepo = recordRepo,
            ledgerRepo = ledgerRepo,
            categoryRepo = categoryRepo,
            accountRepo = accountRepo
        )
    }

    val durableController: DurableItemController by lazy {
        DurableItemController(userPreferences = userPreferences)
    }

    val webDavSyncController: WebDavSyncController by lazy {
        WebDavSyncController(
            appContext = requireContext(),
            database = database,
            userPreferences = userPreferences
        )
    }

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun notifyCloudDataChangedIfInitialized() {
        if (appContext != null) {
            webDavSyncController.notifyLocalDataChanged()
        }
    }

    private fun requireContext(): Context {
        return appContext ?: throw IllegalStateException("ServiceLocator must be initialized with Context in JiZhangApp.onCreate()")
    }
}
