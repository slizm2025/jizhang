package com.example.jizhang.ui.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.R
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.ui.common.AccountInlineIcon
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleDropdownMenu
import com.example.jizhang.ui.common.AppleDropdownMenuItem
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.CategoryAvatar
import com.example.jizhang.ui.common.CategoryInlineIcon
import com.example.jizhang.ui.common.EmptyLedgerIllustration
import com.example.jizhang.ui.common.MoneyText
import com.example.jizhang.ui.common.TeaDatePickerDialog
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.common.recordCardItems
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money
import com.example.jizhang.util.RecordSortOrder
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    onNavigateBack: () -> Unit,
    onNavigateToEditRecord: (Long) -> Unit,
    initialCategoryId: Long? = null,
    initialType: Int? = null,
    initialFrom: Long? = null,
    initialTo: Long? = null,
    initialLedgerId: Long? = null,
    initialKeyword: String? = null,
    initialAccountId: Long? = null,
    exactNote: Boolean = false
) {
    val viewModel: SearchViewModel = viewModel(
        factory = object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return SearchViewModel(
                    initialCategoryId = initialCategoryId,
                    initialType = initialType,
                    initialFrom = initialFrom,
                    initialTo = initialTo,
                    initialLedgerId = initialLedgerId,
                    initialKeyword = initialKeyword,
                    exactNote = exactNote,
                    initialAccountId = initialAccountId
                ) as T
            }
        }
    )
    val uiState by viewModel.uiState.collectAsState()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshDate() }
    val filter = uiState.filter
    val queryComplete = uiState.completedQuery == filter.queryFilter()
    val context = LocalContext.current

    // 默认折叠筛选面板，聚焦搜索框与结果列表，需要时随时一键展开
    var isFilterExpanded by rememberSaveable { mutableStateOf(false) }
    var showSortDropdown by remember { mutableStateOf(false) }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var pendingRangeStartDate by remember { mutableStateOf<LocalDate?>(null) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (isFilterExpanded) 180f else 0f,
        label = "filterChevron"
    )

    fun showCustomRangePicker() {
        showStartDatePicker = true
    }

    if (showStartDatePicker) {
        val initialStart = filter.from?.let {
            Instant.ofEpochMilli(it).atZone(DateRange.zoneId).toLocalDate()
        } ?: LocalDate.now(DateRange.zoneId)
        TeaDatePickerDialog(
            initialDate = initialStart,
            title = "开始日期",
            onDismiss = { showStartDatePicker = false },
            onConfirm = { pickedFrom ->
                showStartDatePicker = false
                pendingRangeStartDate = pickedFrom
            }
        )
    }

    pendingRangeStartDate?.let { fromDate ->
        val initialEnd = filter.to?.let { DateRange.toInclusiveLocalDate(it) } ?: fromDate
        TeaDatePickerDialog(
            initialDate = initialEnd,
            title = "结束日期",
            onDismiss = { pendingRangeStartDate = null },
            onConfirm = { pickedTo ->
                pendingRangeStartDate = null
                viewModel.updateCustomDateRange(fromDate, pickedTo)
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
                        "搜索",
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
                    TextButton(onClick = { viewModel.clearFilters() }) {
                        Text("重置", fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
        ) {
            // 搜索框
            OutlinedTextField(
                value = filter.keyword,
                onValueChange = { viewModel.updateKeyword(it) },
                placeholder = { Text("备注 / 分类", fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                trailingIcon = {
                    if (filter.keyword.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateKeyword("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "清除")
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 筛选折叠控制条 + 排序切换按钮
            val activeCount = filter.activeFilterCount()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            if (activeCount > 0 || isFilterExpanded) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        )
                        .border(
                            0.75.dp,
                            if (activeCount > 0 || isFilterExpanded) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                            RoundedCornerShape(11.dp)
                        )
                        .appleClickable(role = Role.Button, pressedScale = 0.96f) {
                            isFilterExpanded = !isFilterExpanded
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = if (activeCount > 0 || isFilterExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (activeCount > 0) "筛选 · $activeCount" else "筛选",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (activeCount > 0 || isFilterExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        Icons.Default.KeyboardArrowDown,
                        contentDescription = if (isFilterExpanded) "收起筛选" else "展开筛选",
                        modifier = Modifier
                            .size(16.dp)
                            .rotate(chevronRotation),
                        tint = if (activeCount > 0 || isFilterExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // 排序切换胶囊
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(11.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(
                                0.75.dp,
                                if (filter.sortOrder != RecordSortOrder.TIME_DESC) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                RoundedCornerShape(11.dp)
                            )
                            .appleClickable(role = Role.DropdownList, pressedScale = 0.96f) {
                                showSortDropdown = true
                            }
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Sort,
                            contentDescription = "排序",
                            modifier = Modifier.size(15.dp),
                            tint = if (filter.sortOrder != RecordSortOrder.TIME_DESC) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = filter.sortOrder.shortLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (filter.sortOrder != RecordSortOrder.TIME_DESC) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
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
                                isSelected = filter.sortOrder == order,
                                onClick = {
                                    viewModel.updateSortOrder(order)
                                    showSortDropdown = false
                                }
                            )
                        }
                    }
                }
            }

            // 折叠态已选条件摘要条
            AnimatedVisibility(
                visible = !isFilterExpanded && activeCount > 0,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                val activeTags = buildActiveFilterSummary(uiState)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    activeTags.forEach { tag ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                                .appleClickable(pressedScale = 0.96f) { isFilterExpanded = true }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = tag,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // 可折叠筛选面板卡片
            AnimatedVisibility(
                visible = isFilterExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                AppleCard(
                    modifier = Modifier.padding(top = 10.dp),
                    cornerRadius = 16.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 日期筛选
                        FilterSectionLabel("日期")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                DatePreset.ALL to "全部",
                                DatePreset.TODAY to "今天",
                                DatePreset.WEEK to "本周",
                                DatePreset.MONTH to "本月"
                            ).forEach { (preset, label) ->
                                SearchFilterChip(
                                    label = label,
                                    selected = filter.datePreset == preset,
                                    onClick = { viewModel.updateDatePreset(preset) }
                                )
                            }
                            SearchFilterChip(
                                label = if (filter.datePreset == DatePreset.CUSTOM && filter.from != null && filter.to != null) {
                                    DateRange.formatInclusiveRange(filter.from, filter.to)
                                } else {
                                    "自定义"
                                },
                                selected = filter.datePreset == DatePreset.CUSTOM,
                                onClick = { showCustomRangePicker() }
                            )
                        }

                        // 收支类型
                        FilterSectionLabel("类型")
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                Pair("全部", null),
                                Pair("支出", RecordType.EXPENSE),
                                Pair("收入", RecordType.INCOME),
                                Pair("不计入", RecordType.EXCLUDE)
                            ).forEach { (label, typeVal) ->
                                SearchFilterChip(
                                    label = label,
                                    selected = filter.type == typeVal,
                                    onClick = { viewModel.updateType(typeVal) }
                                )
                            }
                        }

                        // 金额区间
                        FilterSectionLabel("金额")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactAmountField(
                                value = filter.minAmountStr,
                                placeholder = "最低",
                                onValueChange = { input ->
                                    val clean = input.filter { it.isDigit() || it == '.' }
                                    if (clean.count { it == '.' } <= 1) viewModel.updateMinAmount(clean)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            CompactAmountField(
                                value = filter.maxAmountStr,
                                placeholder = "最高",
                                onValueChange = { input ->
                                    val clean = input.filter { it.isDigit() || it == '.' }
                                    if (clean.count { it == '.' } <= 1) viewModel.updateMaxAmount(clean)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // 分类筛选
                        val activeCategories = uiState.categories
                        val primaryCategories = activeCategories.filter {
                            it.parentId == null && (filter.type == null || RecordType.acceptsCategory(filter.type, it.type))
                        }
                        if (primaryCategories.isNotEmpty()) {
                            FilterSectionLabel("分类")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val isAllSelected = filter.primaryCategoryId == null && filter.categoryId == null
                                SearchFilterChip(
                                    label = "全部",
                                    selected = isAllSelected,
                                    onClick = { viewModel.updatePrimaryCategoryId(null) },
                                    fontSize = 12.sp
                                )
                                primaryCategories.forEach { primaryCat ->
                                    val isSelected = filter.primaryCategoryId == primaryCat.id
                                    SearchFilterChip(
                                        label = primaryCat.name,
                                        selected = isSelected,
                                        onClick = { viewModel.updatePrimaryCategoryId(if (isSelected) null else primaryCat.id) },
                                        fontSize = 12.sp,
                                        leadingIcon = {
                                            CategoryInlineIcon(
                                                categoryName = primaryCat.name,
                                                fallbackEmoji = primaryCat.icon,
                                                size = 16.dp
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        val subCategories = if (filter.primaryCategoryId != null) {
                            activeCategories.filter { it.parentId == filter.primaryCategoryId }
                        } else emptyList()

                        if (subCategories.isNotEmpty()) {
                            val primaryName = activeCategories.find { it.id == filter.primaryCategoryId }?.name
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                subCategories.forEach { subCat ->
                                    val isSelected = filter.categoryId == subCat.id
                                    SearchFilterChip(
                                        label = subCat.name,
                                        selected = isSelected,
                                        onClick = { viewModel.updateCategoryId(if (isSelected) null else subCat.id) },
                                        fontSize = 11.sp,
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        leadingIcon = {
                                            CategoryInlineIcon(
                                                categoryName = subCat.name,
                                                parentCategoryName = primaryName,
                                                fallbackEmoji = subCat.icon,
                                                size = 15.dp
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        if (uiState.accountModeEnabled || filter.accountId != null) {
                            FilterSectionLabel("账户")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SearchFilterChip(
                                    label = "全部",
                                    selected = filter.accountId == null,
                                    onClick = { viewModel.updateAccountId(null) },
                                    fontSize = 12.sp
                                )
                                SearchFilterChip(
                                    label = "未关联",
                                    selected = filter.accountId == -1L,
                                    onClick = { viewModel.updateAccountId(if (filter.accountId == -1L) null else -1L) },
                                    fontSize = 12.sp
                                )
                                uiState.accounts.forEach { acct ->
                                    val isSelected = filter.accountId == acct.id
                                    SearchFilterChip(
                                        label = if (acct.archived) "${acct.name}(归档)" else acct.name,
                                        selected = isSelected,
                                        onClick = { viewModel.updateAccountId(if (isSelected) null else acct.id) },
                                        fontSize = 12.sp,
                                        leadingIcon = {
                                            AccountInlineIcon(
                                                icon = acct.icon,
                                                name = acct.name,
                                                size = 15.dp
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        if (uiState.tags.isNotEmpty()) {
                            FilterSectionLabel("标签")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                uiState.tags.forEach { tag ->
                                    val isSelected = filter.tagId == tag.id
                                    SearchFilterChip(
                                        label = "#${tag.name}",
                                        selected = isSelected,
                                        onClick = { viewModel.updateTagId(if (isSelected) null else tag.id) },
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 命中统计摘要栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (queryComplete) "${uiState.results.size} 笔" else "查询中…",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (uiState.totalExpenseCents > 0L) {
                        Text(
                            text = "支 ¥${Money.formatCents(uiState.totalExpenseCents)}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (uiState.totalIncomeCents > 0L) {
                        Text(
                            text = "收 ¥${Money.formatCents(uiState.totalIncomeCents)}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (uiState.results.isEmpty() && !queryComplete) return@Column
            if (uiState.results.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyLedgerIllustration(
                        title = "无匹配记录",
                        imageSize = 126.dp,
                        imageRes = R.drawable.illus_search_empty
                    )
                }
            } else if (filter.sortOrder == RecordSortOrder.TIME_DESC) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    uiState.dayGroups.forEach { dayGroup ->
                        item(key = "header_${dayGroup.dateKey}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${dayGroup.dateStr} ${dayGroup.dayOfWeekStr}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (dayGroup.totalExpenseCents > 0) {
                                        Text(
                                            text = "支 ¥${Money.formatCents(dayGroup.totalExpenseCents)}",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (dayGroup.totalIncomeCents > 0) {
                                        Text(
                                            text = "收 ¥${Money.formatCents(dayGroup.totalIncomeCents)}",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "group_${dayGroup.dateKey}") {
                            AppleCard(modifier = Modifier.padding(bottom = 8.dp)) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    dayGroup.records.forEachIndexed { index, record ->
                                        SearchRecordRow(
                                            record = record,
                                            showDatePrefix = false,
                                            showAccountBadge = uiState.accountModeEnabled,
                                            onClick = { onNavigateToEditRecord(record.id) }
                                        )
                                        if (index < dayGroup.records.lastIndex) {
                                            AppleListDivider(startIndent = 66.dp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // 按金额排序：跨日全局排序展示
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    recordCardItems(uiState.results, dividerIndent = 66.dp) { record ->
                        SearchRecordRow(
                            record = record,
                            showDatePrefix = true,
                            showAccountBadge = uiState.accountModeEnabled,
                            onClick = { onNavigateToEditRecord(record.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterSectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun CompactAmountField(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .border(
                0.75.dp,
                MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SearchRecordRow(
    record: RecordWithCategoryAndTags,
    showDatePrefix: Boolean,
    showAccountBadge: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .appleClickable(pressedScale = 0.98f) { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryAvatar(
            categoryName = record.categoryName,
            parentCategoryName = record.parentCategoryName,
            fallbackEmoji = record.categoryIcon,
            colorArgb = record.categoryColor,
            size = 38.dp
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
            val subtitle = buildString {
                if (showDatePrefix) {
                    append(DateRange.formatDate(record.occurredAt))
                    if (record.note.isNotEmpty()) append(" · ")
                }
                if (record.note.isNotEmpty()) append(record.note)
            }
            val showAccount = showAccountBadge && !record.accountName.isNullOrBlank()
            if (subtitle.isNotEmpty() || showAccount) {
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (showAccount) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AccountInlineIcon(
                                icon = record.accountIcon,
                                name = record.accountName,
                                size = 12.dp
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = record.accountName.orEmpty(),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (subtitle.isNotEmpty()) {
                        Text(
                            text = subtitle,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        MoneyText(
            amountCents = record.amountCents,
            type = record.type,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun buildActiveFilterSummary(uiState: SearchUiState): List<String> {
    val f = uiState.filter
    val list = mutableListOf<String>()
    when (f.datePreset) {
        DatePreset.TODAY -> list.add("今天")
        DatePreset.WEEK -> list.add("本周")
        DatePreset.MONTH -> list.add("本月")
        DatePreset.CUSTOM -> if (f.from != null && f.to != null) {
            list.add(DateRange.formatInclusiveRange(f.from, f.to))
        }
        DatePreset.ALL -> Unit
    }
    when (f.type) {
        RecordType.EXPENSE -> list.add("支出")
        RecordType.INCOME -> list.add("收入")
        RecordType.EXCLUDE -> list.add("不计入")
    }
    val targetCatId = f.categoryId ?: f.primaryCategoryId
    if (targetCatId != null) {
        uiState.categories.find { it.id == targetCatId }?.let {
            list.add(it.name)
        }
    }
    if (f.tagId != null) {
        uiState.tags.find { it.id == f.tagId }?.let { list.add("#${it.name}") }
    }
    if (f.minAmountStr.isNotBlank() || f.maxAmountStr.isNotBlank()) {
        val minLabel = f.minAmountStr.ifBlank { "0" }
        val maxLabel = f.maxAmountStr.ifBlank { "∞" }
        list.add("¥$minLabel ~ ¥$maxLabel")
    }
    return list
}

@Composable
private fun SearchFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    fontSize: TextUnit = 12.sp,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor: Color = MaterialTheme.colorScheme.primary,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        leadingIcon = leadingIcon,
        shape = RoundedCornerShape(10.dp),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = Color.Transparent,
            selectedBorderColor = Color.Transparent
        ),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            selectedContainerColor = selectedContainerColor
        ),
        label = {
            Text(
                label,
                fontSize = fontSize,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) selectedLabelColor else MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        modifier = Modifier.height(32.dp)
    )
}
