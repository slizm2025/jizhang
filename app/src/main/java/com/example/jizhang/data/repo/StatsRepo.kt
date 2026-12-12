package com.example.jizhang.data.repo

import com.example.jizhang.data.db.dao.AccountSumRow
import com.example.jizhang.data.db.dao.CategorySumRow
import com.example.jizhang.data.db.dao.MonthSumRow
import com.example.jizhang.data.db.dao.RecordDao
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.util.DateRange
import androidx.sqlite.db.SimpleSQLiteQuery
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.time.YearMonth

class StatsRepo(private val recordDao: RecordDao) {
    fun sumByCategory(type: Int, from: Long, to: Long, ledgerId: Long?, accountId: Long? = null): Flow<List<CategorySumRow>> =
        recordDao.sumByCategory(type, from, to, ledgerId, accountId)

    fun sumByPrimaryCategory(type: Int, from: Long, to: Long, ledgerId: Long?, accountId: Long? = null): Flow<List<CategorySumRow>> =
        recordDao.sumByPrimaryCategory(type, from, to, ledgerId, accountId)

    fun sumByAccount(type: Int, from: Long, to: Long, ledgerId: Long?): Flow<List<AccountSumRow>> =
        recordDao.sumByAccount(type, from, to, ledgerId)

    fun sumByMonth(from: Long, to: Long, ledgerId: Long?, accountId: Long? = null): Flow<List<MonthSumRow>> {
        if (from >= to) return flowOf(emptyList())
        val ranges = mutableListOf<String>()
        var month = YearMonth.from(DateRange.toLocalDate(from))
        var start = from
        while (start < to) {
            val end = minOf(to, DateRange.getMonthRange(month).second)
            ranges += "(${month.year * 100 + month.monthValue},$start,$end)"
            start = end
            month = month.plusMonths(1)
        }
        return sumRanges(ranges, ledgerId, accountId)
    }

    fun sumByDay(month: YearMonth, ledgerId: Long?, accountId: Long?): Flow<List<MonthSumRow>> {
        val ranges = (1..month.lengthOfMonth()).map { day ->
            val (start, end) = DateRange.getDayRange(month.atDay(day))
            "($day,$start,$end)"
        }
        return sumRanges(ranges, ledgerId, accountId)
    }

    private fun sumRanges(ranges: List<String>, ledgerId: Long?, accountId: Long?): Flow<List<MonthSumRow>> {
        val sql = """WITH months(ym, lo, hi) AS (VALUES ${ranges.joinToString()})
            SELECT CAST(ym AS TEXT) AS ym, SUM(CASE WHEN type=0 THEN amountCents ELSE 0 END) AS expenseCents,
                   SUM(CASE WHEN type=1 THEN amountCents ELSE 0 END) AS incomeCents
            FROM months JOIN records ON occurredAt >= lo AND occurredAt < hi
            WHERE type IN (0,1) AND (? IS NULL OR ledgerId=?) AND (? IS NULL OR accountId=?)
            GROUP BY months.ym ORDER BY months.ym"""
        return recordDao.sumByMonthRanges(SimpleSQLiteQuery(sql, arrayOf(ledgerId, ledgerId, accountId, accountId)))
    }

    fun getSummaryByRange(from: Long, to: Long, ledgerId: Long?, accountId: Long? = null): Flow<MonthSumRow?> =
        recordDao.getSummaryByRange(from, to, ledgerId, accountId)

    fun getTopExpenses(from: Long, to: Long, ledgerId: Long?, limit: Int = 10, accountId: Long? = null): Flow<List<RecordWithCategoryAndTags>> =
        recordDao.getTopExpenses(from, to, ledgerId, limit, accountId)

    fun getRecordsByRange(from: Long, to: Long, ledgerId: Long?, accountId: Long? = null): Flow<List<RecordWithCategoryAndTags>> =
        recordDao.getRecordsByRange(from, to, ledgerId, accountId)
}
