package com.example.jizhang.ui.update

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.jizhang.R
import com.example.jizhang.data.update.AppReleaseInfo
import com.example.jizhang.data.update.UpdateController
import com.example.jizhang.data.update.UpdatePhase
import com.example.jizhang.di.ServiceLocator
import java.util.Locale

/**
 * 全局应用更新宿主组件：统一承接启动自动检测、设置页手动检测的更新弹窗与提示消息。
 */
@Composable
fun AppUpdateHost(
    controller: UpdateController = ServiceLocator.updateController
) {
    val state by controller.uiState.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(controller) {
        controller.toastMessage.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    if (!state.showDialog) return

    when (val phase = state.phase) {
        is UpdatePhase.Available -> {
            UpdateAvailableDialog(
                currentVersionName = state.currentVersionName,
                release = phase.release,
                onDownload = { controller.startDownload(context, phase.release) },
                onIgnore = { controller.ignoreRelease(phase.release) },
                onDismiss = { controller.dismissDialog() }
            )
        }
        is UpdatePhase.Downloading -> {
            UpdateDownloadingDialog(
                release = phase.release,
                downloadedBytes = phase.downloadedBytes,
                totalBytes = phase.totalBytes,
                onCancel = { controller.cancelDownload() },
                onHideInBackground = { controller.dismissDialog() }
            )
        }
        is UpdatePhase.ReadyToInstall -> {
            UpdateReadyDialog(
                release = phase.release,
                needsPermission = phase.needsUnknownSourcesPermission,
                onInstall = { controller.launchInstaller(context) },
                onDismiss = { controller.dismissDialog() }
            )
        }
        is UpdatePhase.Error -> {
            UpdateErrorDialog(
                message = phase.message,
                release = phase.release,
                onRetry = {
                    if (phase.release != null) {
                        controller.startDownload(context, phase.release)
                    } else {
                        controller.checkManually()
                    }
                },
                onDismiss = { controller.dismissDialog() }
            )
        }
        else -> Unit
    }
}

@Composable
private fun UpdateAvailableDialog(
    currentVersionName: String,
    release: AppReleaseInfo,
    onDownload: () -> Unit,
    onIgnore: () -> Unit,
    onDismiss: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    AlertDialog(
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = { if (!release.mandatory) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_setting_update),
                        contentDescription = null,
                        modifier = Modifier.size(30.dp),
                        contentScale = ContentScale.Fit
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "发现新版本 v${release.versionName}",
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    val sizeLabel = if (release.sizeBytes > 0) " · ${formatUpdateSize(release.sizeBytes)}" else ""
                    Text(
                        text = "v$currentVersionName → v${release.versionName}$sizeLabel",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                Text(
                    text = "更新内容",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = release.releaseNotes.ifBlank { "优化体验与细节修复，建议升级。" },
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDownload) {
                Text("立即更新", fontWeight = FontWeight.Bold, color = primary)
            }
        },
        dismissButton = {
            if (!release.mandatory) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onIgnore) {
                        Text("忽略此版", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onDismiss) {
                        Text("稍后再说")
                    }
                }
            }
        }
    )
}

@Composable
private fun UpdateDownloadingDialog(
    release: AppReleaseInfo,
    downloadedBytes: Long,
    totalBytes: Long,
    onCancel: () -> Unit,
    onHideInBackground: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val hasTotal = totalBytes > 0L
    val progress = if (hasTotal) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null

    AlertDialog(
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onHideInBackground,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.ic_setting_auto_update),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    contentScale = ContentScale.Fit
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "正在下载 v${release.versionName}",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(99.dp)),
                        strokeCap = StrokeCap.Round
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(99.dp)),
                        strokeCap = StrokeCap.Round
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (hasTotal) {
                            "${formatUpdateSize(downloadedBytes)} / ${formatUpdateSize(totalBytes)}"
                        } else {
                            "已下载 ${formatUpdateSize(downloadedBytes)}"
                        },
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (progress != null) {
                        Text(
                            text = "${(progress * 100).toInt()}%",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onHideInBackground) {
                Text("后台下载")
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text("取消", color = MaterialTheme.colorScheme.error)
            }
        }
    )
}

@Composable
private fun UpdateReadyDialog(
    release: AppReleaseInfo,
    needsPermission: Boolean,
    onInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    AlertDialog(
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.ic_setting_update),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    contentScale = ContentScale.Fit
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "v${release.versionName} 已就绪",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "SHA-256 校验通过",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primary
                    )
                }
                Text(
                    text = if (needsPermission) {
                        "首次内更新需开启「允许安装未知应用」权限，授权后即可无损升级。"
                    } else {
                        "点击安装即可无损覆盖升级，全部记账数据完整保留。"
                    },
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onInstall) {
                Text(
                    text = if (needsPermission) "前往授权" else "立即安装",
                    fontWeight = FontWeight.Bold,
                    color = primary
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("稍后")
            }
        }
    )
}

@Composable
private fun UpdateErrorDialog(
    message: String,
    release: AppReleaseInfo?,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (release != null) "下载更新失败" else "检查更新失败",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }
        },
        text = {
            Text(
                text = "$message\n\n可在「设置 → 下载加速镜像」配置反代提速。",
                fontSize = 13.5.sp,
                lineHeight = 20.sp
            )
        },
        confirmButton = {
            TextButton(onClick = onRetry) {
                Text("重试", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭")
            }
        }
    )
}

@Composable
fun MirrorPrefixConfigDialog(
    currentPrefix: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var input by remember(currentPrefix) { mutableStateOf(currentPrefix) }

    AlertDialog(
        shape = RoundedCornerShape(22.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.ic_setting_mirror),
                    contentDescription = null,
                    modifier = Modifier.size(26.dp),
                    contentScale = ContentScale.Fit
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "下载加速镜像",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }
        },
        text = {
            Column {
                Text(
                    text = "填入反代前缀提速，失败自动回退直连，留空即直连。",
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("加速前缀") },
                    placeholder = { Text("https://gh.example.com/") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(input)
                    onDismiss()
                }
            ) {
                Text("保存", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (input.isNotBlank()) {
                    TextButton(
                        onClick = {
                            onSave("")
                            onDismiss()
                        }
                    ) {
                        Text("清空直连", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("取消")
                }
            }
        }
    )
}

private fun formatUpdateSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
