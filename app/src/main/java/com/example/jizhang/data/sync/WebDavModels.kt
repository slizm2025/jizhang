package com.example.jizhang.data.sync

import kotlinx.serialization.Serializable

@Serializable
enum class CloudSyncProvider {
    WEBDAV,
    GOOGLE_DRIVE
}

@Serializable
data class WebDavConfig(
    val provider: CloudSyncProvider = CloudSyncProvider.WEBDAV,
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val remoteDir: String = "jizhang",
    val googleAccountEmail: String = "",
    val googleAccountName: String = "",
    val googleAuthorized: Boolean = false,
    val autoSyncEnabled: Boolean = false,
    val syncWifiOnly: Boolean = false,
    val encryptEnabled: Boolean = false,
    val encryptPassphrase: String = "",
    val deviceName: String = ""
) {
    val isConfigured: Boolean
        get() = when (provider) {
            CloudSyncProvider.WEBDAV -> serverUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank()
            CloudSyncProvider.GOOGLE_DRIVE -> googleAuthorized
        }

    fun normalizedServerUrl(): String {
        val trimmed = serverUrl.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }

    fun normalizedRemoteDirSegments(): List<String> {
        return remoteDir
            .trim()
            .split("/")
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "." && it != ".." }
    }

    fun displayRemotePath(): String {
        val segs = normalizedRemoteDirSegments()
        return if (segs.isEmpty()) "/" else "/${segs.joinToString("/")}"
    }

    fun locationFingerprint(): String = when (provider) {
        CloudSyncProvider.WEBDAV -> "webdav|${normalizedServerUrl()}|${username.trim()}|${displayRemotePath()}"
        CloudSyncProvider.GOOGLE_DRIVE -> "gdrive|${googleAccountEmail.trim().lowercase()}|${displayRemotePath()}"
    }

    fun providerDisplayName(): String {
        if (provider == CloudSyncProvider.GOOGLE_DRIVE) {
            return "Google 云盘"
        }
        val lower = serverUrl.lowercase()
        return when {
            lower.contains("jianguoyun.com") -> "坚果云"
            lower.contains("nextcloud") -> "Nextcloud"
            lower.contains("owncloud") -> "ownCloud"
            lower.contains("teracloud") || lower.contains("infini-cloud") -> "InfiniCLOUD"
            serverUrl.isBlank() -> "未配置"
            else -> runCatching { java.net.URI(normalizedServerUrl()).host ?: "WebDAV" }.getOrDefault("WebDAV")
        }
    }

    fun googleAccountDisplayLabel(): String {
        return when {
            googleAccountEmail.isNotBlank() -> googleAccountEmail.trim()
            googleAccountName.isNotBlank() -> googleAccountName.trim()
            googleAuthorized -> "已授权 Google 账号"
            else -> "未连接 Google 账号"
        }
    }
}

@Serializable
data class WebDavSyncState(
    val remoteEncrypted: Boolean? = null,
    val lastSyncedRevision: Long = 0L,
    val lastSyncedAt: Long = 0L,
    val lastSyncedHash: String = "",
    val lastError: String? = null,
    val pendingPlainCleanupFile: String? = null,
    val needsPassphraseRotation: Boolean = false
)

@Serializable
data class RemoteSyncMeta(
    val schemaVersion: Int = 1,
    val revision: Long,
    val updatedAt: Long,
    val deviceName: String = "",
    val contentSha256: String,
    val encrypted: Boolean = false,
    val recordCount: Int = 0,
    val ledgerCount: Int = 0,
    val appVersion: String = "",
    val dataFileName: String? = null
) {
    fun resolvedDataFileName(): String {
        val raw = dataFileName?.trim()?.takeIf { it.isNotEmpty() }
        if (raw != null) {
            require(!raw.equals(WebDavSyncController.META_FILE_NAME, ignoreCase = true)) { "元数据不能引用自身" }
            require(!raw.contains('/') && !raw.contains('\\') && raw != "." && raw != "..") {
                "云端元数据中的文件名无效"
            }
            return raw
        }
        return if (encrypted) WebDavSyncController.ENCRYPTED_DATA_FILE_NAME
        else WebDavSyncController.PLAIN_DATA_FILE_NAME
    }
}

enum class SyncDecision {
    UPLOAD_INITIAL,
    ALREADY_IN_SYNC,
    UPLOAD_LOCAL,
    DOWNLOAD_REMOTE,
    CONFLICT
}

enum class ForceSyncDirection {
    UPLOAD,
    DOWNLOAD
}

data class SyncConflictInfo(
    val localRecordCount: Int,
    val localLedgerCount: Int,
    val localHasChanges: Boolean,
    val remoteMeta: RemoteSyncMeta
)

sealed interface WebDavSyncPhase {
    data object Idle : WebDavSyncPhase
    data object Testing : WebDavSyncPhase
    data class Syncing(val message: String) : WebDavSyncPhase
    data class Success(val message: String, val timestamp: Long = System.currentTimeMillis()) : WebDavSyncPhase
    data class Conflict(val info: SyncConflictInfo) : WebDavSyncPhase
    data class Error(val message: String) : WebDavSyncPhase
}

data class WebDavSyncUiState(
    val config: WebDavConfig = WebDavConfig(),
    val syncState: WebDavSyncState = WebDavSyncState(),
    val phase: WebDavSyncPhase = WebDavSyncPhase.Idle,
    val showConflictDialog: Boolean = false
)

/**
 * 纯函数版本冲突决策器（不依赖网络与 Android 框架，方便 100% 单元测试覆盖）。
 */
object WebDavSyncPlanner {

    fun decide(
        localHash: String,
        localRecordCount: Int,
        lastSyncedHash: String,
        lastSyncedRevision: Long,
        remoteMeta: RemoteSyncMeta?,
        hasUserData: Boolean = localRecordCount > 0,
        encryptEnabled: Boolean = false,
        needsPassphraseRotation: Boolean = false
    ): SyncDecision {
        // 1. 云端尚未建立任何同步版本 -> 首次上传
        if (remoteMeta == null) {
            return SyncDecision.UPLOAD_INITIAL
        }

        // 2. 内容哈希完全一致 -> 若需首次加密迁移或已更换加密口令则重传，否则视为已同步
        if (remoteMeta.contentSha256.isNotBlank() && remoteMeta.contentSha256 == localHash) {
            val rotateCurrentRevision = needsPassphraseRotation && remoteMeta.revision == lastSyncedRevision
            return if (encryptEnabled && (!remoteMeta.encrypted || rotateCurrentRevision)) {
                SyncDecision.UPLOAD_LOCAL
            } else {
                SyncDecision.ALREADY_IN_SYNC
            }
        }

        val localChanged = lastSyncedHash.isBlank() || localHash != lastSyncedHash

        // 3. 全新空白设备首次连接已有云端数据 -> 自动下载云端
        if (lastSyncedRevision == 0L && !hasUserData) {
            return SyncDecision.DOWNLOAD_REMOTE
        }

        // 4. 从未同步过但本机与云端都有不同数据 -> 弹出冲突，绝不静默覆盖
        if (lastSyncedRevision == 0L) {
            return SyncDecision.CONFLICT
        }

        // 5. 云端版本号未前进：若本机改过 -> 上传本机；若本机未改但远端摘要与本机不一致（步骤 2 已排除一致）-> 冲突保护
        if (remoteMeta.revision == lastSyncedRevision) {
            return if (localChanged && lastSyncedHash.isNotBlank() && remoteMeta.contentSha256 == lastSyncedHash) {
                SyncDecision.UPLOAD_LOCAL
            } else SyncDecision.CONFLICT
        }

        // 6. 云端版本号更新且本机未改动 -> 拉取云端
        if (remoteMeta.revision > lastSyncedRevision && !localChanged) {
            return SyncDecision.DOWNLOAD_REMOTE
        }

        // 7. 双端并发改动或版本号回退异常 -> 交由用户决策
        return SyncDecision.CONFLICT
    }
}
