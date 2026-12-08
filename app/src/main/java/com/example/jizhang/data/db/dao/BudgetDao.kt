package com.example.jizhang.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.jizhang.data.db.entity.BudgetEntity
import kotlinx.coroutines.flow.Flow

data class BudgetWithCategory(
    val id: Long,
    val ledgerId: Long,
    val categoryId: Long,
    val yearMonth: Int,
    val amountCents: Long,
    val categoryName: String?,
    val categoryIcon: String?,
    val categoryColor: Int?
)

data class BudgetSpending(val ledgerId: Long, val totalCents: Long, val occurredCents: Long)

@Dao
interface BudgetDao {
    @Query("""SELECT ledgerId, SUM(amountCents) AS totalCents,
        SUM(CASE WHEN occurredAt <= :asOf THEN amountCents ELSE 0 END) AS occurredCents
        FROM records WHERE type = 0 AND occurredAt >= :from AND occurredAt < :to GROUP BY ledgerId""")
    fun spendingByLedger(from: Long, to: Long, asOf: Long): Flow<List<BudgetSpending>>

    /**
     * 取某月的生效预算。
     *
     * ledgerId = 0 表示「全部账本」视图，只返回全局预算；
     * ledgerId > 0 时同时返回该账本的预算与全局预算，由上层按「账本优先」二选一。
     */
    @Query("""
        SELECT b.id, b.ledgerId, b.categoryId, b.yearMonth, b.amountCents,
               c.name AS categoryName, c.icon AS categoryIcon, c.colorArgb AS categoryColor
        FROM budgets b
        LEFT JOIN categories c ON c.id = b.categoryId
        WHERE b.yearMonth = :yearMonth
          AND (b.ledgerId = :ledgerId OR (:ledgerId > 0 AND b.ledgerId = 0))
    """)
    fun getBudgetsForMonth(yearMonth: Int, ledgerId: Long): Flow<List<BudgetWithCategory>>

    @Query("SELECT * FROM budgets")
    fun getAllBudgets(): Flow<List<BudgetEntity>>

    @Query("""
        INSERT INTO budgets(ledgerId, categoryId, yearMonth, amountCents)
        VALUES(:ledgerId, :categoryId, :yearMonth, :amountCents)
        ON CONFLICT(ledgerId, categoryId, yearMonth) DO UPDATE SET amountCents = :amountCents
    """)
    suspend fun upsert(ledgerId: Long, categoryId: Long, yearMonth: Int, amountCents: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(budget: BudgetEntity): Long

    @Insert
    suspend fun insertAll(budgets: List<BudgetEntity>): List<Long>

    @Update
    suspend fun update(budget: BudgetEntity)

    @Delete
    suspend fun delete(budget: BudgetEntity)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM budgets")
    suspend fun count(): Int
}
