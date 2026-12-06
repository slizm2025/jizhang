package com.example.jizhang.ui.account

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.R
import com.example.jizhang.data.db.dao.AccountWithBalance
import com.example.jizhang.data.db.entity.AccountEntity
import com.example.jizhang.ui.common.AccountAvatar
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.theme.ClayCoral
import com.example.jizhang.ui.theme.TeaLeaf
import com.example.jizhang.ui.theme.TeaLeafBright
import com.example.jizhang.util.Money

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AccountListScreen(
    onNavigateBack: () -> Unit,
    onNavigateToAccountDetail: (Long) -> Unit,
    viewModel: AccountViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    var hideAmounts by remember { mutableStateOf(false) }
    var showArchived by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var transferInitialFromId by remember { mutableStateOf<Long?>(null) }
    var calibratingAccount by remember { mutableStateOf<AccountWithBalance?>(null) }
    var actionAccount by remember { mutableStateOf<AccountWithBalance?>(null) }

    LaunchedEffect(Unit) {
        viewModel.message.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    if (showAddDialog || editingAccount != null) {
        AccountEditorDialog(
            editing = editingAccount,
            onDismiss = {
                showAddDialog = false
                editingAccount = null
            },
            onSave = { name, icon, colorArgb, initialCents, includeInTotal ->
                val target = editingAccount
                if (target == null) {
                    viewModel.createAccount(name, icon, colorArgb, initialCents, includeInTotal)
                } else {
                    viewModel.updateAccount(
                        target.copy(
                            name = name,
                            icon = icon,
                            colorArgb = colorArgb,
                            initialBalanceCents = initialCents,
                            includeInTotal = includeInTotal
                        )
                    )
                }
            },
            onToggleArchive = { viewModel.toggleArchive(it) },
            onDelete = { viewModel.deleteAccount(it) }
        )
    }

    if (showTransferDialog) {
        TransferDialog(
            accounts = uiState.activeAccounts,
            initialFromAccountId = transferInitialFromId,
            onDismiss = {
                showTransferDialog = false
                transferInitialFromId = null
            },
            onSave = { transferId, fromId, toId, amountCents, feeCents, occurredAt, note ->
                viewModel.saveTransfer(transferId, fromId, toId, amountCents, feeCents, occurredAt, note)
            }
        )
    }

    calibratingAccount?.let { target ->
        CalibrateBalanceDialog(
            accountWithBalance = target,
            onDismiss = { calibratingAccount = null },
            onConfirm = { targetCents, note ->
                viewModel.calibrateBalance(target.account.id, targetCents, note)
            }
        )
    }

    actionAccount?.let { item ->
        AlertDialog(
            onDismissRequest = { actionAccount = null },
            shape = RoundedCornerShape(22.dp),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AccountAvatar(item.account.icon, item.account.name, size = 32.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(item.account.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "当前余额：¥${Money.formatCents(item.balanceCents)}",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    ActionDialogRow("校准余额", R.drawable.ic_account_adjust) {
                        actionAccount = null
                        calibratingAccount = item
                    }
                    if (!item.account.archived && uiState.activeAccounts.size >= 2) {
                        ActionDialogRow("从此账户转出", R.drawable.ic_account_transfer) {
                            actionAccount = null
                            transferInitialFromId = item.account.id
                            showTransferDialog = true
                        }
                    }
                    ActionDialogRow("编辑账户信息", R.drawable.ic_nav_accounts) {
                        actionAccount = null
                        editingAccount = item.account
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionAccount = null }) { Text("关闭") }
            }
        )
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
                        "账户与资产",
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
                },
                actions = {
                    IconButton(onClick = { hideAmounts = !hideAmounts }) {
                        Icon(
                            imageVector = if (hideAmounts) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (hideAmounts) "显示金额" else "隐藏金额",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        val positiveIncludedTotal = remember(uiState.activeAccounts) {
            uiState.activeAccounts
                .filter { it.account.includeInTotal && it.balanceCents > 0L }
                .sumOf { it.balanceCents }
                .coerceAtLeast(1L)
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 顶部总资产卡片
            item(key = "hero_assets") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(TeaLeaf, TeaLeafBright)
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 20.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "总资产（元）",
                                fontSize = 13.sp,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Text(
                                text = "计入 ${uiState.includedActiveCount} 个账户",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = if (hideAmounts) "****" else "¥${Money.formatCents(uiState.totalAssetsCents)}",
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            letterSpacing = (-0.5).sp
                        )

                        if (uiState.excludedAssetsCents != 0L) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (hideAmounts) "未计入总资产：****"
                                else "未计入总资产账户合计：¥${Money.formatCents(uiState.excludedAssetsCents)}",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.18f))
                                    .appleClickable(pressedScale = 0.97f) {
                                        if (uiState.activeAccounts.size < 2) {
                                            Toast.makeText(context, "至少需要 2 个活跃账户才能转账", Toast.LENGTH_SHORT).show()
                                        } else {
                                            transferInitialFromId = null
                                            showTransferDialog = true
                                        }
                                    }
                                    .padding(vertical = 10.dp, horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_account_transfer),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    contentScale = ContentScale.Fit
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    "账户转账",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White)
                                    .appleClickable(pressedScale = 0.97f) { showAddDialog = true }
                                    .padding(vertical = 10.dp, horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = null,
                                    tint = TeaLeaf,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    "新增账户",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TeaLeaf
                                )
                            }
                        }
                    }
                }
            }

            // 活跃账户列表标题
            item(key = "active_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "我的账户 (${uiState.activeAccounts.size})",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "点击看明细 · 长按快捷校准",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                }
            }

            item(key = "active_card") {
                AppleCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        uiState.activeAccounts.forEachIndexed { index, item ->
                            AccountRowItem(
                                item = item,
                                hideAmounts = hideAmounts,
                                ratio = if (item.account.includeInTotal && item.balanceCents > 0L) {
                                    (item.balanceCents.toFloat() / positiveIncludedTotal.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                },
                                onClick = { onNavigateToAccountDetail(item.account.id) },
                                onLongClick = { actionAccount = item }
                            )
                            if (index < uiState.activeAccounts.lastIndex) {
                                AppleListDivider(startIndent = 72.dp)
                            }
                        }
                    }
                }
            }

            // 已归档账户（可折叠）
            if (uiState.archivedAccounts.isNotEmpty()) {
                item(key = "archived_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .appleClickable(pressedScale = 0.98f) { showArchived = !showArchived }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "已归档账户 (${uiState.archivedAccounts.size})",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (showArchived) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(visible = showArchived) {
                            AppleCard {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    uiState.archivedAccounts.forEachIndexed { index, item ->
                                        AccountRowItem(
                                            item = item,
                                            hideAmounts = hideAmounts,
                                            ratio = 0f,
                                            onClick = { onNavigateToAccountDetail(item.account.id) },
                                            onLongClick = { actionAccount = item }
                                        )
                                        if (index < uiState.archivedAccounts.lastIndex) {
                                            AppleListDivider(startIndent = 72.dp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AccountRowItem(
    item: AccountWithBalance,
    hideAmounts: Boolean,
    ratio: Float,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AccountAvatar(
            icon = item.account.icon,
            name = item.account.name,
            size = 44.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.account.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (item.account.archived) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface
                )
                if (!item.account.includeInTotal && !item.account.archived) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "不计入总资产",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
            if (ratio > 0f) {
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(ratio.coerceAtLeast(0.04f))
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(item.account.colorArgb).copy(alpha = 0.75f))
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = if (hideAmounts) "****" else "¥${Money.formatCents(item.balanceCents)}",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = if (item.balanceCents < 0L) ClayCoral else MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            Icons.Default.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        )
    }
}

@Composable
private fun ActionDialogRow(
    title: String,
    iconRes: Int,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .appleClickable(pressedScale = 0.98f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            contentScale = ContentScale.Fit
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}
