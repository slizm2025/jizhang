package com.example.jizhang.ui.recurring

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.R
import com.example.jizhang.data.db.entity.AccountEntity
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.recurring.CountdownUrgency
import com.example.jizhang.data.recurring.RecurrenceFrequency
import com.example.jizhang.data.recurring.RecurringBill
import com.example.jizhang.data.recurring.RecurringScheduleCalculator
import com.example.jizhang.ui.common.AccountInlineIcon
import com.example.jizhang.ui.common.AnimatedAmountDisplay
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleSegmentedControl
import com.example.jizhang.ui.common.CategoryAvatar
import com.example.jizhang.ui.common.CategoryInlineIcon
import com.example.jizhang.ui.common.LedgerInlineIcon
import com.example.jizhang.ui.common.TeaDatePickerDialog
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.theme.ClayCoral
import com.example.jizhang.ui.theme.LocalTeaColors
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

private data class QuickTemplate(
    val label: String,
    val subLabel: String,
    val title: String,
    val type: Int,
    val defaultAmountYuan: String,
    val frequency: RecurrenceFrequency,
    val categoryKeywords: List<String>,
    val autoRecord: Boolean,
    @DrawableRes val iconRes: Int,
    val tintColor: Color
)

private val QUICK_TEMPLATES = listOf(
    QuickTemplate(
        label = "AI 会员",
        subLabel = "每月",
        title = "Claude / Gemini",
        type = RecordType.EXPENSE,
        defaultAmountYuan = "145",
        frequency = RecurrenceFrequency.MONTHLY,
        categoryKeywords = listOf("Claude", "Gemini", "GPT", "AI"),
        autoRecord = false,
        iconRes = R.drawable.ic_art_ai,
        tintColor = Color(0xFFEAF3EE)
    ),
    QuickTemplate(
        label = "云主机",
        subLabel = "每年",
        title = "云主机年付",
        type = RecordType.EXPENSE,
        defaultAmountYuan = "120",
        frequency = RecurrenceFrequency.YEARLY,
        categoryKeywords = listOf("云主机", "VPS", "域名", "NAT"),
        autoRecord = false,
        iconRes = R.drawable.ic_art_vps,
        tintColor = Color(0xFFEDF4F7)
    ),
    QuickTemplate(
        label = "房租水电",
        subLabel = "每月",
        title = "月度房租",
        type = RecordType.EXPENSE,
        defaultAmountYuan = "1500",
        frequency = RecurrenceFrequency.MONTHLY,
        categoryKeywords = listOf("房租", "居住", "住房"),
        autoRecord = false,
        iconRes = R.drawable.ic_art_housing,
        tintColor = Color(0xFFFAF3E6)
    ),
    QuickTemplate(
        label = "生活费",
        subLabel = "每月入账",
        title = "月度生活费",
        type = RecordType.INCOME,
        defaultAmountYuan = "2000",
        frequency = RecurrenceFrequency.MONTHLY,
        categoryKeywords = listOf("生活费", "工资", "薪资"),
        autoRecord = true,
        iconRes = R.drawable.ic_sub_allowance,
        tintColor = Color(0xFFEBF6EE)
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
    val tea = LocalTeaColors.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDate()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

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
                        "周期与订阅",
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
                    Text("新增", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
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
            item(key = "summary_hero") {
                RecurringSummaryHeroCard(uiState = uiState)
            }

            // 2. 筛选切换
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

            // 3. 空状态主插画 + 2x2 图文快捷瓷片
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
                            title = "待确认",
                            count = pending.size,
                            accentColor = tea.expense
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
                            onResume = { viewModel.toggleEnabled(item.bill, true) }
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
                            accentColor = tea.income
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
                            onResume = { viewModel.toggleEnabled(item.bill, true) }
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
                            onResume = { viewModel.toggleEnabled(item.bill, true) }
                        )
                    }
                }

                if (uiState.filteredItems.isEmpty()) {
                    item(key = "filter_empty") {
                        AppleCard {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "暂无匹配项目",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 底部紧凑快捷添加行
                item(key = "quick_templates_footer") {
                    QuickTemplateHorizontalRow(onSelectTemplate = { openNewBill(it) })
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
            accountModeEnabled = uiState.accountModeEnabled,
            accounts = uiState.accounts,
            defaultAccountId = uiState.defaultAccountId,
            onDismiss = { editingBill = null },
            onSave = { saved ->
                viewModel.saveBill(saved, isNew = isCreatingNew, originalDue = draft.nextDueEpochDay)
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
            } else null,
            onTogglePause = if (!isCreatingNew) {
                {
                    viewModel.toggleEnabled(draft, !draft.enabled)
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
            title = { Text("删除「${target.title}」？", fontWeight = FontWeight.Bold) },
            text = { Text("历史流水不受影响。") },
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
    val tea = LocalTeaColors.current
    AppleCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            // 顶部：专属 3D 图标 + 标题 + 生效数/待确认微标
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_setting_recurring),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        contentScale = ContentScale.Fit
                    )
                    Text(
                        text = "折合月均支出",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (summary.duePendingCount > 0) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(tea.expense.copy(alpha = 0.13f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_recurring_remind),
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${summary.duePendingCount} 待确认",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tea.expense
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${summary.activeCount} 项",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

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
                color = MaterialTheme.colorScheme.onSurface
            )
            }

            val monthTotal = summary.monthCompletedExpenseCents + summary.monthRemainingExpenseCents
            if (monthTotal > 0L) {
                val paidRatio = (summary.monthCompletedExpenseCents.toFloat() / monthTotal).coerceIn(0f, 1f)
                Spacer(Modifier.height(12.dp))
                Canvas(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(4.dp))) {
                    val paidWidth = size.width * paidRatio
                    drawRect(tea.income, size = Size(paidWidth, size.height))
                    if (paidWidth < size.width) {
                        clipRect(left = paidWidth) {
                            drawRect(tea.budgetWarning.copy(alpha = .18f))
                            var x = paidWidth
                            while (x < size.width + size.height) {
                                drawLine(tea.budgetWarning.copy(alpha = .62f),
                                    Offset(x, 0f), Offset(x - size.height, size.height), 1.5.dp.toPx())
                                x += 6.dp.toPx()
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("本月已扣 ¥${Money.formatCents(summary.monthCompletedExpenseCents)}",
                        modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                        color = tea.income)
                    Text("待扣 ¥${Money.formatCents(summary.monthRemainingExpenseCents)}",
                        modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        text = "未来 30 天待支",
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
                        text = "月均固定收入",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "¥${Money.formatCents(summary.monthlyNormalizedIncomeCents)}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tea.income
                    )
                }
            }
            val next = remember(uiState.items) {
                uiState.items.asSequence()
                    .filter { it.bill.enabled && !it.isPendingConfirm && it.setupNeeded == null && it.bill.type == RecordType.EXPENSE }
                    .minByOrNull { it.bill.nextDueEpochDay }
            }
            if (next != null) {
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("下期 ${next.shortDueDateText}", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary)
                    Text(next.bill.title.ifBlank { next.categoryName }, modifier = Modifier.weight(1f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    Text("¥${Money.formatCents(next.bill.amountCents)}", style = MaterialTheme.typography.titleSmall)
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
            text = "$count",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        )
    }
}

@Composable
private fun RecurringBillCard(
    item: RecurringBillDisplayItem,
    onEdit: () -> Unit,
    onConfirm: () -> Unit,
    onSkip: () -> Unit,
    onResume: () -> Unit
) {
    val bill = item.bill
    val tea = LocalTeaColors.current
    val badgeBg = when (item.countdown.urgency) {
        CountdownUrgency.OVERDUE_PENDING -> tea.expense.copy(alpha = 0.14f)
        CountdownUrgency.DUE_TODAY -> tea.budgetWarning.copy(alpha = 0.20f)
        CountdownUrgency.SOON -> tea.budgetWarning.copy(alpha = 0.14f)
        CountdownUrgency.NORMAL -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
    }
    val badgeText = when (item.countdown.urgency) {
        CountdownUrgency.OVERDUE_PENDING -> tea.expense
        CountdownUrgency.DUE_TODAY,
        CountdownUrgency.SOON -> if (tea.isDark) tea.budgetWarning else Color(0xFF895A15)
        CountdownUrgency.NORMAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val progressColor = when (item.countdown.urgency) {
        CountdownUrgency.OVERDUE_PENDING -> tea.expense
        CountdownUrgency.DUE_TODAY -> tea.budgetWarning
        CountdownUrgency.SOON -> tea.budgetWarning
        CountdownUrgency.NORMAL -> tea.income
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
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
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
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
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
                            // 以图表意：自动入账绿环 / 到期提醒暖铃（省略文字）
                            Image(
                                painter = painterResource(
                                    id = if (bill.autoRecord) R.drawable.ic_recurring_auto else R.drawable.ic_recurring_remind
                                ),
                                contentDescription = if (bill.autoRecord) "自动入账" else "到期提醒",
                                modifier = Modifier.size(17.dp),
                                contentScale = ContentScale.Fit
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                                    .padding(horizontal = 6.dp, vertical = 1.5.dp)
                            ) {
                                Text(
                                    text = item.frequencyLabel,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (bill.enabled) {
                                Text(
                                    text = item.shortDueDateText,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(badgeBg)
                                        .padding(horizontal = 6.dp, vertical = 1.5.dp)
                                ) {
                                    Text(
                                        text = item.countdown.text,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = badgeText
                                    )
                                }
                            } else if (item.recordedSummaryText != null) {
                                Text(
                                    text = item.recordedSummaryText,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column(horizontalAlignment = Alignment.End) {
                        val sign = if (bill.type == RecordType.INCOME) "+" else "-"
                        val amountColor = if (bill.type == RecordType.INCOME) tea.income else MaterialTheme.colorScheme.onSurface
                        Text(
                            text = "${sign}¥${Money.formatCents(bill.amountCents)}",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = amountColor
                        )
                        if (!bill.enabled) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .appleClickable(role = Role.Button, pressedScale = 0.94f) { onResume() }
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = "恢复",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "恢复",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else if (bill.frequency != RecurrenceFrequency.MONTHLY || bill.interval != 1) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "¥${Money.formatCents(item.monthlyNormalizedCents)}/月",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (item.recordedSummaryText != null) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${bill.recordedCount} 期",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 待确认卡片精简操作条
                if (item.isPendingConfirm) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = if (item.setupNeeded != null) onEdit else onConfirm,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(vertical = 7.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(if (item.setupNeeded != null) "去设置" else "入账", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onSkip,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("跳过", fontSize = 13.sp)
                        }
                    }
                }
            }

            // Moze / Bobby 风格底部 2.5dp 周期倒计时进度细条
            if (bill.enabled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(item.cycleProgress)
                            .height(2.5.dp)
                            .background(progressColor.copy(alpha = 0.78f))
                    )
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
                .padding(horizontal = 18.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 3D 泥塑主视觉插画
            Box(
                modifier = Modifier
                    .size(144.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.illus_recurring_empty),
                    contentDescription = "周期与订阅",
                    modifier = Modifier.size(132.dp),
                    contentScale = ContentScale.Fit
                )
            }
            Spacer(modifier = Modifier.height(16.dp))

            // 2x2 图文快捷瓷片（直接复用现有 3D 泥塑图标）
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                QUICK_TEMPLATES.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { tpl ->
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    .border(
                                        0.75.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .appleClickable(role = Role.Button, pressedScale = 0.96f) {
                                        onSelectTemplate(tpl)
                                    }
                                    .padding(horizontal = 11.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(tpl.tintColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        painter = painterResource(id = tpl.iconRes),
                                        contentDescription = tpl.label,
                                        modifier = Modifier.size(26.dp),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                                Spacer(modifier = Modifier.width(9.dp))
                                Column {
                                    Text(
                                        text = tpl.label,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = tpl.subLabel,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickTemplateHorizontalRow(
    onSelectTemplate: (QuickTemplate) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        QUICK_TEMPLATES.forEach { tpl ->
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                    .appleClickable(role = Role.Button, pressedScale = 0.96f) {
                        onSelectTemplate(tpl)
                    }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Image(
                    painter = painterResource(id = tpl.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    contentScale = ContentScale.Fit
                )
                Text(
                    text = tpl.label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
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
    accountModeEnabled: Boolean,
    accounts: List<AccountEntity>,
    defaultAccountId: Long?,
    onDismiss: () -> Unit,
    onSave: (RecurringBill) -> Unit,
    onDelete: (() -> Unit)?,
    onTriggerNow: (() -> Unit)?,
    onTogglePause: (() -> Unit)?
) {
    val context = LocalContext.current
    val dateFormatter = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd") }

    val initialAmountText = remember(initialBill.id) {
        if (initialBill.amountCents > 0L) Money.formatCentsPlain(initialBill.amountCents) else ""
    }
    var type by remember(initialBill.id) { mutableIntStateOf(initialBill.type) }
    var title by remember(initialBill.id) { mutableStateOf(initialBill.title) }
    var amountText by remember(initialBill.id) {
        mutableStateOf(initialAmountText)
    }
    val initialLedgerId = remember(initialBill.id, isNew, ledgers) {
        val matched = ledgers.find { it.id == initialBill.ledgerId }?.id
        when {
            matched != null -> matched
            isNew -> ledgers.firstOrNull()?.id ?: 0L
            else -> 0L
        }
    }
    var selectedLedgerId by remember(initialBill.id) {
        mutableLongStateOf(initialLedgerId)
    }
    var selectedAccountId by remember(initialBill.id, isNew, defaultAccountId) {
        mutableStateOf(
            if (isNew) {
                initialBill.accountId ?: defaultAccountId
            } else {
                initialBill.accountId
            }
        )
    }

    val typeCategories = remember(categories, type) {
        categories.filter { it.type == type }
    }
    val primaryCategories = remember(typeCategories) {
        typeCategories.filter { it.parentId == null }.sortedBy { it.sortOrder }
    }

    val initialCat = typeCategories.find { it.id == initialBill.categoryId }
    val needsCategoryReplacement = !isNew && initialCat == null && type == initialBill.type
    val initialCategoryId = remember(initialBill.id, isNew, categories) {
        val origTypeCats = categories.filter { it.type == initialBill.type }
        val origCat = origTypeCats.find { it.id == initialBill.categoryId }
        if (!isNew && origCat == null) 0L else origCat?.id ?: initialBill.categoryId
    }
    var selectedPrimaryId by remember(initialBill.id, type) {
        mutableLongStateOf(
            if (needsCategoryReplacement) 0L
            else initialCat?.parentId ?: initialCat?.id ?: primaryCategories.firstOrNull()?.id ?: 0L
        )
    }
    var selectedCategoryId by remember(initialBill.id, type) {
        val subs = typeCategories.filter { it.parentId == selectedPrimaryId }
        val resolved = if (needsCategoryReplacement) 0L else initialCat?.id ?: subs.firstOrNull()?.id ?: selectedPrimaryId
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
    val hasUnsavedChanges = !isNew && (
        type != initialBill.type ||
            title.trim() != initialBill.title.trim() ||
            amountText.trim() != initialAmountText ||
            parsedAmountCents != initialBill.amountCents ||
            selectedLedgerId != initialLedgerId ||
            selectedCategoryId != initialCategoryId ||
            frequency != initialBill.frequency ||
            interval.coerceAtLeast(1) != initialBill.interval.coerceAtLeast(1) ||
            nextDueEpochDay != initialBill.nextDueEpochDay ||
            autoRecord != initialBill.autoRecord ||
            note.trim() != initialBill.note.trim() ||
            (accountModeEnabled && selectedAccountId != initialBill.accountId)
        )
    var pendingUnsavedAction by remember { mutableStateOf<String?>(null) }

    if (pendingUnsavedAction != null) {
        val isTrigger = pendingUnsavedAction == "trigger"
        val toggleLabel = if (initialBill.enabled) "暂停" else "恢复"
        AlertDialog(
            shape = RoundedCornerShape(20.dp),
            onDismissRequest = { pendingUnsavedAction = null },
            title = { Text("有未保存的修改", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (isTrigger) {
                        "直接立即入账将使用保存前的旧配置（¥${Money.formatCents(initialBill.amountCents)}）并丢弃本次修改，建议先点击「保存」后再入账。"
                    } else {
                        "直接${toggleLabel}将丢弃当前未保存的修改，建议先点击「保存」。是否仍要丢弃修改并${toggleLabel}？"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val action = pendingUnsavedAction
                        pendingUnsavedAction = null
                        if (action == "trigger") onTriggerNow?.invoke() else onTogglePause?.invoke()
                    }
                ) {
                    Text(
                        if (isTrigger) "按旧配置入账" else "丢弃并$toggleLabel",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingUnsavedAction = null }) {
                    Text("返回保存", fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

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
                        text = if (isNew) "新增周期" else "编辑周期",
                        fontFamily = FontFamily.Serif,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onTogglePause != null) {
                            IconButton(
                                onClick = {
                                    if (hasUnsavedChanges) pendingUnsavedAction = "togglePause"
                                    else onTogglePause()
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (initialBill.enabled) Icons.Default.PauseCircleOutline else Icons.Default.PlayArrow,
                                    contentDescription = if (initialBill.enabled) "暂停" else "恢复",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (onDelete != null) {
                            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "删除",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // 已有历史入账时展示累计徽章
                if (!isNew && initialBill.recordedCount > 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "已记 ${initialBill.recordedCount} 期",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "¥${Money.formatCents(initialBill.recordedTotalCents)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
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

                // 名称
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("名称") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // 金额 + 月均预览
                Column {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { raw ->
                            if (raw.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                amountText = raw
                            }
                        },
                        label = { Text("每期金额") },
                        prefix = { Text("¥ ", fontWeight = FontWeight.SemiBold) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (parsedAmountCents > 0L && (frequency != RecurrenceFrequency.MONTHLY || interval != 1)) {
                        Text(
                            text = "折合 ¥${Money.formatCents(previewMonthlyCents)} / 月",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                        )
                    }
                }

                // 分类选择
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (selectedCategoryId == 0L && typeCategories.isNotEmpty()) {
                        Text(
                            text = "原分类已隐藏，请重选分类",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = ClayCoral
                        )
                    }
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

                // 账本选择（多账本或原账本已归档需重选时展示）
                if (ledgers.size > 1 || (selectedLedgerId == 0L && ledgers.isNotEmpty())) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (selectedLedgerId == 0L) {
                            Text(
                                text = "原账本已归档，请重选账本",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = ClayCoral
                            )
                        }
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

                // 账户选择（仅开启账户模式时显示）
                if (accountModeEnabled && accounts.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (type == RecordType.INCOME) "入账账户" else "扣款账户",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            accounts.forEach { acct ->
                                val isSelected = acct.id == selectedAccountId
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                        )
                                        .appleClickable(pressedScale = 0.96f) {
                                            selectedAccountId = acct.id
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AccountInlineIcon(icon = acct.icon, name = acct.name, size = 16.dp)
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = acct.name,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // 周期频率与间隔
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            text = frequency.describe(interval),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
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

                // 下次到期日期（统一使用品牌 TeaDatePickerDialog）
                var showNextDuePicker by remember { mutableStateOf(false) }
                if (showNextDuePicker) {
                    TeaDatePickerDialog(
                        initialDate = nextDueDate,
                        title = "选择下次日期",
                        onDismiss = { showNextDuePicker = false },
                        onConfirm = { picked ->
                            nextDueEpochDay = picked.toEpochDay()
                            showNextDuePicker = false
                        }
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .appleClickable(pressedScale = 0.98f) {
                            showNextDuePicker = true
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
                            text = "下次日期",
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

                // 以图表意：双态图文胶囊替代长解释开关
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModeOptionPill(
                        iconRes = R.drawable.ic_recurring_auto,
                        label = "自动入账",
                        selected = autoRecord,
                        modifier = Modifier.weight(1f),
                        onClick = { autoRecord = true }
                    )
                    ModeOptionPill(
                        iconRes = R.drawable.ic_recurring_remind,
                        label = "到期提醒",
                        selected = !autoRecord,
                        modifier = Modifier.weight(1f),
                        onClick = { autoRecord = false }
                    )
                }

                // 备注
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // 编辑态：立即记一笔
                if (onTriggerNow != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (hasUnsavedChanges) pendingUnsavedAction = "trigger"
                                else onTriggerNow()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (hasUnsavedChanges) "立即入账（按原配置）" else "立即入账", fontSize = 13.sp)
                        }
                        if (hasUnsavedChanges) {
                            Text(
                                text = "当前有未保存修改，如需按新内容入账请先点击「保存」",
                                fontSize = 11.sp,
                                color = ClayCoral,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }
                }

                // 底部按钮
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
                            if (accountModeEnabled && (selectedAccountId == null || accounts.none { it.id == selectedAccountId })) {
                                Toast.makeText(context, "请选择可用账户", Toast.LENGTH_SHORT).show()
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
                                note = note.trim(),
                                accountId = if (accountModeEnabled) selectedAccountId else initialBill.accountId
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

@Composable
private fun ModeOptionPill(
    @DrawableRes iconRes: Int,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            )
            .border(
                width = if (selected) 1.2.dp else 0.75.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(12.dp)
            )
            .appleClickable(role = Role.RadioButton, pressedScale = 0.96f) { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            contentScale = ContentScale.Fit
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}
