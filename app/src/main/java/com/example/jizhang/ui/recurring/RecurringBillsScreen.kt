package com.example.jizhang.ui.recurring

import android.app.DatePickerDialog
import android.widget.Toast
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.recurring.CountdownUrgency
import com.example.jizhang.data.recurring.RecurrenceFrequency
import com.example.jizhang.data.recurring.RecurringBill
import com.example.jizhang.data.recurring.RecurringScheduleCalculator
import com.example.jizhang.ui.common.AnimatedAmountDisplay
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleSegmentedControl
import com.example.jizhang.ui.common.CategoryAvatar
import com.example.jizhang.ui.common.CategoryInlineIcon
import com.example.jizhang.ui.common.LedgerInlineIcon
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.theme.ClayCoral
import com.example.jizhang.ui.theme.HoneyAmber
import com.example.jizhang.ui.theme.TeaLeaf
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

private data class QuickTemplate(
    val label: String,
    val title: String,
    val type: Int,
    val defaultAmountYuan: String,
    val frequency: RecurrenceFrequency,
    val categoryKeywords: List<String>,
    val autoRecord: Boolean
)

private val QUICK_TEMPLATES = listOf(
    QuickTemplate(
        label = "AI 会员",
        title = "Claude / Gemini 订阅",
        type = RecordType.EXPENSE,
        defaultAmountYuan = "145",
        frequency = RecurrenceFrequency.MONTHLY,
        categoryKeywords = listOf("Claude", "Gemini", "GPT", "AI"),
        autoRecord = false
    ),
    QuickTemplate(
        label = "VPS 年付",
        title = "云主机年付续费",
        type = RecordType.EXPENSE,
        defaultAmountYuan = "120",
        frequency = RecurrenceFrequency.YEARLY,
        categoryKeywords = listOf("云主机", "VPS", "域名", "NAT"),
        autoRecord = false
    ),
    QuickTemplate(
        label = "房租水电",
        title = "月度房租",
        type = RecordType.EXPENSE,
        defaultAmountYuan = "1500",
        frequency = RecurrenceFrequency.MONTHLY,
        categoryKeywords = listOf("房租", "居住", "住房"),
        autoRecord = false
    ),
    QuickTemplate(
        label = "月度生活费",
        title = "月度生活费入账",
        type = RecordType.INCOME,
        defaultAmountYuan = "2000",
        frequency = RecurrenceFrequency.MONTHLY,
        categoryKeywords = listOf("生活费", "工资", "薪资"),
        autoRecord = true
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringBillsScreen(
    onNavigateBack: () -> Unit,
    viewModel: RecurringViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    var editingBill by remember { mutableStateOf<RecurringBill?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var billToDelete by remember { mutableStateOf<RecurringBill?>(null) }

    LaunchedEffect(Unit) {
        viewModel.message.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    fun openNewBill(template: QuickTemplate? = null) {
        val today = LocalDate.now(DateRange.zoneId)
        val type = template?.type ?: RecordType.EXPENSE
        val suggestedCatId = if (template != null) {
            viewModel.findSuggestedCategoryId(type, template.categoryKeywords)
        } else {
            viewModel.findSuggestedCategoryId(type, listOf("AI", "VPS"))
        }
        val amountCents = template?.let { Money.parseToCents(it.defaultAmountYuan) } ?: 0L
        editingBill = RecurringBill(
            id = UUID.randomUUID().toString(),
            title = template?.title ?: "",
            type = type,
            amountCents = amountCents,
            ledgerId = uiState.defaultLedgerId,
            categoryId = suggestedCatId,
            frequency = template?.frequency ?: RecurrenceFrequency.MONTHLY,
            interval = 1,
            nextDueEpochDay = today.toEpochDay(),
            anchorDayOfMonth = today.dayOfMonth,
            autoRecord = template?.autoRecord ?: true,
            note = "",
            enabled = true
        )
        isCreatingNew = true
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
                        "周期账单与订阅",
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
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { openNewBill(null) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(20.dp),
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = 3.dp,
                    pressedElevation = 6.dp
                ),
                icon = {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                },
                text = {
                    Text("新增周期", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. 顶部汇总卡片：月均固定成本 & 未来30天预计续费
            item(key = "summary_hero") {
                RecurringSummaryHeroCard(uiState = uiState)
            }

            // 2. 筛选切换（全部 / 固定支出 / 固定收入）
            if (uiState.items.isNotEmpty()) {
                item(key = "filter_bar") {
                    AppleSegmentedControl(
                        items = RecurringFilterType.entries.map { it.label },
                        selectedIndex = RecurringFilterType.entries.indexOf(uiState.filterType),
                        onSelect = { idx ->
                            viewModel.selectFilter(RecurringFilterType.entries[idx])
                        }
                    )
                }
            }

            // 3. 空状态 + 快捷模板
            if (uiState.items.isEmpty()) {
                item(key = "empty_guide") {
                    RecurringEmptyGuideCard(onSelectTemplate = { openNewBill(it) })
                }
            } else {
                // 待确认入账区
                val pending = uiState.pendingItems
                if (pending.isNotEmpty()) {
                    item(key = "section_pending") {
                        SectionHeaderRow(
                            title = "到期 · 待确认入账",
                            count = pending.size,
                            accentColor = ClayCoral
                        )
                    }
                    items(pending, key = { "pending_${it.bill.id}" }) { item ->
                        RecurringBillCard(
                            item = item,
                            onEdit = {
                                editingBill = item.bill
                                isCreatingNew = false
                            },
                            onConfirm = { viewModel.confirmBill(item.bill) },
                            onSkip = { viewModel.skipCycle(item.bill) },
                            onToggleEnabled = { viewModel.toggleEnabled(item.bill, it) }
                        )
                    }
                }

                // 续费倒计时列表
                val upcoming = uiState.activeUpcomingItems
                if (upcoming.isNotEmpty()) {
                    item(key = "section_upcoming") {
                        SectionHeaderRow(
                            title = "续费倒计时",
                            count = upcoming.size,
                            accentColor = TeaLeaf
                        )
                    }
                    items(upcoming, key = { "upcoming_${it.bill.id}" }) { item ->
                        RecurringBillCard(
                            item = item,
                            onEdit = {
                                editingBill = item.bill
                                isCreatingNew = false
                            },
                            onConfirm = { viewModel.confirmBill(item.bill) },
                            onSkip = { viewModel.skipCycle(item.bill) },
                            onToggleEnabled = { viewModel.toggleEnabled(item.bill, it) }
                        )
                    }
                }

                // 已暂停列表
                val paused = uiState.pausedItems
                if (paused.isNotEmpty()) {
                    item(key = "section_paused") {
                        SectionHeaderRow(
                            title = "已暂停",
                            count = paused.size,
                            accentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(paused, key = { "paused_${it.bill.id}" }) { item ->
                        RecurringBillCard(
                            item = item,
                            onEdit = {
                                editingBill = item.bill
                                isCreatingNew = false
                            },
                            onConfirm = { viewModel.confirmBill(item.bill) },
                            onSkip = { viewModel.skipCycle(item.bill) },
                            onToggleEnabled = { viewModel.toggleEnabled(item.bill, it) }
                        )
                    }
                }

                if (uiState.filteredItems.isEmpty()) {
                    item(key = "filter_empty") {
                        AppleCard {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "当前筛选下暂无周期账单",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 底部快捷模板行，方便随时快速添加 AI / VPS 等订阅
                item(key = "quick_templates_footer") {
                    QuickTemplateStrip(onSelectTemplate = { openNewBill(it) })
                }
            }
        }
    }

    // 新增/编辑弹窗
    editingBill?.let { draft ->
        RecurringBillEditorDialog(
            initialBill = draft,
            isNew = isCreatingNew,
            ledgers = uiState.ledgers,
            categories = uiState.categories,
            onDismiss = { editingBill = null },
            onSave = { saved ->
                viewModel.saveBill(saved, isNew = isCreatingNew)
                editingBill = null
            },
            onDelete = if (!isCreatingNew) {
                {
                    billToDelete = draft
                    editingBill = null
                }
            } else null,
            onTriggerNow = if (!isCreatingNew) {
                {
                    viewModel.confirmBill(draft)
                    editingBill = null
                }
            } else null
        )
    }

    // 删除确认弹窗
    billToDelete?.let { target ->
        AlertDialog(
            shape = RoundedCornerShape(20.dp),
            onDismissRequest = { billToDelete = null },
            title = { Text("删除周期账单", fontWeight = FontWeight.Bold) },
            text = { Text("确定要删除「${target.title}」吗？已生成的历史流水不会受影响。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteBill(target)
                        billToDelete = null
                    }
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { billToDelete = null }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun RecurringSummaryHeroCard(uiState: RecurringUiState) {
    val summary = uiState.summary
    AppleCard {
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
                    text = "折合月均固定支出",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${summary.activeCount} 项生效中",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "¥",
                    fontSize = 20.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 4.dp, end = 3.dp)
                )
                AnimatedAmountDisplay(
                    amountCents = summary.monthlyNormalizedExpenseCents,
                    fontSize = 34.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    letterSpacing = (-0.5).sp
                )
                Text(
                    text = " / 月",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 5.dp, start = 2.dp)
                )
            }

            if (summary.duePendingCount > 0) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ClayCoral.copy(alpha = 0.10f))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = ClayCoral,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "有 ${summary.duePendingCount} 笔到期账单等待你确认入账",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = ClayCoral
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "未来 30 天预计支出",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "¥${Money.formatCents(summary.upcoming30DaysExpenseCents)}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Box(
                    modifier = Modifier
                        .width(0.5.dp)
                        .height(26.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "折合月均固定收入",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "¥${Money.formatCents(summary.monthlyNormalizedIncomeCents)}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TeaLeaf
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    count: Int,
    accentColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "($count)",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
        )
    }
}

@Composable
private fun RecurringBillCard(
    item: RecurringBillDisplayItem,
    onEdit: () -> Unit,
    onConfirm: () -> Unit,
    onSkip: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit
) {
    val bill = item.bill
    val badgeBg = when (item.countdown.urgency) {
        CountdownUrgency.OVERDUE_PENDING -> ClayCoral.copy(alpha = 0.14f)
        CountdownUrgency.DUE_TODAY -> HoneyAmber.copy(alpha = 0.18f)
        CountdownUrgency.SOON -> HoneyAmber.copy(alpha = 0.12f)
        CountdownUrgency.NORMAL -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
    }
    val badgeText = when (item.countdown.urgency) {
        CountdownUrgency.OVERDUE_PENDING -> ClayCoral
        CountdownUrgency.DUE_TODAY -> Color(0xFF9A6518)
        CountdownUrgency.SOON -> Color(0xFF9A6518)
        CountdownUrgency.NORMAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    AppleCard(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (bill.enabled) 1f else 0.62f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .appleClickable(pressedScale = 0.985f) { onEdit() }
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryAvatar(
                    categoryName = item.categoryName,
                    parentCategoryName = item.parentCategoryName,
                    fallbackEmoji = item.categoryIcon,
                    colorArgb = item.categoryColor,
                    size = 42.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = bill.title.ifBlank { item.categoryName },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = item.frequencyLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    val catDisplay = if (item.parentCategoryName != null) {
                        "${item.parentCategoryName} · ${item.categoryName}"
                    } else {
                        item.categoryName
                    }
                    Text(
                        text = "$catDisplay · ${item.ledgerName}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    val sign = if (bill.type == RecordType.INCOME) "+" else "-"
                    val amountColor = if (bill.type == RecordType.INCOME) TeaLeaf else MaterialTheme.colorScheme.onSurface
                    Text(
                        text = "${sign}¥${Money.formatCents(bill.amountCents)}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = amountColor
                    )
                    if (bill.frequency != RecurrenceFrequency.MONTHLY || bill.interval != 1) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "约 ¥${Money.formatCents(item.monthlyNormalizedCents)}/月",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (bill.enabled) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(badgeBg)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = item.countdown.text,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = badgeText
                            )
                        }
                    }
                    Text(
                        text = "下次 ${item.nextDueDateText}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (bill.autoRecord) Icons.Default.Autorenew else Icons.Default.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (bill.autoRecord) "自动" else "提醒",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(
                        checked = bill.enabled,
                        onCheckedChange = onToggleEnabled,
                        modifier = Modifier.height(24.dp)
                    )
                }
            }

            if (item.isPendingConfirm) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onConfirm,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("确认入账", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onSkip,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("跳过本期", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun RecurringEmptyGuideCard(
    onSelectTemplate: (QuickTemplate) -> Unit
) {
    AppleCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "把固定订阅交给周期管家",
                fontFamily = FontFamily.Serif,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "支持按日 / 周 / 月 / 年自动入账或到期提醒，\n一键换算 AI 会员、VPS 年付的月均固定成本。",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 19.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
            QuickTemplateStrip(onSelectTemplate = onSelectTemplate)
        }
    }
}

@Composable
private fun QuickTemplateStrip(
    onSelectTemplate: (QuickTemplate) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "常用订阅模板 · 点按快速创建",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QUICK_TEMPLATES.forEach { tpl ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                        .appleClickable(role = Role.Button, pressedScale = 0.96f) {
                            onSelectTemplate(tpl)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "+ ${tpl.label}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun RecurringBillEditorDialog(
    initialBill: RecurringBill,
    isNew: Boolean,
    ledgers: List<LedgerEntity>,
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onSave: (RecurringBill) -> Unit,
    onDelete: (() -> Unit)?,
    onTriggerNow: (() -> Unit)?
) {
    val context = LocalContext.current
    val dateFormatter = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd") }

    var type by remember(initialBill.id) { mutableIntStateOf(initialBill.type) }
    var title by remember(initialBill.id) { mutableStateOf(initialBill.title) }
    var amountText by remember(initialBill.id) {
        mutableStateOf(
            if (initialBill.amountCents > 0L) Money.formatCentsPlain(initialBill.amountCents) else ""
        )
    }
    var selectedLedgerId by remember(initialBill.id) {
        mutableLongStateOf(
            ledgers.find { it.id == initialBill.ledgerId }?.id ?: ledgers.firstOrNull()?.id ?: 0L
        )
    }

    val typeCategories = remember(categories, type) {
        categories.filter { it.type == type }
    }
    val primaryCategories = remember(typeCategories) {
        typeCategories.filter { it.parentId == null }.sortedBy { it.sortOrder }
    }

    val initialCat = typeCategories.find { it.id == initialBill.categoryId }
    var selectedPrimaryId by remember(initialBill.id, type) {
        mutableLongStateOf(
            initialCat?.parentId ?: initialCat?.id ?: primaryCategories.firstOrNull()?.id ?: 0L
        )
    }
    var selectedCategoryId by remember(initialBill.id, type) {
        val subs = typeCategories.filter { it.parentId == selectedPrimaryId }
        val resolved = initialCat?.id ?: subs.firstOrNull()?.id ?: selectedPrimaryId
        mutableLongStateOf(resolved)
    }

    var frequency by remember(initialBill.id) { mutableStateOf(initialBill.frequency) }
    var interval by remember(initialBill.id) { mutableIntStateOf(initialBill.interval.coerceAtLeast(1)) }
    var nextDueEpochDay by remember(initialBill.id) { mutableLongStateOf(initialBill.nextDueEpochDay) }
    var autoRecord by remember(initialBill.id) { mutableStateOf(initialBill.autoRecord) }
    var note by remember(initialBill.id) { mutableStateOf(initialBill.note) }

    val subCategories = remember(typeCategories, selectedPrimaryId) {
        typeCategories.filter { it.parentId == selectedPrimaryId }.sortedBy { it.sortOrder }
    }

    val parsedAmountCents = Money.parseToCents(amountText)
    val previewMonthlyCents = RecurringScheduleCalculator.monthlyNormalizedCents(
        parsedAmountCents,
        frequency,
        interval
    )
    val nextDueDate = LocalDate.ofEpochDay(nextDueEpochDay)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        AppleCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 标题栏
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isNew) "新增周期账单" else "编辑周期账单",
                        fontFamily = FontFamily.Serif,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (onDelete != null) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "删除",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // 收支类型切换
                val typeList = listOf(RecordType.EXPENSE to "支出", RecordType.INCOME to "收入")
                AppleSegmentedControl(
                    items = typeList.map { it.second },
                    selectedIndex = typeList.indexOfFirst { it.first == type }.coerceAtLeast(0),
                    onSelect = { idx ->
                        val newType = typeList[idx].first
                        if (newType != type) {
                            type = newType
                            val newTypeCats = categories.filter { it.type == newType }
                            val firstPrimary = newTypeCats.filter { it.parentId == null }.minByOrNull { it.sortOrder }
                            selectedPrimaryId = firstPrimary?.id ?: 0L
                            val firstSub = newTypeCats.filter { it.parentId == selectedPrimaryId }.minByOrNull { it.sortOrder }
                            selectedCategoryId = firstSub?.id ?: selectedPrimaryId
                        }
                    }
                )

                // 账单名称
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("账单名称（如 Claude Pro / RackNerd VPS）") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // 金额 + 折合月均实时预览
                Column {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { raw ->
                            if (raw.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                amountText = raw
                            }
                        },
                        label = { Text("每期金额（元）") },
                        prefix = { Text("¥ ", fontWeight = FontWeight.SemiBold) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (parsedAmountCents > 0L) {
                        Text(
                            text = "折合月均约 ¥${Money.formatCents(previewMonthlyCents)} / 月",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                        )
                    }
                }

                // 分类选择（一级 + 二级）
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "所属分类",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        primaryCategories.forEach { primary ->
                            val isSelected = primary.id == selectedPrimaryId
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                    )
                                    .border(
                                        width = if (isSelected) 1.dp else 0.5.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .appleClickable(pressedScale = 0.96f) {
                                        selectedPrimaryId = primary.id
                                        val firstSub = typeCategories
                                            .filter { it.parentId == primary.id }
                                            .minByOrNull { it.sortOrder }
                                        selectedCategoryId = firstSub?.id ?: primary.id
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CategoryInlineIcon(
                                    categoryName = primary.name,
                                    fallbackEmoji = primary.icon,
                                    size = 16.dp
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = primary.name,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (subCategories.isNotEmpty()) {
                        val parentName = primaryCategories.find { it.id == selectedPrimaryId }?.name
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            subCategories.forEach { sub ->
                                val isSelected = sub.id == selectedCategoryId
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                            else MaterialTheme.colorScheme.surface
                                        )
                                        .border(
                                            width = if (isSelected) 1.dp else 0.5.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .appleClickable(pressedScale = 0.96f) {
                                            selectedCategoryId = sub.id
                                        }
                                        .padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CategoryInlineIcon(
                                        categoryName = sub.name,
                                        parentCategoryName = parentName,
                                        fallbackEmoji = sub.icon,
                                        size = 15.dp
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = sub.name,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // 账本选择
                if (ledgers.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "入账账本",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ledgers.forEach { ledger ->
                                val isSelected = ledger.id == selectedLedgerId
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                        )
                                        .appleClickable(pressedScale = 0.96f) {
                                            selectedLedgerId = ledger.id
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LedgerInlineIcon(
                                        ledgerName = ledger.name,
                                        fallbackEmoji = ledger.icon,
                                        size = 16.dp
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = ledger.name,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // 周期频率与步长
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "重复周期",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RecurrenceFrequency.entries.forEach { freq ->
                            val isSelected = freq == frequency
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                    )
                                    .appleClickable(pressedScale = 0.95f) { frequency = freq }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = freq.displayLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "间隔频次（${frequency.describe(interval)}）",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .appleClickable(pressedScale = 0.92f) {
                                        if (interval > 1) interval--
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "减少", modifier = Modifier.size(15.dp))
                            }
                            Text(
                                text = "$interval",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .appleClickable(pressedScale = 0.92f) {
                                        if (interval < 24) interval++
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "增加", modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }

                // 下次到期日期
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .appleClickable(pressedScale = 0.98f) {
                            DatePickerDialog(
                                context,
                                { _, year, month, dayOfMonth ->
                                    nextDueEpochDay = LocalDate.of(year, month + 1, dayOfMonth).toEpochDay()
                                },
                                nextDueDate.year,
                                nextDueDate.monthValue - 1,
                                nextDueDate.dayOfMonth
                            ).show()
                        }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.CalendarToday,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "下次续费 / 入账日期",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = nextDueDate.format(dateFormatter),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                // 到期自动入账开关
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "到期自动入账",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (autoRecord) "到期打开应用时自动写入账本" else "到期后标记为待确认，手动一键入账",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(checked = autoRecord, onCheckedChange = { autoRecord = it })
                }

                // 备注
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（选填，如账号/节点说明）") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // 编辑态提供提前入账快捷按钮
                if (onTriggerNow != null) {
                    OutlinedButton(
                        onClick = onTriggerNow,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("立即记一笔并推进下个周期", fontSize = 13.sp)
                    }
                }

                // 底部取消 / 保存
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        shape = RoundedCornerShape(12.dp),
                        onClick = {
                            if (parsedAmountCents <= 0L) {
                                Toast.makeText(context, "请输入大于 0 的金额", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            if (selectedCategoryId == 0L) {
                                Toast.makeText(context, "请选择分类", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            if (selectedLedgerId == 0L) {
                                Toast.makeText(context, "请选择账本", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val fallbackName = typeCategories.find { it.id == selectedCategoryId }?.name ?: "周期账单"
                            val finalTitle = title.trim().ifEmpty { fallbackName }
                            val saved = initialBill.copy(
                                title = finalTitle,
                                type = type,
                                amountCents = parsedAmountCents,
                                ledgerId = selectedLedgerId,
                                categoryId = selectedCategoryId,
                                frequency = frequency,
                                interval = interval.coerceAtLeast(1),
                                nextDueEpochDay = nextDueEpochDay,
                                anchorDayOfMonth = LocalDate.ofEpochDay(nextDueEpochDay).dayOfMonth,
                                autoRecord = autoRecord,
                                note = note.trim()
                            )
                            onSave(saved)
                        }
                    ) {
                        Text("保存", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
