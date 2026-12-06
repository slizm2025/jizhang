package com.example.jizhang.ui.stats

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.R
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.ui.common.AccountAvatar
import com.example.jizhang.ui.common.AccountInlineIcon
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToSearch: (Long, Int, Long, Long, Long?) -> Unit,
    onNavigateToKeywordSearch: (String, Int, Long, Long, Long?) -> Unit = { _, _, _, _, _ -> },
    onNavigateToAccountSearch: (Long, Int, Long, Long, Long?) -> Unit = { _, _, _, _, _ -> },
    viewModel: StatsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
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
    var selectedHighlightCatId by remember { mutableStateOf<Long?>(null) }
    val isReducedMotion = LocalReducedMotion.current

    // Apple 物理弹簧图表入场动效
    val animationProgress = remember { Animatable(0f) }
    LaunchedEffect(uiState.displayDateText, uiState.granularity, uiState.selectedType, uiState.currentLedgerId, isReducedMotion) {
        selectedHighlightCatId = null
        selectedYearMonthIndex = null
        if (isReducedMotion) {
            animationProgress.snapTo(1f)
        } else {
            animationProgress.snapTo(0f)
            animationProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    if (showDatePicker) {
        TeaDatePickerDialog(
            initialDate = uiState.selectedDate,
            title = "选择统计日期",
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
                            label = { Text("月份（1–12）") },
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
                                    text = "全部账本汇总",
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

            // 1.5 年度专属：年度总收支概览 + 12 个月收支柱状图 + 逐月收支明细表
            if (uiState.granularity == TimeGranularity.YEAR) {
                item {
                    val yearBalance = uiState.periodIncomeCents - uiState.periodExpenseCents
                    AppleCard {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = "${uiState.selectedYear}年 年度收支总览",
                                fontSize = 15.sp,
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
                                    Text("年度收入", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                    Text("年度支出", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                    Text("年度结余", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${uiState.selectedYear}年 各月收支对比",
                                    fontSize = 15.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(incomeColor))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("收入", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(expenseColor))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("支出", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                                }
                            }

                            val focusedMonth = selectedYearMonthIndex?.let { idx ->
                                uiState.yearMonthlyBreakdown.getOrNull(idx)
                            }
                            if (focusedMonth != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${focusedMonth.monthNumber}月",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "收 ¥${Money.formatCents(focusedMonth.incomeCents)} · 支 ¥${Money.formatCents(focusedMonth.expenseCents)}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            val months = uiState.yearMonthlyBreakdown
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
                                    val incRatio = if (item.incomeCents > 0L) {
                                        (item.incomeCents.toFloat() / maxCents).coerceIn(0.05f, 1f) * progress
                                    } else 0f
                                    val expRatio = if (item.expenseCents > 0L) {
                                        (item.expenseCents.toFloat() / maxCents).coerceIn(0.05f, 1f) * progress
                                    } else 0f
                                    val isSelected = selectedYearMonthIndex == idx

                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                                else Color.Transparent
                                            )
                                            .appleClickable(pressedScale = 0.96f) {
                                                selectedYearMonthIndex = if (isSelected) null else idx
                                            }
                                            .padding(vertical = 4.dp)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            verticalAlignment = Alignment.Bottom,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(6.dp)
                                                    .height((88 * incRatio).dp)
                                                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                                    .background(if (item.incomeCents > 0L) incomeColor else Color.Transparent)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .width(6.dp)
                                                    .height((88 * expRatio).dp)
                                                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                                    .background(if (item.expenseCents > 0L) expenseColor else Color.Transparent)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "${item.monthNumber}",
                                            fontSize = 10.sp,
                                            fontWeight = if (isSelected || item.hasRecords) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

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
                                    text = "${uiState.selectedYear}年 各月收支数额",
                                    fontSize = 15.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (hideEmptyMonthsInYear) "全部 12 月" else "仅看有记录",
                                    fontSize = 11.sp,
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
                                Text("月份", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(44.dp))
                                Text("收入", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                                Text("支出", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                                Text("结余", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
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
                                    Text("${uiState.selectedYear}年暂无收支记录", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

            // 2. 主视觉签名：多维环形统计罗盘 (Signature Category Ring Dial)
            item {
                AppleCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (uiState.selectedType == RecordType.EXPENSE) "支出结构分布" else "收入来源构成",
                                fontSize = 16.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (uiState.categoryRanks.isNotEmpty()) {
                                Text(
                                    text = "${uiState.categoryRanks.size} 个分类",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        if (uiState.totalAmountCents > 0) {
                            Box(modifier = Modifier.size(210.dp), contentAlignment = Alignment.Center) {
                                val baseTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                val ranks = uiState.categoryRanks
                                val totalCents = uiState.totalAmountCents
                                val highlightCat = ranks.find { it.categoryId == selectedHighlightCatId }

                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = buildString {
                                                append(if (uiState.selectedType == RecordType.EXPENSE) "月度支出分类占比。" else "月度收入分类占比。")
                                                ranks.take(8).forEach { item ->
                                                    val percent = (item.totalCents.toDouble() / totalCents) * 100
                                                    append("${item.categoryName} ${String.format(Locale.getDefault(), "%.1f", percent)}%。")
                                                }
                                            }
                                        }
                                        .pointerInput(ranks, totalCents) {
                                            detectTapGestures { offset ->
                                                val dx = offset.x - size.width / 2f
                                                val dy = offset.y - size.height / 2f
                                                val radius = kotlin.math.sqrt(dx * dx + dy * dy)
                                                val strokePx = 28.dp.toPx()
                                                val outer = minOf(size.width, size.height) / 2f
                                                val inner = outer - strokePx
                                                if (radius in inner..outer) {
                                                    var angle = Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                                                    if (angle < 0) angle += 360f
                                                    var accumulated = 0f
                                                    val tapped = ranks.firstOrNull { item ->
                                                        accumulated += (item.totalCents.toFloat() / totalCents) * 360f
                                                        angle <= accumulated
                                                    }
                                                    if (tapped != null) {
                                                        selectedHighlightCatId = if (selectedHighlightCatId == tapped.categoryId) null else tapped.categoryId
                                                    }
                                                } else {
                                                    selectedHighlightCatId = null
                                                }
                                            }
                                        }
                                ) {
                                    val strokeWidth = 26.dp.toPx()
                                    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                                    val arcTopLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)

                                    // 底环背景槽
                                    drawArc(
                                        color = baseTrackColor,
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        topLeft = arcTopLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokeWidth)
                                    )

                                    var startAngle = -90f
                                    val progress = animationProgress.value
                                    for (item in ranks) {
                                        val sweep = (item.totalCents.toFloat() / totalCents) * 360f * progress
                                        val isHighlighted = selectedHighlightCatId == item.categoryId
                                        val isDimmed = selectedHighlightCatId != null && !isHighlighted
                                        val arcColor = Color(item.colorArgb).copy(alpha = if (isDimmed) 0.25f else 1f)
                                        val actualStroke = if (isHighlighted) strokeWidth + 4.dp.toPx() else strokeWidth

                                        if (sweep > 0.5f) {
                                            drawArc(
                                                color = arcColor,
                                                startAngle = startAngle,
                                                sweepAngle = (sweep - 1.5f).coerceAtLeast(0.1f),
                                                useCenter = false,
                                                topLeft = if (isHighlighted) Offset(actualStroke / 2f - 2.dp.toPx(), actualStroke / 2f - 2.dp.toPx()) else arcTopLeft,
                                                size = if (isHighlighted) Size(size.width - actualStroke + 4.dp.toPx(), size.height - actualStroke + 4.dp.toPx()) else arcSize,
                                                style = Stroke(width = actualStroke, cap = StrokeCap.Round)
                                            )
                                        }
                                        startAngle += sweep
                                    }
                                }

                                // 环心数据展示
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .padding(horizontal = 24.dp)
                                        .appleClickable(role = Role.Button, pressedScale = 0.95f) {
                                            if (highlightCat != null) {
                                                onNavigateToSearch(highlightCat.categoryId, uiState.selectedType, uiState.dateRangeFrom, uiState.dateRangeTo, uiState.currentLedgerId)
                                            }
                                        }
                                ) {
                                    if (highlightCat != null) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            CategoryInlineIcon(
                                                categoryName = highlightCat.categoryName,
                                                fallbackEmoji = highlightCat.icon,
                                                size = 16.dp
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = highlightCat.categoryName,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(highlightCat.colorArgb)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "¥${Money.formatCents(highlightCat.totalCents)}",
                                            fontSize = 20.sp,
                                            fontFamily = FontFamily.Serif,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            letterSpacing = (-0.5).sp
                                        )
                                        Text(
                                            text = "占比 ${String.format(Locale.getDefault(), "%.1f", (highlightCat.totalCents.toDouble() / totalCents) * 100)}%",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        val periodLabel = when (uiState.granularity) {
                                            TimeGranularity.DAY -> "今日总"
                                            TimeGranularity.WEEK -> "本周总"
                                            TimeGranularity.MONTH -> "月度总"
                                            TimeGranularity.YEAR -> "年度总"
                                        }
                                        Text(
                                            text = if (uiState.selectedType == RecordType.EXPENSE) "${periodLabel}支出" else "${periodLabel}收入",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = "¥${Money.formatCents(totalCents)}",
                                            fontSize = 22.sp,
                                            fontFamily = FontFamily.Serif,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            letterSpacing = (-0.5).sp
                                        )
                                    }
                                }
                            }
                        } else {
                            EmptyLedgerIllustration(
                                title = "暂无统计数据",
                                imageSize = 124.dp,
                                imageRes = R.drawable.illus_stats_empty,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // 3. 消费节奏对比 (环比微指标卡)
            if (uiState.selectedType == RecordType.EXPENSE) {
                item {
                    AppleCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                val prevLbl = uiState.comparison.previousPeriodLabel
                                Text(
                                    if (prevLbl.startsWith("较")) prevLbl else "较$prevLbl",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "¥${Money.formatCents(uiState.comparison.previousPeriodExpense)}",
                                    fontSize = 17.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            val growth = uiState.comparison.growthPercent
                            if (growth != null) {
                                val isIncreased = growth > 0
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (isIncreased) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                                            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                        )
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        if (isIncreased) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = if (isIncreased) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "${if (isIncreased) "+" else ""}${String.format(Locale.getDefault(), "%.1f", growth)}%",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isIncreased) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else {
                                Text("—", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // 4. 自适应收支走势图：周模式显示 7 天柱状走势，月模式显示 12 个月平滑贝塞尔曲线
            if (uiState.granularity == TimeGranularity.WEEK) {
                item {
                    AppleCard {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "本周每日收支走势",
                                    fontSize = 16.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(expenseColor))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("支出", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(incomeColor))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("收入", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            if (uiState.trendWeekDays.isNotEmpty()) {
                                val maxVal = uiState.trendWeekDays.maxOfOrNull { Math.max(it.expenseCents, it.incomeCents) } ?: 1L
                                val maxCents = if (maxVal <= 0L) 1L else maxVal

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    uiState.trendWeekDays.forEach { dayItem ->
                                        val expRatio = (dayItem.expenseCents.toFloat() / maxCents).coerceIn(0.04f, 1f)
                                        val incRatio = (dayItem.incomeCents.toFloat() / maxCents).coerceIn(0.04f, 1f)

                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                verticalAlignment = Alignment.Bottom,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                // 支出柱
                                                Box(
                                                    modifier = Modifier
                                                        .width(8.dp)
                                                        .height((80 * expRatio).dp)
                                                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                                        .background(if (dayItem.expenseCents > 0) expenseColor else Color.Transparent)
                                                )
                                                // 收入柱
                                                Box(
                                                    modifier = Modifier
                                                        .width(8.dp)
                                                        .height((80 * incRatio).dp)
                                                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                                        .background(if (dayItem.incomeCents > 0) incomeColor else Color.Transparent)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "周${dayItem.dayLabel}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (uiState.granularity == TimeGranularity.MONTH) {
                // 12-Month Smooth Area Curve
                item {
                    AppleCard {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "12 个月收支走势",
                                    fontSize = 16.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(expenseColor))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("支出", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(incomeColor))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("收入", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            if (uiState.trendMonths.isNotEmpty()) {
                                val maxVal = uiState.trendMonths.maxOfOrNull { Math.max(it.expenseCents, it.incomeCents) } ?: 1L
                                val progress = animationProgress.value
                                val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)

                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(145.dp)
                                ) {
                                    val w = size.width
                                    val h = size.height
                                    val dataCount = uiState.trendMonths.size
                                    val stepX = w / (dataCount - 1).coerceAtLeast(1)
                                    val maxCents = if (maxVal <= 0L) 1L else maxVal

                                    // 绘制水平参考虚线
                                    val dashedEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                                    for (i in 1..3) {
                                        val y = h * (i / 4f)
                                        drawLine(
                                            color = gridLineColor,
                                            start = Offset(0f, y),
                                            end = Offset(w, y),
                                            strokeWidth = 1.dp.toPx(),
                                            pathEffect = dashedEffect
                                        )
                                    }

                                    val expensePoints = uiState.trendMonths.mapIndexed { i, m ->
                                        val px = i * stepX
                                        val py = h - ((m.expenseCents.toFloat() / maxCents) * (h * 0.8f) * progress) - 10f
                                        Offset(px, py)
                                    }

                                    val incomePoints = uiState.trendMonths.mapIndexed { i, m ->
                                        val px = i * stepX
                                        val py = h - ((m.incomeCents.toFloat() / maxCents) * (h * 0.8f) * progress) - 10f
                                        Offset(px, py)
                                    }

                                    // 绘制平滑贝塞尔面积与曲线
                                    fun drawSmoothAreaAndLine(points: List<Offset>, strokeColor: Color) {
                                        if (points.size < 2) return
                                        val linePath = Path()
                                        val areaPath = Path()
                                        linePath.moveTo(points[0].x, points[0].y)
                                        areaPath.moveTo(points[0].x, h)
                                        areaPath.lineTo(points[0].x, points[0].y)

                                        for (i in 0 until points.size - 1) {
                                            val p0 = points[i]
                                            val p1 = points[i + 1]
                                            val cx = (p0.x + p1.x) / 2f
                                            linePath.cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                                            areaPath.cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                                        }

                                        areaPath.lineTo(points.last().x, h)
                                        areaPath.close()

                                        drawPath(
                                            path = areaPath,
                                            brush = Brush.verticalGradient(
                                                colors = listOf(strokeColor.copy(alpha = 0.22f * progress), Color.Transparent),
                                                startY = 0f,
                                                endY = h
                                            )
                                        )

                                        drawPath(
                                            path = linePath,
                                            color = strokeColor,
                                            style = Stroke(
                                                width = 2.dp.toPx(),
                                                cap = StrokeCap.Round,
                                                join = StrokeJoin.Round
                                            )
                                        )
                                    }

                                    drawSmoothAreaAndLine(incomePoints, incomeColor)
                                    drawSmoothAreaAndLine(expensePoints, expenseColor)
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // X 轴月份简短标签
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    val currentYm = uiState.selectedYearMonth
                                    val currentKey = "${currentYm.year}${currentYm.monthValue.toString().padStart(2, '0')}"

                                    uiState.trendMonths.forEach { month ->
                                        val isCurrentMonth = month.ym == currentKey
                                        Text(
                                            text = month.ym.takeLast(2).trimStart('0') + "月",
                                            fontSize = 10.sp,
                                            fontWeight = if (isCurrentMonth) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isCurrentMonth) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                Text("暂无走势数据", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // 5. 分类排行榜（极简标题，右侧箭头以图表意可钻取）
            item {
                Text(
                    "分类金额排行",
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp
                )
            }

            item {
                AppleCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (uiState.categoryRanks.isNotEmpty()) {
                            uiState.categoryRanks.forEachIndexed { index, item ->
                                val percent = if (uiState.totalAmountCents > 0) (item.totalCents.toDouble() / uiState.totalAmountCents) * 100 else 0.0
                                val rankBadgeBg = when (index) {
                                    0 -> Color(0xFFFFD54F).copy(alpha = 0.25f) // 金
                                    1 -> Color(0xFFB0BEC5).copy(alpha = 0.25f) // 银
                                    2 -> Color(0xFFFFAB91).copy(alpha = 0.25f) // 铜
                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                }
                                val rankBadgeText = when (index) {
                                    0 -> Color(0xFFC78100)
                                    1 -> Color(0xFF546E7A)
                                    2 -> Color(0xFFBF360C)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .appleClickable(role = Role.Button, pressedScale = 0.98f) {
                                            onNavigateToSearch(item.categoryId, uiState.selectedType, uiState.dateRangeFrom, uiState.dateRangeTo, uiState.currentLedgerId)
                                        }
                                        .padding(vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // 排名徽章
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(rankBadgeBg),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "${index + 1}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = rankBadgeText
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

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
                                                text = "${String.format(Locale.getDefault(), "%.1f", percent)}%",
                                                fontSize = 11.sp,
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

                                    // 自定义圆角渐变进度条
                                    val catColor = Color(item.colorArgb)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(3.5.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(((percent / 100.0) * animationProgress.value).toFloat().coerceIn(0f, 1f))
                                                .height(7.dp)
                                                .clip(RoundedCornerShape(3.5.dp))
                                                .background(
                                                    Brush.horizontalGradient(
                                                        listOf(catColor.copy(alpha = 0.75f), catColor)
                                                    )
                                                )
                                        )
                                    }
                                }
                            }
                        } else {
                            Text("当前时间段无分类排行数据", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        }
                    }
                }
            }

            // 5.5 账户分布占比卡片（仅在开启账户模式且查看全部账户时展示）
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (uiState.selectedType == RecordType.EXPENSE) "账户支出占比" else "账户收入占比",
                                    fontSize = 16.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "点击看明细",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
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
                                                fontSize = 11.sp,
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
                                                text = "${String.format(Locale.getDefault(), "%.1f", ratio * 100f)}%",
                                                fontSize = 11.sp,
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
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth((ratio * animationProgress.value).coerceIn(0f, 1f))
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(accentColor.copy(alpha = 0.85f))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 6. 单笔最大支出 Top 10
            if (uiState.selectedType == RecordType.EXPENSE && uiState.topExpenses.isNotEmpty()) {
                item {
                    Text(
                        "单笔大额支出 Top 10",
                        fontSize = 16.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp
                    )
                }

                item {
                    AppleCard {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            uiState.topExpenses.forEachIndexed { index, r ->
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
                                if (index < uiState.topExpenses.size - 1) {
                                    AppleListDivider(startIndent = 64.dp)
                                }
                            }
                        }
                    }
                }
            }

            // 4.5 纯本地消费行为洞察（拿铁因子 / 时段画像 / 去年同比 / 高频备注）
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
                                uiState.currentLedgerId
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
