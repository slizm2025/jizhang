package com.example.jizhang.ui.list

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.ui.common.AnimatedAmountDisplay
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleDropdownMenu
import com.example.jizhang.ui.common.AppleDropdownMenuItem
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.LocalReducedMotion
import com.example.jizhang.ui.common.MoneyText
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun RecordListScreen(
    onNavigateToAddRecord: (Long?) -> Unit,
    onNavigateToStats: () -> Unit,
    onNavigateToBudget: () -> Unit,
    onNavigateToLedgerManage: () -> Unit,
    onNavigateToCategoryManage: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    viewModel: ListViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val isReducedMotion = LocalReducedMotion.current
    var showLedgerDropdown by remember { mutableStateOf(false) }
    var showMonthPicker by remember { mutableStateOf(false) }
    var selectedRecordForAction by remember { mutableStateOf<RecordWithCategoryAndTags?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .appleClickable(role = Role.DropdownList, pressedScale = 0.95f) { showLedgerDropdown = true }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val currentLedger = uiState.ledgers.find { it.id == uiState.currentLedgerId }
                        Text(
                            text = if (uiState.currentLedgerId == null) "全部账本" else "${currentLedger?.icon ?: "📖"} ${currentLedger?.name ?: "账本"}",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.2).sp
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = "切换账本",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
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
                                    icon = ledger.icon,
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
                    IconButton(onClick = onNavigateToSearch) {
                        Icon(Icons.Default.Search, contentDescription = "搜索", tint = MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = onNavigateToStats) {
                        Icon(Icons.Default.BarChart, contentDescription = "统计分析", tint = MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "设置与备份", tint = MaterialTheme.colorScheme.onSurface)
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onNavigateToAddRecord(null) },
                containerColor = MaterialTheme.colorScheme.primary,
                shape = CircleShape,
                modifier = Modifier.shadow(elevation = 6.dp, shape = CircleShape)
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = "记一笔",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // 超期未备份提醒横幅
            AnimatedVisibility(
                visible = uiState.showBackupBanner,
                enter = if (isReducedMotion) fadeIn() else fadeIn() + slideInVertically(),
                exit = fadeOut()
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = "未备份警告",
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (uiState.unbackedDays == 0) "尚未备份过数据，建议立即备份" else "已 ${uiState.unbackedDays} 天未备份数据，建议立即备份",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onNavigateToSettings) {
                            Text("去备份", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Apple 设计语言月度概览大卡片
            AppleCard(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    // 顶部：月份选择与预算快捷入口
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                .appleClickable(role = Role.DropdownList, pressedScale = 0.95f) { showMonthPicker = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = DateRange.formatYearMonthDisplay(uiState.currentYearMonth),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(4.dp))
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
                                DateRange.getRecentMonths(12).forEach { ym ->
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
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                                .appleClickable(role = Role.Button, pressedScale = 0.95f) { onNavigateToBudget() }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "分类预算 >",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Apple 风格排版：突出大字展示本月支出
                    Text(
                        text = "本月总支出 (元)",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = "¥",
                            fontSize = 22.sp,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 3.dp, end = 3.dp)
                        )
                        AnimatedAmountDisplay(
                            amountCents = uiState.monthExpenseCents,
                            fontSize = 36.sp,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            letterSpacing = (-0.6).sp
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 次级信息：内嵌双列小卡片（本月收入 & 本月结余）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // 收入小卡片
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Column {
                                Text(
                                    text = "本月收入",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                MoneyText(
                                    amountCents = uiState.monthIncomeCents,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    showSign = false
                                )
                            }
                        }

                        // 结余小卡片
                        val balance = uiState.monthIncomeCents - uiState.monthExpenseCents
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Column {
                                Text(
                                    text = "月结余",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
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
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Apple 弹簧触感「记一笔」大胶囊按钮
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .shadow(2.dp, RoundedCornerShape(16.dp))
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .appleClickable(role = Role.Button, pressedScale = 0.96f) { onNavigateToAddRecord(null) },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "记一笔",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                letterSpacing = (-0.2).sp
                            )
                        }
                    }
                }
            }

            // 流水列表按日分组（支持月份切换时的流畅内容淡入淡出与轻量位移）
            val isReducedMotion = LocalReducedMotion.current
            AnimatedContent(
                targetState = uiState.dayGroups,
                transitionSpec = {
                    if (isReducedMotion) {
                        fadeIn(tween(200)).togetherWith(fadeOut(tween(150)))
                    } else {
                        (fadeIn(animationSpec = tween(280, easing = CubicBezierEasing(0.16f, 1.0f, 0.3f, 1.0f))) +
                            slideInVertically(
                                initialOffsetY = { 30 },
                                animationSpec = tween(280, easing = CubicBezierEasing(0.16f, 1.0f, 0.3f, 1.0f))
                            )).togetherWith(
                            fadeOut(animationSpec = tween(180)) +
                                slideOutVertically(
                                    targetOffsetY = { -20 },
                                    animationSpec = tween(180)
                                )
                        )
                    }
                },
                modifier = Modifier.fillMaxSize(),
                label = "RecordListMonthTransition"
            ) { dayGroups ->
                if (dayGroups.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "本月暂无记账记录，点击「+」开始记账吧",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 15.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp)
                    ) {
                        dayGroups.forEach { dayGroup ->
                            // 日期分组 Header
                            item(key = "header_${dayGroup.dateStr}") {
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
                                        .offset(y = if (isFirst) 0.dp else (-1).dp)
                                        .padding(bottom = if (isLast) 8.dp else 0.dp)
                                        .clip(shape)
                                        .background(MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(
                                                onClick = { onNavigateToAddRecord(record.id) },
                                                onLongClick = { selectedRecordForAction = record }
                                            )
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(Color(record.categoryColor).copy(alpha = 0.18f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(record.categoryIcon, fontSize = 20.sp)
                                        }

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (record.parentCategoryName != null) "${record.parentCategoryName} - ${record.categoryName}" else record.categoryName,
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
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    if (!isLast) {
                                        AppleListDivider(startIndent = 68.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 长按菜单弹窗
    selectedRecordForAction?.let { record ->
        AlertDialog(
            shape = RoundedCornerShape(20.dp),
            onDismissRequest = { selectedRecordForAction = null },
            title = { Text("流水操作", fontWeight = FontWeight.Bold) },
            text = { Text("请选择需要对该笔流水进行的操作：") },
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
                            viewModel.deleteRecord(record.id)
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
}
