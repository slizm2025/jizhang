package com.example.jizhang.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.recurring.PostedPayment
import kotlinx.coroutines.flow.Flow

data class CategorySumRow(
    val categoryId: Long,
    val categoryName: String,
    val icon: String,
    val colorArgb: Int,
    val totalCents: Long,
    val cnt: Int
)

data class MonthSumRow(
    val ym: String,
    val expenseCents: Long,
    val incomeCents: Long
)

data class RecordWithCategoryAndTags(
    val id: Long,
    val ledgerId: Long,
    val categoryId: Long,
    val amountCents: Long,
    val type: Int,
    val occurredAt: Long,
    val note: String,
    val imagePath: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val categoryName: String,
    val categoryIcon: String,
    val categoryColor: Int,
    val parentCategoryId: Long?,
    val parentCategoryName: String?,
    val recurringAuto: Boolean? = null,
    val accountId: Long? = null,
    val accountName: String? = null,
    val accountIcon: String? = null
)

@Dao
interface RecordDao {
    @Query("SELECT recurringOccurrence, amountCents, type FROM records WHERE recurringOccurrence IS NOT NULL AND type IN (0, 1)")
    fun postedPayments(): Flow<List<PostedPayment>>

    @Query("SELECT recurringOccurrence, amountCents, type FROM records WHERE recurringOccurrence IS NOT NULL AND type IN (0, 1)")
    suspend fun postedPaymentsSync(): List<PostedPayment>

    @Query("SELECT * FROM records WHERE recurringOccurrence = :key LIMIT 1")
    suspend fun getOccurrence(key: String): RecordEntity?

    @Query("""SELECT COALESCE(SUM(amountCents),0) FROM records WHERE type = 0
        AND occurredAt >= :from AND occurredAt < :to AND (recurringOccurrence IS NOT NULL
        OR note LIKE '%[周期自动]' OR note LIKE '%[周期账单]')""")
    fun recurringExpense(from: Long, to: Long): Flow<Long>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(record: RecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(records: List<RecordEntity>): List<Long>

    @Update
    suspend fun update(record: RecordEntity)

    @Delete
    suspend fun delete(record: RecordEntity)

    @Query("DELETE FROM records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM records WHERE id = :id LIMIT 1")
    suspend fun getRecordById(id: Long): RecordEntity?

    @Query("SELECT * FROM records ORDER BY occurredAt DESC, id DESC")
    fun getAllRecords(): Flow<List<RecordEntity>>

    @Query("""
        SELECT r.id, r.ledgerId, r.categoryId, r.amountCents, r.type, r.occurredAt,
               r.note, r.imagePath, r.createdAt, r.updatedAt, r.recurringAuto,
               r.accountId, a.name AS accountName, a.icon AS accountIcon,
               c.name AS categoryName, c.icon AS categoryIcon, c.colorArgb AS categoryColor,
               c.parentId AS parentCategoryId, p.name AS parentCategoryName
        FROM records r
        JOIN categories c ON c.id = r.categoryId
        LEFT JOIN categories p ON p.id = c.parentId
        LEFT JOIN accounts a ON a.id = r.accountId
        WHERE (:ledgerId IS NULL OR r.ledgerId = :ledgerId)
          AND (:accountId IS NULL OR r.accountId = :accountId)
          AND r.occurredAt >= :from AND r.occurredAt < :to
        ORDER BY r.occurredAt DESC, r.id DESC
    """)
    fun getRecordsByRange(
        from: Long,
        to: Long,
        ledgerId: Long?,
        accountId: Long? = null
    ): Flow<List<RecordWithCategoryAndTags>>

    @Query("""
        SELECT r.id, r.ledgerId, r.categoryId, r.amountCents, r.type, r.occurredAt,
               r.note, r.imagePath, r.createdAt, r.updatedAt, r.recurringAuto,
               r.accountId, a.name AS accountName, a.icon AS accountIcon,
               c.name AS categoryName, c.icon AS categoryIcon, c.colorArgb AS categoryColor,
               c.parentId AS parentCategoryId, p.name AS parentCategoryName
        FROM records r
        JOIN categories c ON c.id = r.categoryId
        LEFT JOIN categories p ON p.id = c.parentId
        LEFT JOIN accounts a ON a.id = r.accountId
        WHERE r.accountId = :accountId
        ORDER BY r.occurredAt DESC, r.id DESC
    """)
    fun getRecordsByAccount(accountId: Long): Flow<List<RecordWithCategoryAndTags>>

    // 某时间段内按分类汇总（分析页饼图 / 排行榜的数据源）
    @Query("""
        SELECT c.id AS categoryId, c.name AS categoryName, c.icon, c.colorArgb,
               SUM(r.amountCents) AS totalCents, COUNT(*) AS cnt
        FROM records r
        JOIN categories c ON c.id = r.categoryId
        WHERE r.type = :type
          AND r.occurredAt >= :from AND r.occurredAt < :to
          AND (:ledgerId IS NULL OR r.ledgerId = :ledgerId)
          AND (:accountId IS NULL OR r.accountId = :accountId)
        GROUP BY c.id
        ORDER BY totalCents DESC
    """)
    fun sumByCategory(
        type: Int,
        from: Long,
        to: Long,
        ledgerId: Long?,
        accountId: Long? = null
    ): Flow<List<CategorySumRow>>

    // 某时间段内按一级分类汇总
    @Query("""
        SELECT COALESCE(p.id, c.id) AS categoryId,
               COALESCE(p.name, c.name) AS categoryName,
               COALESCE(p.icon, c.icon) AS icon,
               COALESCE(p.colorArgb, c.colorArgb) AS colorArgb,
               SUM(r.amountCents) AS totalCents, COUNT(*) AS cnt
        FROM records r
        JOIN categories c ON c.id = r.categoryId
        LEFT JOIN categories p ON p.id = c.parentId
        WHERE r.type = :type
          AND r.occurredAt >= :from AND r.occurredAt < :to
          AND (:ledgerId IS NULL OR r.ledgerId = :ledgerId)
          AND (:accountId IS NULL OR r.accountId = :accountId)
        GROUP BY COALESCE(p.id, c.id)
        ORDER BY totalCents DESC
    """)
    fun sumByPrimaryCategory(
        type: Int,
        from: Long,
        to: Long,
        ledgerId: Long?,
        accountId: Long? = null
    ): Flow<List<CategorySumRow>>

    // 某时间段内按账户汇总（统计页「账户消费/收入占比」卡片数据源，含未关联账户）
    @Query("""
        SELECT r.accountId AS accountId,
               a.name AS accountName,
               a.icon AS accountIcon,
               a.colorArgb AS colorArgb,
               SUM(r.amountCents) AS totalCents,
               COUNT(*) AS cnt
        FROM records r
        LEFT JOIN accounts a ON a.id = r.accountId
        WHERE r.type = :type
          AND r.occurredAt >= :from AND r.occurredAt < :to
          AND (:ledgerId IS NULL OR r.ledgerId = :ledgerId)
        GROUP BY r.accountId
        ORDER BY totalCents DESC
    """)
    fun sumByAccount(
        type: Int,
        from: Long,
        to: Long,
        ledgerId: Long?
    ): Flow<List<AccountSumRow>>

    // 按月汇总（多月趋势折线的数据源）
    @Query("""
        SELECT strftime('%Y%m', r.occurredAt / 1000, 'unixepoch', 'localtime') AS ym,
               SUM(CASE WHEN r.type = 0 THEN r.amountCents ELSE 0 END) AS expenseCents,
               SUM(CASE WHEN r.type = 1 THEN r.amountCents ELSE 0 END) AS incomeCents
        FROM records r
        WHERE r.type IN (0, 1)
          AND r.occurredAt >= :from AND r.occurredAt < :to
          AND (:ledgerId IS NULL OR r.ledgerId = :ledgerId)
          AND (:accountId IS NULL OR r.accountId = :accountId)
        GROUP BY ym
        ORDER BY ym
    """)
    fun sumByMonth(
        from: Long,
        to: Long,
        ledgerId: Long?,
        accountId: Long? = null
    ): Flow<List<MonthSumRow>>

    @androidx.room.RawQuery(observedEntities = [RecordEntity::class])
    fun sumByMonthRanges(query: androidx.sqlite.db.SupportSQLiteQuery): Flow<List<MonthSumRow>>

    // 某月总支出与总收入（排除了 type = 2 EXCLUDE）
    @Query("""
        SELECT COALESCE(SUM(CASE WHEN r.type = 0 THEN r.amountCents ELSE 0 END), 0) AS expenseCents,
               COALESCE(SUM(CASE WHEN r.type = 1 THEN r.amountCents ELSE 0 END), 0) AS incomeCents,
               '' AS ym
        FROM records r
        WHERE r.occurredAt >= :from AND r.occurredAt < :to
          AND (:ledgerId IS NULL OR r.ledgerId = :ledgerId)
          AND (:accountId IS NULL OR r.accountId = :accountId)
    """)
    fun getSummaryByRange(
        from: Long,
        to: Long,
        ledgerId: Long?,
        accountId: Long? = null
    ): Flow<MonthSumRow?>

    // 单笔最大支出 Top N
    @Query("""
        SELECT r.id, r.ledgerId, r.categoryId, r.amountCents, r.type, r.occurredAt,
               r.note, r.imagePath, r.createdAt, r.updatedAt, r.recurringAuto,
               r.accountId, a.name AS accountName, a.icon AS accountIcon,
               c.name AS categoryName, c.icon AS categoryIcon, c.colorArgb AS categoryColor,
               c.parentId AS parentCategoryId, p.name AS parentCategoryName
        FROM records r
        JOIN categories c ON c.id = r.categoryId
        LEFT JOIN categories p ON p.id = c.parentId
        LEFT JOIN accounts a ON a.id = r.accountId
        WHERE r.type = 0
          AND r.occurredAt >= :from AND r.occurredAt < :to
          AND (:ledgerId IS NULL OR r.ledgerId = :ledgerId)
          AND (:accountId IS NULL OR r.accountId = :accountId)
        ORDER BY r.amountCents DESC, r.occurredAt DESC, r.id DESC
        LIMIT :limit
    """)
    fun getTopExpenses(
        from: Long,
        to: Long,
        ledgerId: Long?,
        limit: Int = 10,
        accountId: Long? = null
    ): Flow<List<RecordWithCategoryAndTags>>

    // 多条件搜索（支持 keyword 模糊匹配备注、分类名、一级分类名或账户名，支持 accountId 与未关联账户筛选）
    // accountId == -1L 表示筛选「未关联账户（accountId IS NULL）」；null 表示不限账户
    @Query("""
        SELECT DISTINCT r.id, r.ledgerId, r.categoryId, r.amountCents, r.type, r.occurredAt,
               r.note, r.imagePath, r.createdAt, r.updatedAt, r.recurringAuto,
               r.accountId, a.name AS accountName, a.icon AS accountIcon,
               c.name AS categoryName, c.icon AS categoryIcon, c.colorArgb AS categoryColor,
               c.parentId AS parentCategoryId, p.name AS parentCategoryName
        FROM records r
        JOIN categories c ON c.id = r.categoryId
        LEFT JOIN categories p ON p.id = c.parentId
        LEFT JOIN accounts a ON a.id = r.accountId
        LEFT JOIN record_tags rt ON rt.recordId = r.id
        WHERE (:ledgerId IS NULL OR r.ledgerId = :ledgerId)
          AND (:accountId IS NULL OR (:accountId = -1 AND r.accountId IS NULL) OR r.accountId = :accountId)
          AND (:categoryId IS NULL OR r.categoryId = :categoryId OR c.parentId = :categoryId)
          AND (:tagId IS NULL OR rt.tagId = :tagId)
          AND (:type IS NULL OR r.type = :type)
          AND (:minAmount IS NULL OR r.amountCents >= :minAmount)
          AND (:maxAmount IS NULL OR r.amountCents <= :maxAmount)
          AND (:from IS NULL OR r.occurredAt >= :from)
          AND (:to IS NULL OR r.occurredAt < :to)
          AND (:keyword IS NULL OR r.note LIKE '%' || :keyword || '%' ESCAPE '\' OR c.name LIKE '%' || :keyword || '%' ESCAPE '\' OR p.name LIKE '%' || :keyword || '%' ESCAPE '\' OR a.name LIKE '%' || :keyword || '%' ESCAPE '\')
        ORDER BY r.occurredAt DESC, r.id DESC
    """)
    fun searchRecords(
        ledgerId: Long?,
        categoryId: Long?,
        tagId: Long?,
        type: Int?,
        minAmount: Long?,
        maxAmount: Long?,
        from: Long?,
        to: Long?,
        keyword: String?,
        accountId: Long? = null
    ): Flow<List<RecordWithCategoryAndTags>>

    @Query("SELECT COUNT(*) FROM records WHERE categoryId = :categoryId")
    suspend fun countRecordsByCategoryId(categoryId: Long): Int

    @Query("SELECT COUNT(*) FROM records WHERE accountId = :accountId")
    suspend fun countRecordsByAccountId(accountId: Long): Int

    @Query("SELECT COUNT(*) FROM records WHERE accountId IS NOT NULL")
    suspend fun countRecordsWithAccount(): Int

    @Query("UPDATE records SET categoryId = :targetCategoryId, updatedAt = :updatedAt WHERE categoryId = :sourceCategoryId")
    suspend fun migrateRecordsCategory(
        sourceCategoryId: Long,
        targetCategoryId: Long,
        updatedAt: Long = System.currentTimeMillis()
    ): Int

    @Query("DELETE FROM records")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM records")
    suspend fun count(): Int
}
