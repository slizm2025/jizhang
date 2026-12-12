package com.example.jizhang.ui.stats

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.KeyboardType
import java.time.YearMonth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.R
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.ui.common.AccountAvatar
import com.example.jizhang.ui.common.AccountInlineIcon
import com.example.jizhang.ui.common.formatShare
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleDropdownMenu
import com.example.jizhang.ui.common.AppleDropdownMenuItem
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.AppleSegmentedControl
import com.example.jizhang.ui.common.CategoryAvatar
import com.example.jizhang.ui.common.CategoryInlineIcon
import com.example.jizhang.ui.common.EmptyLedgerIllustration
import com.example.jizhang.ui.common.LedgerInlineIcon
import com.example.jizhang.ui.common.LocalReducedMotion
import com.example.jizhang.ui.common.MoneyText
import com.example.jizhang.ui.common.TeaDatePickerDialog
import com.example.jizhang.ui.common.TopBarScrollDivider
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.theme.LocalTeaColors
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money
import java.util.Locale

private const val PREVIEW_ROWS = 3

@Composable
private fun DetailHeading(title: String, count: Int, expanded: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (count > PREVIEW_ROWS) {
            TextButton(onClick = onToggle) {
                Text(if (expanded) "收起" else "展开全部 ($count)", style = MaterialTheme.typography.labelMedium)
                Icon(if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun PeriodSummary(state: StatsUiState) {
    val expense = state.selectedType == RecordType.EXPENSE
    val comparison = state.comparison
    val singleDay = state.granularity == TimeGranularity.DAY
    val days = periodDays(state.dateRangeFrom, state.dateRangeTo, DateRange.zoneId)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val numeric = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum")
    Spacer(Modifier.height(16.dp))
    AppleListDivider(startIndent = 0.dp)
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(if (singleDay) "记录笔数" else if (expense) "日均支出" else "日均收入",
                style = MaterialTheme.typography.labelMedium, color = muted)
            Text(if (singleDay) "${state.categoryRanks.sumOf { it.cnt }} 笔" else "¥${Money.formatCents(state.totalAmountCents / days)}", style = numeric)
        }
        if (expense) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(comparison.previousPeriodLabel.removePrefix("较") + "支出", style = MaterialTheme.typography.labelMedium, color = muted)
                Text("¥${Money.formatCents(comparison.previousPeriodExpense)}", style = numeric)
            }
            val growth = comparison.growthPercent
            if (growth != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Text("环比", style = MaterialTheme.typography.labelMedium, color = muted)
                    Text(if (growth == 0.0) "持平" else String.format(Locale.getDefault(), "%+.1f%%", growth),
                        style = numeric, color = when {
                            growth > 0 -> LocalTeaColors.current.expense
                            growth < 0 -> LocalTeaColors.current.income
                            else -> muted
                        })
                }
            }
        } else {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text("收入分类", style = MaterialTheme.typography.labelMedium, color = muted)
                Text("${state.categoryRanks.size} 类", style = numeric)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToSearch: (Long, Int, Long, Long, Long?, Long?) -> Unit,
    onNavigateToKeywordSearch: (String, Int, Long, Long, Long?, Long?) -> Unit = { _, _, _, _, _, _ -> },
    onNavigateToAccountSearch: (Long, Int, Long, Long, Long?) -> Unit = { _, _, _, _, _ -> },
    viewModel: StatsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshDate() }
    val includeZeroExpenseMonths by viewModel.includeZeroExpenseMonths.collectAsState()
    val selectedGranularity by viewModel.selectedGranularity.collectAsState()
    val selectedType by viewModel.selectedType.collectAsState()
    val listState = rememberLazyListState()
    val teaColors = LocalTeaColors.current
    val incomeColor = teaColors.income
    val expenseColor = teaColors.expense
    var showLedgerDropdown by remember { mutableStateOf(false) }
    var showAccountDropdown by remember { mutableStateOf(false) }
    var showMonthDropdown by remember { mutableStateOf(false) }
    var showYearDropdown by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var periodPicker by remember { mutableStateOf<TimeGranularity?>(null) }
    var hideEmptyMonthsInYear by remember { mutableStateOf(false) }
    var selectedYearMonthIndex by remember { mutableStateOf<Int?>(null) }
    var selectedHighlightCatId by rememberSaveable(
        uiState.dateRangeFrom, uiState.dateRangeTo, uiState.granularity,
        uiState.selectedType, uiState.currentLedgerId, uiState.currentAccountId
    ) { mutableStateOf<Long?>(null) }
    val isReducedMotion = LocalReducedMotion.current

    var categoriesExpanded by rememberSaveable(uiState.selectedType, uiState.currentLedgerId, uiState.currentAccountId) { mutableStateOf(false) }
    var expensesExpanded by rememberSaveable(uiState.currentLedgerId, uiState.currentAccountId) { mutableStateOf(false) }
    val animationProgress = remember { Animatable(0f) }
    LaunchedEffect(uiState.displayDateText, uiState.granularity, uiState.selectedType, uiState.currentLedgerId, isReducedMotion) {
        selectedYearMonthIndex = null
        if (isReducedMotion) {
            animationProgress.snapTo(1f)
        } else {
            animationProgress.snapTo(0f)
            animationProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(300)
            )
        }
    }

    if (showDatePicker) {
        TeaDatePickerDialog(
            initialDate = uiState.selectedDate,
            title = "选择日期",
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                viewModel.selectDate(picked)
                showDatePicker = false
            }
        )
    }

    periodPicker?.let { granularity ->
        val monthly = granularity == TimeGranularity.MONTH
        var year by remember { mutableStateOf(uiState.selectedYear.toString()) }
        var month by remember { mutableStateOf(uiState.selectedYearMonth.monthValue.toString()) }
        val y = year.toIntOrNull()
        val m = month.toIntOrNull()
        AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { periodPicker = null },
            title = {
                Text(
                    text = if (monthly) "选择年月" else "选择年份",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = year,
                        onValueChange = { year = it.filter(Char::isDigit).take(4) },
                        label = { Text("年份") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (monthly) {
                        OutlinedTextField(
                            value = month,
                            onValueChange = { month = it.filter(Char::isDigit).take(2) },
                            label = { Text("月份") },
                            placeholder = { Text("1–12") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = y != null && y in 1..9999 && (!monthly || m != null && m in 1..12),
                    shape = RoundedCornerShape(10.dp),
                    onClick = {
                        if (monthly) viewModel.selectYearMonth(YearMonth.of(requireNotNull(y), requireNotNull(m)))
                        else viewModel.selectYear(requireNotNull(y))
                        periodPicker = null
                    }
                ) {
                    Text("确定", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { periodPicker = null }) { Text("取消") }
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
                            "财务透视",
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    actions = {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .appleClickable(role = Role.DropdownList, pressedScale = 0.94f) { showLedgerDropdown = true }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val currentLedger = uiState.ledgers.find { it.id == uiState.currentLedgerId }
                            if (uiState.currentLedgerId != null) {
                                LedgerInlineIcon(
                                    ledgerName = currentLedger?.name,
                                    fallbackEmoji = currentLedger?.icon ?: "📖",
                                    size = 16.dp
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = if (uiState.currentLedgerId == null) "全部账本" else currentLedger?.name ?: "账本",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = "切换账本",
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )

                            AppleDropdownMenu(
                                expanded = showLedgerDropdown,
                                onDismissRequest = { showLedgerDropdown = false }
                            ) {
                                AppleDropdownMenuItem(
                                    text = "全部账本",
                                    icon = "📚",
                                    isSelected = uiState.currentLedgerId == null,
                                    onClick = {
                                        viewModel.selectLedger(null)
                                        showLedgerDropdown = false
                                    }
                                )
                                uiState.ledgers.forEach { ledger ->
                                    AppleDropdownMenuItem(
                                        text = ledger.name,
                                        leadingContent = {
                                            LedgerInlineIcon(
                                                ledgerName = ledger.name,
                                                fallbackEmoji = ledger.icon,
                                                size = 18.dp
                                            )
                                        },
                                        isSelected = uiState.currentLedgerId == ledger.id,
                                        onClick = {
                                            viewModel.selectLedger(ledger.id)
                                            showLedgerDropdown = false
                                        }
                                    )
                                }
                            }
                        }
                        if (uiState.accountModeEnabled && uiState.accounts.isNotEmpty()) {
                            val currentAcct = uiState.accounts.find { it.id == uiState.currentAccountId }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .appleClickable(role = Role.DropdownList, pressedScale = 0.94f) { showAccountDropdown = true }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (currentAcct != null) {
                                    AccountInlineIcon(icon = currentAcct.icon, name = currentAcct.name, size = 15.dp)
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = currentAcct?.name ?: "全账户",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = "切换账户",
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                AppleDropdownMenu(
                                    expanded = showAccountDropdown,
                                    onDismissRequest = { showAccountDropdown = false }
                                ) {
                                    AppleDropdownMenuItem(
                                        text = "全部账户",
                                        isSelected = uiState.currentAccountId == null,
                                        onClick = {
                                            viewModel.selectAccount(null)
                                            showAccountDropdown = false
                                        }
                                    )
                                    uiState.accounts.forEach { acct ->
                                        AppleDropdownMenuItem(
                                            text = acct.name,
                                            leadingContent = {
                                                AccountInlineIcon(icon = acct.icon, name = acct.name, size = 18.dp)
                                            },
                                            isSelected = uiState.currentAccountId == acct.id,
                                            onClick = {
                                                viewModel.selectAccount(acct.id)
                                                showAccountDropdown = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                )
                TopBarScrollDivider(visible = listState.canScrollBackward)
            }
        }
    ) { paddingValues ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. 时间颗粒度 (日/周/月/年) & 支出/收入 双分段控制器
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val granItems = listOf("日", "周", "月", "年")
                    val granIndex = when (selectedGranularity) {
                        TimeGranularity.DAY -> 0
                        TimeGranularity.WEEK -> 1
                        TimeGranularity.MONTH -> 2
                        TimeGranularity.YEAR -> 3
                    }
                    AppleSegmentedControl(
                        items = granItems,
                        selectedIndex = granIndex,
                        onSelect = { idx ->
                            val g = when (idx) {
                                0 -> TimeGranularity.DAY
                                1 -> TimeGranularity.WEEK
                                2 -> TimeGranularity.MONTH
                                else -> TimeGranularity.YEAR
                            }
                            viewModel.selectGranularity(g)
                        },
                        modifier = Modifier.weight(1.45f)
                    )

                    AppleSegmentedControl(
                        items = listOf("支出", "收入"),
                        selectedIndex = if (selectedType == RecordType.EXPENSE) 0 else 1,
                        onSelect = { idx ->
                            viewModel.selectType(if (idx == 0) RecordType.EXPENSE else RecordType.INCOME)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 1.1 动态时间导航器 (前一期 / 日期展示 / 后一期)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { viewModel.navigatePrevious() },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .size(44.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "前一期",
                            modifier = Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .appleClickable(role = Role.Button, pressedScale = 0.94f) {
                                when (uiState.granularity) {
                                    TimeGranularity.MONTH -> showMonthDropdown = true
                                    TimeGranularity.YEAR -> showYearDropdown = true
                                    else -> showDatePicker = true
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.CalendarToday,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = uiState.displayDateText,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (uiState.granularity == TimeGranularity.MONTH || uiState.granularity == TimeGranularity.YEAR) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (uiState.granularity == TimeGranularity.MONTH) {
                            AppleDropdownMenu(
                                expanded = showMonthDropdown,
                                onDismissRequest = { showMonthDropdown = false }
                            ) {
                                DateRange.getRecentMonths(18).forEach { ym ->
                                    AppleDropdownMenuItem(
                                        text = DateRange.formatYearMonthDisplay(ym),
                                        isSelected = uiState.selectedYearMonth == ym,
                                        onClick = {
                                            viewModel.selectYearMonth(ym)
                                            showMonthDropdown = false
                                        }
                                    )
                                }
                                AppleDropdownMenuItem("其他年月…", onClick = {
                                    showMonthDropdown = false
                                    periodPicker = TimeGranularity.MONTH
                                })
                            }
                        }

                        if (uiState.granularity == TimeGranularity.YEAR) {
                            AppleDropdownMenu(
                                expanded = showYearDropdown,
                                onDismissRequest = { showYearDropdown = false }
                            ) {
                                DateRange.getRecentYears(8).forEach { y ->
                                    AppleDropdownMenuItem(
                                        text = DateRange.formatYearDisplay(y),
                                        isSelected = uiState.selectedYear == y,
                                        onClick = {
                                            viewModel.selectYear(y)
                                            showYearDropdown = false
                                        }
                                    )
                                }
                                AppleDropdownMenuItem("其他年份…", onClick = {
                                    showYearDropdown = false
                                    periodPicker = TimeGranularity.YEAR
                                })
                            }
                        }
                    }

                    IconButton(
                        onClick = { viewModel.navigateNext() },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .size(44.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "后一期",
                            modifier = Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // 年度概览与趋势
            if (uiState.granularity == TimeGranularity.YEAR) {
                item {
                    val yearBalance = uiState.periodIncomeCents - uiState.periodExpenseCents
                    AppleCard {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = "年度收支",
                                fontSize = 16.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("收入", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "¥${Money.formatCents(uiState.periodIncomeCents)}",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = incomeColor,
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("支出", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "¥${Money.formatCents(uiState.periodExpenseCents)}",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = expenseColor,
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                    Text("结余", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "${if (yearBalance < 0) "-" else ""}¥${Money.formatCents(kotlin.math.abs(yearBalance))}",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (yearBalance >= 0) MaterialTheme.colorScheme.onSurface else expenseColor,
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
                        }
                    }
                }

                // 年度 12 个月双柱状图
                item {
                    AppleCard {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                "各月收支",
                                fontSize = 16.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            val months = uiState.yearMonthlyBreakdown
                            val focusIndex = selectedYearMonthIndex ?: months.indices.maxByOrNull { months[it].expenseCents }
                            focusIndex?.let { months.getOrNull(it) }?.let { month ->
                                Spacer(Modifier.height(12.dp))
                                TrendReadout("${month.monthNumber}月", month.incomeCents, month.expenseCents)
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            val maxVal = months.maxOfOrNull { maxOf(it.incomeCents, it.expenseCents) } ?: 1L
                            val maxCents = if (maxVal <= 0L) 1L else maxVal
                            val progress = animationProgress.value

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(126.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                months.forEachIndexed { idx, item ->
                                    val incRatio = item.incomeCents.toFloat() / maxCents * progress
                                    val expRatio = item.expenseCents.toFloat() / maxCents * progress
                                    val isSelected = focusIndex == idx

                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .semantics { selected = isSelected }
                                            .background(
                                                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                                else Color.Transparent
                                            )
                                            .appleClickable(pressedScale = 0.96f) {
                                                selectedYearMonthIndex = idx
                                            }
                                            .padding(vertical = 4.dp)
                                    ) {
                                        IncomeExpenseBars(incRatio, expRatio, isSelected, Modifier.weight(1f).fillMaxWidth())
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "${item.monthNumber}",
                                            maxLines = 1,
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected || item.hasRecords) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

            }

            // 分类与周期概览
            item(key = "category_structure") {
                CategoryStructureCard(
                    ranks = uiState.categoryRanks,
                    totalCents = uiState.totalAmountCents,
                    selectedType = uiState.selectedType,
                    summary = { PeriodSummary(uiState) },
                    animationProgress = animationProgress.value,
                    selectedHighlightCatId = selectedHighlightCatId,
                    onSelectCategory = { selectedHighlightCatId = it },
                    onDrillDownCategory = { catId ->
                        onNavigateToSearch(catId, uiState.selectedType, uiState.dateRangeFrom, uiState.dateRangeTo, uiState.currentLedgerId, uiState.currentAccountId)
                    }
                )
            }

            // 4. 自适应交互式收支走势图：周模式 7 天可点柱图，月模式 12 个月划动准星曲线/净结余双视图
            if (uiState.granularity == TimeGranularity.WEEK) {
                item {
                    InteractiveWeeklyTrendCard(
                        trendWeekDays = uiState.trendWeekDays,
                        animationProgress = animationProgress.value
                    )
                }
            } else if (uiState.granularity == TimeGranularity.MONTH) {
                item {
                    InteractiveMonthlyTrendCard(
                        days = uiState.trendMonthDays,
                        includeZeroExpenseMonths = includeZeroExpenseMonths,
                        onIncludeZeroExpenseMonthsChange = viewModel::setIncludeZeroExpenseMonths,
                        trendMonths = uiState.trendMonths,
                        selectedYearMonth = uiState.selectedYearMonth,
                        animationProgress = animationProgress.value
                    )
                }
            }

            // 资金流向与账户分布
            if (uiState.selectedType == RecordType.EXPENSE && uiState.periodIncomeCents > 0L && uiState.categoryRanks.isNotEmpty()) {
                item {
                    TeaSankeyFlowCard(
                        periodIncomeCents = uiState.periodIncomeCents,
                        periodExpenseCents = uiState.periodExpenseCents,
                        expenseRanks = uiState.categoryRanks,
                        onDrillDownCategory = { catId ->
                            onNavigateToSearch(catId, RecordType.EXPENSE, uiState.dateRangeFrom, uiState.dateRangeTo, uiState.currentLedgerId, uiState.currentAccountId)
                        }
                    )
                }
            }

            if (uiState.accountModeEnabled && uiState.currentAccountId == null && uiState.accountRanks.isNotEmpty()) {
                item {
                    val acctTotal = uiState.accountRanks.sumOf { it.totalCents }.coerceAtLeast(1L)
                    AppleCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = if (uiState.selectedType == RecordType.EXPENSE) "账户支出占比" else "账户收入占比",
                                fontSize = 16.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold
                            )
                            uiState.accountRanks.forEach { row ->
                                val ratio = (row.totalCents.toDouble() / acctTotal.toDouble()).toFloat().coerceIn(0f, 1f)
                                val displayName = row.accountName ?: "未关联账户"
                                val accentColor = Color(row.colorArgb ?: 0xFF34875B.toInt())
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .appleClickable(role = Role.Button, pressedScale = 0.98f) {
                                            onNavigateToAccountSearch(
                                                row.accountId ?: -1L,
                                                uiState.selectedType,
                                                uiState.dateRangeFrom,
                                                uiState.dateRangeTo,
                                                uiState.currentLedgerId
                                            )
                                        }
                                        .padding(vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AccountAvatar(
                                            icon = row.accountIcon,
                                            name = displayName,
                                            size = 34.dp
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = displayName,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${row.cnt} 笔",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "¥${Money.formatCents(row.totalCents)}",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = formatShare(ratio * 100.0),
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            Icons.Default.ChevronRight,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth((ratio * animationProgress.value).coerceIn(0f, 1f))
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(accentColor.copy(alpha = 0.85f))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.categoryRanks.isNotEmpty()) {
                item(key = "category_heading") {
                    DetailHeading("分类排行", uiState.categoryRanks.size, categoriesExpanded) {
                        categoriesExpanded = !categoriesExpanded
                    }
                }
                item {
                    AppleCard {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            val rows = if (categoriesExpanded) uiState.categoryRanks else uiState.categoryRanks.take(PREVIEW_ROWS)
                            rows.forEach { item ->
                                val percent = if (uiState.totalAmountCents > 0) (item.totalCents.toDouble() / uiState.totalAmountCents) * 100 else 0.0
                                val isRowHighlighted = selectedHighlightCatId == item.categoryId
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (isRowHighlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                                            else Color.Transparent
                                        )
                                        .appleClickable(role = Role.Button, pressedScale = 0.98f) {
                                            onNavigateToSearch(item.categoryId, uiState.selectedType, uiState.dateRangeFrom, uiState.dateRangeTo, uiState.currentLedgerId, uiState.currentAccountId)
                                        }
                                        .padding(horizontal = 4.dp, vertical = 6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // 分类定制图标
                                        CategoryAvatar(
                                            categoryName = item.categoryName,
                                            parentCategoryName = null,
                                            fallbackEmoji = item.icon,
                                            colorArgb = item.colorArgb,
                                            size = 36.dp
                                        )

                                        Spacer(modifier = Modifier.width(10.dp))

                                        Text(
                                            item.categoryName,
                                            modifier = Modifier.weight(1f),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )

                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "¥${Money.formatCents(item.totalCents)}",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = formatShare(percent),
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            Icons.Default.ChevronRight,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    val catColor = Color(item.colorArgb)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(((percent / 100.0) * animationProgress.value).toFloat().coerceIn(0f, 1f))
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(catColor.copy(alpha = 0.85f))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }


            if (uiState.selectedType == RecordType.EXPENSE && uiState.topExpenses.isNotEmpty()) {
                item(key = "expense_heading") {
                    DetailHeading("大额支出", uiState.topExpenses.size, expensesExpanded) {
                        expensesExpanded = !expensesExpanded
                    }
                }
                item {
                    AppleCard {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            val rows = if (expensesExpanded) uiState.topExpenses else uiState.topExpenses.take(PREVIEW_ROWS)
                            rows.forEachIndexed { index, r ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CategoryAvatar(
                                        categoryName = r.categoryName,
                                        parentCategoryName = r.parentCategoryName,
                                        fallbackEmoji = r.categoryIcon,
                                        colorArgb = r.categoryColor,
                                        size = 38.dp
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            if (r.parentCategoryName != null) "${r.parentCategoryName} · ${r.categoryName}" else r.categoryName,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        val topSub = buildString {
                                            append(DateRange.formatDate(r.occurredAt))
                                            if (r.note.isNotEmpty()) {
                                                append(" · ")
                                                append(r.note)
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(1.dp))
                                        Text(
                                            topSub,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    MoneyText(
                                        amountCents = r.amountCents,
                                        type = r.type,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (index < rows.lastIndex) {
                                    AppleListDivider(startIndent = 64.dp)
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.granularity == TimeGranularity.YEAR) {
                // 年度逐月收支明细表（1月 ~ 12月）
                item {
                    AppleCard {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "各月明细",
                                    fontSize = 16.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (hideEmptyMonthsInYear) "全部 12 月" else "仅看有记录",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                                        .appleClickable(pressedScale = 0.95f) {
                                            hideEmptyMonthsInYear = !hideEmptyMonthsInYear
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            // 表头
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .padding(horizontal = 18.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("月份", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(44.dp))
                                Text("收入", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                                Text("支出", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                                Text("结余", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                                Spacer(modifier = Modifier.width(18.dp))
                            }

                            val displayedMonths = if (hideEmptyMonthsInYear) {
                                uiState.yearMonthlyBreakdown.filter { it.hasRecords }
                            } else {
                                uiState.yearMonthlyBreakdown
                            }

                            if (displayedMonths.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("暂无记录", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            } else {
                                displayedMonths.forEachIndexed { idx, row ->
                                    val dimAlpha = if (row.hasRecords) 1f else 0.45f
                                    val numStyle = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.sp,
                                        fontFeatureSettings = "tnum"
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .appleClickable(role = Role.Button, pressedScale = 0.98f) {
                                                viewModel.jumpToMonth(row.yearMonth)
                                            }
                                            .padding(horizontal = 18.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${row.monthNumber}月",
                                            fontSize = 13.sp,
                                            fontWeight = if (row.hasRecords) FontWeight.SemiBold else FontWeight.Normal,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = dimAlpha),
                                            modifier = Modifier.width(44.dp)
                                        )
                                        Text(
                                            text = "¥${Money.formatCents(row.incomeCents)}",
                                            style = numStyle,
                                            fontWeight = if (row.incomeCents > 0L) FontWeight.Medium else FontWeight.Normal,
                                            color = (if (row.incomeCents > 0L) incomeColor else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = dimAlpha),
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "¥${Money.formatCents(row.expenseCents)}",
                                            style = numStyle,
                                            fontWeight = if (row.expenseCents > 0L) FontWeight.Medium else FontWeight.Normal,
                                            color = (if (row.expenseCents > 0L) expenseColor else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = dimAlpha),
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        val balPrefix = if (row.balanceCents < 0L) "-" else ""
                                        Text(
                                            text = "${balPrefix}¥${Money.formatCents(kotlin.math.abs(row.balanceCents))}",
                                            style = numStyle,
                                            fontWeight = if (row.hasRecords) FontWeight.SemiBold else FontWeight.Normal,
                                            color = (if (row.balanceCents < 0L) expenseColor else MaterialTheme.colorScheme.onSurface).copy(alpha = dimAlpha),
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            Icons.Default.ChevronRight,
                                            contentDescription = "查看${row.monthNumber}月详情",
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                        )
                                    }
                                    if (idx < displayedMonths.lastIndex) {
                                        AppleListDivider(startIndent = 18.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 消费行为洞察
            val insights = uiState.behaviorInsights
            if (uiState.selectedType == RecordType.EXPENSE && insights != null && insights.totalExpenseCount > 0) {
                item(key = "behavior_insights") {
                    BehaviorInsightsBlock(
                        insights = insights,
                        onSelectLatteThreshold = { viewModel.selectLatteThreshold(it) },
                        onClickNoteKeyword = { kw ->
                            onNavigateToKeywordSearch(
                                kw,
                                RecordType.EXPENSE,
                                uiState.dateRangeFrom,
                                uiState.dateRangeTo,
                                uiState.currentLedgerId,
                                uiState.currentAccountId
                            )
                        }
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }
}
