package com.example.jizhang.ui.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.R
import com.example.jizhang.data.backup.SnapshotItem
import com.example.jizhang.data.durable.DurableCostCalculator
import com.example.jizhang.data.profile.UserIdentityMode
import com.example.jizhang.data.recurring.RecurringScheduleCalculator
import com.example.jizhang.data.sync.WebDavSyncPhase
import com.example.jizhang.data.update.UpdatePhase
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.theme.AppleBlue
import com.example.jizhang.ui.update.MirrorPrefixConfigDialog
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money
import com.example.jizhang.util.SalaryCalculator
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToLedgerManage: () -> Unit,
    onNavigateToCategoryManage: () -> Unit,
    onNavigateToAccounts: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onNavigateToRecurring: () -> Unit = {},
    onNavigateToDurable: () -> Unit = {},
    onNavigateToWebDavSync: () -> Unit = {},
    viewModel: SettingsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val updateController = remember { ServiceLocator.updateController }
    val updateState by updateController.uiState.collectAsState()
    val webDavState by remember { ServiceLocator.webDavSyncController.uiState }.collectAsState()
    val recurringBills by remember { ServiceLocator.recurringController.bills }.collectAsState(initial = emptyList())
    val recurringSummary = remember(recurringBills) {
        RecurringScheduleCalculator.calculateSummary(recurringBills, LocalDate.now(DateRange.zoneId))
    }
    val durableItems by remember { ServiceLocator.durableController.items }.collectAsState(initial = emptyList())
    val durableSummary = remember(durableItems) {
        DurableCostCalculator.summarize(durableItems, LocalDate.now(DateRange.zoneId))
    }
    var showMirrorDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // 每次进入设置页或从系统文件选择器/后台返回时，自动重新检索本地快照目录
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.loadSnapshots(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.loadSnapshots(context)
        viewModel.message.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    val jsonExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        uri?.let { viewModel.exportJsonTo(context, it) }
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        uri?.let { viewModel.exportCsvTo(context, it) }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { viewModel.readBackupFile(context, it) }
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
                        "设置与备份",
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    "身份与收入模式",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }

            item {
                val profile = uiState.userProfile
                val (profileIconRes, profileBgTint, profileSubtitle) = when (profile.mode) {
                    UserIdentityMode.STUDENT -> Triple(
                        R.drawable.ic_art_mode_student,
                        Color(0xFFECF6F0),
                        "学生模式 · 生活费 ¥${Money.formatCents(profile.monthlyAllowanceCents)}"
                    )
                    UserIdentityMode.CAREER -> {
                        val breakdown = SalaryCalculator.calculate(profile)
                        Triple(
                            R.drawable.ic_art_mode_career,
                            Color(0xFFFAF3E8),
                            "职场模式 · 实发 ¥${Money.formatCents(breakdown.netSalaryCents)}"
                        )
                    }
                    UserIdentityMode.UNSET -> Triple(
                        R.drawable.ic_setting_profile_unset,
                        Color(0xFFEDF6F5),
                        "未开启 · 点击配置学生生活费或职场薪资"
                    )
                }
                val identityEnabled = profile.mode != UserIdentityMode.UNSET
                AppleCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .appleClickable(pressedScale = 0.98f) { onNavigateToProfile() }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingIconBadge(
                            resId = profileIconRes,
                            bgTint = profileBgTint,
                            contentDescription = "个人身份与收入规划"
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("个人身份与收入规划", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                profileSubtitle,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = identityEnabled,
                            onCheckedChange = { checked ->
                                if (checked) {
                                    onNavigateToProfile()
                                } else {
                                    viewModel.disableIdentityMode()
                                }
                            }
                        )
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "基础数据管理",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }

            item {
                AppleCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .appleClickable(pressedScale = 0.98f) { onNavigateToLedgerManage() }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingIconBadge(
                                resId = R.drawable.ic_setting_ledger,
                                bgTint = Color(0xFFECF6F0),
                                contentDescription = "账本管理"
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text("账本管理", fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                        }

                        AppleListDivider(startIndent = 70.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingIconBadge(
                                resId = R.drawable.ic_nav_accounts,
                                bgTint = Color(0xFFECF6F0),
                                contentDescription = "账户模式"
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("账户模式", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (uiState.accountModeEnabled) {
                                        "已开启 · 收支必选账户，支持转账与余额校准"
                                    } else {
                                        "默认关闭 · 开启后可管理微信/支付宝/银行卡余额"
                                    },
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = uiState.accountModeEnabled,
                                onCheckedChange = { viewModel.setAccountModeEnabled(it) }
                            )
                        }

                        if (uiState.accountModeEnabled) {
                            AppleListDivider(startIndent = 70.dp)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .appleClickable(pressedScale = 0.98f) { onNavigateToAccounts() }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SettingIconBadge(
                                    resId = R.drawable.ic_acct_bank_card,
                                    bgTint = Color(0xFFFAF3E8),
                                    contentDescription = "账户与资产"
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("账户与资产", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        "${uiState.activeAccountCount} 个活跃账户 · 总资产 ¥${Money.formatCents(uiState.totalAssetsCents)}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                            }
                        }

                        AppleListDivider(startIndent = 70.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .appleClickable(pressedScale = 0.98f) { onNavigateToCategoryManage() }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingIconBadge(
                                resId = R.drawable.ic_setting_category,
                                bgTint = Color(0xFFFAF3E8),
                                contentDescription = "两级分类管理"
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text("两级分类管理", fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                        }

                        AppleListDivider(startIndent = 70.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .appleClickable(pressedScale = 0.98f) { onNavigateToRecurring() }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingIconBadge(
                                resId = R.drawable.ic_setting_recurring,
                                bgTint = Color(0xFFECF6F0),
                                contentDescription = "周期与订阅"
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("周期与订阅", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                if (recurringSummary.activeCount > 0) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        "${recurringSummary.activeCount} 项 · 月均 ¥${Money.formatCents(recurringSummary.monthlyNormalizedExpenseCents)}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                        }

                        AppleListDivider(startIndent = 70.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .appleClickable(pressedScale = 0.98f) { onNavigateToDurable() }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingIconBadge(
                                resId = R.drawable.ic_durable_box,
                                bgTint = Color(0xFFFAF3E8),
                                contentDescription = "耐用品库"
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("耐用品库", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Spacer(modifier = Modifier.height(2.dp))
                                val durableSub = if (durableSummary.activeCount > 0) {
                                    "${durableSummary.activeCount} 件服役 · 日均 ¥${Money.formatCents(durableSummary.activeTotalDailyCostCents)}/天"
                                } else {
                                    "大件日均成本 · 保修与二手回血"
                                }
                                Text(
                                    durableSub,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "数据备份与导出",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }

            item {
                AppleCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .appleClickable(pressedScale = 0.98f) { onNavigateToWebDavSync() }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingIconBadge(
                                resId = R.drawable.ic_setting_auto_update,
                                bgTint = Color(0xFFEDF6F5),
                                contentDescription = "云同步"
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("云同步", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Spacer(modifier = Modifier.height(2.dp))
                                val syncSub = when (webDavState.phase) {
                                    is WebDavSyncPhase.Syncing -> "正在同步…"
                                    is WebDavSyncPhase.Conflict -> "发现版本差异 · 待处理"
                                    else -> when {
                                        !webDavState.config.isConfigured -> "Google 云盘 / WebDAV · 未配置"
                                        webDavState.syncState.lastSyncedAt > 0L -> {
                                            val t = "${DateRange.formatDate(webDavState.syncState.lastSyncedAt).drop(5)} ${DateRange.formatTime(webDavState.syncState.lastSyncedAt)}"
                                            "${webDavState.config.providerDisplayName()} · 上次 $t"
                                        }
                                        else -> {
                                            val detail = if (webDavState.config.provider == com.example.jizhang.data.sync.CloudSyncProvider.GOOGLE_DRIVE && webDavState.config.googleAccountEmail.isNotBlank()) {
                                                webDavState.config.googleAccountEmail
                                            } else {
                                                webDavState.config.displayRemotePath()
                                            }
                                            "${webDavState.config.providerDisplayName()} · $detail"
                                        }
                                    }
                                }
                                Text(
                                    syncSub,
                                    fontSize = 12.sp,
                                    color = if (webDavState.phase is WebDavSyncPhase.Conflict) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                        }

                        AppleListDivider(startIndent = 70.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .appleClickable(pressedScale = 0.98f) {
                                    if (!uiState.isExporting && !uiState.isImporting) {
                                        jsonExportLauncher.launch(viewModel.suggestJsonFileName())
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingIconBadge(
                                resId = R.drawable.ic_setting_backup_export,
                                bgTint = Color(0xFFECF6F0),
                                contentDescription = "导出 JSON 完整备份"
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("导出 JSON 完整备份", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Spacer(modifier = Modifier.height(2.dp))
                                val lastBackupStr = if (uiState.lastBackupTime > 0) {
                                    "上次 ${DateRange.formatDate(uiState.lastBackupTime).drop(5)} ${DateRange.formatTime(uiState.lastBackupTime)}"
                                } else {
                                    "未备份"
                                }
                                Text(
                                    lastBackupStr,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        AppleListDivider(startIndent = 70.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .appleClickable(pressedScale = 0.98f) {
                                    if (!uiState.isExporting && !uiState.isImporting) {
                                        csvExportLauncher.launch(viewModel.suggestCsvFileName())
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingIconBadge(
                                resId = R.drawable.ic_setting_csv_export,
                                bgTint = Color(0xFFEDF6F5),
                                contentDescription = "导出 CSV 表格"
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("导出 CSV 表格", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text("Excel 表格", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        AppleListDivider(startIndent = 70.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .appleClickable(pressedScale = 0.98f) {
                                    if (!uiState.isImporting && !uiState.isExporting) {
                                        filePickerLauncher.launch("application/json")
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingIconBadge(
                                resId = R.drawable.ic_setting_backup_import,
                                bgTint = Color(0xFFFAF3E8),
                                contentDescription = "导入恢复 JSON 备份"
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("导入恢复 JSON 备份", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text("恢复前自动留存快照", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "本地安全快照",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.snapshots.isNotEmpty()) {
                            Text(
                                "${uiState.snapshots.size}/3",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (uiState.isImporting || uiState.isExporting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .appleClickable(pressedScale = 0.94f) {
                                    viewModel.loadSnapshots(context, showFeedback = true)
                                }
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "重新检索本地快照",
                                tint = AppleBlue,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "重新检索",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = AppleBlue
                            )
                        }
                    }
                }
            }

            item {
                AppleCard {
                    if (uiState.snapshots.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingIconBadge(
                                resId = R.drawable.ic_setting_snapshot,
                                bgTint = Color(0xFFEDF5FB),
                                contentDescription = "本地快照"
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                "暂无本地快照",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            uiState.snapshots.forEachIndexed { index, snapshot ->
                                if (index > 0) {
                                    AppleListDivider(startIndent = 70.dp)
                                }
                                SnapshotRow(
                                    snapshot = snapshot,
                                    enabled = !uiState.isImporting && !uiState.isExporting,
                                    onRestoreClick = {
                                        viewModel.selectSnapshotForRestore(snapshot)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "应用更新",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }

            item {
                AppleCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        val isChecking = updateState.phase is UpdatePhase.Checking
                        val isDownloading = updateState.phase is UpdatePhase.Downloading
                        val knownRelease = updateState.latestKnownRelease

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .appleClickable(pressedScale = 0.98f) {
                                    when (updateState.phase) {
                                        is UpdatePhase.Downloading, is UpdatePhase.ReadyToInstall -> {
                                            updateController.reopenDialogIfUpdateKnown()
                                        }
                                        is UpdatePhase.Checking -> Unit
                                        else -> updateController.checkManually()
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingIconBadge(
                                resId = R.drawable.ic_setting_update,
                                bgTint = Color(0xFFECF6F0),
                                contentDescription = "检查更新"
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("检查新版本", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Spacer(modifier = Modifier.height(2.dp))
                                val subtitle = when (val phase = updateState.phase) {
                                    is UpdatePhase.Checking -> "正在检查…"
                                    is UpdatePhase.Downloading -> "正在下载 v${phase.release.versionName}"
                                    is UpdatePhase.ReadyToInstall -> "v${phase.release.versionName} 已就绪，点此安装"
                                    else -> "当前 v${updateState.currentVersionName}"
                                }
                                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            when {
                                isChecking || isDownloading -> {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                }
                                knownRelease != null -> {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(MaterialTheme.colorScheme.primary)
                                            .padding(horizontal = 9.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = "v${knownRelease.versionName}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                                else -> {
                                    Text(
                                        text = "检查",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AppleBlue
                                    )
                                }
                            }
                        }

                        AppleListDivider(startIndent = 70.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingIconBadge(
                                resId = R.drawable.ic_setting_auto_update,
                                bgTint = Color(0xFFEDF6F5),
                                contentDescription = "自动检查更新"
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("自动检查更新", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text("静默检测新版本", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = updateState.autoCheckEnabled,
                                onCheckedChange = { updateController.setAutoCheckEnabled(it) }
                            )
                        }

                        AppleListDivider(startIndent = 70.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .appleClickable(pressedScale = 0.98f) { showMirrorDialog = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingIconBadge(
                                resId = R.drawable.ic_setting_mirror,
                                bgTint = Color(0xFFFAF3E8),
                                contentDescription = "下载加速镜像"
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("下载加速镜像", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = updateState.mirrorPrefix.ifBlank { "直连 GitHub" },
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    uiState.pendingImportJson?.let { jsonContent ->
        AlertDialog(
            shape = RoundedCornerShape(22.dp),
            onDismissRequest = { viewModel.clearPendingImport() },
            title = { Text("确认恢复数据？", fontWeight = FontWeight.Bold) },
            text = {
                Text("导入操作将使用备份文件【全量覆盖】当前应用的所有账本、分类与流水数据！确定继续吗？覆盖前会自动在本地生成快照。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.importJsonBackup(context, jsonContent)
                    }
                ) {
                    Text("确定恢复", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.clearPendingImport() }) {
                    Text("取消")
                }
            }
        )
    }

    uiState.selectedSnapshotForRestore?.let { snapshot ->
        AlertDialog(
            shape = RoundedCornerShape(22.dp),
            onDismissRequest = { viewModel.clearSelectedSnapshot() },
            title = { Text("恢复该快照？", fontWeight = FontWeight.Bold) },
            text = {
                Text("即将恢复快照「${snapshot.fileName}」中的数据。当前数据将在恢复前自动保存为新快照以备撤销。确定继续吗？")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.restoreFromSnapshot(context, snapshot)
                    }
                ) {
                    Text("确定恢复", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.clearSelectedSnapshot() }) {
                    Text("取消")
                }
            }
        )
    }

    if (showMirrorDialog) {
        MirrorPrefixConfigDialog(
            currentPrefix = updateState.mirrorPrefix,
            onDismiss = { showMirrorDialog = false },
            onSave = { updateController.setMirrorPrefix(it) }
        )
    }
}

@Composable
private fun SnapshotRow(
    snapshot: SnapshotItem,
    enabled: Boolean,
    onRestoreClick: () -> Unit
) {
    val sizeText = formatFileSize(snapshot.sizeBytes)
    val timeText = if (snapshot.lastModified > 0) {
        "${DateRange.formatDate(snapshot.lastModified)} ${DateRange.formatTime(snapshot.lastModified)}"
    } else {
        snapshot.fileName
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .appleClickable(pressedScale = 0.98f) {
                if (enabled) onRestoreClick()
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingIconBadge(
            resId = R.drawable.ic_setting_snapshot,
            bgTint = Color(0xFFEDF5FB),
            contentDescription = "恢复快照"
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                snapshot.fileName,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                "$timeText · $sizeText",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            "恢复",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) AppleBlue else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        )
    }
}

/**
 * 设置页统一可爱图标徽章：与全站 CuteIconBadge 保持一致的柔和底色、圆角与描边风格
 */
@Composable
private fun SettingIconBadge(
    @DrawableRes resId: Int,
    bgTint: Color,
    contentDescription: String? = null
) {
    val corner = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(corner)
            .background(bgTint)
            .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), corner),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = resId),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        )
    }
}

private fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
