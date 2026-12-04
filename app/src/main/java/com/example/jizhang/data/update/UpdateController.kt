package com.example.jizhang.data.update

import android.content.Context
import com.example.jizhang.BuildConfig
import com.example.jizhang.data.datastore.UserPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.atomic.AtomicLong

sealed interface UpdatePhase {
    data object Idle : UpdatePhase
    data object Checking : UpdatePhase
    data object UpToDate : UpdatePhase
    data class Available(val release: AppReleaseInfo) : UpdatePhase
    data class Downloading(
        val release: AppReleaseInfo,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdatePhase
    data class ReadyToInstall(
        val release: AppReleaseInfo,
        val apkFile: File,
        val needsUnknownSourcesPermission: Boolean = false
    ) : UpdatePhase
    data class Error(
        val message: String,
        val release: AppReleaseInfo? = null
    ) : UpdatePhase
}

data class UpdateUiState(
    val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    val currentVersionName: String = BuildConfig.VERSION_NAME,
    val phase: UpdatePhase = UpdatePhase.Idle,
    val showDialog: Boolean = false,
    val autoCheckEnabled: Boolean = true,
    val mirrorPrefix: String = "",
    val latestKnownRelease: AppReleaseInfo? = null
)

/**
 * 全局共享的应用更新状态控制器（挂载于 ServiceLocator），
 * 保证主页面静默检查、设置页手动检查与后台 APK 下载共享同一份状态与进度。
 */
class UpdateController(
    private val userPreferences: UserPreferences
) {
    companion object {
        private const val AUTO_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(UpdateUiState())
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private var hasAttemptedAutoCheckThisSession = false
    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private val downloadFileMutex = Mutex()
    private val downloadGeneration = AtomicLong(0L)

    init {
        scope.launch {
            userPreferences.autoCheckUpdate.collect { enabled ->
                _uiState.update { it.copy(autoCheckEnabled = enabled) }
            }
        }
        scope.launch {
            userPreferences.updateMirrorPrefix.collect { prefix ->
                _uiState.update { it.copy(mirrorPrefix = prefix) }
            }
        }
    }

    /**
     * 进入主界面时触发一次静默自动检查（每 6 小时最多 1 次，且尊重「关闭自动检查」与「忽略此版本」）。
     */
    fun maybeAutoCheckOnLaunch() {
        if (hasAttemptedAutoCheckThisSession) return
        hasAttemptedAutoCheckThisSession = true

        scope.launch {
            val enabled = userPreferences.autoCheckUpdate.first()
            if (!enabled) return@launch

            val now = System.currentTimeMillis()
            val lastCheck = userPreferences.lastUpdateCheckTime.first()
            if (now - lastCheck < AUTO_CHECK_INTERVAL_MS) return@launch

            val ignoredCode = userPreferences.ignoredUpdateVersionCode.first()
            val mirror = userPreferences.updateMirrorPrefix.first()
            userPreferences.setLastUpdateCheckTime(now)

            when (val result = AppUpdateManager.checkForUpdate(
                currentVersionCode = BuildConfig.VERSION_CODE,
                currentVersionName = BuildConfig.VERSION_NAME,
                mirrorPrefix = mirror
            )) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.update { it.copy(latestKnownRelease = result.release) }
                    val isIgnored = result.release.versionCode > 0 &&
                        result.release.versionCode == ignoredCode &&
                        !result.release.mandatory
                    if (!isIgnored) {
                        _uiState.update { state ->
                            if (state.phase is UpdatePhase.Downloading || state.phase is UpdatePhase.ReadyToInstall) {
                                state
                            } else {
                                state.copy(
                                    phase = UpdatePhase.Available(result.release),
                                    showDialog = true
                                )
                            }
                        }
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _uiState.update { state ->
                        if (state.phase is UpdatePhase.Downloading || state.phase is UpdatePhase.ReadyToInstall) {
                            state
                        } else {
                            state.copy(phase = UpdatePhase.UpToDate)
                        }
                    }
                }
                is UpdateCheckResult.Error -> {
                    // 静默检查遇到离线或网络波动不打扰用户
                }
            }
        }
    }

    /**
     * 用户在设置页主动点击「检查更新」（无视节流与忽略标记）。
     */
    fun checkManually() {
        if (_uiState.value.phase is UpdatePhase.Downloading) {
            _uiState.update { it.copy(showDialog = true) }
            return
        }
        checkJob?.cancel()
        checkJob = scope.launch {
            _uiState.update { it.copy(phase = UpdatePhase.Checking) }
            val mirror = userPreferences.updateMirrorPrefix.first()
            userPreferences.setLastUpdateCheckTime(System.currentTimeMillis())

            when (val result = AppUpdateManager.checkForUpdate(
                currentVersionCode = BuildConfig.VERSION_CODE,
                currentVersionName = BuildConfig.VERSION_NAME,
                mirrorPrefix = mirror
            )) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.update {
                        it.copy(
                            latestKnownRelease = result.release,
                            phase = UpdatePhase.Available(result.release),
                            showDialog = true
                        )
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _uiState.update { it.copy(phase = UpdatePhase.UpToDate, showDialog = false) }
                    _toastMessage.tryEmit("当前已是最新版本 v${BuildConfig.VERSION_NAME}")
                }
                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            phase = UpdatePhase.Error(result.message),
                            showDialog = false
                        )
                    }
                    _toastMessage.tryEmit("检查更新失败：${result.message}")
                }
            }
        }
    }

    fun startDownload(context: Context, release: AppReleaseInfo) {
        if (downloadJob?.isActive == true) return
        val appContext = context.applicationContext
        val generation = downloadGeneration.incrementAndGet()
        downloadJob = scope.launch {
            _uiState.update {
                it.copy(
                    phase = UpdatePhase.Downloading(release, 0L, release.sizeBytes),
                    showDialog = true
                )
            }
            val mirror = userPreferences.updateMirrorPrefix.first()
            try {
                // 通过 downloadFileMutex 串行化缓存目录读写，防止前一次已取消但尚未退出 I/O 的任务误删新 .part 文件
                val apkFile = downloadFileMutex.withLock {
                    AppUpdateManager.downloadApk(
                        context = appContext,
                        release = release,
                        mirrorPrefix = mirror
                    ) { downloaded, total ->
                        if (downloadGeneration.get() == generation) {
                            _uiState.update { state ->
                                if (state.phase is UpdatePhase.Downloading) {
                                    state.copy(phase = UpdatePhase.Downloading(release, downloaded, total))
                                } else {
                                    state
                                }
                            }
                        }
                    }
                }
                if (downloadGeneration.get() != generation) return@launch
                val canInstall = AppUpdateManager.canRequestPackageInstalls(appContext)
                _uiState.update {
                    it.copy(
                        phase = UpdatePhase.ReadyToInstall(
                            release = release,
                            apkFile = apkFile,
                            needsUnknownSourcesPermission = !canInstall
                        ),
                        showDialog = true
                    )
                }
                if (canInstall) {
                    runCatching {
                        appContext.startActivity(AppUpdateManager.createInstallIntent(appContext, apkFile))
                    }.onFailure {
                        _toastMessage.tryEmit("安装包已就绪，请点击「立即安装」继续")
                    }
                }
            } catch (_: CancellationException) {
                if (downloadGeneration.get() == generation) {
                    _uiState.update {
                        it.copy(phase = UpdatePhase.Available(release), showDialog = false)
                    }
                    _toastMessage.tryEmit("已取消下载")
                }
            } catch (e: Exception) {
                if (downloadGeneration.get() == generation) {
                    _uiState.update {
                        it.copy(
                            phase = UpdatePhase.Error(e.message ?: "下载安装包失败", release),
                            showDialog = true
                        )
                    }
                }
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
    }

    fun launchInstaller(context: Context) {
        val current = _uiState.value.phase as? UpdatePhase.ReadyToInstall ?: return
        val appContext = context.applicationContext
        if (!current.apkFile.exists()) {
            startDownload(appContext, current.release)
            return
        }
        if (!AppUpdateManager.canRequestPackageInstalls(appContext)) {
            _uiState.update {
                it.copy(phase = current.copy(needsUnknownSourcesPermission = true))
            }
            runCatching {
                appContext.startActivity(AppUpdateManager.createUnknownSourcesSettingsIntent(appContext))
                _toastMessage.tryEmit("请先开启「允许安装未知应用」，返回后再点立即安装")
            }.onFailure {
                _toastMessage.tryEmit("无法打开系统授权页，请在系统设置中手动允许安装未知应用")
            }
            return
        }
        _uiState.update {
            it.copy(phase = current.copy(needsUnknownSourcesPermission = false))
        }
        runCatching {
            appContext.startActivity(AppUpdateManager.createInstallIntent(appContext, current.apkFile))
        }.onFailure {
            _toastMessage.tryEmit("唤起系统安装器失败：${it.message ?: "请检查系统安装权限"}")
        }
    }

    fun dismissDialog() {
        _uiState.update { it.copy(showDialog = false) }
    }

    fun reopenDialogIfUpdateKnown() {
        val known = _uiState.value.latestKnownRelease ?: return
        _uiState.update { state ->
            val nextPhase = when (state.phase) {
                is UpdatePhase.Downloading, is UpdatePhase.ReadyToInstall -> state.phase
                else -> UpdatePhase.Available(known)
            }
            state.copy(phase = nextPhase, showDialog = true)
        }
    }

    fun ignoreRelease(release: AppReleaseInfo) {
        scope.launch {
            if (release.versionCode > 0) {
                userPreferences.setIgnoredUpdateVersionCode(release.versionCode)
            }
            _uiState.update { it.copy(showDialog = false) }
        }
    }

    fun setAutoCheckEnabled(enabled: Boolean) {
        scope.launch {
            userPreferences.setAutoCheckUpdate(enabled)
        }
    }

    fun setMirrorPrefix(rawPrefix: String) {
        scope.launch {
            val normalized = UpdateUrlResolver.normalizeMirrorPrefix(rawPrefix)
            if (rawPrefix.isNotBlank() && normalized.isEmpty()) {
                _toastMessage.tryEmit("加速地址需为合法的 https:// 链接")
                return@launch
            }
            userPreferences.setUpdateMirrorPrefix(normalized)
            _toastMessage.tryEmit(
                if (normalized.isEmpty()) "已恢复直连 GitHub" else "已保存下载加速前缀"
            )
        }
    }
}
