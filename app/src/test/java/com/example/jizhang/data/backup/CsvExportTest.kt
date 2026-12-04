package com.example.jizhang.data.backup

import android.content.Context
import androidx.room.Room
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordTagEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.db.entity.TagEntity
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CsvExportTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    /**
     * 极简 RFC 4180 CSV 解析器，用于无第三方库下精准核验导出字段
     */
    private fun parseCsv(csvText: String): Pair<Boolean, List<List<String>>> {
        var text = csvText
        val hasBom = text.startsWith("\uFEFF")
        if (hasBom) {
            text = text.substring(1)
        }

        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        currentField.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    currentField.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                    }
                    '\r' -> {
                        if (i + 1 < text.length && text[i + 1] == '\n') {
                            i++
                        }
                        currentRow.add(currentField.toString())
                        currentField.clear()
                        rows.add(ArrayList(currentRow))
                        currentRow.clear()
                    }
                    '\n' -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                        rows.add(ArrayList(currentRow))
                        currentRow.clear()
                    }
                    else -> currentField.append(c)
                }
            }
            i++
        }

        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            rows.add(currentRow)
        }

        return Pair(hasBom, rows)
    }

    @Test
    fun testExportWithComplexEscapingAndSnapshot() = runBlocking {
        val now = System.currentTimeMillis()

        // 1. 账本名称包含逗号、换行符(\r\n)与双引号
        val ledgerId = database.ledgerDao().insert(
            LedgerEntity(
                name = "日常,带逗号\r\n和\"双引号\"账本",
                icon = "wallet",
                colorArgb = 0,
                archived = false,
                sortOrder = 0,
                createdAt = now
            )
        )

        // 2. 一级分类包含逗号与双引号
        val parentCatId = database.categoryDao().insert(
            CategoryEntity(
                parentId = null,
                name = "餐饮,与\"美食\"",
                icon = "food",
                colorArgb = 1,
                type = RecordType.EXPENSE,
                sortOrder = 0,
                hidden = false,
                isPreset = false
            )
        )

        // 3. 二级分类包含回车与换行
        val subCatId = database.categoryDao().insert(
            CategoryEntity(
                parentId = parentCatId,
                name = "外卖\r\n午餐,套餐\"A\"",
                icon = "food_sub",
                colorArgb = 2,
                type = RecordType.EXPENSE,
                sortOrder = 0,
                hidden = false,
                isPreset = false
            )
        )

        // 4. 标签包含逗号、引号与回车
        val tag1Id = database.tagDao().insert(
            TagEntity(name = "报销,待审\"核\"", colorArgb = 3, sortOrder = 0, createdAt = now)
        )
        val tag2Id = database.tagDao().insert(
            TagEntity(name = "加班\r餐", colorArgb = 4, sortOrder = 1, createdAt = now)
        )

        // 5. 插入多条记录：包含 EXCLUDE 类型、超大额 Long 精度、复杂备注
        // 第一条：大额支出，复杂备注
        val largeCents = 98765432109876L // 987654321098.76 元，验证 Long 精度不丢失
        val record1Id = database.recordDao().insert(
            RecordEntity(
                ledgerId = ledgerId,
                categoryId = subCatId,
                amountCents = largeCents,
                type = RecordType.EXPENSE,
                occurredAt = now,
                note = "备注带,逗号和\r\n换行以及\"引号\"",
                createdAt = now,
                updatedAt = now
            )
        )
        database.recordTagDao().insert(RecordTagEntity(recordId = record1Id, tagId = tag1Id))
        database.recordTagDao().insert(RecordTagEntity(recordId = record1Id, tagId = tag2Id))

        // 第二条：EXCLUDE 类型（不计入统计），仅一级分类
        database.recordDao().insert(
            RecordEntity(
                ledgerId = ledgerId,
                categoryId = parentCatId,
                amountCents = 10050L, // 100.50 元
                type = RecordType.EXCLUDE,
                occurredAt = now - 10000L,
                note = "转账,自用",
                createdAt = now,
                updatedAt = now
            )
        )

        // 执行导出
        val csv = CsvExport.exportToCsv(database)

        // 验证 BOM
        assertTrue("必须以 UTF-8 BOM 开头", csv.startsWith("\uFEFF"))

        // 解析并验证行列
        val (hasBom, rows) = parseCsv(csv)
        assertTrue(hasBom)

        // 验证表头
        val header = rows[0]
        val expectedHeader = listOf("日期", "时间", "账本", "一级分类", "二级分类", "类型", "金额(元)", "备注", "标签")
        assertEquals(expectedHeader, header)

        // 验证有 2 条数据行（倒序排列）
        assertEquals(3, rows.size)

        val row1 = rows[1] // record1 (occurredAt = now)
        assertEquals(DateRange.formatDate(now), row1[0])
        assertEquals(DateRange.formatTime(now), row1[1])
        assertEquals("日常,带逗号\r\n和\"双引号\"账本", row1[2])
        assertEquals("餐饮,与\"美食\"", row1[3])
        assertEquals("外卖\r\n午餐,套餐\"A\"", row1[4])
        assertEquals("支出", row1[5])
        assertEquals(Money.formatCentsPlain(largeCents), row1[6])
        assertEquals("987654321098.76", row1[6])
        assertEquals("备注带,逗号和\r\n换行以及\"引号\"", row1[7])
        // 标签合并以分号分隔："报销,待审"核";加班\r餐"
        assertEquals("报销,待审\"核\";加班\r餐", row1[8])

        val row2 = rows[2] // record2 (occurredAt = now - 10000L, type = EXCLUDE)
        assertEquals("不计入统计", row2[5])
        assertEquals("100.50", row2[6])
        assertEquals("餐饮,与\"美食\"", row2[3])
        assertEquals("", row2[4]) // 无二级分类时应为空字符串
        assertEquals("转账,自用", row2[7])
    }

    @Test
    fun testEscapeCsvDirectly() {
        assertEquals("normal", CsvExport.escapeCsv("normal"))
        assertEquals("\"with,comma\"", CsvExport.escapeCsv("with,comma"))
        assertEquals("\"with\"\"quote\"\"\"", CsvExport.escapeCsv("with\"quote\""))
        assertEquals("\"with\nnewline\"", CsvExport.escapeCsv("with\nnewline"))
        assertEquals("\"with\rcarriage_return\"", CsvExport.escapeCsv("with\rcarriage_return"))
        assertEquals("\"mixed,with\r\nand\"\"quotes\"\"\"", CsvExport.escapeCsv("mixed,with\r\nand\"quotes\""))

        // Excel 公式注入中和
        assertEquals("'=SUM(A1:A10)", CsvExport.escapeCsvText("=SUM(A1:A10)"))
        assertEquals("'+cmd|' /C calc'!A0", CsvExport.escapeCsvText("+cmd|' /C calc'!A0"))
        assertEquals("'-2+3", CsvExport.escapeCsvText("-2+3"))
        assertEquals("'@SUM(1+1)", CsvExport.escapeCsvText("@SUM(1+1)"))
        assertEquals("\"'=1,2\"", CsvExport.escapeCsvText("=1,2"))
        assertEquals("普通备注", CsvExport.escapeCsvText("普通备注"))
    }
}
