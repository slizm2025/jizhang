package com.example.jizhang.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.example.jizhang.BuildConfig
import com.example.jizhang.data.backup.BackupRestore
import com.example.jizhang.data.backup.JsonBackup
import com.example.jizhang.data.backup.hasUserData
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.AppDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicLong

class WebDavSyncController(
    private val appContext: Context,
    private val database: AppDatabase,
    private val userPreferences: UserPreferences,
    val googleAuthManager: GoogleDriveAuthManager = GoogleDriveAuthManager(appContext),
    private val googleDriveClient: GoogleDriveClient = GoogleDriveClient(googleAuthManager),
    private val transport: WebDavTransport = RoutingCloudSyncTransport(
        webDavTransport = OkHttpWebDavClient(),
        googleDriveTransport = googleDriveClient
    ),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val debounceDelayMs: Long = DEBOUNCE_DELAY_MS
) {
    companion object {
        const val META_FILE_NAME = "sync_meta.json"
        const val PLAIN_DATA_FILE_NAME = "jizhang_backup.json.gz"
        const val ENCRYPTED_DATA_FILE_NAME = "jizhang_backup.enc"
        private const val AUTO_SYNC_COOLDOWN_MS = 45_000L
        private const val DEBOUNCE_DELAY_MS = 6_000L
    }

    private val metaJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val syncMutex = Mutex()
    private val lastAutoTriggerMs = AtomicLong(0L)
    private val debounceLock = Any()
    private var debounceTimerJob: Job? = null
    private var syncRunnerJob: Job? = null
    private var pendingResync = false

    private val _uiState = MutableStateFlow(WebDavSyncUiState())
    val uiState: StateFlow<WebDavSyncUiState> = _uiState.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    init {
        scope.launch {
            combine(
                userPreferences.webDavConfig,
                userPreferences.webDavSyncState
            ) { config, state ->
                Pair(config, state)
            }.collect { (config, state) ->
                _uiState.update { it.copy(config = config, syncState = state) }
            }
        }
    }

    fun defaultDeviceName(): String {
        val model = Build.MODEL?.trim().orEmpty()
        val brand = Build.BRAND?.trim().orEmpty()
        return when {
            model.isNotEmpty() && brand.isNotEmpty() && !model.startsWith(brand, ignoreCase = true) -> "$brand $model"
            model.isNotEmpty() -> model
            else -> "Android 设备"
        }
    }

    suspend fun saveConfig(newConfig: WebDavConfig) {
        syncMutex.withLock {
            saveConfigLocked(newConfig)
        }
    }

    private suspend fun saveConfigLocked(newConfig: WebDavConfig) {
        val oldConfig = userPreferences.webDavConfig.first()
        val resolved = newConfig.copy(
            serverUrl = newConfig.serverUrl.trim(),
            username = newConfig.username.trim(),
            remoteDir = newConfig.remoteDir.trim().ifEmpty { "jizhang" },
            deviceName = newConfig.deviceName.trim().ifEmpty { defaultDeviceName() }
        )
        userPreferences.saveWebDavConfig(resolved)

        // 若更换了云盘类型、服务器地址、账号或同步目录，重置本地同步游标，避免与旧目录版本错位
        val locationChanged = oldConfig.locationFingerprint() != resolved.locationFingerprint()
        if (locationChanged) {
            googleDriveClient.clearCache()
            userPreferences.saveWebDavSyncState(WebDavSyncState())
        }
        _uiState.update { it.copy(phase = WebDavSyncPhase.Idle, showConflictDialog = false) }
    }

    /**
     * 完成 Google Play Services 授权后，查询账号信息并持久化为当前 Google 云盘配置。
     */
    suspend fun completeGoogleDriveAuthorization(
        accessToken: String,
        draftConfig: WebDavConfig,
        selectedAccountEmail: String = ""
    ): Result<GoogleDriveAccountInfo> = syncMutex.withLock {
        _uiState.update { it.copy(phase = WebDavSyncPhase.Testing) }
        googleDriveClient.clearCache()
        val accountInfo = googleDriveClient.fetchAccountInfo(accessToken).getOrElse { err ->
            // 如果 Drive API 尚未启用或网络异常，给出准确报错；仅在正常拿到空字段时兜底
            if (err.message?.contains("Google Drive API", ignoreCase = true) == true) {
                val msg = err.message ?: "请先在 Google Cloud 控制台启用 Google Drive API"
                _uiState.update { it.copy(phase = WebDavSyncPhase.Error(msg)) }
                _toastMessage.emit(msg)
                return@withLock Result.failure(err)
            }
            GoogleDriveAccountInfo(email = selectedAccountEmail.trim(), displayName = "")
        }

        val resolvedEmail = accountInfo.email.ifBlank { selectedAccountEmail.trim() }
        val resolvedInfo = accountInfo.copy(email = resolvedEmail)

        googleAuthManager.updateCachedToken(accessToken, resolvedEmail)
        val updated = draftConfig.copy(
            provider = CloudSyncProvider.GOOGLE_DRIVE,
            googleAccountEmail = resolvedEmail,
            googleAccountName = resolvedInfo.displayName,
            googleAuthorized = true
        )

        // 先验证目标目录可建/可访问，成功后再持久化 googleAuthorized = true，避免目录不可达时仍显示已连接
        val dirRes = transport.ensureDirectory(updated)
        dirRes.fold(
            onSuccess = {
                saveConfigLocked(updated)
                val label = updated.googleAccountDisplayLabel()
                val msg = "已连接 Google 云盘 ($label)"
                _uiState.update { it.copy(phase = WebDavSyncPhase.Success(msg)) }
                _toastMessage.emit("$msg · 目录 ${updated.displayRemotePath()}")
                Result.success(resolvedInfo)
            },
            onFailure = { err ->
                googleAuthManager.invalidateCachedToken()
                val msg = err.message ?: "无法访问 Google 云盘目录"
                _uiState.update { it.copy(phase = WebDavSyncPhase.Error(msg)) }
                _toastMessage.emit(msg)
                Result.failure(err)
            }
        )
    }

    /**
     * 断开当前设备的 Google 云盘连接（仅清除本机状态，不影响其他设备授权）。
     */
    suspend fun disconnectGoogleDrive() {
        syncMutex.withLock {
            googleAuthManager.invalidateCachedToken()
            googleDriveClient.clearCache()
            val old = userPreferences.webDavConfig.first()
            saveConfigLocked(
                old.copy(
                    googleAccountEmail = "",
                    googleAccountName = "",
                    googleAuthorized = false
                )
            )
            _toastMessage.emit("已断开 Google 云盘连接")
        }
    }

    fun testConnection(config: WebDavConfig) {
        scope.launch {
            if (!syncMutex.tryLock()) {
                _toastMessage.emit("正在执行同步任务，请稍候")
                return@launch
            }
            try {
                _uiState.update { it.copy(phase = WebDavSyncPhase.Testing) }
                val res = transport.testConnection(config)
                res.onSuccess { msg ->
                    // 顺带验证目标目录可建/可访问
                    val dirRes = transport.ensureDirectory(config)
                    dirRes.onSuccess {
                        _uiState.update { it.copy(phase = WebDavSyncPhase.Success(msg)) }
                        _toastMessage.emit("$msg，目录 ${config.displayRemotePath()} 就绪")
                    }.onFailure { err ->
                        val errMsg = err.message ?: "远端目录不可用"
                        _uiState.update { it.copy(phase = WebDavSyncPhase.Error(errMsg)) }
                        _toastMessage.emit(errMsg)
                    }
                }.onFailure { err ->
                    val errMsg = err.message ?: "连接失败"
                    _uiState.update { it.copy(phase = WebDavSyncPhase.Error(errMsg)) }
                    _toastMessage.emit(errMsg)
                }
            } finally {
                syncMutex.unlock()
            }
        }
    }

    fun syncNow(
        forceDirection: ForceSyncDirection? = null,
        isSilentAuto: Boolean = false
    ) {
        scope.launch {
            performSync(forceDirection = forceDirection, isSilentAuto = isSilentAuto)
        }
    }

    fun maybeAutoSyncOnLaunch() {
        scope.launch {
            maybeAutoSyncOnLaunchAndWait()
        }
    }

    suspend fun maybeAutoSyncOnLaunchAndWait() {
        val config = userPreferences.webDavConfig.first()
        if (!config.isConfigured || !config.autoSyncEnabled) return
        if (config.syncWifiOnly && !isOnWifi()) return
        val now = System.currentTimeMillis()
        val prev = lastAutoTriggerMs.get()
        if (now - prev < AUTO_SYNC_COOLDOWN_MS) return
        if (!lastAutoTriggerMs.compareAndSet(prev, now)) return
        performSync(forceDirection = null, isSilentAuto = true)
    }

    /**
     * 本地记账/修改后调用，6 秒防抖后静默同步至云端。
     * 防抖计时器与真实同步执行彻底解耦：绝不取消正在执行中的 performSync，
     * 若同步期间又有新改动，则在当前同步完成后自动补跑一轮。
     */
    fun notifyLocalDataChanged() {
        synchronized(debounceLock) {
            debounceTimerJob?.cancel()
            debounceTimerJob = scope.launch {
                delay(debounceDelayMs)
                triggerDebouncedSync()
            }
        }
    }

    private fun triggerDebouncedSync() {
        synchronized(debounceLock) {
            if (syncRunnerJob?.isActive == true) {
                pendingResync = true
                return
            }
            pendingResync = false
            syncRunnerJob = scope.launch {
                do {
                    synchronized(debounceLock) { pendingResync = false }
                    runSilentAutoSyncIfEligible()
                } while (synchronized(debounceLock) { pendingResync })
            }
        }
    }

    private suspend fun runSilentAutoSyncIfEligible() {
        val config = userPreferences.webDavConfig.first()
        if (!config.isConfigured || !config.autoSyncEnabled) return
        if (config.syncWifiOnly && !isOnWifi()) return
        lastAutoTriggerMs.set(System.currentTimeMillis())
        performSync(forceDirection = null, isSilentAuto = true)
    }

    fun dismissConflictDialog() {
        _uiState.update { it.copy(showConflictDialog = false) }
    }

    fun reopenConflictDialogIfPresent() {
        if (_uiState.value.phase is WebDavSyncPhase.Conflict) {
            _uiState.update { it.copy(showConflictDialog = true) }
        }
    }

    internal suspend fun performSync(
        forceDirection: ForceSyncDirection? = null,
        isSilentAuto: Boolean = false
    ): Result<String> = syncMutex.withLock {
        val config = userPreferences.webDavConfig.first()
        if (!config.isConfigured) {
            val msg = when (config.provider) {
                CloudSyncProvider.GOOGLE_DRIVE -> "请先连接 Google 账号"
                CloudSyncProvider.WEBDAV -> "请先配置 WebDAV 地址、账号与密码"
            }
            if (!isSilentAuto) {
                _uiState.update { it.copy(phase = WebDavSyncPhase.Error(msg)) }
                _toastMessage.emit(msg)
            }
            return@withLock Result.failure(IllegalStateException(msg))
        }

        if (config.encryptEnabled && config.encryptPassphrase.isBlank()) {
            val msg = "已开启端到端加密，请先填写加密口令"
            _uiState.update { it.copy(phase = WebDavSyncPhase.Error(msg)) }
            if (!isSilentAuto) _toastMessage.emit(msg)
            return@withLock Result.failure(IllegalStateException(msg))
        }

        return@withLock try {
            _uiState.update {
                it.copy(
                    phase = WebDavSyncPhase.Syncing("正在连接云端…"),
                    showConflictDialog = false
                )
            }

            // 1. 确保目标目录存在
            transport.ensureDirectory(config).getOrThrow()

            // 2. 构建本机完整快照与确定性哈希（持有数据锁避免与恢复/周期入账交叉读写）
            val localDto = BackupRestore.withExclusiveAccess {
                JsonBackup.createBackupDto(database, userPreferences)
            }
            val localHash = SyncCrypto.canonicalBackupHash(localDto)
            val syncState = userPreferences.webDavSyncState.first()

            // 3. 拉取云端 meta.json
            _uiState.update { it.copy(phase = WebDavSyncPhase.Syncing("正在比对云端版本…")) }
            val metaBytes = transport.getFile(config, META_FILE_NAME).getOrThrow()
            val remoteMeta = metaBytes?.let { bytes ->
                metaJson.decodeFromString<RemoteSyncMeta>(bytes.toString(Charsets.UTF_8))
            }

            // 4. 决定同步方向
            val decision = when (forceDirection) {
                ForceSyncDirection.UPLOAD -> SyncDecision.UPLOAD_LOCAL
                ForceSyncDirection.DOWNLOAD -> {
                    if (remoteMeta == null) {
                        throw IllegalStateException("云端目录 ${config.displayRemotePath()} 暂无可拉取的同步数据")
                    }
                    SyncDecision.DOWNLOAD_REMOTE
                }
                null -> WebDavSyncPlanner.decide(
                    localHash = localHash,
                    localRecordCount = localDto.records.size,
                    lastSyncedHash = syncState.lastSyncedHash,
                    lastSyncedRevision = syncState.lastSyncedRevision,
                    remoteMeta = remoteMeta,
                    hasUserData = syncState.lastSyncedRevision != 0L || localDto.hasUserData(),
                    encryptEnabled = config.encryptEnabled
                )
            }

            when (decision) {
                SyncDecision.ALREADY_IN_SYNC -> {
                    if (remoteMeta?.encrypted == true && config.encryptEnabled && syncState.remoteEncrypted != true) {
                        verifyEncryptedBackup(config, remoteMeta.contentSha256)
                        transport.deleteFile(config, PLAIN_DATA_FILE_NAME).getOrThrow()
                    }
                    val now = System.currentTimeMillis()
                    val rev = remoteMeta?.revision ?: syncState.lastSyncedRevision
                    userPreferences.saveWebDavSyncState(
                        WebDavSyncState(
                            lastSyncedRevision = rev,
                            remoteEncrypted = remoteMeta?.encrypted,
                            lastSyncedAt = now,
                            lastSyncedHash = localHash,
                            lastError = null
                        )
                    )
                    val msg = "云端与本机已是最新一致"
                    _uiState.update { it.copy(phase = WebDavSyncPhase.Success(msg, now)) }
                    if (!isSilentAuto) _toastMessage.emit(msg)
                    Result.success(msg)
                }

                SyncDecision.UPLOAD_INITIAL, SyncDecision.UPLOAD_LOCAL -> {
                    _uiState.update { it.copy(phase = WebDavSyncPhase.Syncing("正在上传到云端…")) }
                    val plainJson = JsonBackup.encodeDto(localDto)
                    val (dataFileName, dataBytes, contentType) = if (config.encryptEnabled) {
                        Triple(
                            ENCRYPTED_DATA_FILE_NAME,
                            SyncCrypto.encryptJson(plainJson, config.encryptPassphrase),
                            "application/json; charset=utf-8"
                        )
                    } else {
                        Triple(
                            PLAIN_DATA_FILE_NAME,
                            SyncCrypto.gzipCompress(plainJson),
                            "application/gzip"
                        )
                    }

                    // 先写数据文件，再写 sync_meta.json，保证原子发布语义
                    transport.putFile(config, dataFileName, dataBytes, contentType).getOrThrow()
                    val migrateEncryption = config.encryptEnabled && (remoteMeta?.encrypted != true || syncState.remoteEncrypted != true)
                    if (migrateEncryption) verifyEncryptedBackup(config, localHash)

                    val now = System.currentTimeMillis()
                    val nextRevision = maxOf(syncState.lastSyncedRevision, remoteMeta?.revision ?: 0L) + 1L
                    val newMeta = RemoteSyncMeta(
                        schemaVersion = 1,
                        revision = nextRevision,
                        updatedAt = now,
                        deviceName = config.deviceName.ifBlank { defaultDeviceName() },
                        contentSha256 = localHash,
                        encrypted = config.encryptEnabled,
                        recordCount = localDto.records.size,
                        ledgerCount = localDto.ledgers.size,
                        appVersion = BuildConfig.VERSION_NAME
                    )
                    val metaPayload = metaJson.encodeToString(newMeta).toByteArray(Charsets.UTF_8)
                    transport.putFile(config, META_FILE_NAME, metaPayload, "application/json; charset=utf-8").getOrThrow()

                    // 先落盘新版本游标：即便紧随其后的旧明文清理因网络抖动失败，用户继续记账也不会误判为双端冲突
                    val publishedState = WebDavSyncState(
                        lastSyncedRevision = nextRevision,
                        remoteEncrypted = if (migrateEncryption) false else config.encryptEnabled,
                        lastSyncedAt = now,
                        lastSyncedHash = localHash,
                        lastError = null
                    )
                    userPreferences.saveWebDavSyncState(publishedState)
                    userPreferences.setLastBackupTime(now)

                    if (migrateEncryption) {
                        transport.deleteFile(config, PLAIN_DATA_FILE_NAME).getOrThrow()
                        userPreferences.saveWebDavSyncState(publishedState.copy(remoteEncrypted = true))
                    }

                    val msg = "已同步至云端 (#$nextRevision)"
                    _uiState.update { it.copy(phase = WebDavSyncPhase.Success(msg, now)) }
                    if (!isSilentAuto) _toastMessage.emit(msg)
                    Result.success(msg)
                }

                SyncDecision.DOWNLOAD_REMOTE -> {
                    val targetMeta = requireNotNull(remoteMeta)
                    _uiState.update { it.copy(phase = WebDavSyncPhase.Syncing("正在拉取云端数据…")) }
                    val fileName = if (targetMeta.encrypted) ENCRYPTED_DATA_FILE_NAME else PLAIN_DATA_FILE_NAME
                    val rawBytes = transport.getFile(config, fileName).getOrThrow()
                        ?: throw IllegalStateException("云端缺少数据文件 $fileName")

                    val restoredJson = if (targetMeta.encrypted) {
                        SyncCrypto.decryptJson(rawBytes, config.encryptPassphrase)
                    } else {
                        SyncCrypto.gzipDecompress(rawBytes)
                    }

                    // 复用 BackupRestore：覆盖前自动生成本地安全快照
                    check(SyncCrypto.canonicalBackupHash(JsonBackup.parseBackup(restoredJson)) == targetMeta.contentSha256) {
                        "云端数据与版本摘要不一致，请重新同步"
                    }
                    BackupRestore.fromJson(appContext, database, restoredJson, userPreferences).getOrThrow()

                    val afterDto = BackupRestore.withExclusiveAccess {
                        JsonBackup.createBackupDto(database, userPreferences)
                    }
                    val afterHash = SyncCrypto.canonicalBackupHash(afterDto)
                    val now = System.currentTimeMillis()

                    val publishedMeta = if (config.encryptEnabled && !targetMeta.encrypted) {
                        val encrypted = SyncCrypto.encryptJson(restoredJson, config.encryptPassphrase)
                        transport.putFile(config, ENCRYPTED_DATA_FILE_NAME, encrypted, "application/json").getOrThrow()
                        verifyEncryptedBackup(config, targetMeta.contentSha256)
                        val migrated = targetMeta.copy(encrypted = true, revision = targetMeta.revision + 1, updatedAt = now)
                        val metadata = metaJson.encodeToString(migrated).toByteArray(Charsets.UTF_8)
                        transport.putFile(config, META_FILE_NAME, metadata, "application/json").getOrThrow()
                        // 先落盘新版本游标，防止清理明文失败后引发假冲突
                        userPreferences.saveWebDavSyncState(
                            WebDavSyncState(
                                lastSyncedRevision = migrated.revision,
                                remoteEncrypted = false,
                                lastSyncedAt = now,
                                lastSyncedHash = afterHash,
                                lastError = null
                            )
                        )
                        transport.deleteFile(config, PLAIN_DATA_FILE_NAME).getOrThrow()
                        migrated
                    } else {
                        if (targetMeta.encrypted && config.encryptEnabled && syncState.remoteEncrypted != true) {
                            userPreferences.saveWebDavSyncState(
                                WebDavSyncState(
                                    lastSyncedRevision = targetMeta.revision,
                                    remoteEncrypted = false,
                                    lastSyncedAt = now,
                                    lastSyncedHash = afterHash,
                                    lastError = null
                                )
                            )
                            transport.deleteFile(config, PLAIN_DATA_FILE_NAME).getOrThrow()
                        }
                        targetMeta
                    }
                    userPreferences.saveWebDavSyncState(
                        WebDavSyncState(
                            lastSyncedRevision = publishedMeta.revision,
                            remoteEncrypted = publishedMeta.encrypted,
                            lastSyncedAt = now,
                            lastSyncedHash = afterHash,
                            lastError = null
                        )
                    )
                    val msg = "已从云端拉取最新数据 (#${publishedMeta.revision})"
                    _uiState.update { it.copy(phase = WebDavSyncPhase.Success(msg, now)) }
                    _toastMessage.emit(msg)
                    Result.success(msg)
                }

                SyncDecision.CONFLICT -> {
                    val conflictInfo = SyncConflictInfo(
                        localRecordCount = localDto.records.size,
                        localLedgerCount = localDto.ledgers.size,
                        localHasChanges = syncState.lastSyncedHash.isBlank() || localHash != syncState.lastSyncedHash,
                        remoteMeta = requireNotNull(remoteMeta)
                    )
                    _uiState.update {
                        it.copy(
                            phase = WebDavSyncPhase.Conflict(conflictInfo),
                            showConflictDialog = true
                        )
                    }
                    Result.success("检测到双端数据差异，请确认保留版本")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val errMsg = e.message ?: "同步失败"
            val currentState = userPreferences.webDavSyncState.first()
            userPreferences.saveWebDavSyncState(currentState.copy(lastError = errMsg))
            _uiState.update { it.copy(phase = WebDavSyncPhase.Error(errMsg)) }
            if (!isSilentAuto) _toastMessage.emit("云同步失败：$errMsg")
            Result.failure(e)
        }
    }

    private suspend fun verifyEncryptedBackup(config: WebDavConfig, expectedHash: String) {
        val bytes = transport.getFile(config, ENCRYPTED_DATA_FILE_NAME).getOrThrow()
            ?: error("找不到刚上传的加密备份，已保留原备份")
        val restored = JsonBackup.parseBackup(SyncCrypto.decryptJson(bytes, config.encryptPassphrase))
        check(SyncCrypto.canonicalBackupHash(restored) == expectedHash) { "加密备份校验失败，已保留原备份" }
    }

    private fun isOnWifi(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}
