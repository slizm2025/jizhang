package com.example.jizhang.data.repo

import com.example.jizhang.data.db.dao.BudgetDao
import com.example.jizhang.data.db.dao.BudgetWithCategory
import kotlinx.coroutines.flow.Flow

class BudgetRepo(private val budgetDao: BudgetDao) {
    fun getBudgetsForMonth(yearMonth: Int, ledgerId: Long): Flow<List<BudgetWithCategory>> =
        budgetDao.getBudgetsForMonth(yearMonth, ledgerId)

    suspend fun setBudget(
        ledgerId: Long,
        categoryId: Long,
        yearMonth: Int,
        amountCents: Long
    ) {
        budgetDao.upsert(
            ledgerId = ledgerId,
            categoryId = categoryId,
            yearMonth = yearMonth,
            amountCents = amountCents
        )
    }

    suspend fun deleteBudget(id: Long) {
        budgetDao.deleteById(id)
    }
}
