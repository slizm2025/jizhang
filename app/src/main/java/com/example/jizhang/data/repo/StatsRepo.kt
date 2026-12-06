package com.example.jizhang.data.repo

import com.example.jizhang.data.db.dao.AccountSumRow
import com.example.jizhang.data.db.dao.CategorySumRow
import com.example.jizhang.data.db.dao.MonthSumRow
import com.example.jizhang.data.db.dao.RecordDao
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import kotlinx.coroutines.flow.Flow

class StatsRepo(private val recordDao: RecordDao) {
    fun sumByCategory(type: Int, from: Long, to: Long, ledgerId: Long?, accountId: Long? = null): Flow<List<CategorySumRow>> =
        recordDao.sumByCategory(type, from, to, ledgerId, accountId)

    fun sumByPrimaryCategory(type: Int, from: Long, to: Long, ledgerId: Long?, accountId: Long? = null): Flow<List<CategorySumRow>> =
        recordDao.sumByPrimaryCategory(type, from, to, ledgerId, accountId)

    fun sumByAccount(type: Int, from: Long, to: Long, ledgerId: Long?): Flow<List<AccountSumRow>> =
        recordDao.sumByAccount(type, from, to, ledgerId)

    fun sumByMonth(from: Long, to: Long, ledgerId: Long?, accountId: Long? = null): Flow<List<MonthSumRow>> =
        recordDao.sumByMonth(from, to, ledgerId, accountId)

    fun getSummaryByRange(from: Long, to: Long, ledgerId: Long?, accountId: Long? = null): Flow<MonthSumRow?> =
        recordDao.getSummaryByRange(from, to, ledgerId, accountId)

    fun getTopExpenses(from: Long, to: Long, ledgerId: Long?, limit: Int = 10, accountId: Long? = null): Flow<List<RecordWithCategoryAndTags>> =
        recordDao.getTopExpenses(from, to, ledgerId, limit, accountId)

    fun getRecordsByRange(from: Long, to: Long, ledgerId: Long?, accountId: Long? = null): Flow<List<RecordWithCategoryAndTags>> =
        recordDao.getRecordsByRange(from, to, ledgerId, accountId)
}
