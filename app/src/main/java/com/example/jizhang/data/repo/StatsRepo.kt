package com.example.jizhang.data.repo

import com.example.jizhang.data.db.dao.CategorySumRow
import com.example.jizhang.data.db.dao.MonthSumRow
import com.example.jizhang.data.db.dao.RecordDao
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import kotlinx.coroutines.flow.Flow

class StatsRepo(private val recordDao: RecordDao) {
    fun sumByCategory(type: Int, from: Long, to: Long, ledgerId: Long?): Flow<List<CategorySumRow>> =
        recordDao.sumByCategory(type, from, to, ledgerId)

    fun sumByPrimaryCategory(type: Int, from: Long, to: Long, ledgerId: Long?): Flow<List<CategorySumRow>> =
        recordDao.sumByPrimaryCategory(type, from, to, ledgerId)

    fun sumByMonth(from: Long, to: Long, ledgerId: Long?): Flow<List<MonthSumRow>> =
        recordDao.sumByMonth(from, to, ledgerId)

    fun getSummaryByRange(from: Long, to: Long, ledgerId: Long?): Flow<MonthSumRow?> =
        recordDao.getSummaryByRange(from, to, ledgerId)

    fun getTopExpenses(from: Long, to: Long, ledgerId: Long?, limit: Int = 10): Flow<List<RecordWithCategoryAndTags>> =
        recordDao.getTopExpenses(from, to, ledgerId, limit)

    fun getRecordsByRange(from: Long, to: Long, ledgerId: Long?): Flow<List<RecordWithCategoryAndTags>> =
        recordDao.getRecordsByRange(from, to, ledgerId)
}
