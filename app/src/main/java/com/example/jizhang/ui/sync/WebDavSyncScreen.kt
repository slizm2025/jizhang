package com.example.jizhang.ui.sync

import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.jizhang.R
import com.example.jizhang.data.sync.CloudSyncProvider
import com.example.jizhang.data.sync.ForceSyncDirection
import com.example.jizhang.data.sync.GoogleAuthStepResult
import com.example.jizhang.data.sync.SyncConflictInfo
import com.example.jizhang.data.sync.WebDavConfig
import com.example.jizhang.data.sync.WebDavSyncController
import com.example.jizhang.data.sync.WebDavSyncPhase
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.AppleSegmentedControl
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.theme.ClayCoral
import com.example.jizhang.ui.theme.HoneyAmber
import com.example.jizhang.ui.theme.TeaLeaf
import com.example.jizhang.util.DateRange
import kotlinx.coroutines.launch

private data class WebDavPreset(
    val name: String,
    val serverUrl: String
)

private val WEBDAV_PRESETS = listOf(
    WebDavPreset("坚果云", "https://dav.jianguoyun.com/dav/"),
    WebDavPreset("Alist / 自建", "https://your-domain.com/dav/"),
    WebDavPreset("Nextcloud", "https://cloud.example.com/remote.php/dav/files/username/")
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebDavSyncScreen(
    onNavigateBack: () -> Unit,
    controller: WebDavSyncController = ServiceLocator.webDavSyncController
) {
    val uiState by controller.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val savedConfig = uiState.config
    var selectedProvider by remember(savedConfig.provider) { mutableStateOf(savedConfig.provider) }
    var serverUrl by remember(savedConfig.serverUrl) { mutableStateOf(savedConfig.serverUrl) }
    var username by remember(savedConfig.username) { mutableStateOf(savedConfig.username) }
    var password by remember(savedConfig.password) { mutableStateOf(savedConfig.password) }
    var remoteDir by remember(savedConfig.remoteDir) { mutableStateOf(savedConfig.remoteDir.ifBlank { "jizhang" }) }
    var autoSyncEnabled by remember(savedConfig.autoSyncEnabled) { mutableStateOf(savedConfig.autoSyncEnabled) }
    var syncWifiOnly by remember(savedConfig.syncWifiOnly) { mutableStateOf(savedConfig.syncWifiOnly) }
    var encryptEnabled by remember(savedConfig.encryptEnabled) { mutableStateOf(savedConfig.encryptEnabled) }
    var encryptPassphrase by remember(savedConfig.encryptPassphrase) { mutableStateOf(savedConfig.encryptPassphrase) }
    var deviceName by remember(savedConfig.deviceName) {
        mutableStateOf(savedConfig.deviceName.ifBlank { controller.defaultDeviceName() })
    }

    var passwordVisible by remember { mutableStateOf(false) }
    var passphraseVisible by remember { mutableStateOf(false) }
    var pendingForceAction by remember { mutableStateOf<ForceSyncDirection?>(null) }
    var showDisconnectDialog by remember { mutableStateOf(false) }
    var isAuthorizingGoogle by remember { mutableStateOf(false) }
    var pendingSelectedGoogleEmail by remember { mutableStateOf<String?>(null) }

    val isBusy = isAuthorizingGoogle ||
        uiState.phase is WebDavSyncPhase.Testing ||
        uiState.phase is WebDavSyncPhase.Syncing

    fun buildDraftConfig(providerOverride: CloudSyncProvider = selectedProvider): WebDavConfig = WebDavConfig(
        provider = providerOverride,
        serverUrl = serverUrl.trim(),
        username = username.trim(),
        password = password,
        remoteDir = remoteDir.trim().ifEmpty { "jizhang" },
        googleAccountEmail = savedConfig.googleAccountEmail,
        googleAccountName = savedConfig.googleAccountName,
        googleAuthorized = savedConfig.googleAuthorized,
        autoSyncEnabled = autoSyncEnabled,
        syncWifiOnly = syncWifiOnly,
        encryptEnabled = encryptEnabled,
        encryptPassphrase = encryptPassphrase,
        deviceName = deviceName.trim().ifEmpty { controller.defaultDeviceName() }
    )

    val googleAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val activity = context.findActivity()
        if (activity == null) {
            isAuthorizingGoogle = false
            Toast.makeText(context, "无法获取页面上下文，请重试", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        val chosenEmail = pendingSelectedGoogleEmail
        val step = controller.googleAuthManager.handleAuthorizationIntentResult(
            activity = activity,
            data = activityResult.data,
            accountEmail = chosenEmail
        )
        when (step) {
            is GoogleAuthStepResult.Authorized -> {
                scope.launch {
                    try {
                        controller.completeGoogleDriveAuthorization(
                            accessToken = step.accessToken,
                            draftConfig = buildDraftConfig(CloudSyncProvider.GOOGLE_DRIVE),
                            selectedAccountEmail = chosenEmail.orEmpty()
                        )
                    } finally {
                        pendingSelectedGoogleEmail = null
                        isAuthorizingGoogle = false
                    }
                }
            }
            is GoogleAuthStepResult.Error -> {
                pendingSelectedGoogleEmail = null
                isAuthorizingGoogle = false
                Toast.makeText(context, step.message, Toast.LENGTH_LONG).show()
            }
            is GoogleAuthStepResult.NeedsConsent -> {
                pendingSelectedGoogleEmail = null
                isAuthorizingGoogle = false
            }
        }
    }

    fun authorizeGoogleAccount(activity: Activity, accountEmail: String?) {
        isAuthorizingGoogle = true
        pendingSelectedGoogleEmail = accountEmail
        scope.launch {
            when (val step = controller.googleAuthManager.requestInteractiveAuthorization(activity, accountEmail)) {
                is GoogleAuthStepResult.NeedsConsent -> {
                    runCatching {
                        googleAuthLauncher.launch(IntentSenderRequest.Builder(step.pendingIntent).build())
                    }.onFailure { err ->
                        pendingSelectedGoogleEmail = null
                        isAuthorizingGoogle = false
                        Toast.makeText(context, "无法打开 Google 授权页：${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
                is GoogleAuthStepResult.Authorized -> {
                    try {
                        controller.completeGoogleDriveAuthorization(
                            accessToken = step.accessToken,
                            draftConfig = buildDraftConfig(CloudSyncProvider.GOOGLE_DRIVE),
                            selectedAccountEmail = accountEmail.orEmpty()
                        )
                    } finally {
                        pendingSelectedGoogleEmail = null
                        isAuthorizingGoogle = false
                    }
                }
                is GoogleAuthStepResult.Error -> {
                    pendingSelectedGoogleEmail = null
                    isAuthorizingGoogle = false
                    Toast.makeText(context, step.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val googleAccountPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { activityResult ->
        val activity = context.findActivity()
        if (activityResult.resultCode != Activity.RESULT_OK || activity == null) {
            isAuthorizingGoogle = false
            return@rememberLauncherForActivityResult
        }
        val chosenEmail = activityResult.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)?.trim()
        if (chosenEmail.isNullOrBlank()) {
            isAuthorizingGoogle = false
            Toast.makeText(context, "未选择 Google 账号", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        authorizeGoogleAccount(activity, chosenEmail)
    }

    fun startGoogleConnect() {
        val activity = context.findActivity()
        if (activity == null) {
            Toast.makeText(context, "当前页面无法调起 Google 授权", Toast.LENGTH_SHORT).show()
            return
        }
        if (!controller.googleAuthManager.isPlayServicesAvailable()) {
            Toast.makeText(context, "当前设备未启用 Google Play 服务，请先在系统设置中开启 Google 服务框架", Toast.LENGTH_LONG).show()
            return
        }
        isAuthorizingGoogle = true
        val pickerIntent = controller.googleAuthManager.buildChooseAccountIntent(
            currentAccountEmail = savedConfig.googleAccountEmail.ifBlank { null }
        )
        runCatching {
            googleAccountPickerLauncher.launch(pickerIntent)
        }.onFailure {
            // 极少数 ROM 若不支持 AccountPicker，自动降级为直接授权
            authorizeGoogleAccount(activity, null)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Text(
                        "云同步",
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        letterSpacing = (-0.2).sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. 顶部云同步状态与主操作卡
            item(key = "sync_hero") {
                val syncState = uiState.syncState
                val (statusLabel, statusColor) = when (val phase = uiState.phase) {
                    is WebDavSyncPhase.Testing -> "连接检测中…" to HoneyAmber
                    is WebDavSyncPhase.Syncing -> phase.message to HoneyAmber
                    is WebDavSyncPhase.Conflict -> "发现版本差异" to ClayCoral
                    is WebDavSyncPhase.Error -> "同步异常" to ClayCoral
                    is WebDavSyncPhase.Success -> "已同步" to TeaLeaf
                    WebDavSyncPhase.Idle -> when {
                        isAuthorizingGoogle -> "Google 授权中…" to HoneyAmber
                        !savedConfig.isConfigured -> "未配置" to MaterialTheme.colorScheme.onSurfaceVariant
                        syncState.lastSyncedAt > 0L -> "已连接" to TeaLeaf
                        else -> "待首次同步" to HoneyAmber
                    }
                }

                AppleCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_setting_auto_update),
                                    contentDescription = null,
                                    modifier = Modifier.size(34.dp),
                                    contentScale = ContentScale.Fit
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (savedConfig.isConfigured) savedConfig.providerDisplayName() else "独立云盘同步",
                                        fontFamily = FontFamily.Serif,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(statusColor.copy(alpha = 0.14f))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = statusLabel,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = statusColor
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                val subtitle = when {
                                    syncState.lastSyncedAt > 0L -> {
                                        val time = "${DateRange.formatDate(syncState.lastSyncedAt).drop(5)} ${DateRange.formatTime(syncState.lastSyncedAt)}"
                                        val protection = when (syncState.remoteEncrypted) {
                                            true -> "已加密"
                                            false -> "未加密"
                                            null -> "加密待确认"
                                        }
                                        "上次 $time · #${syncState.lastSyncedRevision} · $protection · ${savedConfig.displayRemotePath()}"
                                    }
                                    savedConfig.isConfigured && savedConfig.provider == CloudSyncProvider.GOOGLE_DRIVE ->
                                        "${savedConfig.googleAccountDisplayLabel()} · ${savedConfig.displayRemotePath()}"
                                    savedConfig.isConfigured -> "目录 ${savedConfig.displayRemotePath()}"
                                    else -> "支持 Google 云盘 / 坚果云 / Alist"
                                }
                                Text(
                                    text = subtitle,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (uiState.phase is WebDavSyncPhase.Conflict) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ClayCoral.copy(alpha = 0.12f))
                                    .appleClickable(role = Role.Button, pressedScale = 0.98f) {
                                        controller.reopenConflictDialogIfPresent()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = ClayCoral, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "双端均有改动，点此选择保留版本",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ClayCoral
                                )
                            }
                        }

                        if (uiState.phase is WebDavSyncPhase.Error) {
                            val errText = (uiState.phase as WebDavSyncPhase.Error).message
                            Text(
                                text = errText,
                                fontSize = 12.sp,
                                color = ClayCoral,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ClayCoral.copy(alpha = 0.08f))
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }

                        // 主同步按钮 + 手动覆盖双按钮
                        Button(
                            onClick = {
                                val draft = buildDraftConfig()
                                if (!draft.isConfigured) {
                                    val hint = if (draft.provider == CloudSyncProvider.GOOGLE_DRIVE) {
                                        "请先在下方连接 Google 账号"
                                    } else {
                                        "请先填写 WebDAV 地址、账号与密码"
                                    }
                                    Toast.makeText(context, hint, Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                scope.launch {
                                    controller.saveConfig(draft)
                                    controller.syncNow()
                                }
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (isAuthorizingGoogle) "授权中…" else "同步中…", fontWeight = FontWeight.SemiBold)
                            } else {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("立即同步", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        if (savedConfig.isConfigured) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { pendingForceAction = ForceSyncDirection.UPLOAD },
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(11.dp),
                                    contentPadding = PaddingValues(vertical = 8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("上传覆盖", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { pendingForceAction = ForceSyncDirection.DOWNLOAD },
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(11.dp),
                                    contentPadding = PaddingValues(vertical = 8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("拉取覆盖", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            // 2. 云盘通道切换器（Google 云盘 / WebDAV）
            item(key = "provider_switcher") {
                AppleSegmentedControl(
                    items = listOf("Google 云盘", "WebDAV"),
                    selectedIndex = if (selectedProvider == CloudSyncProvider.GOOGLE_DRIVE) 0 else 1,
                    onSelect = { idx ->
                        selectedProvider = if (idx == 0) CloudSyncProvider.GOOGLE_DRIVE else CloudSyncProvider.WEBDAV
                    },
                    modifier = Modifier.fillMaxWidth(),
                    height = 40.dp
                )
            }

            // 3A. Google 云盘配置卡
            if (selectedProvider == CloudSyncProvider.GOOGLE_DRIVE) {
                item(key = "google_drive_config") {
                    AppleCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (savedConfig.googleAuthorized) TeaLeaf.copy(alpha = 0.16f)
                                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (savedConfig.googleAuthorized) Icons.Default.CloudDone else Icons.Default.AccountCircle,
                                        contentDescription = null,
                                        tint = if (savedConfig.googleAuthorized) TeaLeaf else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = savedConfig.googleAccountDisplayLabel(),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (savedConfig.googleAuthorized) {
                                            "各自 Google 账号独立隔离 · 仅访问本 App 目录"
                                        } else {
                                            "通过系统 Google 账号一键授权"
                                        },
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (!savedConfig.googleAuthorized) {
                                Button(
                                    onClick = { startGoogleConnect() },
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.AccountCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("连接 Google 账号", fontWeight = FontWeight.SemiBold)
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { startGoogleConnect() },
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("切换账号", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    }
                                    OutlinedButton(
                                        onClick = { showDisconnectDialog = true },
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(0.75f)
                                    ) {
                                        Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(15.dp), tint = ClayCoral)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("断开", fontSize = 13.sp, color = ClayCoral)
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = remoteDir,
                                onValueChange = { remoteDir = it },
                                label = { Text("云盘目录（我的云端硬盘）") },
                                placeholder = { Text("jizhang") },
                                leadingIcon = {
                                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                supportingText = {
                                    Text("默认存于「我的云端硬盘/jizhang」，支持多级目录", fontSize = 11.sp)
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (savedConfig.googleAuthorized) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            controller.testConnection(buildDraftConfig(CloudSyncProvider.GOOGLE_DRIVE))
                                        },
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("测试连接", fontWeight = FontWeight.Medium)
                                    }
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                controller.saveConfig(buildDraftConfig(CloudSyncProvider.GOOGLE_DRIVE))
                                                Toast.makeText(context, "Google 云盘配置已保存", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("保存配置", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // 3B. WebDAV 快捷服务商预设 + 配置卡
                item(key = "presets") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "常用模板",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                        WEBDAV_PRESETS.forEach { preset ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                                    .appleClickable(role = Role.Button, pressedScale = 0.95f) {
                                        serverUrl = preset.serverUrl
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = preset.name,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                item(key = "server_config") {
                    AppleCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = serverUrl,
                                onValueChange = { serverUrl = it },
                                label = { Text("WebDAV 服务器地址") },
                                placeholder = { Text("https://dav.jianguoyun.com/dav/") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = username,
                                onValueChange = { username = it },
                                label = { Text("账号") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("密码 / 应用专用密码") },
                                singleLine = true,
                                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                        Icon(
                                            imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = remoteDir,
                                onValueChange = { remoteDir = it },
                                label = { Text("同步目录（多用户隔离）") },
                                placeholder = { Text("jizhang/你的名字") },
                                leadingIcon = {
                                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                supportingText = {
                                    Text("不同人填不同子目录即可完全隔离，如 jizhang/userA", fontSize = 11.sp)
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        controller.testConnection(buildDraftConfig(CloudSyncProvider.WEBDAV))
                                    },
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("测试连接", fontWeight = FontWeight.Medium)
                                }
                                Button(
                                    onClick = {
                                        val draft = buildDraftConfig(CloudSyncProvider.WEBDAV)
                                        if (!draft.isConfigured) {
                                            Toast.makeText(context, "请完整填写地址、账号和密码", Toast.LENGTH_SHORT).show()
                                            return@Button
                                        }
                                        scope.launch {
                                            controller.saveConfig(draft)
                                            Toast.makeText(context, "WebDAV 配置已保存", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("保存配置", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            // 4. 自动同步与端到端加密选项卡（Google 云盘与 WebDAV 共用）
            item(key = "sync_options") {
                AppleCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("自动云同步", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text("启动及记账后静默同步", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = autoSyncEnabled,
                                onCheckedChange = { checked ->
                                    autoSyncEnabled = checked
                                    scope.launch {
                                        controller.saveConfig(
                                            buildDraftConfig(savedConfig.provider).copy(autoSyncEnabled = checked)
                                        )
                                    }
                                }
                            )
                        }

                        AppleListDivider(startIndent = 0.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("仅 Wi-Fi 自动同步", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text("移动网络下不自动上传下载", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = syncWifiOnly,
                                onCheckedChange = { checked ->
                                    syncWifiOnly = checked
                                    scope.launch {
                                        controller.saveConfig(
                                            buildDraftConfig(savedConfig.provider).copy(syncWifiOnly = checked)
                                        )
                                    }
                                }
                            )
                        }

                        AppleListDivider(startIndent = 0.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("端到端加密 (AES-256)", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text("云端仅存密文，换机需填同口令", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = encryptEnabled,
                                onCheckedChange = { checked ->
                                    encryptEnabled = checked
                                    scope.launch {
                                        controller.saveConfig(
                                            buildDraftConfig(savedConfig.provider).copy(encryptEnabled = checked)
                                        )
                                    }
                                }
                            )
                        }

                        if (encryptEnabled) {
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = encryptPassphrase,
                                onValueChange = { encryptPassphrase = it },
                                label = { Text("同步加密口令") },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                singleLine = true,
                                visualTransformation = if (passphraseVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { passphraseVisible = !passphraseVisible }) {
                                        Icon(
                                            imageVector = if (passphraseVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        AppleListDivider(startIndent = 0.dp)
                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = deviceName,
                            onValueChange = { deviceName = it },
                            label = { Text("本机标识名") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                        )
                    }
                }
            }
        }
    }

    // 断开 Google 云盘二次确认弹窗
    if (showDisconnectDialog) {
        AlertDialog(
            shape = RoundedCornerShape(22.dp),
            onDismissRequest = { showDisconnectDialog = false },
            title = { Text("断开 Google 云盘？", fontWeight = FontWeight.Bold) },
            text = { Text("仅断开本机连接，不会删除你 Google 云盘中已同步的备份文件。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDisconnectDialog = false
                        scope.launch { controller.disconnectGoogleDrive() }
                    }
                ) {
                    Text("确认断开", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisconnectDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    // 强制覆盖二次确认弹窗
    pendingForceAction?.let { direction ->
        val isUpload = direction == ForceSyncDirection.UPLOAD
        AlertDialog(
            shape = RoundedCornerShape(22.dp),
            onDismissRequest = { pendingForceAction = null },
            title = { Text(if (isUpload) "上传并覆盖云端？" else "拉取并覆盖本机？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (isUpload) {
                        "将使用本机全部账本、流水与周期订阅覆盖云端目录 ${savedConfig.displayRemotePath()}。"
                    } else {
                        "将使用云端数据覆盖本机（覆盖前会自动在本地留存安全快照，可随时恢复）。"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingForceAction = null
                        scope.launch {
                            controller.saveConfig(buildDraftConfig())
                            controller.syncNow(forceDirection = direction)
                        }
                    }
                ) {
                    Text(
                        if (isUpload) "确认上传" else "确认拉取",
                        color = if (isUpload) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingForceAction = null }) {
                    Text("取消")
                }
            }
        )
    }
}

/**
 * 全局云同步宿主：统一承接 Toast 与双端冲突选择弹窗。
 */
@Composable
fun WebDavSyncHost(
    controller: WebDavSyncController = ServiceLocator.webDavSyncController
) {
    val state by controller.uiState.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(controller) {
        controller.toastMessage.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val conflictPhase = state.phase as? WebDavSyncPhase.Conflict ?: return
    if (!state.showConflictDialog) return

    WebDavConflictDialog(
        info = conflictPhase.info,
        onKeepRemote = { controller.syncNow(forceDirection = ForceSyncDirection.DOWNLOAD) },
        onKeepLocal = { controller.syncNow(forceDirection = ForceSyncDirection.UPLOAD) },
        onDismiss = { controller.dismissConflictDialog() }
    )
}

@Composable
private fun WebDavConflictDialog(
    info: SyncConflictInfo,
    onKeepRemote: () -> Unit,
    onKeepLocal: () -> Unit,
    onDismiss: () -> Unit
) {
    val remote = info.remoteMeta
    val remoteTime = if (remote.updatedAt > 0L) {
        "${DateRange.formatDate(remote.updatedAt).drop(5)} ${DateRange.formatTime(remote.updatedAt)}"
    } else "未知"

    AlertDialog(
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = HoneyAmber, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("云同步版本差异", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "本机与云端均存在独立改动，请选择保留哪一份：",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("云端版本 (#${remote.revision})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TeaLeaf)
                    Text(
                        text = "${remote.recordCount} 笔流水 · ${remote.ledgerCount} 个账本 · 来自 ${remote.deviceName.ifBlank { "其他设备" }} ($remoteTime)",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("本机版本", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "${info.localRecordCount} 笔流水 · ${info.localLedgerCount} 个账本",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "注：选择保留云端前，会自动在本地保存安全快照。",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onKeepLocal) {
                    Text("保留本机", fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = onKeepRemote) {
                    Text("保留云端", fontWeight = FontWeight.Bold, color = TeaLeaf)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("稍后")
            }
        }
    )
}
