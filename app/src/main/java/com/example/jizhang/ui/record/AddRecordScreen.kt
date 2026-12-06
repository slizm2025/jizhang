package com.example.jizhang.ui.record

import android.widget.Toast
import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.data.db.entity.RecordType
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import com.example.jizhang.ui.common.AccountIconCatalog
import com.example.jizhang.ui.common.AccountInlineIcon
import com.example.jizhang.ui.common.AppleDropdownMenu
import com.example.jizhang.ui.common.AppleDropdownMenuItem
import com.example.jizhang.ui.common.AppleSegmentedControl
import com.example.jizhang.ui.common.CategoryAvatar
import com.example.jizhang.ui.common.CategoryInlineIcon
import com.example.jizhang.ui.common.LedgerInlineIcon
import com.example.jizhang.ui.common.LocalReducedMotion
import com.example.jizhang.ui.common.NumericKeyboard
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.util.DateRange
import java.time.LocalDate
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRecordScreen(
    recordId: Long? = null,
    initialEpochDay: Long? = null,
    initialAccountId: Long? = null,
    onNavigateBack: () -> Unit,
    viewModel: RecordViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var isKeyboardMinimized by remember { mutableStateOf(false) }
    var showLedgerDropdown by remember { mutableStateOf(false) }

    LaunchedEffect(recordId, initialEpochDay, initialAccountId) {
        if (recordId != null && recordId > 0) {
            viewModel.loadRecordForEdit(recordId)
        } else {
            if (initialEpochDay != null && initialEpochDay > 0) {
                viewModel.setInitialDateEpochDay(initialEpochDay)
            }
            if (initialAccountId != null && initialAccountId > 0) {
                viewModel.setInitialAccountId(initialAccountId)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.message.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(uiState.isSaved) {
        if (uiState.isSaved) {
            onNavigateBack()
        }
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
                        if (recordId != null) "编辑流水" else "记一笔",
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
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Apple 分段选择器
            val typePairs = listOf(
                Pair("支出", RecordType.EXPENSE),
                Pair("收入", RecordType.INCOME),
                Pair("不计入", RecordType.EXCLUDE)
            )
            val selectedTypeIndex = typePairs.indexOfFirst { it.second == uiState.type }.coerceAtLeast(0)

            // 顶部核心控制区：左侧分段选择，右侧账本与日期胶囊（高度紧凑整合）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 分段选择器（占左侧主体）
                AppleSegmentedControl(
                    items = typePairs.map { it.first },
                    selectedIndex = selectedTypeIndex,
                    onSelect = { idx -> viewModel.setType(typePairs[idx].second) },
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(8.dp))

                // 账本选择胶囊（统一下拉选择）
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(
                            0.75.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(12.dp)
                        )
                        .appleClickable(role = Role.DropdownList, pressedScale = 0.94f) {
                            if (uiState.ledgers.isNotEmpty()) {
                                showLedgerDropdown = true
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 7.dp)
                ) {
                    val currentLedger = uiState.ledgers.find { it.id == uiState.selectedLedgerId }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LedgerInlineIcon(
                            ledgerName = currentLedger?.name,
                            fallbackEmoji = currentLedger?.icon ?: "📖",
                            size = 15.dp
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = currentLedger?.name ?: "账本",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = "选择账本",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AppleDropdownMenu(
                        expanded = showLedgerDropdown,
                        onDismissRequest = { showLedgerDropdown = false }
                    ) {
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
                                isSelected = uiState.selectedLedgerId == ledger.id,
                                onClick = {
                                    viewModel.setLedgerId(ledger.id)
                                    showLedgerDropdown = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                // 日期选择胶囊
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            RoundedCornerShape(12.dp)
                        )
                        .appleClickable(role = Role.Button, pressedScale = 0.94f) {
                            val cal = Calendar.getInstance()
                            cal.timeInMillis = uiState.occurredAt
                            DatePickerDialog(
                                context,
                                { _, year, month, dayOfMonth ->
                                    val newCal = Calendar.getInstance()
                                    newCal.timeInMillis = uiState.occurredAt
                                    newCal.set(Calendar.YEAR, year)
                                    newCal.set(Calendar.MONTH, month)
                                    newCal.set(Calendar.DAY_OF_MONTH, dayOfMonth)
                                    viewModel.setOccurredAt(newCal.timeInMillis)
                                },
                                cal.get(Calendar.YEAR),
                                cal.get(Calendar.MONTH),
                                cal.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.CalendarToday,
                        contentDescription = "日期",
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    val fullDate = DateRange.formatDate(uiState.occurredAt)
                    val currentYearPrefix = "${LocalDate.now(DateRange.zoneId).year}-"
                    Text(
                        text = fullDate.removePrefix(currentYearPrefix),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // 账户选择行（仅开启「账户模式」后展示：方式 A 边框柔光纯图标 + 超出横向滑动）
            if (uiState.accountModeEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 3.dp)
                ) {
                    if (uiState.type == RecordType.EXCLUDE) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "「不计入」流水不增减账户余额",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (uiState.accounts.isNotEmpty()) {
                        val showLegacyUnassignedSlot =
                            uiState.editingRecordId != null && uiState.editingLegacyUnassignedAccount
                        val duplicateIconKeys = remember(uiState.accounts) {
                            AccountIconCatalog.duplicateIconKeys(
                                uiState.accounts.map { it.icon to it.name }
                            )
                        }
                        val accountListState = rememberLazyListState()
                        val canScrollRight by remember {
                            derivedStateOf { accountListState.canScrollForward }
                        }

                        LaunchedEffect(uiState.selectedAccountId, uiState.accounts) {
                            val selectedIdx = uiState.accounts.indexOfFirst { it.id == uiState.selectedAccountId }
                            if (selectedIdx >= 0) {
                                val targetIdx = selectedIdx + if (showLegacyUnassignedSlot) 1 else 0
                                val layoutInfo = accountListState.layoutInfo
                                val visibleItem = layoutInfo.visibleItemsInfo.find { it.index == targetIdx }
                                val isFullyVisible = visibleItem != null &&
                                    visibleItem.offset >= layoutInfo.viewportStartOffset &&
                                    (visibleItem.offset + visibleItem.size) <= layoutInfo.viewportEndOffset
                                if (!isFullyVisible) {
                                    accountListState.animateScrollToItem(targetIdx)
                                }
                            }
                        }

                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            LazyRow(
                                state = accountListState,
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(
                                    top = 2.dp,
                                    bottom = 4.dp,
                                    start = 2.dp,
                                    end = 18.dp
                                )
                            ) {
                                if (showLegacyUnassignedSlot) {
                                    item(key = "acct_unassigned") {
                                        val isSelected = uiState.selectedAccountId == null
                                        val itemScale by animateFloatAsState(
                                            targetValue = if (isSelected) 1.02f else 0.96f,
                                            animationSpec = tween(160),
                                            label = "acctScaleUnassigned"
                                        )
                                        val itemAlpha by animateFloatAsState(
                                            targetValue = if (isSelected) 1f else 0.62f,
                                            animationSpec = tween(160),
                                            label = "acctAlphaUnassigned"
                                        )
                                        Row(
                                            modifier = Modifier
                                                .height(42.dp)
                                                .then(
                                                    if (isSelected) Modifier
                                                    else Modifier.width(42.dp)
                                                )
                                                .animateContentSize(animationSpec = tween(180))
                                                .scale(itemScale)
                                                .alpha(itemAlpha)
                                                .clip(RoundedCornerShape(13.dp))
                                                .background(
                                                    if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                                    else MaterialTheme.colorScheme.surface
                                                )
                                                .border(
                                                    width = if (isSelected) 1.75.dp else 0.75.dp,
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.outlineVariant,
                                                    shape = RoundedCornerShape(13.dp)
                                                )
                                                .appleClickable(role = Role.RadioButton, pressedScale = 0.90f) {
                                                    viewModel.setAccountId(null)
                                                }
                                                .padding(
                                                    start = if (isSelected) 8.dp else 0.dp,
                                                    end = if (isSelected) 10.dp else 0.dp
                                                ),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Block,
                                                contentDescription = "未关联账户（保持历史）",
                                                modifier = Modifier.size(20.dp),
                                                tint = if (isSelected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (isSelected) {
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = "未关联",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }

                                items(uiState.accounts, key = { it.id }) { acct ->
                                    val isSelected = uiState.selectedAccountId == acct.id
                                    val resolvedIconKey = AccountIconCatalog.resolve(acct.icon, acct.name).key
                                    val badgeChar = AccountIconCatalog.badgeInitial(acct.name)
                                    val showDuplicateBadge =
                                        !isSelected && resolvedIconKey in duplicateIconKeys && !badgeChar.isNullOrBlank()
                                    val itemScale by animateFloatAsState(
                                        targetValue = if (isSelected) 1.02f else 0.96f,
                                        animationSpec = tween(160),
                                        label = "acctScale_${acct.id}"
                                    )
                                    val itemAlpha by animateFloatAsState(
                                        targetValue = if (isSelected) 1f else 0.68f,
                                        animationSpec = tween(160),
                                        label = "acctAlpha_${acct.id}"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .scale(itemScale)
                                            .animateContentSize(animationSpec = tween(180)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .height(42.dp)
                                                .then(
                                                    if (isSelected) Modifier
                                                    else Modifier.width(42.dp)
                                                )
                                                .alpha(itemAlpha)
                                                .clip(RoundedCornerShape(13.dp))
                                                .background(
                                                    if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                                    else MaterialTheme.colorScheme.surface
                                                )
                                                .border(
                                                    width = if (isSelected) 1.75.dp else 0.75.dp,
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.outlineVariant,
                                                    shape = RoundedCornerShape(13.dp)
                                                )
                                                .appleClickable(role = Role.RadioButton, pressedScale = 0.90f) {
                                                    viewModel.setAccountId(acct.id)
                                                }
                                                .padding(
                                                    start = if (isSelected) 7.dp else 0.dp,
                                                    end = if (isSelected) 10.dp else 0.dp
                                                ),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            AccountInlineIcon(
                                                icon = acct.icon,
                                                name = acct.name,
                                                size = 28.dp
                                            )
                                            if (isSelected) {
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = acct.name,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.widthIn(max = 112.dp)
                                                )
                                            }
                                        }

                                        if (showDuplicateBadge) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .offset(x = 2.dp, y = 2.dp)
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.surface)
                                                    .border(
                                                        width = 0.75.dp,
                                                        color = MaterialTheme.colorScheme.outlineVariant,
                                                        shape = CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = badgeChar.orEmpty(),
                                                    fontSize = 9.sp,
                                                    lineHeight = 9.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (canScrollRight) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .width(24.dp)
                                        .height(46.dp)
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    MaterialTheme.colorScheme.background
                                                )
                                            )
                                        )
                                )
                            }
                        }
                    }
                }
            }

            // 备注输入框与标签水平滚动条（单行合并或极简展示，彻底节省顶部空间）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(142.dp)
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(
                            0.75.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (uiState.note.isEmpty()) {
                        Text(
                            text = "添加备注...",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        )
                    }
                    BasicTextField(
                        value = uiState.note,
                        onValueChange = { viewModel.setNote(it) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // 标签单行横向滚动胶囊
                if (uiState.tags.isNotEmpty()) {
                    val tagScrollState = rememberScrollState()
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(tagScrollState),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        uiState.tags.forEach { tag ->
                            val isSelected = uiState.selectedTagIds.contains(tag.id)
                            FilterChip(
                                selected = isSelected,
                                onClick = { viewModel.toggleTag(tag.id) },
                                shape = RoundedCornerShape(8.dp),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = Color.Transparent,
                                    selectedBorderColor = Color.Transparent
                                ),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                label = {
                                    Text(
                                        "#${tag.name}",
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                modifier = Modifier.height(28.dp)
                            )
                        }
                    }
                }
            }

            // 一级分类水平胶囊导航栏（Apple 风格横向标签栏，先选一级分类）
            val primaryCategories = uiState.categories.filter { it.parentId == null }
            if (primaryCategories.isNotEmpty()) {
                val scrollState = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 3.dp)
                        .horizontalScroll(scrollState),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    primaryCategories.forEach { primaryCat ->
                        val isPrimarySelected = uiState.selectedPrimaryCategoryId == primaryCat.id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isPrimarySelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                )
                                .appleClickable(role = Role.Tab, pressedScale = 0.94f) {
                                    viewModel.selectPrimaryCategory(primaryCat.id)
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CategoryInlineIcon(
                                    categoryName = primaryCat.name,
                                    fallbackEmoji = primaryCat.icon,
                                    size = 18.dp
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = primaryCat.name,
                                    fontSize = 12.sp,
                                    fontWeight = if (isPrimarySelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isPrimarySelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 二级分类宫格选择区（优化尺寸，使可视区域显著增加，能容纳多行分类）
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp)
            ) {
                val subCategories = uiState.categories.filter { it.parentId == uiState.selectedPrimaryCategoryId }
                val displayList = if (subCategories.isNotEmpty()) {
                    subCategories
                } else {
                    uiState.categories.filter { it.id == uiState.selectedPrimaryCategoryId }
                }

                val selectedPrimary = primaryCategories.find { it.id == uiState.selectedPrimaryCategoryId }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(displayList, key = { it.id }) { cat ->
                        val isSelected = uiState.selectedCategoryId == cat.id
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                    else MaterialTheme.colorScheme.surface
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 0.75.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .appleClickable(role = Role.RadioButton, pressedScale = 0.93f) {
                                    viewModel.setCategoryId(cat.id)
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CategoryAvatar(
                                categoryName = cat.name,
                                parentCategoryName = if (cat.parentId != null) selectedPrimary?.name else null,
                                fallbackEmoji = cat.icon,
                                colorArgb = cat.colorArgb,
                                size = 38.dp
                            )
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = cat.name,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // 当前选中的二级分类，传给键盘顶部实时展示（使用统一可爱图标）
            val currentSelectedCategory = uiState.categories.find { it.id == uiState.selectedCategoryId }
            val currentParentName = currentSelectedCategory?.parentId?.let { pid ->
                uiState.categories.find { it.id == pid }?.name
            }

            // 底部数字键盘（顶部实时显示输入与计算结果）
            NumericKeyboard(
                amountInput = uiState.amountInput,
                onInputChanged = { viewModel.setAmountInput(it) },
                onConfirm = { viewModel.saveRecord() },
                isMinimized = isKeyboardMinimized,
                onToggleMinimize = { isKeyboardMinimized = !isKeyboardMinimized },
                categoryHint = currentSelectedCategory?.name,
                categoryLeadingIcon = currentSelectedCategory?.let { cat ->
                    {
                        CategoryInlineIcon(
                            categoryName = cat.name,
                            parentCategoryName = currentParentName,
                            fallbackEmoji = cat.icon,
                            size = 18.dp
                        )
                    }
                }
            )
        }
    }
}
