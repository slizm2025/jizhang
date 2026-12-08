package com.example.jizhang.data.backup

import android.content.Context
import androidx.room.Room
import com.example.jizhang.data.db.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class BackupSnapshotsTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        val dir = BackupSnapshots.getSnapshotDir(context)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `test list snapshots compatible with legacy format`() = runBlocking {
        val dir = BackupSnapshots.getSnapshotDir(context)
        dir.mkdirs()

        // 模拟旧版按旧命名格式生成的文件 snapshot-yyyyMMdd-HHmm.json
        val legacyFile1 = File(dir, "snapshot-20261016-1200.json")
        legacyFile1.writeText("{\"schemaVersion\":1}")
        legacyFile1.setLastModified(1000000L)

        val legacyFile2 = File(dir, "snapshot-20261016-1201.json")
        legacyFile2.writeText("{\"schemaVersion\":1}")
        legacyFile2.setLastModified(2000000L)

        val snapshots = BackupSnapshots.listSnapshots(context)
        assertEquals(2, snapshots.size)
        assertEquals("snapshot-20261016-1201.json", snapshots[0].fileName)
        assertEquals("snapshot-20261016-1200.json", snapshots[1].fileName)

        val readContent = BackupSnapshots.readSnapshot(context, legacyFile1)
        assertEquals("{\"schemaVersion\":1}", readContent)
    }

    @Test
    fun `test save snapshot unique in same minute`() = runBlocking {
        val file1 = BackupSnapshots.saveSnapshot(context, "content-1")
        val file2 = BackupSnapshots.saveSnapshot(context, "content-2")

        assertTrue(file1.exists())
        assertTrue(file2.exists())
        assertFalse("同分钟内保存的快照文件名必须唯一", file1.name == file2.name)

        val list = BackupSnapshots.listSnapshots(context)
        assertEquals(2, list.size)
    }

    @Test
    fun `concurrent saves publish distinct complete snapshots`() = runBlocking {
        val saved = (1..12).map { index ->
            async(Dispatchers.Default) {
                val content = "snapshot-$index".repeat(100)
                BackupSnapshots.saveSnapshot(context, content) to content
            }
        }.awaitAll()

        assertEquals(12, saved.map { it.first.name }.toSet().size)
        saved.forEach { (file, content) -> assertEquals(content, file.readText()) }
        assertEquals(12, BackupSnapshots.listSnapshots(context).size)
        assertTrue(BackupSnapshots.getSnapshotDir(context).listFiles()!!.none { it.name.endsWith(".tmp") })
    }

    @Test
    fun `test keep maximum 3 snapshots`() = runBlocking {
        val dir = BackupSnapshots.getSnapshotDir(context)
        dir.mkdirs()

        val f1 = BackupSnapshots.saveSnapshot(context, "1")
        f1.setLastModified(1000L)
        val f2 = BackupSnapshots.saveSnapshot(context, "2")
        f2.setLastModified(2000L)
        val f3 = BackupSnapshots.saveSnapshot(context, "3")
        f3.setLastModified(3000L)

        val listBeforePrune = BackupSnapshots.listSnapshots(context)
        assertEquals(3, listBeforePrune.size)

        val f4 = BackupSnapshots.saveSnapshot(context, "4")
        f4.setLastModified(4000L)

        // saveSnapshot 不应自动轮换，此时应该有 4 个快照
        assertEquals(4, BackupSnapshots.listSnapshots(context).size)
        assertTrue(f1.exists())

        // 显式 prune 保护 f4
        BackupSnapshots.pruneSnapshots(context, f4)
        val listAfterPrune = BackupSnapshots.listSnapshots(context)
        assertEquals(3, listAfterPrune.size)
        assertFalse(f1.exists())
        assertTrue(f2.exists())
        assertTrue(f3.exists())
        assertTrue(f4.exists())
    }

    @Test
    fun `test read target before rotate allows restoring oldest snapshot`() = runBlocking {
        val dir = BackupSnapshots.getSnapshotDir(context)
        dir.mkdirs()

        // 已经有 3 个快照
        val f1 = BackupSnapshots.saveSnapshot(context, "snapshot-data-1")
        f1.setLastModified(1000L)
        val f2 = BackupSnapshots.saveSnapshot(context, "snapshot-data-2")
        f2.setLastModified(2000L)
        val f3 = BackupSnapshots.saveSnapshot(context, "snapshot-data-3")
        f3.setLastModified(3000L)

        val targetSnapshot = BackupSnapshots.listSnapshots(context).last()
        assertEquals(f1.name, targetSnapshot.fileName)

        // 核心流程：先读取目标、保存新快照、恢复成功后再 prune 轮换
        val contentToRestore = BackupSnapshots.readSnapshot(context, targetSnapshot.file)
        assertEquals("snapshot-data-1", contentToRestore)

        val newPreRestoreSnapshot = BackupSnapshots.saveSnapshot(context, "current-data-before-restore")
        newPreRestoreSnapshot.setLastModified(4000L)

        // 保存阶段旧文件不动
        assertTrue(f1.exists())

        // 模拟恢复成功后 prune，保护新快照
        BackupSnapshots.pruneSnapshots(context, newPreRestoreSnapshot)

        // 此时 f1 已经被轮换删除，新快照保留
        assertFalse(f1.exists())
        assertTrue(newPreRestoreSnapshot.exists())
        assertEquals("snapshot-data-1", contentToRestore)
    }

    @Test
    fun `test pre restore snapshot survives when older files have future timestamps`() = runBlocking {
        val dir = BackupSnapshots.getSnapshotDir(context)
        dir.mkdirs()
        repeat(3) { index ->
            File(dir, "snapshot-legacy-$index.json").apply {
                writeText("old-$index")
                setLastModified(System.currentTimeMillis() + 86400000L + index)
            }
        }
        val snapshot = BackupSnapshots.saveSnapshot(context, "current-before-restore")
        assertTrue(snapshot.exists())
        // 保存后未轮换前共有 4 个
        assertEquals(4, BackupSnapshots.listSnapshots(context).size)
        // 模拟恢复成功后 prune 保护刚创建的快照
        BackupSnapshots.pruneSnapshots(context, snapshot)
        assertEquals("current-before-restore", BackupSnapshots.readSnapshot(context, snapshot))
        assertEquals(3, BackupSnapshots.listSnapshots(context).size)
        assertTrue("即使其他文件有时钟未来时间戳，受保护文件也必须保留", snapshot.exists())
    }

    @Test
    fun `test save snapshot does not prune old snapshots`() = runBlocking {
        val dir = BackupSnapshots.getSnapshotDir(context)
        dir.mkdirs()
        repeat(5) { i ->
            val f = BackupSnapshots.saveSnapshot(context, "snap-$i")
            assertTrue(f.exists())
        }
        assertEquals(5, BackupSnapshots.listSnapshots(context).size)
    }

    @Test
    fun `test list snapshots ignores tmp and non snapshot files`() = runBlocking {
        val dir = BackupSnapshots.getSnapshotDir(context)
        dir.mkdirs()
        val valid = BackupSnapshots.saveSnapshot(context, "valid-json")
        val tmpFile = File(dir, ".tmp-snapshot-test.tmp").apply { writeText("tmp") }
        val otherFile = File(dir, "other.json").apply { writeText("other") }
        val wrongSuffix = File(dir, "snapshot-test.txt").apply { writeText("txt") }

        val list = BackupSnapshots.listSnapshots(context)
        assertEquals(1, list.size)
        assertEquals(valid.name, list.first().fileName)

        assertTrue(tmpFile.delete())
        assertTrue(otherFile.delete())
        assertTrue(wrongSuffix.delete())
    }

    @Test
    fun `test delete snapshot successfully deletes target`() = runBlocking {
        val file = BackupSnapshots.saveSnapshot(context, "to-delete")
        assertTrue(file.exists())
        assertEquals(1, BackupSnapshots.listSnapshots(context).size)

        BackupSnapshots.deleteSnapshot(context, file)
        assertFalse(file.exists())
        assertEquals(0, BackupSnapshots.listSnapshots(context).size)
    }

    @Test
    fun `test delete snapshot rejects outside file or nonexistent file`() = runBlocking {
        val outsideFile = File(context.filesDir, "snapshot-outside.json").apply { writeText("outside") }
        try {
            BackupSnapshots.deleteSnapshot(context, outsideFile)
            fail("删除快照目录外的文件必须抛出 SecurityException")
        } catch (e: SecurityException) {
            // expected
        } finally {
            outsideFile.delete()
        }

        val dir = BackupSnapshots.getSnapshotDir(context)
        val nonexistent = File(dir, "snapshot-not-exists.json")
        try {
            BackupSnapshots.deleteSnapshot(context, nonexistent)
            fail("删除不存在的快照文件必须抛出 SecurityException")
        } catch (e: SecurityException) {
            // expected
        }
    }

    @Test
    fun `test prune snapshots rejects outside file and nonexistent protected file`() = runBlocking {
        val dir = BackupSnapshots.getSnapshotDir(context)
        dir.mkdirs()
        val f1 = BackupSnapshots.saveSnapshot(context, "1")
        val f2 = BackupSnapshots.saveSnapshot(context, "2")
        val f3 = BackupSnapshots.saveSnapshot(context, "3")
        val f4 = BackupSnapshots.saveSnapshot(context, "4")

        val outsideFile = File(context.filesDir, "snapshot-outside.json").apply { writeText("outside") }
        try {
            BackupSnapshots.pruneSnapshots(context, outsideFile)
            fail("prune 保护快照目录外的文件必须抛出 SecurityException")
        } catch (e: SecurityException) {
            // expected
        } finally {
            outsideFile.delete()
        }

        val nonexistent = File(dir, "snapshot-nonexistent.json")
        try {
            BackupSnapshots.pruneSnapshots(context, nonexistent)
            fail("prune 保护不存在的文件必须抛出 SecurityException 且不删除历史快照")
        } catch (e: SecurityException) {
            // expected
        }

        // 校验历史快照均未被误删
        val list = BackupSnapshots.listSnapshots(context)
        assertEquals(4, list.size)
        assertTrue(f1.exists())
        assertTrue(f2.exists())
        assertTrue(f3.exists())
        assertTrue(f4.exists())
    }
    @Test
    fun `test readSnapshot rejects files outside snapshots dir`() = runBlocking {
        val outsideFile = File(context.filesDir, "outside.json")
        outsideFile.writeText("malicious")

        try {
            BackupSnapshots.readSnapshot(context, outsideFile)
            fail("读取快照目录外的文件必须抛出 SecurityException")
        } catch (e: SecurityException) {
            // expected
        } finally {
            outsideFile.delete()
        }
    }

    @Test
    fun `test restore legacy budgets with null ledgerId or categoryId`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val legacyJson = """
            {
              "schemaVersion": 1,
              "exportedAt": 1700000000000,
              "appVersion": "1.0.0",
              "ledgers": [
                {
                  "id": 1,
                  "name": "日常",
                  "icon": "art:ledger_daily",
                  "colorArgb": -1,
                  "archived": false,
                  "sortOrder": 0,
                  "createdAt": 1700000000000
                }
              ],
              "categories": [
                {
                  "id": 2,
                  "parentId": null,
                  "name": "餐饮",
                  "icon": "art:food",
                  "colorArgb": -1,
                  "type": 0,
                  "sortOrder": 0,
                  "hidden": false,
                  "isPreset": false
                }
              ],
              "tags": [],
              "records": [],
              "recordTags": [],
              "budgets": [
                {
                  "id": 1,
                  "ledgerId": null,
                  "categoryId": null,
                  "yearMonth": 202610,
                  "amountCents": 10000
                },
                {
                  "id": 2,
                  "ledgerId": 0,
                  "categoryId": null,
                  "yearMonth": 202610,
                  "amountCents": 20000
                },
                {
                  "id": 3,
                  "ledgerId": 1,
                  "categoryId": 2,
                  "yearMonth": 202610,
                  "amountCents": 30000
                }
              ]
            }
        """.trimIndent()

        val result = JsonBackup.restoreFromJson(db, legacyJson)
        assertTrue(result.isSuccess)

        val budgetList = db.budgetDao().getAllBudgets().first()
        assertEquals(2, budgetList.size)

        val totalBudget = budgetList.find { it.ledgerId == 0L && it.categoryId == 0L }
        assertNotNull(totalBudget)
        assertEquals(20000L, totalBudget?.amountCents)
        assertEquals(2L, totalBudget?.id)

        val catBudget = budgetList.find { it.ledgerId == 1L && it.categoryId == 2L }
        assertNotNull(catBudget)
        assertEquals(30000L, catBudget?.amountCents)

        db.close()
    }

    @Test
    fun `test restore malformed budgets fails without silent drop`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        // 畸形数据：yearMonth 字段格式不合法或缺失必填项，不可静默丢弃
        val malformedJson = """
            {
              "schemaVersion": 1,
              "exportedAt": 1700000000000,
              "appVersion": "1.0.0",
              "ledgers": [
                {
                  "id": 1,
                  "name": "日常",
                  "icon": "art:ledger_daily",
                  "colorArgb": -1,
                  "archived": false,
                  "sortOrder": 0,
                  "createdAt": 1700000000000
                }
              ],
              "categories": [
                {
                  "id": 2,
                  "parentId": null,
                  "name": "餐饮",
                  "icon": "art:food",
                  "colorArgb": -1,
                  "type": 0,
                  "sortOrder": 0,
                  "hidden": false,
                  "isPreset": false
                }
              ],
              "tags": [],
              "records": [],
              "recordTags": [],
              "budgets": [
                {
                  "id": 1,
                  "ledgerId": null,
                  "categoryId": null,
                  "yearMonth": "invalid_int",
                  "amountCents": 10000
                }
              ]
            }
        """.trimIndent()

        val result = JsonBackup.restoreFromJson(db, malformedJson)
        assertTrue("畸形数据必须返回 failure 且不修改库", result.isFailure)

        db.close()
    }

    @Test
    fun `test pruneSnapshots cleans up stale orphan tmp files`() = runBlocking {
        val dir = BackupSnapshots.getSnapshotDir(context).apply { mkdirs() }
        val valid = BackupSnapshots.saveSnapshot(context, """{"ok":1}""")
        val staleTmp = File(dir, ".tmp-snapshot-stale.tmp").apply {
            writeText("partial")
            setLastModified(System.currentTimeMillis() - 10 * 60 * 1000L)
        }
        val freshTmp = File(dir, ".tmp-snapshot-active.tmp").apply {
            writeText("writing")
            setLastModified(System.currentTimeMillis())
        }

        BackupSnapshots.pruneSnapshots(context, valid)

        assertTrue(valid.exists())
        assertTrue("超过 5 分钟的孤立临时文件应被清理", !staleTmp.exists())
        assertTrue("正在写入的新鲜临时文件不应被误删", freshTmp.exists())
    }
}
