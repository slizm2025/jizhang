package com.example.jizhang.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.backup.CsvExport
import com.example.jizhang.data.backup.JsonBackup
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.di.ServiceLocator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SettingsUiState(
    val lastBackupTime: Long = 0L,
    val isExporting: Boolean = false,
    val isImporting: Boolean = false,
    val pendingImportJson: String? = null
)

class SettingsViewModel(
    private val userPreferences: UserPreferences = ServiceLocator.userPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _message = MutableSharedFlow<String>()
    val message: SharedFlow<String> = _message.asSharedFlow()

    init {
        viewModelScope.launch {
            userPreferences.lastBackupTime.collect { time ->
                _uiState.value = _uiState.value.copy(lastBackupTime = time)
            }
        }
    }

    /**
     * 建议的备份文件名，交给系统文件选择器作为默认值。
     */
    fun suggestJsonFileName(): String = "backup-${timestamp()}.json"

    fun suggestCsvFileName(): String = "export-${timestamp()}.csv"

    private fun timestamp(): String =
        SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())

    /**
     * 导出 JSON 到用户通过系统文件选择器指定的位置。
     *
     * 必须用 SAF（而不是 getExternalFilesDir）：应用私有外部目录会在**卸载时被系统一并删除**，
     * 而备份的全部意义就是「App 没了还能恢复」。此外 Android 11+ 起 /Android/data/ 对
     * 文件管理器和网盘 App 不可见，存在那里就无法同步到云端。
     */
    fun exportJsonTo(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(isExporting = true)
                val jsonString = JsonBackup.createBackupJson(ServiceLocator.database)
                writeTextToUri(context, uri, jsonString)
                userPreferences.setLastBackupTime(System.currentTimeMillis())
                _message.emit("JSON 备份已导出")
            } catch (e: Exception) {
                _message.emit("备份失败: ${e.message}")
            } finally {
                _uiState.value = _uiState.value.copy(isExporting = false)
            }
        }
    }

    fun exportCsvTo(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(isExporting = true)
                val csvContent = CsvExport.exportToCsv(ServiceLocator.database)
                writeTextToUri(context, uri, csvContent)
                _message.emit("CSV 已导出")
            } catch (e: Exception) {
                _message.emit("CSV 导出失败: ${e.message}")
            } finally {
                _uiState.value = _uiState.value.copy(isExporting = false)
            }
        }
    }

    /**
     * 导入 JSON：全量覆盖。
     *
     * 覆盖前先在应用内部目录写一份快照，用于「刚才导错了」的即时撤销。
     * 注意这份快照只能撤销误操作，**不能当灾难备份**——卸载 App 时它会一起消失。
     */
    fun readBackupFile(context: Context, uri: Uri) {
        viewModelScope.launch {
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
            } catch (e: Exception) {
                _message.emit("读取文件失败: ${e.message}")
            } finally {
                _uiState.value = _uiState.value.copy(isImporting = false)
            }
        }
    }

    fun clearPendingImport() {
        _uiState.value = _uiState.value.copy(pendingImportJson = null)
    }

    fun importJsonBackup(context: Context, jsonContent: String) {
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(isImporting = true, pendingImportJson = null)

                val snapshotPath = writePreImportSnapshot(context)

                val result = JsonBackup.restoreFromJson(ServiceLocator.database, jsonContent)
                if (result.isSuccess) {
                    _message.emit("导入恢复成功！覆盖前快照：$snapshotPath")
                } else {
                    _message.emit("导入失败，数据未改动: ${result.exceptionOrNull()?.message}")
                }
            } catch (e: Exception) {
                _message.emit("导入异常: ${e.message}")
            } finally {
                _uiState.value = _uiState.value.copy(isImporting = false)
            }
        }
    }

    private suspend fun writePreImportSnapshot(context: Context): String =
        withContext(Dispatchers.IO) {
            val snapshot = JsonBackup.createBackupJson(ServiceLocator.database)
            val dir = File(context.filesDir, "snapshots")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "snapshot-${timestamp()}.json")
            file.writeText(snapshot)

            // 快照只保留最近 3 份，避免无上限增长
            dir.listFiles { f -> f.name.startsWith("snapshot-") }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(3)
                ?.forEach { it.delete() }

            file.name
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
