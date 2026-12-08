package com.example.jizhang.ui.list

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.dao.TransferWithAccountNames
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.profile.UserIdentityMode
import com.example.jizhang.di.ServiceLocator
import kotlinx.coroutines.launch
import com.example.jizhang.ui.account.TransferDialog
import com.example.jizhang.ui.common.AccountInlineIcon
import com.example.jizhang.ui.common.AnimatedAmountDisplay
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleDropdownMenu
import com.example.jizhang.ui.common.AppleDropdownMenuItem
import com.example.jizhang.ui.common.CategoryAvatar
import com.example.jizhang.ui.common.EmptyLedgerIllustration
import com.example.jizhang.ui.common.LedgerInlineIcon
import com.example.jizhang.ui.common.LocalReducedMotion
import com.example.jizhang.ui.common.MoneyText
import com.example.jizhang.ui.common.TopBarScrollDivider
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.common.appleCombinedClickable
import com.example.jizhang.ui.common.recordCardItems
import com.example.jizhang.ui.common.timelineCardItems
import com.example.jizhang.ui.theme.LocalTeaColors
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money
import com.example.jizhang.util.RecordSortOrder
import com.example.jizhang.util.SalaryCalculator
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun RecordListScreen(
    onNavigateToAddRecord: (Long?) -> Unit,
    onNavigateToAddRecordForDate: (LocalDate) -> Unit = { onNavigateToAddRecord(null) },
    onNavigateToStats: () -> Unit,
    onNavigateToBudget: () -> Unit,
    onNavigateToLedgerManage: () -> Unit,
    onNavigateToCategoryManage: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToProfile: () -> Unit = {},
    onNavigateToRecurring: () -> Unit = {},
    onNavigateToAccounts: () -> Unit = {},
    viewModel: ListViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val screenScope = rememberCoroutineScope()
    val autoNotice by ServiceLocator.recurringController.lastAutoInsertedNotice.collectAsState()
    var showLedgerDropdown by remember { mutableStateOf(false) }
    var showMonthPicker by remember { mutableStateOf(false) }
    var showSortDropdown by remember { mutableStateOf(false) }
    var selectedRecordForAction by remember { mutableStateOf<RecordWithCategoryAndTags?>(null) }
    var editingTransfer by remember { mutableStateOf<TransferWithAccountNames?>(null) }
    val listState = rememberLazyListState()
    val teaColors = LocalTeaColors.current

    LaunchedEffect(autoNotice) {
        autoNotice?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            ServiceLocator.recurringController.clearAutoInsertedNotice()
        }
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
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .appleClickable(role = Role.DropdownList, pressedScale = 0.96f) { showLedgerDropdown = true }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val currentLedger = uiState.ledgers.find { it.id == uiState.currentLedgerId }
                            if (uiState.currentLedgerId != null) {
                                LedgerInlineIcon(
                                    ledgerName = currentLedger?.name,
                                    fallbackEmoji = currentLedger?.icon ?: "📖",
                                    size = 20.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = if (uiState.currentLedgerId == null) "全部账本" else currentLedger?.name ?: "账本",
                                style = MaterialTheme.typography.titleLarge,
                                fontSize = 19.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = "切换账本",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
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
                    },
                    actions = {
                        Row(
                            modifier = Modifier.padding(end = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (uiState.accountModeEnabled) {
                                HomeTopActionIcon(
                                    iconRes = R.drawable.ic_nav_accounts,
                                    contentDescription = "账户与资产",
                                    onClick = onNavigateToAccounts
                                )
                            }
                            HomeTopActionIcon(
                                iconRes = R.drawable.ic_nav_search,
                                contentDescription = "搜索",
                                onClick = onNavigateToSearch
                            )
                            HomeTopActionIcon(
                                iconRes = R.drawable.ic_nav_stats,
                                contentDescription = "统计分析",
                                onClick = onNavigateToStats
                            )
                            HomeTopActionIcon(
                                iconRes = R.drawable.ic_nav_settings,
                                contentDescription = "设置与备份",
                                onClick = onNavigateToSettings
                            )
                        }
                    }
                )
                TopBarScrollDivider(visible = listState.canScrollBackward)
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onNavigateToAddRecord(null) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(20.dp),
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = 3.dp,
                    pressedElevation = 6.dp
                ),
                icon = {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                },
                text = {
                    Text(
                        text = "记一笔",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp
                    )
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // 素雅瓷白月度概览卡片（叠加定制茶韵水彩叶脉氛围底纹）
            val isDark = isSystemInDarkTheme()
            AppleCard(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.bg_home_hero),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .alpha(if (isDark) 0.16f else 0.78f)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp)
                    ) {
                    // 顶部：月份切换 & 周期 / 预算（轻盈纯排版入口，去胶囊噪音）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .appleClickable(role = Role.DropdownList, pressedScale = 0.96f) { showMonthPicker = true }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = DateRange.formatYearMonthDisplay(uiState.currentYearMonth),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = "切换月份",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            AppleDropdownMenu(
                                expanded = showMonthPicker,
                                onDismissRequest = { showMonthPicker = false }
                            ) {
                                DateRange.getRecentMonths(18).forEach { ym ->
                                    AppleDropdownMenuItem(
                                        text = DateRange.formatYearMonthDisplay(ym),
                                        isSelected = uiState.currentYearMonth == ym,
                                        onClick = {
                                            viewModel.selectYearMonth(ym)
                                            showMonthPicker = false
                                        }
                                    )
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .appleClickable(role = Role.Button, pressedScale = 0.95f) { onNavigateToRecurring() }
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (uiState.pendingRecurringCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(teaColors.expense)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                }
                                Text(
                                    text = if (uiState.pendingRecurringCount > 0) {
                                        "周期 ${uiState.pendingRecurringCount}"
                                    } else {
                                        "周期"
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (uiState.pendingRecurringCount > 0) teaColors.expense else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .appleClickable(role = Role.Button, pressedScale = 0.95f) { onNavigateToBudget() }
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "预算",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 核心数据：当月支出
                    Text(
                        text = "支出",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "¥",
                            fontSize = 21.sp,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 4.dp, end = 3.dp)
                        )
                        AnimatedAmountDisplay(
                            amountCents = uiState.monthExpenseCents,
                            fontSize = 36.sp,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            letterSpacing = (-0.5).sp
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.5.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // 本月收入 & 月结余（简洁双栏）
                    val balance = uiState.monthIncomeCents - uiState.monthExpenseCents
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "收入",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            MoneyText(
                                amountCents = uiState.monthIncomeCents,
                                type = RecordType.INCOME,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                showSign = false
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
                                text = "结余",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            MoneyText(
                                amountCents = balance,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                showSign = false
                            )
                        }
                    }

                    // 身份模式状态轻条（仅在用户开启学生/职场模式后展示；手动关闭后保持首页卡片简洁）
                    if (uiState.userProfile.mode != UserIdentityMode.UNSET) {
                        Spacer(modifier = Modifier.height(12.dp))
                        IdentityProfileStrip(
                            uiState = uiState,
                            onClick = onNavigateToProfile
                        )
                    }
                }
                }
            }

            // 视图切换（列表 / 月历热力图）与排序控制条
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${uiState.sortedRecords.size} 笔",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 排序按钮放在左侧，保证最右侧的「列表 / 月历」切换图标在切换视图时位置固定不偏移
                    if (uiState.viewMode == ListViewMode.LIST) {
                        Box {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(
                                        0.75.dp,
                                        if (uiState.sortOrder != RecordSortOrder.TIME_DESC) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                        RoundedCornerShape(10.dp)
                                    )
                                    .appleClickable(role = Role.DropdownList, pressedScale = 0.95f) {
                                        showSortDropdown = true
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Sort,
                                    contentDescription = "排序方式",
                                    modifier = Modifier.size(14.dp),
                                    tint = if (uiState.sortOrder != RecordSortOrder.TIME_DESC) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = uiState.sortOrder.shortLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (uiState.sortOrder != RecordSortOrder.TIME_DESC) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            AppleDropdownMenu(
                                expanded = showSortDropdown,
                                onDismissRequest = { showSortDropdown = false }
                            ) {
                                RecordSortOrder.entries.forEach { order ->
                                    AppleDropdownMenuItem(
                                        text = order.label,
                                        isSelected = uiState.sortOrder == order,
                                        onClick = {
                                            viewModel.selectSortOrder(order)
                                            showSortDropdown = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // iCost 风格纯图标双态开关（始终锚定最右端，切换时位置零偏移）
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(
                                0.75.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(10.dp)
                            )
                            .padding(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val listSelected = uiState.viewMode == ListViewMode.LIST
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (listSelected) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent
                                )
                                .appleClickable(role = Role.Tab, pressedScale = 0.94f) {
                                    viewModel.selectViewMode(ListViewMode.LIST)
                                }
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.FormatListBulleted,
                                contentDescription = "列表视图",
                                modifier = Modifier.size(15.dp),
                                tint = if (listSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val calSelected = uiState.viewMode == ListViewMode.CALENDAR
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (calSelected) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent
                                )
                                .appleClickable(role = Role.Tab, pressedScale = 0.94f) {
                                    viewModel.selectViewMode(ListViewMode.CALENDAR)
                                }
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.CalendarMonth,
                                contentDescription = "月历视图",
                                modifier = Modifier.size(15.dp),
                                tint = if (calSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 流水列表 / 月历热力图切换
            val isReducedMotion = LocalReducedMotion.current
            AnimatedContent(
                targetState = uiState,
                contentKey = { it.viewMode },
                transitionSpec = {
                    if (isReducedMotion) {
                        fadeIn(tween(180)).togetherWith(fadeOut(tween(140)))
                    } else {
                        (fadeIn(animationSpec = tween(240, easing = CubicBezierEasing(0.16f, 1.0f, 0.3f, 1.0f))) +
                            slideInVertically(
                                initialOffsetY = { 20 },
                                animationSpec = tween(240, easing = CubicBezierEasing(0.16f, 1.0f, 0.3f, 1.0f))
                            )).togetherWith(
                            fadeOut(animationSpec = tween(160)) +
                                slideOutVertically(
                                    targetOffsetY = { -14 },
                                    animationSpec = tween(160)
                                )
                        )
                    }
                },
                modifier = Modifier.fillMaxSize(),
                label = "RecordListTransition"
            ) { page ->
                val sortedRecords = page.sortedRecords
                val isMixedMode = page.accountModeEnabled && page.currentLedgerId == null
                val useMixedTimeline = isMixedMode && page.sortOrder == RecordSortOrder.TIME_DESC
                val useMixedAmountList = isMixedMode && page.sortOrder != RecordSortOrder.TIME_DESC
                val isListEmpty = when {
                    useMixedTimeline -> page.mixedDayGroups.isEmpty()
                    useMixedAmountList -> page.sortedTimelineEntries.isEmpty()
                    else -> sortedRecords.isEmpty()
                }
                if (page.viewMode == ListViewMode.CALENDAR) {
                    val calendarSelection by viewModel.selectedCalendarDate.collectAsState()
                    page.calendarGrid?.let { grid ->
                        CalendarBillView(
                            grid = grid,
                            calendarSelection = calendarSelection,
                            onSelectDate = viewModel::selectCalendarDate,
                            onSelectYearMonth = { ym -> viewModel.selectYearMonth(ym) },
                            onEditRecord = { recordId -> onNavigateToAddRecord(recordId) },
                            onLongClickRecord = { record -> selectedRecordForAction = record },
                            onAddRecordForDate = { date -> onNavigateToAddRecordForDate(date) }
                        )
                    }
                } else if (isListEmpty) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyLedgerIllustration(
                            title = "茶笺尚空"
                        )
                    }
                } else if (useMixedTimeline) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentPadding = PaddingValues(bottom = 88.dp)
                    ) {
                        page.mixedDayGroups.forEach { dayGroup ->
                            item(key = "header_${dayGroup.dateStr}") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${dayGroup.dateStr} ${dayGroup.dayOfWeekStr}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (dayGroup.totalExpenseCents > 0) {
                                            Text(
                                                text = "支 ¥${Money.formatCents(dayGroup.totalExpenseCents)}",
                                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (dayGroup.totalIncomeCents > 0) {
                                            Text(
                                                text = "收 ¥${Money.formatCents(dayGroup.totalIncomeCents)}",
                                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            timelineCardItems(
                                items = dayGroup.entries,
                                key = { it.stableKey },
                                dividerIndent = 68.dp
                            ) { entry ->
                                when (entry) {
                                    is HomeTimelineEntry.RecordEntry -> {
                                        RecordRowItem(
                                            record = entry.record,
                                            showDatePrefix = false,
                                            showAccountBadge = true,
                                            onClick = { onNavigateToAddRecord(entry.record.id) },
                                            onLongClick = { selectedRecordForAction = entry.record }
                                        )
                                    }
                                    is HomeTimelineEntry.TransferEntry -> {
                                        HomeTransferRowItem(
                                            transfer = entry.transfer,
                                            onClick = { editingTransfer = entry.transfer }
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (page.sortOrder == RecordSortOrder.TIME_DESC) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentPadding = PaddingValues(bottom = 88.dp)
                    ) {
                        page.dayGroups.forEach { dayGroup ->
                            item(key = "header_${dayGroup.dateStr}") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${dayGroup.dateStr} ${dayGroup.dayOfWeekStr}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (dayGroup.totalExpenseCents > 0) {
                                            Text(
                                                text = "支 ¥${Money.formatCents(dayGroup.totalExpenseCents)}",
                                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (dayGroup.totalIncomeCents > 0) {
                                            Text(
                                                text = "收 ¥${Money.formatCents(dayGroup.totalIncomeCents)}",
                                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            recordCardItems(dayGroup.records, dividerIndent = 68.dp) { record ->
                                RecordRowItem(
                                    record = record,
                                    showDatePrefix = false,
                                    showAccountBadge = page.accountModeEnabled,
                                    onClick = { onNavigateToAddRecord(record.id) },
                                    onLongClick = { selectedRecordForAction = record }
                                )
                            }
                        }
                    }
                } else if (useMixedAmountList) {
                    // 混合模式金额排序：流水与转账统一按金额严格排列，每条附带日期
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp)
                    ) {
                        timelineCardItems(
                            items = page.sortedTimelineEntries,
                            key = { it.stableKey },
                            dividerIndent = 68.dp
                        ) { entry ->
                            when (entry) {
                                is HomeTimelineEntry.RecordEntry -> {
                                    RecordRowItem(
                                        record = entry.record,
                                        showDatePrefix = true,
                                        showAccountBadge = true,
                                        onClick = { onNavigateToAddRecord(entry.record.id) },
                                        onLongClick = { selectedRecordForAction = entry.record }
                                    )
                                }
                                is HomeTimelineEntry.TransferEntry -> {
                                    HomeTransferRowItem(
                                        transfer = entry.transfer,
                                        showDatePrefix = true,
                                        onClick = { editingTransfer = entry.transfer }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // 金额排序模式：单卡按金额严格排列，每条附带日期
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp)
                    ) {
                        recordCardItems(sortedRecords, dividerIndent = 68.dp) { record ->
                            RecordRowItem(
                                record = record,
                                showDatePrefix = true,
                                showAccountBadge = page.accountModeEnabled,
                                onClick = { onNavigateToAddRecord(record.id) },
                                onLongClick = { selectedRecordForAction = record }
                            )
                        }
                    }
                }
            }
        }
    }

    // 长按操作弹窗（直接展示该笔流水摘要，省去引导废话）
    selectedRecordForAction?.let { record ->
        AlertDialog(
            shape = RoundedCornerShape(20.dp),
            onDismissRequest = { selectedRecordForAction = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryAvatar(
                        categoryName = record.categoryName,
                        parentCategoryName = record.parentCategoryName,
                        fallbackEmoji = record.categoryIcon,
                        colorArgb = record.categoryColor,
                        size = 36.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (record.parentCategoryName != null) {
                                "${record.parentCategoryName} · ${record.categoryName}"
                            } else {
                                record.categoryName
                            },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = DateRange.formatDate(record.occurredAt) +
                                if (record.note.isNotEmpty()) " · ${record.note}" else "",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoneyText(
                        amountCents = record.amountCents,
                        type = record.type,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (record.type == RecordType.EXPENSE) {
                        val copyContext = LocalContext.current.applicationContext
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                                .appleClickable(role = Role.Button, pressedScale = 0.96f) {
                                    val title = record.note.trim().ifEmpty { record.categoryName }
                                    selectedRecordForAction = null
                                    screenScope.launch {
                                        ServiceLocator.durableController.addCopyFromRecord(
                                            suggestedName = title,
                                            amountCents = record.amountCents,
                                            occurredAtMillis = record.occurredAt,
                                            note = record.note
                                        )
                                        Toast.makeText(copyContext, "已加入耐用品", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "加入耐用品",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = record.id
                        selectedRecordForAction = null
                        onNavigateToAddRecord(id)
                    }
                ) {
                    Text("编辑", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            screenScope.launch {
                                if (!viewModel.deleteRecord(record)) {
                                    Toast.makeText(context, "流水已变更或删除，请重新确认", Toast.LENGTH_SHORT).show()
                                }
                            }
                            selectedRecordForAction = null
                        }
                    ) {
                        Text("删除", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(onClick = { selectedRecordForAction = null }) {
                        Text("取消")
                    }
                }
            }
        )
    }

    editingTransfer?.let { tr ->
        val transferAccounts = uiState.allAccountsWithBalance.filter {
            !it.account.archived ||
                it.account.id == tr.fromAccountId ||
                it.account.id == tr.toAccountId
        }
        TransferDialog(
            accounts = transferAccounts,
            editingTransfer = tr,
            onDismiss = { editingTransfer = null },
            onSave = { transferId, fromId, toId, amountCents, feeCents, occurredAt, note ->
                viewModel.saveTransfer(transferId, fromId, toId, amountCents, feeCents, occurredAt, note, tr)
                Toast.makeText(context, "已保存", Toast.LENGTH_SHORT).show()
            },
            onDelete = { transfer ->
                viewModel.deleteTransfer(transfer)
                Toast.makeText(context, "已删除", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun HomeTopActionIcon(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit
) {
    // 纯净无框图标，保留 44dp 舒适触控热区，去除外框视觉噪音
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
            .clip(CircleShape)
            .appleClickable(role = Role.Button, pressedScale = 0.90f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = iconRes),
            contentDescription = contentDescription,
            modifier = Modifier.size(23.dp),
            contentScale = ContentScale.Fit
        )
    }
}

@Composable
private fun IdentityProfileStrip(
    uiState: ListUiState,
    onClick: () -> Unit
) {
    val profile = uiState.userProfile
    val teaColors = LocalTeaColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(MaterialTheme.colorScheme.outlineVariant)
        )
        Spacer(modifier = Modifier.height(10.dp))
        when (profile.mode) {
            UserIdentityMode.UNSET -> Unit
            UserIdentityMode.STUDENT -> {
                val status = SalaryCalculator.calculateStudentStatus(
                    allowanceCents = profile.monthlyAllowanceCents,
                    spentCents = uiState.monthExpenseCents,
                    targetYearMonth = uiState.currentYearMonth
                )
                val usedRatio = if (status.allowanceCents > 0L) {
                    (status.spentCents.toFloat() / status.allowanceCents).coerceIn(0f, 1f)
                } else 0f
                val barColor = when {
                    status.remainingCents < 0L -> teaColors.budgetOver
                    usedRatio >= 0.8f -> teaColors.budgetWarning
                    else -> teaColors.budgetSafe
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .appleClickable(role = Role.Button, pressedScale = 0.98f) { onClick() }
                        .padding(vertical = 2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_art_mode_student),
                                contentDescription = "学生模式",
                                modifier = Modifier.size(18.dp),
                                contentScale = ContentScale.Fit
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (status.remainingCents >= 0L) {
                                    "余 ¥${Money.formatCents(status.remainingCents)}"
                                } else {
                                    "超 ¥${Money.formatCents(-status.remainingCents)}"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Medium,
                                color = if (status.remainingCents >= 0L) MaterialTheme.colorScheme.onSurface else teaColors.budgetOver
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (status.remainingDays > 0) {
                                    "日均 ¥${Money.formatCents(status.dailyAvailableCents)}"
                                } else {
                                    "本月已结"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                Icons.Default.ChevronRight,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(usedRatio)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(barColor)
                        )
                    }
                }
            }
            UserIdentityMode.CAREER -> {
                val breakdown = SalaryCalculator.calculate(profile)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .appleClickable(role = Role.Button, pressedScale = 0.98f) { onClick() }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_art_mode_career),
                            contentDescription = "职场模式",
                            modifier = Modifier.size(18.dp),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "实发 ¥${Money.formatCents(breakdown.netSalaryCents)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "扣 ¥${Money.formatCents(breakdown.totalSocialAndFundCents + breakdown.personalTaxCents + breakdown.otherDeductionCents)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RecordRowItem(
    record: RecordWithCategoryAndTags,
    showDatePrefix: Boolean,
    showAccountBadge: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .appleCombinedClickable(
                pressedScale = 0.985f,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryAvatar(
            categoryName = record.categoryName,
            parentCategoryName = record.parentCategoryName,
            fallbackEmoji = record.categoryIcon,
            colorArgb = record.categoryColor,
            size = 40.dp
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (record.parentCategoryName != null) {
                    "${record.parentCategoryName} · ${record.categoryName}"
                } else {
                    record.categoryName
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.1).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val showAccount = showAccountBadge && !record.accountName.isNullOrBlank()
            val metaText = buildList {
                if (showAccount) add(record.accountName.orEmpty())
                if (showDatePrefix) add(DateRange.formatDate(record.occurredAt))
                if (record.note.isNotEmpty()) add(record.note)
            }.joinToString(" · ")
            if (metaText.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        MoneyText(
            amountCents = record.amountCents,
            type = record.type,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun HomeTransferRowItem(
    transfer: TransferWithAccountNames,
    showDatePrefix: Boolean = false,
    onClick: () -> Unit
) {
    val teaColors = LocalTeaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .appleClickable(pressedScale = 0.985f, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(teaColors.iconMint),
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${transfer.fromAccountName} → ${transfer.toAccountName}",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val feeText = if (transfer.feeCents > 0L) "手续费 ¥${Money.formatCents(transfer.feeCents)}" else ""
            val dateText = if (showDatePrefix) DateRange.formatDate(transfer.occurredAt) else ""
            val sub = listOf(dateText, feeText, transfer.note).filter { it.isNotBlank() }.joinToString(" · ")
            if (sub.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = "¥${Money.formatCents(transfer.amountCents)}",
            style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
