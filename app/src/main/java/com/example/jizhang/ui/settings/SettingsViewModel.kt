package com.example.jizhang.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.backup.BackupRestore
import com.example.jizhang.data.backup.BackupSnapshots
import com.example.jizhang.data.backup.CsvExport
import com.example.jizhang.data.backup.JsonBackup
import com.example.jizhang.data.backup.RestoreOutcome
import com.example.jizhang.data.backup.SnapshotItem
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import com.example.jizhang.data.profile.UserProfile
import com.example.jizhang.di.ServiceLocator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SettingsUiState(
    val lastBackupTime: Long = 0L,
    val isExporting: Boolean = false,
    val isImporting: Boolean = false,
    val pendingImportJson: String? = null,
    val snapshots: List<SnapshotItem> = emptyList(),
    val selectedSnapshotForRestore: SnapshotItem? = null,
    val userProfile: UserProfile = UserProfile()
)

class SettingsViewModel(
    private val userPreferences: UserPreferences = ServiceLocator.userPreferences,
    private val database: AppDatabase = ServiceLocator.database
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _message = MutableSharedFlow<String>()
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
                val jsonString = JsonBackup.createBackupJson(database, userPreferences)
                writeTextToUri(context, uri, jsonString)
                userPreferences.setLastBackupTime(System.currentTimeMillis())

                // 导出成功后自动写入一份最新本地安全快照，并立即重新检索快照目录刷新 UI
                val snapshotError = try {
                    val savedSnapshot = BackupSnapshots.saveSnapshot(context, jsonString)
                    BackupSnapshots.pruneSnapshots(context, savedSnapshot)
                    null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    e.message ?: e.javaClass.simpleName
                }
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
                val csvContent = CsvExport.exportToCsv(database)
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
     * 导入外部 JSON：读取并准备覆盖确认。
     */
    fun readBackupFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            if (!opMutex.tryLock()) {
                _message.emit("当前有其他备份或恢复任务正在执行，请稍候")
                return@launch
            }
            try {
                _uiState.value = _uiState.value.copy(isImporting = true)
                val content = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                        reader.readText()
                    }
                }
                when {
                    content.isNullOrBlank() -> _message.emit("备份文件内容为空")
                    else -> _uiState.value = _uiState.value.copy(pendingImportJson = content)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.emit("读取文件失败: ${e.message}")
            } finally {
                _uiState.value = _uiState.value.copy(isImporting = false)
                opMutex.unlock()
            }
        }
    }

    fun clearPendingImport() {
        _uiState.value = _uiState.value.copy(pendingImportJson = null)
    }

    fun selectSnapshotForRestore(snapshot: SnapshotItem) {
        _uiState.value = _uiState.value.copy(selectedSnapshotForRestore = snapshot)
    }

    fun clearSelectedSnapshot() {
        _uiState.value = _uiState.value.copy(selectedSnapshotForRestore = null)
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
                    it.copy(isImporting = true, pendingImportJson = null, selectedSnapshotForRestore = null)
                }
                val result = restore()
                refreshSnapshots(context)
                if (result.isSuccess) {
                    val outcome = result.getOrThrow()
                    val warning = outcome.cleanupWarning?.let { "；旧快照清理未完成: $it" }.orEmpty()
                    _message.emit("$successMessage！覆盖前快照：${outcome.savedSnapshot.name}$warning")
                } else {
                    _message.emit("$failureMessage，数据未改动: ${result.exceptionOrNull()?.message}")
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

    private suspend fun writeTextToUri(context: Context, uri: Uri, text: String) {
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: throw IllegalStateException("无法写入所选位置")
        }
    }
}
