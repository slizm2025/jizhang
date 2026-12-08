package com.example.jizhang.data.backup

import androidx.room.withTransaction
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.AccountAdjustmentEntity
import com.example.jizhang.data.db.entity.AccountEntity
import com.example.jizhang.data.db.entity.AccountTransferEntity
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
     * - 未启用账户模式且无账户关联/转账数据时保持原 9 列：
     *   日期,时间,账本,一级分类,二级分类,类型,金额(元),备注,标签
     * - 启用账户模式或存在账户/转账数据时输出 10 列（新增「账户」列，并导出转账记录）：
     *   日期,时间,账本,账户,一级分类,二级分类,类型,金额(元),备注,标签
     */
    suspend fun exportToCsv(
        database: AppDatabase,
        userPreferences: UserPreferences? = null
    ): String {
        val (accountModeEnabled, snapshot) = BackupRestore.withExclusiveAccess {
            val enabled = userPreferences?.accountModeEnabled?.first() ?: false
            val data = database.withTransaction {
                val recs = database.recordDao().getAllRecords().first()
                val leds = database.ledgerDao().getAllLedgers().first().associateBy { it.id }
                val cats = database.categoryDao().getAllCategories().first().associateBy { it.id }
                val tgs = database.tagDao().getAllTags().first().associateBy { it.id }
                val rTags = database.recordTagDao().getAllRecordTags().groupBy { it.recordId }
                val accts = database.accountDao().getAllAccounts().first().associateBy { it.id }
                val transfers = database.accountTransferDao().getAllTransfers().first()
                val adjustments = database.accountAdjustmentDao().getAllAdjustments().first()
                SnapshotData(recs, leds, cats, tgs, rTags, accts, transfers, adjustments)
            }
            enabled to data
        }

        val includeAccounts = accountModeEnabled ||
            snapshot.accounts.values.any { it.initialBalanceCents != 0L } ||
            snapshot.records.any { it.accountId != null } ||
            snapshot.transfers.isNotEmpty() ||
            snapshot.adjustments.isNotEmpty()

        return withContext(Dispatchers.Default) {
            val sb = StringBuilder()
            // UTF-8 BOM：不加这个，Excel 打开中文会全部乱码。CSV 的唯一用途就是给 Excel 看。
            sb.append('\uFEFF')
            if (includeAccounts) {
                sb.append("日期,时间,账本,账户,一级分类,二级分类,类型,金额(元),备注,标签\n")
            } else {
                sb.append("日期,时间,账本,一级分类,二级分类,类型,金额(元),备注,标签\n")
            }

            if (!includeAccounts) {
                for (record in snapshot.records) {
                    appendRecordRow(sb, record, snapshot, includeAccounts = false)
                }
            } else {
                val merged: List<CsvTimelineRow> = buildList {
                    for (account in snapshot.accounts.values.filter { it.initialBalanceCents != 0L }) {
                        add(CsvTimelineRow(account.createdAt, -1, account.id) {
                            sb.append("${DateRange.formatDate(account.createdAt)},${DateRange.formatTime(account.createdAt)},,${escapeCsvText(account.name)},,,期初余额,${Money.formatCentsPlain(account.initialBalanceCents)},,\n")
                        })
                    }
                    for (record in snapshot.records) {
                        add(CsvTimelineRow(record.occurredAt, 0, record.id) {
                            appendRecordRow(sb, record, snapshot, includeAccounts = true)
                        })
                    }
                    for (transfer in snapshot.transfers) {
                        add(CsvTimelineRow(transfer.occurredAt, 1, transfer.id) {
                            appendTransferRow(sb, transfer, snapshot.accounts)
                        })
                    }
                    for (adjustment in snapshot.adjustments) {
                        add(CsvTimelineRow(adjustment.occurredAt, 2, adjustment.id) {
                            appendAdjustmentRow(sb, adjustment, snapshot.accounts)
                        })
                    }
                }.sortedWith(
                    compareByDescending<CsvTimelineRow> { it.occurredAt }
                        .thenBy { it.kindOrder }
                        .thenByDescending { it.id }
                )
                merged.forEach { it.emit() }
            }

            sb.toString()
        }
    }

    private fun appendRecordRow(
        sb: StringBuilder,
        record: RecordEntity,
        snapshot: SnapshotData,
        includeAccounts: Boolean
    ) {
        val dateStr = escapeCsv(DateRange.formatDate(record.occurredAt))
        val timeStr = escapeCsv(DateRange.formatTime(record.occurredAt))
        val ledgerName = escapeCsvText(snapshot.ledgers[record.ledgerId]?.name ?: "未知账本")

        val category = snapshot.categories[record.categoryId]
        val (rawPrimaryName, rawSubName) = if (category != null) {
            if (category.parentId != null) {
                val parent = snapshot.categories[category.parentId]
                Pair(parent?.name ?: "", category.name)
            } else {
                Pair(category.name, "")
            }
        } else {
            Pair("未知分类", "")
        }
        val primaryName = escapeCsvText(rawPrimaryName)
        val subName = escapeCsvText(rawSubName)

        val typeStr = escapeCsv(
            when (record.type) {
                RecordType.EXPENSE -> "支出"
                RecordType.INCOME -> "收入"
                else -> "不计入统计"
            }
        )

        val amountStr = escapeCsv(Money.formatCentsPlain(record.amountCents))
        val noteEscaped = escapeCsvText(record.note)

        val tagList = snapshot.recordTags[record.id].orEmpty().mapNotNull { snapshot.tags[it.tagId] }
            .sortedWith(compareBy({ it.sortOrder }, { it.id })).map { it.name }
        val tagStr = escapeCsvText(tagList.joinToString(";"))

        if (includeAccounts) {
            val accountName = escapeCsvText(record.accountId?.let { snapshot.accounts[it]?.name } ?: "")
            sb.append("$dateStr,$timeStr,$ledgerName,$accountName,$primaryName,$subName,$typeStr,$amountStr,$noteEscaped,$tagStr\n")
        } else {
            sb.append("$dateStr,$timeStr,$ledgerName,$primaryName,$subName,$typeStr,$amountStr,$noteEscaped,$tagStr\n")
        }
    }

    private fun appendTransferRow(
        sb: StringBuilder,
        transfer: AccountTransferEntity,
        accounts: Map<Long, AccountEntity>
    ) {
        val dateStr = escapeCsv(DateRange.formatDate(transfer.occurredAt))
        val timeStr = escapeCsv(DateRange.formatTime(transfer.occurredAt))
        val fromName = accounts[transfer.fromAccountId]?.name ?: "未知账户"
        val toName = accounts[transfer.toAccountId]?.name ?: "未知账户"
        val accountCol = escapeCsvText("$fromName→$toName")
        val amountStr = escapeCsv(Money.formatCentsPlain(transfer.amountCents))
        val feeSuffix = if (transfer.feeCents > 0L) {
            "手续费 ¥${Money.formatCentsPlain(transfer.feeCents)}"
        } else {
            ""
        }
        val rawNote = listOf(transfer.note.trim(), feeSuffix).filter { it.isNotEmpty() }.joinToString(" · ")
        val noteEscaped = escapeCsvText(rawNote)
        sb.append("$dateStr,$timeStr,,$accountCol,,,转账,$amountStr,$noteEscaped,\n")
        if (transfer.feeCents > 0) {
            sb.append("$dateStr,$timeStr,,${escapeCsvText(fromName)},,,转账手续费,${Money.formatCentsPlain(transfer.feeCents)},,\n")
        }
    }

    private fun appendAdjustmentRow(
        sb: StringBuilder,
        adjustment: AccountAdjustmentEntity,
        accounts: Map<Long, AccountEntity>
    ) {
        val dateStr = escapeCsv(DateRange.formatDate(adjustment.occurredAt))
        val timeStr = escapeCsv(DateRange.formatTime(adjustment.occurredAt))
        val accountCol = escapeCsvText(accounts[adjustment.accountId]?.name ?: "未知账户")
        val amountStr = escapeCsv(Money.formatCentsPlain(adjustment.deltaCents))
        val noteEscaped = escapeCsvText(adjustment.note)
        sb.append("$dateStr,$timeStr,,$accountCol,,,余额校准,$amountStr,$noteEscaped,\n")
    }

    private data class CsvTimelineRow(
        val occurredAt: Long,
        val kindOrder: Int,
        val id: Long,
        val emit: () -> Unit
    )

    private data class SnapshotData(
        val records: List<RecordEntity>,
        val ledgers: Map<Long, LedgerEntity>,
        val categories: Map<Long, CategoryEntity>,
        val tags: Map<Long, TagEntity>,
        val recordTags: Map<Long, List<RecordTagEntity>>,
        val accounts: Map<Long, AccountEntity>,
        val transfers: List<AccountTransferEntity>,
        val adjustments: List<AccountAdjustmentEntity>
    )

    /**
     * 对用户可控文本列（备注、账本/账户/分类/标签名）防御 Excel/LibreOffice 公式注入：
     * 若首字符为 =, +, -, @, \t, \r，则前置单引号中和公式语义，再执行标准 RFC 4180 转义。
     */
    internal fun escapeCsvText(value: String): String {
        val neutralized = if (value.firstOrNull() in listOf('\t', '\r', '\n') ||
            value.dropWhile { it.isWhitespace() || it.isISOControl() || it == '\uFEFF' }.firstOrNull()?.let { it in FORMULA_TRIGGER_CHARS } == true) {
            "'$value"
        } else {
            value
        }
        return escapeCsv(neutralized)
    }

    internal fun escapeCsv(value: String): String {
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"${value.replace("\"", "\"\"")}\""
        }
        return value
    }

    private val FORMULA_TRIGGER_CHARS = charArrayOf('=', '+', '-', '@', '\t', '\r')
}
