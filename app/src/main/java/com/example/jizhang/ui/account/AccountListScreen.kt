package com.example.jizhang.ui.account

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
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
import com.example.jizhang.ui.common.AnimatedAmountDisplay
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.AppleSectionHeader
import com.example.jizhang.ui.common.LocalReducedMotion
import com.example.jizhang.ui.common.TeaFlowAuraCard
import com.example.jizhang.ui.common.TopBarScrollDivider
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.common.appleCombinedClickable
import com.example.jizhang.ui.theme.LocalTeaColors
import com.example.jizhang.util.Money
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AccountListScreen(
    onNavigateBack: () -> Unit,
    onNavigateToAccountDetail: (Long) -> Unit,
    viewModel: AccountViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val teaColors = LocalTeaColors.current

    var hideAmounts by remember { mutableStateOf(false) }
    var showArchived by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var transferInitialFromId by remember { mutableStateOf<Long?>(null) }
    var calibratingAccount by remember { mutableStateOf<AccountWithBalance?>(null) }
    var actionAccount by remember { mutableStateOf<AccountWithBalance?>(null) }
    var focusedAccountId by remember { mutableStateOf<Long?>(null) }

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
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        Text(
                            "账户与资产",
                            style = MaterialTheme.typography.titleLarge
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
                TopBarScrollDivider(visible = listState.canScrollBackward)
            }
        }
    ) { paddingValues ->
        val positiveIncludedAccounts = remember(uiState.activeAccounts) {
            uiState.activeAccounts
                .filter { it.account.includeInTotal && it.balanceCents > 0L }
                .sortedByDescending { it.balanceCents }
        }
        val positiveIncludedTotal = remember(positiveIncludedAccounts) {
            positiveIncludedAccounts.sumOf { it.balanceCents }.coerceAtLeast(1L)
        }
        val effectiveFocusedId = focusedAccountId?.takeIf { id ->
            positiveIncludedAccounts.any { it.account.id == id }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 顶部总资产卡片：外部玉青流光边框 + 动态多账户余额比例条
            item(key = "hero_assets") {
                TeaFlowAuraCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "净资产 · 计入 ${uiState.includedActiveCount} 个账户",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .appleClickable(role = Role.Button, pressedScale = 0.94f) {
                                        showAddDialog = true
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = "新增账户",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = "新增",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (hideAmounts) {
                                    Text(
                                        text = "****",
                                        fontSize = 32.sp,
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                } else {
                                    Text(
                                        text = if (uiState.totalAssetsCents < 0L) "-¥" else "¥",
                                        fontSize = 20.sp,
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold,
                                        color = if (uiState.totalAssetsCents < 0L) teaColors.expense else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(bottom = 4.dp, end = 3.dp)
                                    )
                                    AnimatedAmountDisplay(
                                        amountCents = kotlin.math.abs(uiState.totalAssetsCents),
                                        fontSize = 32.sp,
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold,
                                        color = if (uiState.totalAssetsCents < 0L) teaColors.expense else MaterialTheme.colorScheme.onSurface,
                                        letterSpacing = (-0.5).sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                                    .appleClickable(role = Role.Button, pressedScale = 0.95f) {
                                        if (uiState.activeAccounts.size < 2) {
                                            Toast.makeText(context, "至少需要 2 个活跃账户才能转账", Toast.LENGTH_SHORT).show()
                                        } else {
                                            transferInitialFromId = null
                                            showTransferDialog = true
                                        }
                                    }
                                    .padding(horizontal = 13.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "转账",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }

                        if (uiState.excludedAssetsCents != 0L) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (hideAmounts) "未计入总资产：****"
                                else "未计入总资产账户：¥${Money.formatCents(uiState.excludedAssetsCents)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // 多账户余额比例动态流条（静息零多余文案，点选色段/图例实时聚焦详情）
                        if (positiveIncludedAccounts.isNotEmpty() && !hideAmounts) {
                            Spacer(modifier = Modifier.height(16.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(0.5.dp)
                                    .background(MaterialTheme.colorScheme.outlineVariant)
                            )
                            Spacer(modifier = Modifier.height(12.dp))

                            AccountAllocationSection(
                                accounts = positiveIncludedAccounts,
                                totalCents = positiveIncludedTotal,
                                focusedAccountId = effectiveFocusedId,
                                onToggleFocus = { id ->
                                    focusedAccountId = if (effectiveFocusedId == id) null else id
                                }
                            )
                        }
                    }
                }
            }

            // 活跃账户列表标题（统一 AppleSectionHeader，无教学式多余提示）
            item(key = "active_header") {
                AppleSectionHeader(
                    title = "我的账户",
                    trailing = {
                        Text(
                            text = "${uiState.activeAccounts.size} 个活跃",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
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
                                isHighlighted = effectiveFocusedId == item.account.id,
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
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "已归档账户 (${uiState.archivedAccounts.size})",
                                fontSize = 15.sp,
                                fontFamily = FontFamily.Serif,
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
                                            isHighlighted = false,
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

            item { Spacer(modifier = Modifier.height(28.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountAllocationSection(
    accounts: List<AccountWithBalance>,
    totalCents: Long,
    focusedAccountId: Long?,
    onToggleFocus: (Long) -> Unit
) {
    val isReducedMotion = LocalReducedMotion.current
    val focusedItem = accounts.find { it.account.id == focusedAccountId }

    Column(modifier = Modifier.fillMaxWidth()) {
        // 仅在点击聚焦某个账户时按需展开精确占比与余额，静息态零废话
        AnimatedVisibility(
            visible = focusedItem != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            focusedItem?.let { item ->
                val pct = (item.balanceCents.toDouble() / totalCents.toDouble()) * 100.0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(item.account.colorArgb))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${item.account.name} · ${String.format(Locale.getDefault(), "%.1f", pct)}%",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "¥${Money.formatCents(item.balanceCents)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // 动态分段比例条（余额变动时各段按弹簧平滑伸缩）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            accounts.forEach { item ->
                val rawWeight = (item.balanceCents.toFloat() / totalCents.toFloat()).coerceAtLeast(0.03f)
                val animatedWeight by animateFloatAsState(
                    targetValue = rawWeight,
                    animationSpec = if (isReducedMotion) {
                        spring(stiffness = Spring.StiffnessHigh)
                    } else {
                        spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    },
                    label = "allocWeight_${item.account.id}"
                )
                val isSelected = focusedAccountId == item.account.id
                val isDimmed = focusedAccountId != null && !isSelected
                val targetAlpha by animateFloatAsState(
                    targetValue = if (isDimmed) 0.28f else 1f,
                    label = "allocAlpha_${item.account.id}"
                )
                val targetScaleY by animateFloatAsState(
                    targetValue = if (isSelected) 1.3f else 1f,
                    label = "allocScaleY_${item.account.id}"
                )

                Box(
                    modifier = Modifier
                        .weight(animatedWeight.coerceAtLeast(0.01f))
                        .fillMaxHeight()
                        .graphicsLayer { scaleY = targetScaleY }
                        .alpha(targetAlpha)
                        .clip(CircleShape)
                        .background(Color(item.account.colorArgb))
                        .appleClickable(role = Role.RadioButton, pressedScale = 0.96f) {
                            onToggleFocus(item.account.id)
                        }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 清晰完整的色点图例（无截断、无胶囊框）
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            accounts.forEach { item ->
                val pct = ((item.balanceCents.toDouble() / totalCents.toDouble()) * 100.0)
                val isSelected = focusedAccountId == item.account.id
                val isDimmed = focusedAccountId != null && !isSelected
                Row(
                    modifier = Modifier
                        .alpha(if (isDimmed) 0.45f else 1f)
                        .clip(RoundedCornerShape(6.dp))
                        .appleClickable(role = Role.RadioButton, pressedScale = 0.96f) {
                            onToggleFocus(item.account.id)
                        }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(item.account.colorArgb))
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "${item.account.name} ${String.format(Locale.getDefault(), "%.0f", pct)}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountRowItem(
    item: AccountWithBalance,
    hideAmounts: Boolean,
    ratio: Float,
    isHighlighted: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val teaColors = LocalTeaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isHighlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                else Color.Transparent
            )
            .appleCombinedClickable(
                pressedScale = 0.985f,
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
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color(item.account.colorArgb))
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = item.account.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (item.account.archived) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface
                )
            }
            val subText = when {
                !item.account.includeInTotal && !item.account.archived -> "不计入总资产"
                ratio > 0f -> "占比 ${String.format(Locale.getDefault(), "%.1f", ratio * 100f)}%"
                else -> null
            }
            if (subText != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subText,
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = if (hideAmounts) "****" else "¥${Money.formatCents(item.balanceCents)}",
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = if (item.balanceCents < 0L) teaColors.expense else MaterialTheme.colorScheme.onSurface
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
