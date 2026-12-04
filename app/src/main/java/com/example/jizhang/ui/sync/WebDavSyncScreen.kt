package com.example.jizhang.ui.sync

import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FolderOpen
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
import com.example.jizhang.data.sync.ForceSyncDirection
import com.example.jizhang.data.sync.SyncConflictInfo
import com.example.jizhang.data.sync.WebDavConfig
import com.example.jizhang.data.sync.WebDavSyncController
import com.example.jizhang.data.sync.WebDavSyncPhase
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleListDivider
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

    val isBusy = uiState.phase is WebDavSyncPhase.Testing || uiState.phase is WebDavSyncPhase.Syncing

    fun buildDraftConfig(): WebDavConfig = WebDavConfig(
        serverUrl = serverUrl.trim(),
        username = username.trim(),
        password = password,
        remoteDir = remoteDir.trim().ifEmpty { "jizhang" },
        autoSyncEnabled = autoSyncEnabled,
        syncWifiOnly = syncWifiOnly,
        encryptEnabled = encryptEnabled,
        encryptPassphrase = encryptPassphrase,
        deviceName = deviceName.trim().ifEmpty { controller.defaultDeviceName() }
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Text(
                        "WebDAV 云同步",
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
                                        "上次 $time · #${syncState.lastSyncedRevision} · ${savedConfig.displayRemotePath()}"
                                    }
                                    savedConfig.isConfigured -> "目录 ${savedConfig.displayRemotePath()}"
                                    else -> "支持坚果云 / Alist / 自建 VPS"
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

                        // 主同步按钮 + 手动覆盖双按钮
                        Button(
                            onClick = {
                                val draft = buildDraftConfig()
                                if (!draft.isConfigured) {
                                    Toast.makeText(context, "请先填写 WebDAV 地址、账号与密码", Toast.LENGTH_SHORT).show()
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
                                Text("同步中…", fontWeight = FontWeight.SemiBold)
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

            // 2. 快捷服务商预设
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

            // 3. 服务器与隔离目录配置卡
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
                                    controller.testConnection(buildDraftConfig())
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("测试连接", fontWeight = FontWeight.Medium)
                            }
                            Button(
                                onClick = {
                                    val draft = buildDraftConfig()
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

            // 4. 自动同步与端到端加密选项卡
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
                                    scope.launch { controller.saveConfig(buildDraftConfig().copy(autoSyncEnabled = checked)) }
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
                                    scope.launch { controller.saveConfig(buildDraftConfig().copy(syncWifiOnly = checked)) }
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
                                    scope.launch { controller.saveConfig(buildDraftConfig().copy(encryptEnabled = checked)) }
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
 * 全局 WebDAV 云同步宿主：统一承接 Toast 与双端冲突选择弹窗。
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
