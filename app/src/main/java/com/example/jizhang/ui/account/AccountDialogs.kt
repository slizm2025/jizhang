package com.example.jizhang.ui.account

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.jizhang.R
import com.example.jizhang.data.db.dao.AccountWithBalance
import com.example.jizhang.data.db.dao.TransferWithAccountNames
import com.example.jizhang.data.db.entity.AccountEntity
import com.example.jizhang.ui.common.AccountAvatar
import com.example.jizhang.ui.common.AccountIconCatalog
import com.example.jizhang.ui.common.AccountInlineIcon
import com.example.jizhang.ui.common.AppleDropdownMenu
import com.example.jizhang.ui.common.AppleDropdownMenuItem
import com.example.jizhang.ui.common.TeaDatePickerDialog
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.theme.ClayCoral
import com.example.jizhang.ui.theme.TeaLeaf
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun AccountEditorDialog(
    editing: AccountEntity?,
    onDismiss: () -> Unit,
    onSave: (name: String, icon: String, colorArgb: Int, initialBalanceCents: Long, includeInTotal: Boolean) -> Unit,
    onToggleArchive: ((AccountEntity) -> Unit)? = null,
    onDelete: ((AccountEntity) -> Unit)? = null
) {
    val editingId = editing?.id
    val defaultIconEntry = remember(editingId) {
        AccountIconCatalog.resolve(editing?.icon, editing?.name)
    }
    var name by remember(editingId) { mutableStateOf(editing?.name.orEmpty()) }
    var selectedIconKey by remember(editingId) { mutableStateOf(editing?.icon ?: defaultIconEntry.key) }
    var selectedColorArgb by remember(editingId) { mutableStateOf(editing?.colorArgb ?: defaultIconEntry.defaultColorArgb) }
    var initialBalanceText by remember(editingId) {
        mutableStateOf(
            if (editing == null) "0" else Money.formatCentsPlain(editing.initialBalanceCents)
        )
    }
    var includeInTotal by remember(editingId) { mutableStateOf(editing?.includeInTotal ?: true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccountAvatar(icon = selectedIconKey, name = name, size = 34.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (editing == null) "新增账户" else "编辑账户",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(20)
                        errorMsg = null
                    },
                    label = { Text("名称") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = initialBalanceText,
                    onValueChange = {
                        initialBalanceText = it
                        errorMsg = null
                    },
                    label = { Text("初始余额") },
                    prefix = { Text("¥ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 248.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(AccountIconCatalog.allEntries, key = { it.key }) { entry ->
                        val selected = selectedIconKey == entry.key
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                )
                                .border(
                                    width = if (selected) 1.5.dp else 0.75.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    selectedIconKey = entry.key
                                    selectedColorArgb = entry.defaultColorArgb
                                    if (editing == null && name.isBlank()) {
                                        name = entry.label
                                    }
                                }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Image(
                                painter = painterResource(id = entry.resId),
                                contentDescription = entry.label,
                                modifier = Modifier.size(30.dp),
                                contentScale = ContentScale.Fit
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = entry.label,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "计入总资产",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = includeInTotal,
                        onCheckedChange = { includeInTotal = it }
                    )
                }

                if (editing != null && (onToggleArchive != null || onDelete != null)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onToggleArchive != null) {
                            TextButton(
                                onClick = {
                                    onToggleArchive(editing)
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (editing.archived) "恢复" else "归档")
                            }
                        }
                        if (onDelete != null) {
                            TextButton(
                                onClick = {
                                    onDelete(editing)
                                    onDismiss()
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = ClayCoral),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("删除")
                            }
                        }
                    }
                }

                errorMsg?.let { msg ->
                    Text(msg, fontSize = 12.sp, color = ClayCoral)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        errorMsg = "请输入账户名称"
                        return@Button
                    }
                    val cents = Money.parseToCentsOrNull(initialBalanceText.ifBlank { "0" })
                    if (cents == null) {
                        errorMsg = "初始余额格式无效"
                        return@Button
                    }
                    onSave(trimmed, selectedIconKey, selectedColorArgb, cents, includeInTotal)
                    onDismiss()
                },
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
fun TransferDialog(
    accounts: List<AccountWithBalance>,
    initialFromAccountId: Long? = null,
    editingTransfer: TransferWithAccountNames? = null,
    onDismiss: () -> Unit,
    onSave: suspend (
        transferId: Long?,
        fromAccountId: Long,
        toAccountId: Long,
        amountCents: Long,
        feeCents: Long,
        occurredAt: Long,
        note: String
    ) -> Unit,
    onDelete: (suspend (TransferWithAccountNames) -> Unit)? = null
) {
    val defaultFromId = editingTransfer?.fromAccountId
        ?: initialFromAccountId?.takeIf { id -> accounts.any { it.account.id == id } }
        ?: accounts.firstOrNull()?.account?.id
        ?: 0L
    val defaultToId = editingTransfer?.toAccountId
        ?: accounts.firstOrNull { it.account.id != defaultFromId }?.account?.id
        ?: defaultFromId

    val dialogKey = editingTransfer?.id
    var fromId by remember(dialogKey, initialFromAccountId) { mutableStateOf(defaultFromId) }
    var toId by remember(dialogKey, initialFromAccountId) { mutableStateOf(defaultToId) }
    LaunchedEffect(accounts) {
        if (fromId <= 0L && defaultFromId > 0L) {
            fromId = defaultFromId
        }
        if (toId <= 0L && defaultToId > 0L) {
            toId = defaultToId
        }
    }
    var amountText by remember(dialogKey) {
        mutableStateOf(editingTransfer?.let { Money.formatCentsPlain(it.amountCents) } ?: "")
    }
    var feeText by remember(dialogKey) {
        mutableStateOf(
            if (editingTransfer != null && editingTransfer.feeCents > 0L) {
                Money.formatCentsPlain(editingTransfer.feeCents)
            } else {
                ""
            }
        )
    }
    var note by remember(dialogKey) { mutableStateOf(editingTransfer?.note.orEmpty()) }
    var selectedDate by remember(dialogKey) {
        mutableStateOf(
            editingTransfer?.let { DateRange.toLocalDate(it.occurredAt) } ?: LocalDate.now(DateRange.zoneId)
        )
    }
    var showFromMenu by remember { mutableStateOf(false) }
    var showToMenu by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val fromAcct = accounts.find { it.account.id == fromId }
    val toAcct = accounts.find { it.account.id == toId }
    val scope = rememberCoroutineScope()
    var submitting by remember { mutableStateOf(false) }

    fun submit(operation: suspend () -> Unit) {
        if (submitting) return
        submitting = true
        errorMsg = null
        scope.launch {
            try {
                operation()
                onDismiss()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                errorMsg = error.message ?: "操作失败，请重试"
            } finally {
                submitting = false
            }
        }
    }

    val parsedAmount = Money.parseToCentsOrNull(amountText) ?: 0L
    val parsedFee = if (feeText.isBlank()) 0L else (Money.parseToCentsOrNull(feeText) ?: -1L)
    val totalDeductCents = if (parsedAmount > 0L && parsedFee > 0L) {
        runCatching { Math.addExact(parsedAmount, parsedFee) }.getOrNull()
    } else {
        null
    }

    if (showDatePicker) {
        TeaDatePickerDialog(
            initialDate = selectedDate,
            title = "选择日期",
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                selectedDate = picked
                showDatePicker = false
            }
        )
    }

    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.ic_account_transfer),
                    contentDescription = null,
                    modifier = Modifier.size(26.dp),
                    contentScale = ContentScale.Fit
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (editingTransfer == null) "账户转账" else "编辑转账",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // 转出账户
                    Box(modifier = Modifier.weight(1f)) {
                        AccountPickerBox(
                            label = "转出",
                            account = fromAcct,
                            onClick = { showFromMenu = true }
                        )
                        AppleDropdownMenu(
                            expanded = showFromMenu,
                            onDismissRequest = { showFromMenu = false }
                        ) {
                            accounts.forEach { item ->
                                AppleDropdownMenuItem(
                                    text = "${item.account.name} (¥${Money.formatCents(item.balanceCents)})",
                                    leadingContent = {
                                        AccountInlineIcon(item.account.icon, item.account.name, size = 18.dp)
                                    },
                                    isSelected = item.account.id == fromId,
                                    onClick = {
                                        fromId = item.account.id
                                        showFromMenu = false
                                        errorMsg = null
                                    }
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            val tmp = fromId
                            fromId = toId
                            toId = tmp
                            errorMsg = null
                        },
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            Icons.Default.SwapHoriz,
                            contentDescription = "互换转出转入",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // 转入账户
                    Box(modifier = Modifier.weight(1f)) {
                        AccountPickerBox(
                            label = "转入",
                            account = toAcct,
                            onClick = { showToMenu = true }
                        )
                        AppleDropdownMenu(
                            expanded = showToMenu,
                            onDismissRequest = { showToMenu = false }
                        ) {
                            accounts.forEach { item ->
                                AppleDropdownMenuItem(
                                    text = "${item.account.name} (¥${Money.formatCents(item.balanceCents)})",
                                    leadingContent = {
                                        AccountInlineIcon(item.account.icon, item.account.name, size = 18.dp)
                                    },
                                    isSelected = item.account.id == toId,
                                    onClick = {
                                        toId = item.account.id
                                        showToMenu = false
                                        errorMsg = null
                                    }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        errorMsg = null
                    },
                    label = { Text("金额") },
                    prefix = { Text("¥ ") },
                    placeholder = { Text("0.00") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = feeText,
                    onValueChange = {
                        feeText = it
                        errorMsg = null
                    },
                    label = { Text("手续费") },
                    prefix = { Text("¥ ") },
                    placeholder = { Text("0.00") },
                    supportingText = if (totalDeductCents != null) {
                        {
                            Text(
                                "实扣 ¥${Money.formatCents(totalDeductCents)} · 到账 ¥${Money.formatCents(parsedAmount)}（手续费不计入账本支出）",
                                fontSize = 11.sp,
                                color = TeaLeaf
                            )
                        }
                    } else if (parsedAmount > 0L && parsedFee > 0L) {
                        {
                            Text(
                                "转账金额与手续费合计超出上限",
                                fontSize = 11.sp,
                                color = ClayCoral
                            )
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .appleClickable(pressedScale = 0.98f) { showDatePicker = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.CalendarToday,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("日期", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        DateRange.formatDayDisplay(selectedDate),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(60) },
                    label = { Text("备注") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (editingTransfer != null && onDelete != null) {
                    TextButton(
                        enabled = !submitting,
                        onClick = { submit { onDelete(editingTransfer) } },
                        colors = ButtonDefaults.textButtonColors(contentColor = ClayCoral),
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("删除")
                    }
                }

                errorMsg?.let { msg ->
                    Text(msg, fontSize = 12.sp, color = ClayCoral)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (fromId <= 0L || toId <= 0L) {
                        errorMsg = "请先创建至少两个账户"
                        return@Button
                    }
                    if (fromId == toId) {
                        errorMsg = "转出账户与转入账户不能相同"
                        return@Button
                    }
                    val amt = Money.parseToCentsOrNull(amountText)
                    if (amt == null || amt <= 0L) {
                        errorMsg = "请输入大于 0 的转账金额"
                        return@Button
                    }
                    val fee = if (feeText.isBlank()) 0L else Money.parseToCentsOrNull(feeText)
                    if (fee == null || fee < 0L) {
                        errorMsg = "手续费格式无效"
                        return@Button
                    }
                    if (runCatching { Math.addExact(amt, fee) }.isFailure) {
                        errorMsg = "转账金额与手续费合计超出上限"
                        return@Button
                    }
                    val occurredAt = if (editingTransfer != null && DateRange.toLocalDate(editingTransfer.occurredAt) == selectedDate) {
                        editingTransfer.occurredAt
                    } else if (selectedDate == LocalDate.now(DateRange.zoneId)) {
                        System.currentTimeMillis()
                    } else {
                        selectedDate.atTime(LocalTime.NOON).atZone(DateRange.zoneId).toInstant().toEpochMilli()
                    }
                    submit { onSave(editingTransfer?.id, fromId, toId, amt, fee, occurredAt, note.trim()) }
                },
                enabled = !submitting,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(if (editingTransfer == null) "转账" else "保存")
            }
        },
        dismissButton = {
            TextButton(enabled = !submitting, onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun AccountPickerBox(
    label: String,
    account: AccountWithBalance?,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .appleClickable(pressedScale = 0.97f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (account != null) {
                AccountInlineIcon(account.account.icon, account.account.name, size = 18.dp)
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = account?.account?.name ?: "选择账户",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (account != null) {
            Text(
                text = "¥${Money.formatCents(account.balanceCents)}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CalibrateBalanceDialog(
    accountWithBalance: AccountWithBalance,
    onDismiss: () -> Unit,
    onConfirm: (targetBalanceCents: Long, note: String) -> Unit
) {
    var targetText by remember(accountWithBalance.account.id) {
        mutableStateOf(Money.formatCentsPlain(accountWithBalance.balanceCents))
    }
    var note by remember(accountWithBalance.account.id) { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val parsedTarget = Money.parseToCentsOrNull(targetText)
    val deltaCents = if (parsedTarget != null) {
        runCatching { Math.subtractExact(parsedTarget, accountWithBalance.balanceCents) }.getOrNull()
    } else {
        null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.ic_account_adjust),
                    contentDescription = null,
                    modifier = Modifier.size(26.dp),
                    contentScale = ContentScale.Fit
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "校准「${accountWithBalance.account.name}」余额",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "截至当前账面 ¥${Money.formatCents(accountWithBalance.balanceCents)}",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (accountWithBalance.hasFutureEntries) {
                    val fDelta = accountWithBalance.futureDeltaCents
                    val fSign = if (fDelta >= 0L) "+" else "-"
                    Text(
                        text = "另有 ${accountWithBalance.futureEntryCount} 笔未来预记（$fSign¥${Money.formatCents(kotlin.math.abs(fDelta))}），不计入本次校准",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                OutlinedTextField(
                    value = targetText,
                    onValueChange = {
                        targetText = it
                        errorMsg = null
                    },
                    label = { Text("实际余额") },
                    prefix = { Text("¥ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (deltaCents != null && deltaCents != 0L && deltaCents != Long.MIN_VALUE) {
                    val previewText = if (deltaCents > 0L) {
                        "差额 +¥${Money.formatCents(deltaCents)} · 不计收支"
                    } else {
                        "差额 -¥${Money.formatCents(-deltaCents)} · 不计收支"
                    }
                    Text(
                        text = previewText,
                        fontSize = 12.sp,
                        color = if (deltaCents > 0L) TeaLeaf else ClayCoral
                    )
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(50) },
                    label = { Text("备注") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                errorMsg?.let { msg ->
                    Text(msg, fontSize = 12.sp, color = ClayCoral)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val target = Money.parseToCentsOrNull(targetText)
                    if (target == null) {
                        errorMsg = "请输入有效的金额"
                        return@Button
                    }
                    if (runCatching { Math.subtractExact(target, accountWithBalance.balanceCents) }.isFailure) {
                        errorMsg = "校准差额超出允许范围"
                        return@Button
                    }
                    onConfirm(target, note.trim())
                    onDismiss()
                },
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("确认校准")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
