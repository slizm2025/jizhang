package com.example.jizhang.data.backup

import androidx.room.withTransaction
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordTagEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.db.entity.TagEntity
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

object CsvExport {
    /**
     * CSV 格式：
     * 日期,时间,账本,一级分类,二级分类,类型,金额(元),备注,标签
     * 2026-08-27,12:30,日常,餐饮,午餐,支出,28.50,公司楼下,
     */
    suspend fun exportToCsv(database: AppDatabase): String {
        val (records, ledgers, categories, tags, recordTags) = database.withTransaction {
            val recs = database.recordDao().getAllRecords().first()
            val leds = database.ledgerDao().getAllLedgers().first().associateBy { it.id }
            val cats = database.categoryDao().getAllCategories().first().associateBy { it.id }
            val tgs = database.tagDao().getAllTags().first().associateBy { it.id }
            val rTags = database.recordTagDao().getAllRecordTags().groupBy { it.recordId }
            SnapshotData(recs, leds, cats, tgs, rTags)
        }

        return withContext(Dispatchers.Default) {
            val sb = StringBuilder()
            // UTF-8 BOM：不加这个，Excel 打开中文会全部乱码。CSV 的唯一用途就是给 Excel 看。
            sb.append('\uFEFF')
            sb.append("日期,时间,账本,一级分类,二级分类,类型,金额(元),备注,标签\n")

            for (record in records) {
                val dateStr = escapeCsv(DateRange.formatDate(record.occurredAt))
                val timeStr = escapeCsv(DateRange.formatTime(record.occurredAt))
                val ledgerName = escapeCsv(ledgers[record.ledgerId]?.name ?: "未知账本")

                val category = categories[record.categoryId]
                val (rawPrimaryName, rawSubName) = if (category != null) {
                    if (category.parentId != null) {
                        val parent = categories[category.parentId]
                        Pair(parent?.name ?: "", category.name)
                    } else {
                        Pair(category.name, "")
                    }
                } else {
                    Pair("未知分类", "")
                }
                val primaryName = escapeCsv(rawPrimaryName)
                val subName = escapeCsv(rawSubName)

                val typeStr = escapeCsv(when (record.type) {
                    RecordType.EXPENSE -> "支出"
                    RecordType.INCOME -> "收入"
                    else -> "不计入统计"
                })

                val amountStr = escapeCsv(Money.formatCentsPlain(record.amountCents))
                val noteEscaped = escapeCsv(record.note)

                val tagList = recordTags[record.id]?.mapNotNull { tags[it.tagId]?.name } ?: emptyList()
                val tagStr = escapeCsv(tagList.joinToString(";"))

                sb.append("$dateStr,$timeStr,$ledgerName,$primaryName,$subName,$typeStr,$amountStr,$noteEscaped,$tagStr\n")
            }

            sb.toString()
        }
    }

    private data class SnapshotData(
        val records: List<RecordEntity>,
        val ledgers: Map<Long, LedgerEntity>,
        val categories: Map<Long, CategoryEntity>,
        val tags: Map<Long, TagEntity>,
        val recordTags: Map<Long, List<RecordTagEntity>>
    )

    internal fun escapeCsv(value: String): String {
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"${value.replace("\"", "\"\"")}\""
        }
        return value
    }
}
