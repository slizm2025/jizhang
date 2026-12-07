package com.example.jizhang.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import com.example.jizhang.data.backup.BackupSnapshots
import com.example.jizhang.data.backup.JsonBackup
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.db.entity.LedgerEntity
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsViewModelBackupTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var viewModel: SettingsViewModel
    private val store = ViewModelStore()

    @Before fun setUp() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        context = RuntimeEnvironment.getApplication()
        BackupSnapshots.getSnapshotDir(context).deleteRecursively()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        database.ledgerDao().insert(LedgerEntity(1, "original", "", 0, createdAt = 1))
        viewModel = SettingsViewModel(UserPreferences(context), database)
        store.put("settings", viewModel)
        Unit
    }

    @After fun tearDown() {
        store.clear()
        database.close()
        Dispatchers.resetMain()
    }

    @Test fun repeatedInvalidImportsKeepSnapshotsAndReleaseBusyState() = runBlocking {
        val dir = BackupSnapshots.getSnapshotDir(context).apply { mkdirs() }
        val files = (1..3).map { File(dir, "snapshot-legacy-$it.json").apply { writeText("old-$it") } }
        repeat(3) {
            val message = async(start = CoroutineStart.UNDISPATCHED) { viewModel.message.first() }
            viewModel.importJsonBackup(context, "not-json")
            assertTrue(withTimeout(10000) { message.await() }.startsWith("导入失败"))
            val state = withTimeout(10000) { viewModel.uiState.first { !it.isImporting } }
            assertEquals(files.map { it.name }.toSet(), state.snapshots.map { it.fileName }.toSet())
            assertNull(state.pendingImportFile)
        }
        assertEquals("original", database.ledgerDao().getLedgerById(1)?.name)
        files.forEach { assertTrue(it.exists()) }
    }

    @Test fun localSnapshotRestoreRefreshesListAndCanBeUndone() = runBlocking {
        val target = BackupSnapshots.saveSnapshot(context, JsonBackup.createBackupJson(database))
        val ledger = database.ledgerDao().getLedgerById(1)!!
        database.ledgerDao().update(ledger.copy(name = "current"))
        val selected = BackupSnapshots.listSnapshots(context).single()
        viewModel.selectSnapshotForRestore(selected)

        val restored = async(start = CoroutineStart.UNDISPATCHED) { viewModel.message.first() }
        viewModel.restoreFromSnapshot(context, selected)
        assertTrue(withTimeout(10000) { restored.await() }.startsWith("快照恢复成功"))
        val state = withTimeout(10000) { viewModel.uiState.first { !it.isImporting } }
        assertNull(state.selectedSnapshotForRestore)
        assertEquals("original", database.ledgerDao().getLedgerById(1)?.name)
        val undo = state.snapshots.single { it.file != target }

        val undone = async(start = CoroutineStart.UNDISPATCHED) { viewModel.message.first() }
        viewModel.restoreFromSnapshot(context, undo)
        assertTrue(withTimeout(10000) { undone.await() }.startsWith("快照恢复成功"))
        withTimeout(10000) { viewModel.uiState.first { !it.isImporting } }
        assertEquals("current", database.ledgerDao().getLedgerById(1)?.name)
    }

    @Test fun exportJsonAutomaticallyUpdatesAndPrunesLocalSnapshots() = runBlocking {
        val dir = BackupSnapshots.getSnapshotDir(context).apply { mkdirs() }
        // 预先放入 3 份旧快照
        val oldFiles = (1..3).map { i ->
            File(dir, "snapshot-20250101-00000$i.json").apply {
                writeText("{\"old\":$i}")
                setLastModified(1000L * i)
            }
        }
        viewModel.loadSnapshots(context)
        val before = withTimeout(10000) { viewModel.uiState.first { it.snapshots.size == 3 } }
        assertEquals("snapshot-20250101-000003.json", before.snapshots.first().fileName)

        // 导出 JSON 备份到外部 SAF Uri（使用 Robolectric ShadowContentResolver 模拟输出流）
        val exportUri = Uri.parse("content://com.example.jizhang.test/backup.json")
        val exportedBytes = ByteArrayOutputStream()
        Shadows.shadowOf(context.contentResolver).registerOutputStream(exportUri, exportedBytes)

        val exportMsg = async(start = CoroutineStart.UNDISPATCHED) { viewModel.message.first() }
        viewModel.exportJsonTo(context, exportUri)

        val msg = withTimeout(10000) { exportMsg.await() }
        assertTrue("Actual msg: $msg", msg.contains("JSON 备份已导出"))
        assertTrue("Actual msg: $msg", msg.contains("本地安全快照"))

        val after = withTimeout(10000) {
            viewModel.uiState.first { !it.isExporting && it.snapshots.firstOrNull()?.fileName != "snapshot-20250101-000003.json" }
        }
        assertEquals(3, after.snapshots.size)
        // 最旧的 000001 已被轮换淘汰，最新导出的快照置顶
        assertTrue(after.snapshots.none { it.fileName == oldFiles[0].name })
        assertEquals(exportedBytes.toString(Charsets.UTF_8.name()), after.snapshots.first().file.readText())
        Unit
    }

    @Test fun streamingImportFromUriRestoresExportedBackupIncludingLargePayloadsOver20MiB() = runBlocking {
        // 构造超过原 20 MiB 上限的合法备份 JSON（通过备注填充模拟海量数据）
        val baseJson = JsonBackup.createBackupJson(database)
        val padding = " ".repeat(21 * 1024 * 1024)
        val oversizedJson = "$baseJson$padding"
        assertTrue(oversizedJson.length > 20 * 1024 * 1024)

        // 修改当前库中的账本名，以便验证恢复生效
        val ledger = database.ledgerDao().getLedgerById(1)!!
        database.ledgerDao().update(ledger.copy(name = "modified"))

        val importUri = Uri.parse("content://com.example.jizhang.test/large-backup.json")
        val resolver = Shadows.shadowOf(context.contentResolver)
        resolver.registerInputStream(importUri, oversizedJson.byteInputStream())

        viewModel.readBackupFile(context, importUri)
        val pendingState = withTimeout(10000) { viewModel.uiState.first { !it.isImporting && it.pendingImportFile != null } }
        assertEquals(importUri, pendingState.pendingImportFile!!.uri)

        // 再次注册流供确认恢复时流式读取解析
        resolver.registerInputStream(importUri, oversizedJson.byteInputStream())
        val msgDeferred = async(start = CoroutineStart.UNDISPATCHED) { viewModel.message.first() }
        viewModel.importJsonBackup(context, importUri)
        val msg = withTimeout(20000) { msgDeferred.await() }
        assertTrue("Expected restore success, got: $msg", msg.startsWith("导入恢复成功"))
        val done = withTimeout(10000) { viewModel.uiState.first { !it.isImporting } }
        assertNull(done.pendingImportFile)
        assertEquals("original", database.ledgerDao().getLedgerById(1)?.name)
    }

    @Test fun readBackupFileRejectsNonJsonAndAcceptsUtf8BomJson() = runBlocking {
        val resolver = Shadows.shadowOf(context.contentResolver)

        // 1. 非 JSON 文件（例如文本或二进制头）在预检阶段直接拦截
        val badUri = Uri.parse("content://com.example.jizhang.test/not-backup.txt")
        resolver.registerInputStream(badUri, "PNG_FAKE_BINARY_CONTENT".byteInputStream())
        val errDeferred = async(start = CoroutineStart.UNDISPATCHED) { viewModel.message.first() }
        viewModel.readBackupFile(context, badUri)
        val errMsg = withTimeout(10000) { errDeferred.await() }
        assertTrue("Expected non-JSON error, got: $errMsg", errMsg.contains("有效的 JSON"))
        val afterBad = withTimeout(10000) { viewModel.uiState.first { !it.isImporting } }
        assertNull(afterBad.pendingImportFile)

        // 2. 带 UTF-8 BOM 前缀的合法 JSON 备份可以通过预检并完成流式恢复
        val baseJson = JsonBackup.createBackupJson(database)
        val bomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + baseJson.toByteArray(Charsets.UTF_8)
        val ledger = database.ledgerDao().getLedgerById(1)!!
        database.ledgerDao().update(ledger.copy(name = "before-bom"))

        val bomUri = Uri.parse("content://com.example.jizhang.test/bom-backup.json")
        resolver.registerInputStream(bomUri, bomBytes.inputStream())
        viewModel.readBackupFile(context, bomUri)
        val pending = withTimeout(10000) { viewModel.uiState.first { !it.isImporting && it.pendingImportFile != null } }
        assertEquals(bomUri, pending.pendingImportFile!!.uri)

        resolver.registerInputStream(bomUri, bomBytes.inputStream())
        val okDeferred = async(start = CoroutineStart.UNDISPATCHED) { viewModel.message.first() }
        viewModel.importJsonBackup(context, bomUri)
        assertTrue(withTimeout(10000) { okDeferred.await() }.startsWith("导入恢复成功"))
        assertEquals("original", database.ledgerDao().getLedgerById(1)?.name)
    }
}
