package com.example.jizhang.ui.budget

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.R
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleDropdownMenu
import com.example.jizhang.ui.common.AppleDropdownMenuItem
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.AppleSectionHeader
import com.example.jizhang.ui.common.AppleSegmentedControl
import com.example.jizhang.ui.common.CategoryAvatar
import com.example.jizhang.ui.common.CategoryInlineIcon
import com.example.jizhang.ui.common.EmptyLedgerIllustration
import com.example.jizhang.ui.common.LedgerInlineIcon
import com.example.jizhang.ui.common.LocalReducedMotion
import com.example.jizhang.ui.common.TopBarScrollDivider
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.theme.LocalTeaColors
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetScreen(
    onNavigateBack: () -> Unit,
    viewModel: BudgetViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var showMonthDropdown by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showLedgerDropdown by remember { mutableStateOf(false) }
    var editingCategoryBudget by remember { mutableStateOf<BudgetCategoryItem?>(null) }
    val isReducedMotion = LocalReducedMotion.current
    val listState = rememberLazyListState()
    val teaColors = LocalTeaColors.current

    val animProgress = remember { Animatable(0f) }
    LaunchedEffect(uiState.selectedYearMonth, uiState.currentLedgerId, isReducedMotion) {
        if (isReducedMotion) {
            animProgress.snapTo(1f)
        } else {
            animProgress.snapTo(0f)
            animProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "分类预算",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .appleClickable(role = Role.DropdownList, pressedScale = 0.94f) { showLedgerDropdown = true }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (uiState.currentLedgerId != null) {
                                    val cur = uiState.ledgers.find { it.id == uiState.currentLedgerId }
                                    LedgerInlineIcon(
                                        ledgerName = cur?.name,
                                        fallbackEmoji = cur?.icon ?: "📖",
                                        size = 15.dp
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = if (uiState.currentLedgerId == null) "全部账本" else uiState.ledgers.find { it.id == uiState.currentLedgerId }?.name ?: "账本",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = "切换账本",
                                    modifier = Modifier.size(15.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                AppleDropdownMenu(expanded = showLedgerDropdown, onDismissRequest = { showLedgerDropdown = false }) {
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
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    }
                )
                TopBarScrollDivider(visible = listState.canScrollBackward)
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(18.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "设置预算", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(26.dp))
            }
        }
    ) { paddingValues ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 月份选择
            item {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .appleClickable(role = Role.DropdownList, pressedScale = 0.94f) { showMonthDropdown = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = DateRange.formatYearMonthDisplay(uiState.selectedYearMonth),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "切换月份", modifier = Modifier.size(16.dp))

                    AppleDropdownMenu(
                        expanded = showMonthDropdown,
                        onDismissRequest = { showMonthDropdown = false }
                    ) {
                        DateRange.getRecentMonths(12).forEach { ym ->
                            AppleDropdownMenuItem(
                                text = DateRange.formatYearMonthDisplay(ym),
                                isSelected = uiState.selectedYearMonth == ym,
                                onClick = {
                                    viewModel.selectYearMonth(ym)
                                    showMonthDropdown = false
                                }
                            )
                        }
                    }
                }
            }

            // 月度总预算卡片（带 3D 预算守护盾与范围徽标，省去冗长全账本说明）
            item {
                val scopeLabel = when {
                    uiState.currentLedgerId == null -> "全局"
                    uiState.totalBudgetLedgerId == 0L -> "继承全局"
                    else -> uiState.ledgers.find { it.id == uiState.currentLedgerId }?.name ?: "账本"
                }
                AppleCard {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_budget_shield),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    contentScale = ContentScale.Fit
                                )
                                Text(
                                    "月度总预算",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = scopeLabel,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (uiState.totalBudgetCents > 0) {
                            val ratio = uiState.totalUsedCents.toFloat() / uiState.totalBudgetCents
                            val remain = uiState.totalBudgetCents - uiState.totalUsedCents
                            val color = when {
                                ratio < 0.8f -> teaColors.budgetSafe
                                ratio <= 1.0f -> teaColors.budgetWarning
                                else -> teaColors.budgetOver
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Column {
                                    Text(
                                        text = if (remain >= 0) "可用余额" else "已超支",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "¥${Money.formatCents(kotlin.math.abs(remain))}",
                                        fontSize = 28.sp,
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold,
                                        color = if (remain >= 0) MaterialTheme.colorScheme.onSurface else teaColors.budgetOver
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(color.copy(alpha = 0.14f))
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "${String.format(Locale.getDefault(), "%.0f", ratio * 100)}%",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = color
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            LinearProgressIndicator(
                                progress = { (ratio.coerceAtMost(1.0f) * animProgress.value) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = color,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "¥${Money.formatCents(uiState.totalUsedCents)} / ¥${Money.formatCents(uiState.totalBudgetCents)}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (remain >= 0) "余 ¥${Money.formatCents(remain)}" else "超 ¥${Money.formatCents(-remain)}",
                                    fontSize = 12.sp,
                                    color = if (remain >= 0) MaterialTheme.colorScheme.primary else teaColors.budgetOver,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        } else {
                            Text(
                                text = "未设置",
                                fontSize = 22.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }

            // 分类预算列表 Header
            item {
                AppleSectionHeader(title = "分类预算")
            }

            if (uiState.categoryBudgets.isEmpty()) {
                item {
                    EmptyLedgerIllustration(
                        title = "本月尚未设预算",
                        imageSize = 126.dp,
                        imageRes = R.drawable.illus_budget_empty,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                item {
                    AppleCard {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            uiState.categoryBudgets.forEachIndexed { index, b ->
                                val ratio = if (b.budgetCents > 0) b.usedCents.toFloat() / b.budgetCents else 0f
                                val remain = b.budgetCents - b.usedCents
                                val progressColor = when {
                                    ratio < 0.8f -> teaColors.budgetSafe
                                    ratio <= 1.0f -> teaColors.budgetWarning
                                    else -> teaColors.budgetOver
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .appleClickable(pressedScale = 0.985f) {
                                            editingCategoryBudget = b
                                        }
                                        .padding(16.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CategoryAvatar(
                                            categoryName = b.name,
                                            parentCategoryName = null,
                                            fallbackEmoji = b.icon,
                                            colorArgb = b.colorArgb,
                                            size = 38.dp
                                        )

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            val inherited = b.ledgerId == 0L && uiState.currentLedgerId != null
                                            Text(if (inherited) "${b.name} · 全局" else b.name,
                                                fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                "¥${Money.formatCents(b.usedCents)} / ¥${Money.formatCents(b.budgetCents)}",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(progressColor.copy(alpha = 0.13f))
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = if (remain >= 0) "余 ¥${Money.formatCents(remain)}" else "超 ¥${Money.formatCents(-remain)}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = progressColor
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    LinearProgressIndicator(
                                        progress = { (ratio.coerceAtMost(1.0f) * animProgress.value) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp)),
                                        color = progressColor,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    )
                                }
                                if (index < uiState.categoryBudgets.size - 1) {
                                    AppleListDivider(startIndent = 66.dp)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // 点击分类预算条目：快捷修改额度或删除（避免列表上裸露删除按钮误触）
    editingCategoryBudget?.let { target ->
        var editAmount by remember(target.budgetId) { mutableStateOf(Money.formatCentsPlain(target.budgetCents)) }
        AlertDialog(
            shape = RoundedCornerShape(22.dp),
            onDismissRequest = { editingCategoryBudget = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryInlineIcon(
                        categoryName = target.name,
                        fallbackEmoji = target.icon,
                        size = 20.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val scopeName = uiState.ledgers.find { it.id == target.ledgerId }?.name ?: "全局"
                    Text("$scopeName · ${target.name}预算", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                OutlinedTextField(
                    value = editAmount,
                    onValueChange = { input ->
                        val clean = input.filter { it.isDigit() || it == '.' }
                        if (clean.count { it == '.' } <= 1) editAmount = clean
                    },
                    label = { Text("预算金额 (元)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cents = Money.parseToCents(editAmount)
                        if (cents > 0L) {
                            viewModel.setBudget(target.categoryId, cents, target.ledgerId)
                            editingCategoryBudget = null
                        }
                    }
                ) {
                    Text("保存", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            viewModel.deleteBudget(target.budgetId)
                            editingCategoryBudget = null
                        }
                    ) {
                        Text("删除", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(onClick = { editingCategoryBudget = null }) {
                        Text("取消")
                    }
                }
            }
        )
    }

    // 设置预算弹窗
    if (showAddDialog) {
        val primaries = uiState.availableCategories.filter { it.parentId == null }
        var isTotalBudget by remember { mutableStateOf(primaries.isEmpty()) }
        var selectedCatId by remember { mutableStateOf(primaries.firstOrNull()?.id) }
        var amountInput by remember { mutableStateOf("") }

        AlertDialog(
            shape = RoundedCornerShape(22.dp),
            onDismissRequest = { showAddDialog = false },
            title = { Text("设置月度预算", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    // Apple 分段选择器
                    val canSelectCategory = primaries.isNotEmpty()
                    AppleSegmentedControl(
                        items = listOf("总预算", "分类预算"),
                        selectedIndex = if (isTotalBudget || !canSelectCategory) 0 else 1,
                        onSelect = { idx ->
                            if (idx == 0 || !canSelectCategory) {
                                isTotalBudget = true
                                selectedCatId = null
                            } else {
                                isTotalBudget = false
                                selectedCatId = primaries.firstOrNull()?.id
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (!isTotalBudget && canSelectCategory) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("选择分类：", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        var catDropdown by remember { mutableStateOf(false) }
                        val currentCat = primaries.find { it.id == selectedCatId }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .appleClickable(role = Role.DropdownList, pressedScale = 0.96f) { catDropdown = true }
                                .padding(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (currentCat != null) {
                                    CategoryInlineIcon(
                                        categoryName = currentCat.name,
                                        fallbackEmoji = currentCat.icon,
                                        size = 18.dp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text(currentCat?.name ?: "点击选择分类", fontWeight = FontWeight.Medium)
                            }
                            AppleDropdownMenu(expanded = catDropdown, onDismissRequest = { catDropdown = false }) {
                                primaries.forEach { cat ->
                                    AppleDropdownMenuItem(
                                        text = cat.name,
                                        leadingContent = {
                                            CategoryInlineIcon(
                                                categoryName = cat.name,
                                                fallbackEmoji = cat.icon,
                                                size = 18.dp
                                            )
                                        },
                                        isSelected = selectedCatId == cat.id,
                                        onClick = {
                                            selectedCatId = cat.id
                                            catDropdown = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { input ->
                            val clean = input.filter { it.isDigit() || it == '.' }
                            if (clean.count { it == '.' } <= 1) amountInput = clean
                        },
                        label = { Text("预算金额 (元)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cents = Money.parseToCents(amountInput)
                        val catId = selectedCatId
                        if (cents > 0) {
                            if (isTotalBudget) {
                                viewModel.setBudget(categoryId = 0L, amountCents = cents)
                                showAddDialog = false
                            } else if (catId != null) {
                                viewModel.setBudget(categoryId = catId, amountCents = cents)
                                showAddDialog = false
                            }
                        }
                    }
                ) {
                    Text("保存", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}
