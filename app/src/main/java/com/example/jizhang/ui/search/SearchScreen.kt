package com.example.jizhang.ui.search

import android.app.DatePickerDialog
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.MoneyText
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money
import java.time.LocalDate
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    onNavigateBack: () -> Unit,
    onNavigateToEditRecord: (Long) -> Unit,
    initialCategoryId: Long? = null,
    initialType: Int? = null,
    initialFrom: Long? = null,
    initialTo: Long? = null,
    initialLedgerId: Long? = null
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
                    initialLedgerId = initialLedgerId
                ) as T
            }
        }
    )
    val uiState by viewModel.uiState.collectAsState()
    val filter = uiState.filter
    val context = LocalContext.current

    fun showCustomRangePicker() {
        val startCal = Calendar.getInstance()
        filter.from?.let { startCal.timeInMillis = it }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val fromDate = LocalDate.of(year, month + 1, dayOfMonth)
                val endCal = Calendar.getInstance()
                if (filter.to != null) {
                    val inclusiveEnd = DateRange.toInclusiveLocalDate(filter.to)
                    endCal.set(inclusiveEnd.year, inclusiveEnd.monthValue - 1, inclusiveEnd.dayOfMonth)
                } else {
                    endCal.set(year, month, dayOfMonth)
                }
                DatePickerDialog(
                    context,
                    { _, endYear, endMonth, endDay ->
                        val toDate = LocalDate.of(endYear, endMonth + 1, endDay)
                        viewModel.updateCustomDateRange(fromDate, toDate)
                    },
                    endCal.get(Calendar.YEAR),
                    endCal.get(Calendar.MONTH),
                    endCal.get(Calendar.DAY_OF_MONTH)
                ).apply {
                    setTitle("结束日期")
                }.show()
            },
            startCal.get(Calendar.YEAR),
            startCal.get(Calendar.MONTH),
            startCal.get(Calendar.DAY_OF_MONTH)
        ).apply {
            setTitle("开始日期")
        }.show()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = { Text("搜索与筛选", fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp) },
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
            OutlinedTextField(
                value = filter.keyword,
                onValueChange = { viewModel.updateKeyword(it) },
                placeholder = { Text("搜索备注或金额...", fontSize = 14.sp) },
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
                    unfocusedBorderColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                ),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "日期",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    Pair("全部类型", null),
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

            val activeCategories = uiState.categories
            val primaryCategories = activeCategories.filter { it.parentId == null && (filter.type == null || it.type == filter.type) }
            if (primaryCategories.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isAllSelected = filter.primaryCategoryId == null && filter.categoryId == null
                    SearchFilterChip(
                        label = "全部分类",
                        selected = isAllSelected,
                        onClick = { viewModel.updatePrimaryCategoryId(null) },
                        fontSize = 12.sp
                    )
                    primaryCategories.forEach { primaryCat ->
                        val isSelected = filter.primaryCategoryId == primaryCat.id
                        SearchFilterChip(
                            label = "${primaryCat.icon} ${primaryCat.name}",
                            selected = isSelected,
                            onClick = { viewModel.updatePrimaryCategoryId(if (isSelected) null else primaryCat.id) },
                            fontSize = 12.sp
                        )
                    }
                }
            }

            val subCategories = if (filter.primaryCategoryId != null) {
                activeCategories.filter { it.parentId == filter.primaryCategoryId }
            } else emptyList()

            if (subCategories.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    subCategories.forEach { subCat ->
                        val isSelected = filter.categoryId == subCat.id
                        SearchFilterChip(
                            label = "${subCat.icon} ${subCat.name}",
                            selected = isSelected,
                            onClick = { viewModel.updateCategoryId(if (isSelected) null else subCat.id) },
                            fontSize = 11.sp,
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            if (uiState.tags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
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

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "找到 ${uiState.results.size} 条记录",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (uiState.dayGroups.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("无匹配流水记录", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    uiState.dayGroups.forEach { dayGroup ->
                        item(key = "header_${dayGroup.dateKey}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${dayGroup.dateStr} ${dayGroup.dayOfWeekStr}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row {
                                    if (dayGroup.totalExpenseCents > 0) {
                                        Text(
                                            text = "支: ¥${Money.formatCents(dayGroup.totalExpenseCents)}  ",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (dayGroup.totalIncomeCents > 0) {
                                        Text(
                                            text = "收: ¥${Money.formatCents(dayGroup.totalIncomeCents)}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        itemsIndexed(
                            items = dayGroup.records,
                            key = { _, record -> "record_${record.id}" }
                        ) { index, record ->
                            val isFirst = index == 0
                            val isLast = index == dayGroup.records.lastIndex
                            val shape = RoundedCornerShape(
                                topStart = if (isFirst) 20.dp else 0.dp,
                                topEnd = if (isFirst) 20.dp else 0.dp,
                                bottomStart = if (isLast) 20.dp else 0.dp,
                                bottomEnd = if (isLast) 20.dp else 0.dp
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = if (isLast) 8.dp else 0.dp)
                                    .clip(shape)
                                    .background(MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .appleClickable(pressedScale = 0.98f) { onNavigateToEditRecord(record.id) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(Color(record.categoryColor).copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(record.categoryIcon, fontSize = 18.sp)
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (record.parentCategoryName != null) {
                                                "${record.parentCategoryName} - ${record.categoryName}"
                                            } else {
                                                record.categoryName
                                            },
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = (-0.2).sp
                                        )
                                        if (record.note.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = record.note,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }

                                    MoneyText(
                                        amountCents = record.amountCents,
                                        type = record.type,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                if (!isLast) {
                                    AppleListDivider(startIndent = 66.dp)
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
private fun SearchFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    fontSize: TextUnit = 13.sp,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor: Color = MaterialTheme.colorScheme.primary
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = Color.Transparent,
            selectedBorderColor = Color.Transparent
        ),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            selectedContainerColor = selectedContainerColor
        ),
        label = {
            Text(
                label,
                fontSize = fontSize,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) selectedLabelColor else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    )
}
