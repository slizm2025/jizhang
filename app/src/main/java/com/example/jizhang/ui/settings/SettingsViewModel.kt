package com.example.jizhang.ui.settings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.backup.BackupRestore
import com.example.jizhang.data.backup.BackupSnapshots
import com.example.jizhang.data.backup.CsvExport
import com.example.jizhang.data.backup.JsonBackup
import com.example.jizhang.data.backup.PartialRestoreException
import com.example.jizhang.data.backup.RestoreOutcome
import com.example.jizhang.data.backup.SnapshotItem
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.profile.UserIdentityMode
import com.example.jizhang.data.profile.UserProfile
import com.example.jizhang.data.repo.AccountRepo
import com.example.jizhang.di.ServiceLocator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PendingImportFile(
    val uri: Uri,
    val displayName: String? = null,
    val sizeBytes: Long? = null
)

data class SettingsUiState(
    val lastBackupTime: Long = 0L,
    val isExporting: Boolean = false,
    val isImporting: Boolean = false,
    val pendingImportFile: PendingImportFile? = null,
    val snapshots: List<SnapshotItem> = emptyList(),
    val selectedSnapshotForRestore: SnapshotItem? = null,
    val userProfile: UserProfile = UserProfile(),
    val accountModeEnabled: Boolean = false,
    val activeAccountCount: Int = 0,
    val totalAssetsCents: Long = 0L
)

class SettingsViewModel(
    private val userPreferences: UserPreferences = ServiceLocator.userPreferences,
    private val database: AppDatabase = ServiceLocator.database,
    accountRepo: AccountRepo? = null
) : ViewModel() {

    private val resolvedAccountRepo: AccountRepo = accountRepo
        ?: runCatching {
            if (database === ServiceLocator.database) ServiceLocator.accountRepo else null
        }.getOrNull()
        ?: AccountRepo(
            database = database,
            accountDao = database.accountDao(),
            transferDao = database.accountTransferDao(),
            adjustmentDao = database.accountAdjustmentDao(),
            recordDao = database.recordDao(),
            userPreferences = userPreferences
        )

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _message = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val message: SharedFlow<String> = _message.asSharedFlow()

    private val opMutex = Mutex()

    init {
        viewModelScope.launch {
            userPreferences.lastBackupTime.collect { time ->
                _uiState.update { it.copy(lastBackupTime = time) }
            }
        }
        viewModelScope.launch {
            userPreferences.userProfile.collect { profile ->
                _uiState.update { it.copy(userProfile = profile) }
            }
        }
        viewModelScope.launch {
            userPreferences.accountModeEnabled.collect { enabled ->
                _uiState.update { it.copy(accountModeEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            resolvedAccountRepo.allAccountsWithBalance
                .collect { list ->
                    val active = list.filter { !it.account.archived }
                    val total = active.filter { it.account.includeInTotal }.sumOf { it.balanceCents }
                    _uiState.update {
                        it.copy(activeAccountCount = active.size, totalAssetsCents = total)
                    }
                }
        }
    }

    fun refreshBalances() {
        resolvedAccountRepo.refreshBalances()
    }

    fun setAccountModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferences.setAccountModeEnabled(enabled)
            ServiceLocator.notifyCloudDataChangedIfInitialized()
            _message.emit(
                if (enabled) "已开启账户模式，首页顶栏已显示资产入口"
                else "已关闭账户模式（历史账户与转账数据已完整保留）"
            )
        }
    }

    fun disableIdentityMode() {
        viewModelScope.launch {
            val current = userPreferences.userProfile.first()
            if (current.mode != UserIdentityMode.UNSET) {
                userPreferences.saveUserProfile(
                    current.copy(mode = UserIdentityMode.UNSET)
                )
                ServiceLocator.notifyCloudDataChangedIfInitialized()
                _message.emit("已关闭身份模式（已填配置已保留）")
            }
        }
    }

    fun loadSnapshots(context: Context, showFeedback: Boolean = false) {
        viewModelScope.launch {
            val count = refreshSnapshots(context)
            if (showFeedback && count != null) {
                _message.emit(
                    if (count > 0) "已检索到 $count 份本地安全快照" else "当前暂无本地安全快照"
                )
            }
        }
    }

    private suspend fun refreshSnapshots(context: Context): Int? {
        return try {
            val list = BackupSnapshots.listSnapshots(context)
            _uiState.update { it.copy(snapshots = list) }
            list.size
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _message.emit("加载本地快照失败: ${e.message}")
            null
        }
    }

    /**
     * 建议的备份文件名，交给系统文件选择器作为默认值。
     */
    fun suggestJsonFileName(): String = "backup-${timestamp()}.json"

    fun suggestCsvFileName(): String = "export-${timestamp()}.csv"

    private fun timestamp(): String =
        SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())

    /**
     * 导出 JSON 到用户通过系统文件选择器指定的位置，并同步保存最新本地安全快照且刷新列表。
     */
    fun exportJsonTo(context: Context, uri: Uri) {
        viewModelScope.launch {
            if (!opMutex.tryLock()) {
                _message.emit("当前有其他备份或恢复任务正在执行，请稍候")
                return@launch
            }
            try {
                _uiState.update { it.copy(isExporting = true) }
                val (jsonString, snapshotError) = BackupRestore.withExclusiveAccess {
                    val exported = JsonBackup.createBackupJson(database, userPreferences)
                    writeTextToUri(context, uri, exported)
                    userPreferences.setLastBackupTime(System.currentTimeMillis())

                    // 导出成功后自动写入一份最新本地安全快照，并立即重新检索快照目录刷新 UI
                    val err = try {
                        val savedSnapshot = BackupSnapshots.saveSnapshot(context, exported)
                        BackupSnapshots.pruneSnapshots(context, savedSnapshot)
                        null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        e.message ?: e.javaClass.simpleName
                    }
                    exported to err
                }
                @Suppress("UNUSED_VARIABLE")
                val unused = jsonString
                refreshSnapshots(context)

                if (snapshotError == null) {
                    _message.emit("JSON 备份已导出，并同步更新本地安全快照")
                } else {
                    _message.emit("JSON 备份已导出（本地快照同步失败: $snapshotError）")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.emit("备份失败: ${e.message}")
            } finally {
                _uiState.update { it.copy(isExporting = false) }
                opMutex.unlock()
            }
        }
    }

    fun exportCsvTo(context: Context, uri: Uri) {
        viewModelScope.launch {
            if (!opMutex.tryLock()) {
                _message.emit("当前有其他备份或恢复任务正在执行，请稍候")
                return@launch
            }
            try {
                _uiState.update { it.copy(isExporting = true) }
                val csvContent = CsvExport.exportToCsv(database, userPreferences)
                writeTextToUri(context, uri, csvContent)
                refreshSnapshots(context)
                _message.emit("CSV 已导出")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.emit("CSV 导出失败: ${e.message}")
            } finally {
                _uiState.update { it.copy(isExporting = false) }
                opMutex.unlock()
            }
        }
    }

    /**
     * 导入外部 JSON：仅检查文件可读且非空，缓存 Uri 等待用户确认后流式解析，
     * 避免把几十 MB 的 JSON 全文缓存在 UI 状态中占用双倍堆内存，也不设低于导出能力的硬上限。
     */
    fun readBackupFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            if (!opMutex.tryLock()) {
                _message.emit("当前有其他备份或恢复任务正在执行，请稍候")
                return@launch
            }
            try {
                _uiState.update { it.copy(isImporting = true) }
                val inspected = withContext(Dispatchers.IO) {
                    inspectBackupUri(context, uri)
                }
                if (inspected == null) {
                    _message.emit("备份文件内容为空")
                } else {
                    _uiState.update { it.copy(pendingImportFile = inspected) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.emit("读取文件失败: ${e.message}")
            } finally {
                _uiState.update { it.copy(isImporting = false) }
                opMutex.unlock()
            }
        }
    }

    fun clearPendingImport() {
        _uiState.update { it.copy(pendingImportFile = null) }
    }

    fun selectSnapshotForRestore(snapshot: SnapshotItem) {
        _uiState.update { it.copy(selectedSnapshotForRestore = snapshot) }
    }

    fun clearSelectedSnapshot() {
        _uiState.update { it.copy(selectedSnapshotForRestore = null) }
    }

    fun importJsonBackup(context: Context, uri: Uri) {
        runRestore(context, "导入恢复成功", "导入失败") {
            BackupRestore.fromStream(
                context = context,
                database = database,
                openStream = {
                    context.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("无法打开所选备份文件")
                },
                userPreferences = userPreferences
            )
        }
    }

    fun importJsonBackup(context: Context, jsonContent: String) {
        runRestore(context, "导入恢复成功", "导入失败") {
            BackupRestore.fromJson(context, database, jsonContent, userPreferences)
        }
    }

    fun restoreFromSnapshot(context: Context, snapshot: SnapshotItem) {
        runRestore(context, "快照恢复成功", "快照恢复失败") {
            BackupRestore.fromSnapshot(context, database, snapshot.file, userPreferences)
        }
    }

    private fun runRestore(
        context: Context,
        successMessage: String,
        failureMessage: String,
        restore: suspend () -> Result<RestoreOutcome>
    ) {
        viewModelScope.launch {
            if (!opMutex.tryLock()) {
                _message.emit("当前有其他备份或恢复任务正在执行，请稍候")
                return@launch
            }
            try {
                _uiState.update {
                    it.copy(isImporting = true, pendingImportFile = null, selectedSnapshotForRestore = null)
                }
                val result = restore()
                refreshSnapshots(context)
                if (result.isSuccess) {
                    val outcome = result.getOrThrow()
                    val warning = outcome.cleanupWarning?.let { "；$it" }.orEmpty()
                    _message.emit("$successMessage！覆盖前快照：${outcome.savedSnapshot.name}$warning")
                } else {
                    val err = result.exceptionOrNull()
                    if (err is PartialRestoreException) {
                        _message.emit("$failureMessage（部分生效）: ${err.message}")
                    } else {
                        _message.emit("$failureMessage，数据未改动: ${err?.message}")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.emit("$failureMessage: ${e.message}")
            } finally {
                _uiState.update { it.copy(isImporting = false) }
                opMutex.unlock()
            }
        }
    }

    private fun inspectBackupUri(context: Context, uri: Uri): PendingImportFile? {
        var displayName: String? = null
        var sizeBytes: Long? = null
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) displayName = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }
        val reportedSize = sizeBytes
        if (reportedSize != null && reportedSize > JsonBackup.MAX_STREAM_BACKUP_BYTES) {
            throw IllegalArgumentException(
                "备份文件过大（超过 ${JsonBackup.MAX_STREAM_BACKUP_BYTES / (1024 * 1024)} MB 上限）"
            )
        }

        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("无法打开所选文件")
        val firstNonWhitespaceByte = input.use { stream ->
            val buf = ByteArray(1024)
            var checked = 0
            var firstByte: Int? = null
            var bomChecked = false
            val header = ByteArray(3)
            var headerLen = 0

            while (checked < 64 * 1024 && firstByte == null) {
                val read = stream.read(buf)
                if (read <= 0) break
                var startIdx = 0
                if (!bomChecked) {
                    val toCopy = minOf(3 - headerLen, read)
                    System.arraycopy(buf, 0, header, headerLen, toCopy)
                    headerLen += toCopy
                    if (headerLen == 3) {
                        bomChecked = true
                        val isUtf8Bom = (header[0].toInt() and 0xFF) == 0xEF &&
                            (header[1].toInt() and 0xFF) == 0xBB &&
                            (header[2].toInt() and 0xFF) == 0xBF
                        if (isUtf8Bom) {
                            startIdx = toCopy
                        } else {
                            for (h in 0 until headerLen) {
                                val hb = header[h].toInt() and 0xFF
                                if (hb != ' '.code && hb != '\t'.code && hb != '\n'.code && hb != '\r'.code) {
                                    firstByte = hb
                                    break
                                }
                            }
                            startIdx = toCopy
                        }
                    } else {
                        checked += read
                        continue
                    }
                }
                if (firstByte == null) {
                    for (i in startIdx until read) {
                        val b = buf[i].toInt() and 0xFF
                        if (b != ' '.code && b != '\t'.code && b != '\n'.code && b != '\r'.code) {
                            firstByte = b
                            break
                        }
                    }
                }
                checked += read
            }
            if (firstByte == null && !bomChecked && headerLen > 0) {
                for (h in 0 until headerLen) {
                    val hb = header[h].toInt() and 0xFF
                    if (hb != ' '.code && hb != '\t'.code && hb != '\n'.code && hb != '\r'.code) {
                        firstByte = hb
                        break
                    }
                }
            }
            firstByte
        }
        if (firstNonWhitespaceByte == null) return null
        if (firstNonWhitespaceByte != '{'.code) {
            throw IllegalArgumentException("所选文件不是有效的 JSON 备份文件")
        }

        return PendingImportFile(uri = uri, displayName = displayName, sizeBytes = sizeBytes)
    }

    private suspend fun writeTextToUri(context: Context, uri: Uri, text: String) {
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: throw IllegalStateException("无法写入所选位置")
        }
    }
}
