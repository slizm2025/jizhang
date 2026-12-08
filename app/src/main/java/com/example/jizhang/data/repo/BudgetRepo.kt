package com.example.jizhang.data.repo

import androidx.room.withTransaction
import com.example.jizhang.data.backup.BackupRestore
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.dao.BudgetDao
import com.example.jizhang.data.db.dao.BudgetWithCategory
import com.example.jizhang.data.db.entity.RecordType
import kotlinx.coroutines.flow.Flow

class BudgetRepo(
    private val budgetDao: BudgetDao,
    private val database: AppDatabase? = null
) {
    fun spendingByLedger(from: Long, to: Long, asOf: Long) = budgetDao.spendingByLedger(from, to, asOf)

    fun getBudgetsForMonth(yearMonth: Int, ledgerId: Long): Flow<List<BudgetWithCategory>> =
        budgetDao.getBudgetsForMonth(yearMonth, ledgerId)

    suspend fun setBudget(
        ledgerId: Long,
        categoryId: Long,
        yearMonth: Int,
        amountCents: Long
    ) {
        require(ledgerId >= 0L) { "账本参数无效" }
        require(categoryId >= 0L) { "分类参数无效" }
        require(amountCents > 0L) { "预算金额必须大于 0" }
        val year = yearMonth / 100
        val month = yearMonth % 100
        require(year in 1900..9999 && month in 1..12) { "预算月份无效" }

        BackupRestore.withExclusiveAccess {
            val op: suspend () -> Unit = {
                val db = database
                if (db != null) {
                    if (ledgerId > 0L) {
                        requireNotNull(db.ledgerDao().getLedgerById(ledgerId)) { "目标账本不存在" }
                    }
                    if (categoryId > 0L) {
                        val cat = requireNotNull(db.categoryDao().getCategoryById(categoryId)) { "目标分类不存在" }
                        require(cat.type == RecordType.EXPENSE && cat.parentId == null) {
                            "仅支持为支出一级分类设置预算"
                        }
                    }
                }
                budgetDao.upsert(
                    ledgerId = ledgerId,
                    categoryId = categoryId,
                    yearMonth = yearMonth,
                    amountCents = amountCents
                )
            }
            val db = database
            if (db != null) db.withTransaction { op() } else op()
        }
    }

    suspend fun deleteBudget(id: Long) {
        BackupRestore.withExclusiveAccess {
            budgetDao.deleteById(id)
        }
    }
}
