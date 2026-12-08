package com.example.jizhang.ui.account

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.R
import com.example.jizhang.data.db.dao.TransferWithAccountNames
import com.example.jizhang.data.db.entity.AccountAdjustmentEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.ui.common.AccountAvatar
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.CategoryAvatar
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.theme.LocalTeaColors
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountDetailScreen(
    accountId: Long,
    onNavigateBack: () -> Unit,
    onNavigateToAddRecord: (accountId: Long) -> Unit,
    onNavigateToEditRecord: (recordId: Long) -> Unit,
    viewModel: AccountDetailViewModel = viewModel(
        key = "account_detail_$accountId",
        factory = AccountDetailViewModel.Factory(accountId)
    )
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    var showEditDialog by remember { mutableStateOf(false) }
    var showCalibrateDialog by remember { mutableStateOf(false) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var editingTransfer by remember { mutableStateOf<TransferWithAccountNames?>(null) }
    var deletingAdjustment by remember { mutableStateOf<AccountAdjustmentEntity?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshBalances()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.message.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(uiState.isDeleted) {
        if (uiState.isDeleted) {
            onNavigateBack()
        }
    }

    val acctBalance = uiState.accountWithBalance

    if (showEditDialog && acctBalance != null) {
        AccountEditorDialog(
            editing = acctBalance.account,
            onDismiss = { showEditDialog = false },
            onSave = { name, icon, colorArgb, initialCents, includeInTotal ->
                viewModel.updateAccount(
                    acctBalance.account.copy(
                        name = name,
                        icon = icon,
                        colorArgb = colorArgb,
                        initialBalanceCents = initialCents,
                        includeInTotal = includeInTotal
                    )
                )
            },
            onToggleArchive = { viewModel.toggleArchive(it) },
            onDelete = { viewModel.deleteAccount(it) }
        )
    }

    if (showCalibrateDialog && acctBalance != null) {
        CalibrateBalanceDialog(
            accountWithBalance = acctBalance,
            onDismiss = { showCalibrateDialog = false },
            onConfirm = { targetCents, note ->
                viewModel.calibrateBalance(targetCents, note)
            }
        )
    }

    if (showTransferDialog || editingTransfer != null) {
        val editing = editingTransfer
        val transferAccounts = if (editing != null) {
            uiState.allAccounts.filter {
                !it.account.archived ||
                    it.account.id == editing.fromAccountId ||
                    it.account.id == editing.toAccountId
            }
        } else {
            uiState.allActiveAccounts
        }
        TransferDialog(
            accounts = transferAccounts,
            initialFromAccountId = accountId,
            editingTransfer = editing,
            onDismiss = {
                showTransferDialog = false
                editingTransfer = null
            },
            onSave = { transferId, fromId, toId, amountCents, feeCents, occurredAt, note ->
                viewModel.saveTransfer(transferId, fromId, toId, amountCents, feeCents, occurredAt, note, editing)
            },
            onDelete = viewModel::deleteTransfer
        )
    }

    deletingAdjustment?.let { adj ->
        val sign = if (adj.deltaCents >= 0L) "+" else "-"
        AlertDialog(
            onDismissRequest = { deletingAdjustment = null },
            shape = RoundedCornerShape(20.dp),
            title = { Text("撤销余额校准？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "余额将回退 $sign¥${Money.formatCents(kotlin.math.abs(adj.deltaCents))}",
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAdjustment(adj.id)
                        deletingAdjustment = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = LocalTeaColors.current.expense)
                ) {
                    Text("撤销")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingAdjustment = null }) { Text("取消") }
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
                        acctBalance?.account?.name ?: "账户明细",
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (acctBalance != null) {
                        IconButton(onClick = { showEditDialog = true }) {
                            Icon(Icons.Default.Edit, contentDescription = "编辑账户")
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (acctBalance != null) {
                item(key = "header_card") {
                    AppleCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AccountAvatar(acctBalance.account.icon, acctBalance.account.name, size = 48.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "余额",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "¥${Money.formatCents(acctBalance.balanceCents)}",
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (acctBalance.balanceCents < 0L) LocalTeaColors.current.expense
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                    if (acctBalance.hasFutureEntries) {
                                        val fDelta = acctBalance.futureDeltaCents
                                        val fSign = if (fDelta >= 0L) "+" else "-"
                                        Text(
                                            text = "含 ${acctBalance.futureEntryCount} 笔未来预记（$fSign¥${Money.formatCents(kotlin.math.abs(fDelta))}）未计入当前余额",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                if (acctBalance.account.archived) {
                                    Text(
                                        "已归档",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("本月流入", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        "+¥${Money.formatCents(uiState.monthInflowCents)}",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = LocalTeaColors.current.income
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("本月流出", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        "-¥${Money.formatCents(uiState.monthOutflowCents)}",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = LocalTeaColors.current.expense
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!acctBalance.account.archived) {
                                    DetailActionChip(
                                        label = "记一笔",
                                        modifier = Modifier.weight(1f),
                                        leading = {
                                            Icon(
                                                Icons.Default.Add,
                                                contentDescription = null,
                                                tint = LocalTeaColors.current.income,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        onClick = { onNavigateToAddRecord(accountId) }
                                    )
                                    DetailActionChip(
                                        label = "转账",
                                        modifier = Modifier.weight(1f),
                                        leading = {
                                            Image(
                                                painter = painterResource(id = R.drawable.ic_account_transfer),
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                contentScale = ContentScale.Fit
                                            )
                                        },
                                        onClick = {
                                            if (uiState.allActiveAccounts.size < 2) {
                                                Toast.makeText(context, "至少需要 2 个活跃账户才能转账", Toast.LENGTH_SHORT).show()
                                            } else {
                                                editingTransfer = null
                                                showTransferDialog = true
                                            }
                                        }
                                    )
                                }
                                DetailActionChip(
                                    label = "校准余额",
                                    modifier = Modifier.weight(1f),
                                    leading = {
                                        Image(
                                            painter = painterResource(id = R.drawable.ic_account_adjust),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            contentScale = ContentScale.Fit
                                        )
                                    },
                                    onClick = { showCalibrateDialog = true }
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.dayGroups.isEmpty() && !uiState.isLoading) {
                item(key = "empty") {
                    AppleCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp, horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "暂无明细",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                uiState.dayGroups.forEach { group ->
                    item(key = "day_${group.dateKey}") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${group.dateStr} ${group.dayOfWeekStr}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            AppleCard {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    group.items.forEachIndexed { idx, item ->
                                        when (item) {
                                            is AccountTimelineItem.RecordItem -> {
                                                val rec = item.record
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .appleClickable(pressedScale = 0.99f) {
                                                            onNavigateToEditRecord(rec.id)
                                                        }
                                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    CategoryAvatar(
                                                        categoryName = rec.categoryName,
                                                        parentCategoryName = rec.parentCategoryName,
                                                        fallbackEmoji = rec.categoryIcon,
                                                        colorArgb = rec.categoryColor,
                                                        size = 38.dp
                                                    )
                                                    Spacer(modifier = Modifier.width(12.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            rec.categoryName,
                                                            fontSize = 15.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        val sub = listOf(
                                                            DateRange.formatTime(rec.occurredAt),
                                                            rec.note
                                                        ).filter { it.isNotBlank() }.joinToString(" · ")
                                                        Text(
                                                            sub,
                                                            fontSize = 12.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    val (prefix, color) = when (rec.type) {
                                                        RecordType.INCOME -> "+" to LocalTeaColors.current.income
                                                        RecordType.EXPENSE -> "-" to LocalTeaColors.current.expense
                                                        else -> "" to LocalTeaColors.current.exclude
                                                    }
                                                    Text(
                                                        "$prefix¥${Money.formatCents(rec.amountCents)}",
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = color
                                                    )
                                                }
                                            }

                                            is AccountTimelineItem.TransferItem -> {
                                                val tr = item.transfer
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .appleClickable(pressedScale = 0.99f) {
                                                            editingTransfer = tr
                                                        }
                                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(38.dp)
                                                            .clip(RoundedCornerShape(11.dp))
                                                            .background(Color(0xFFECF6F0)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Image(
                                                            painter = painterResource(id = R.drawable.ic_account_transfer),
                                                            contentDescription = "转账",
                                                            modifier = Modifier.size(24.dp),
                                                            contentScale = ContentScale.Fit
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.width(12.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = if (item.isIncoming) {
                                                                "来自 ${tr.fromAccountName}"
                                                            } else {
                                                                "转至 ${tr.toAccountName}"
                                                            },
                                                            fontSize = 15.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        val feePart = if (!item.isIncoming && tr.feeCents > 0L) {
                                                            "手续费 ¥${Money.formatCents(tr.feeCents)}"
                                                        } else {
                                                            ""
                                                        }
                                                        val sub = listOf(
                                                            DateRange.formatTime(tr.occurredAt),
                                                            feePart,
                                                            tr.note
                                                        ).filter { it.isNotBlank() }.joinToString(" · ")
                                                        Text(
                                                            sub,
                                                            fontSize = 12.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    val displayCents = if (item.isIncoming) tr.amountCents else tr.amountCents + tr.feeCents
                                                    Text(
                                                        text = (if (item.isIncoming) "+" else "-") + "¥${Money.formatCents(displayCents)}",
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (item.isIncoming) LocalTeaColors.current.income else LocalTeaColors.current.expense
                                                    )
                                                }
                                            }

                                            is AccountTimelineItem.AdjustmentItem -> {
                                                val adj = item.adjustment
                                                val positive = adj.deltaCents >= 0L
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .appleClickable(pressedScale = 0.99f) {
                                                            deletingAdjustment = adj
                                                        }
                                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(38.dp)
                                                            .clip(RoundedCornerShape(11.dp))
                                                            .background(Color(0xFFFAF3E8)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Image(
                                                            painter = painterResource(id = R.drawable.ic_account_adjust),
                                                            contentDescription = "余额校准",
                                                            modifier = Modifier.size(24.dp),
                                                            contentScale = ContentScale.Fit
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.width(12.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            adj.note.ifBlank { "余额校准" },
                                                            fontSize = 15.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            DateRange.formatTime(adj.occurredAt),
                                                            fontSize = 12.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Text(
                                                        text = (if (positive) "+" else "-") + "¥${Money.formatCents(kotlin.math.abs(adj.deltaCents))}",
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (positive) LocalTeaColors.current.income else LocalTeaColors.current.expense
                                                    )
                                                }
                                            }
                                        }
                                        if (idx < group.items.lastIndex) {
                                            AppleListDivider(startIndent = 64.dp)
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

@Composable
private fun DetailActionChip(
    label: String,
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .appleClickable(pressedScale = 0.96f, onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        leading()
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
