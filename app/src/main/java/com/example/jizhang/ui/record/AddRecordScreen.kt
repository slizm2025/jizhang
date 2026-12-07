package com.example.jizhang.ui.record

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.ui.common.AccountIconCatalog
import com.example.jizhang.ui.common.AccountInlineIcon
import com.example.jizhang.ui.common.AppleDropdownMenu
import com.example.jizhang.ui.common.AppleDropdownMenuItem
import com.example.jizhang.ui.common.AppleSegmentedControl
import com.example.jizhang.ui.common.CategoryAvatar
import com.example.jizhang.ui.common.CategoryInlineIcon
import com.example.jizhang.ui.common.LedgerInlineIcon
import com.example.jizhang.ui.common.NumericKeyboard
import com.example.jizhang.ui.common.TeaDatePickerDialog
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.util.DateRange
import java.time.Instant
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
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    var isKeyboardMinimized by remember { mutableStateOf(false) }
    var isNoteFocused by remember { mutableStateOf(false) }
    var wasImeVisible by remember { mutableStateOf(false) }
    var showLedgerDropdown by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTagBar by remember { mutableStateOf(false) }

    // 系统返回键或键盘自带收起按钮隐藏输入法时不会自动失焦，主动清除焦点以立即恢复底部数字键盘
    LaunchedEffect(isImeVisible) {
        if (wasImeVisible && !isImeVisible && isNoteFocused) {
            focusManager.clearFocus()
        }
        wasImeVisible = isImeVisible
    }

    val hideCustomKeypadForIme = isImeVisible || isNoteFocused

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

    if (showDatePicker) {
        val currentZoned = Instant.ofEpochMilli(uiState.occurredAt).atZone(DateRange.zoneId)
        TeaDatePickerDialog(
            initialDate = currentZoned.toLocalDate(),
            initialTime = currentZoned.toLocalTime().withSecond(0).withNano(0),
            title = "记账时间",
            onDismiss = { showDatePicker = false },
            onConfirmDateTime = { pickedDate, pickedTime ->
                viewModel.setOccurredDateTime(pickedDate, pickedTime)
                showDatePicker = false
            }
        )
    }

    uiState.editConflict?.let { conflict ->
        when (conflict) {
            RecordEditConflict.ModifiedExternally -> {
                AlertDialog(
                    shape = RoundedCornerShape(22.dp),
                    onDismissRequest = { viewModel.dismissEditConflict() },
                    title = { Text("记录已被更新", fontWeight = FontWeight.Bold) },
                    text = {
                        Text("该流水已在后台同步或其他操作中被修改。为避免覆盖最新金额与明细，您的本次草稿暂未覆盖原记录，请刷新核对后再保存。")
                    },
                    confirmButton = {
                        TextButton(onClick = { viewModel.reloadEditingRecord() }) {
                            Text("刷新最新内容", fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { viewModel.dismissEditConflict() }) {
                            Text("保留当前草稿")
                        }
                    }
                )
            }
            RecordEditConflict.Deleted -> {
                AlertDialog(
                    shape = RoundedCornerShape(22.dp),
                    onDismissRequest = { viewModel.dismissEditConflict() },
                    title = { Text("原记录已不存在", fontWeight = FontWeight.Bold) },
                    text = {
                        Text("该流水已被删除，未能保存修改。您可返回列表，或留在当前页面查看已编辑内容。")
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            viewModel.dismissEditConflict()
                            onNavigateBack()
                        }) {
                            Text("返回列表", fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { viewModel.dismissEditConflict() }) {
                            Text("留在当前页")
                        }
                    }
                )
            }
        }
    }

    val typePairs = listOf(
        Pair("支出", RecordType.EXPENSE),
        Pair("收入", RecordType.INCOME),
        Pair("不计入", RecordType.EXCLUDE)
    )
    val selectedTypeIndex = typePairs.indexOfFirst { it.second == uiState.type }.coerceAtLeast(0)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    title = {
                        // 将「支出/收入/不计入」分段选择器整合进顶栏，为二级分类宫格释放整行空间
                        AppleSegmentedControl(
                            items = typePairs.map { it.first },
                            selectedIndex = selectedTypeIndex,
                            onSelect = { idx -> viewModel.setType(typePairs[idx].second) },
                            height = 34.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 6.dp)
                        )
                    },
                    actions = {
                        // 账本切换轻入口（与顶栏同排对齐）
                        val currentLedger = uiState.ledgers.find { it.id == uiState.selectedLedgerId }
                        Box(
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .appleClickable(role = Role.DropdownList, pressedScale = 0.94f) {
                                    if (uiState.ledgers.isNotEmpty()) {
                                        showLedgerDropdown = true
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LedgerInlineIcon(
                                    ledgerName = currentLedger?.name,
                                    fallbackEmoji = currentLedger?.icon ?: "📖",
                                    size = 16.dp
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = currentLedger?.name ?: "账本",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 68.dp)
                                )
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = "选择账本",
                                    modifier = Modifier.size(15.dp),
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
                    }
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                )
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = paddingValues.calculateTopPadding())
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            // 账户选择行（仅开启「账户模式」且非「不计入」时展示；选「不计入」直接隐藏以释放空间）
            if (uiState.accountModeEnabled && uiState.type != RecordType.EXCLUDE && uiState.accounts.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 3.dp)
                ) {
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
                                    if (hideCustomKeypadForIme) {
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                    }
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

            // 底部一体化输入底座：日期（TeaDatePickerDialog）+ 备注（IME 联动防遮挡）+ #标签 + 数字键盘（无缝延伸至手势条）
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                    .imePadding()
                    .navigationBarsPadding()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f))
                )

                // 可展开的标签快选条（点击 #标签 或已有选中标签时可便捷管理）
                AnimatedVisibility(
                    visible = showTagBar && uiState.tags.isNotEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    val tagScrollState = rememberScrollState()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(tagScrollState)
                            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        uiState.tags.forEach { tag ->
                            val isSelected = uiState.selectedTagIds.contains(tag.id)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surface
                                    )
                                    .border(
                                        0.75.dp,
                                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                                        else MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(9.dp)
                                    )
                                    .appleClickable(role = Role.Checkbox, pressedScale = 0.94f) {
                                        viewModel.toggleTag(tag.id)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "#${tag.name}",
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 日期 + 备注输入 + #标签/收起 系统输入法紧贴工具带
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = if (hideCustomKeypadForIme) 8.dp else 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 日期按钮（统一品牌 TeaDatePickerDialog）
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(
                                0.75.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(10.dp)
                            )
                            .appleClickable(role = Role.Button, pressedScale = 0.94f) {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                showDatePicker = true
                            }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CalendarToday,
                            contentDescription = "日期",
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        val fullDate = DateRange.formatDate(uiState.occurredAt)
                        val currentYearPrefix = "${LocalDate.now(DateRange.zoneId).year}-"
                        val timePart = DateRange.formatTime(uiState.occurredAt)
                        Text(
                            text = "${fullDate.removePrefix(currentYearPrefix)} $timePart",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // 备注输入框（获得焦点弹出系统输入法时，自绘数字键盘自动收起，备注框紧贴输入法顶边绝不遮挡）
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(
                                width = if (isNoteFocused) 1.25.dp else 0.75.dp,
                                color = if (isNoteFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (uiState.note.isEmpty()) {
                            Text(
                                text = "备注",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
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
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                }
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isNoteFocused = it.isFocused }
                        )
                    }

                    // 输入法弹出时显示「收起」一键返回数字键盘；常态下显示「#标签」切换
                    if (hideCustomKeypadForIme) {
                        Box(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary)
                                .appleClickable(role = Role.Button, pressedScale = 0.94f) {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "完成",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    } else if (uiState.tags.isNotEmpty()) {
                        val tagCount = uiState.selectedTagIds.size
                        val tagActive = showTagBar || tagCount > 0
                        Box(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (tagActive) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surface
                                )
                                .border(
                                    0.75.dp,
                                    if (tagActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(10.dp)
                                )
                                .appleClickable(role = Role.Button, pressedScale = 0.94f) {
                                    showTagBar = !showTagBar
                                }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (tagCount > 0) "#$tagCount" else "#",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (tagActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 底部自绘数字键盘（系统输入法弹出时自动折叠，避免双键盘叠罗汉）
                AnimatedVisibility(
                    visible = !hideCustomKeypadForIme,
                    enter = fadeIn(tween(160)) + expandVertically(tween(180)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(140))
                ) {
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
                        },
                        applyBackgroundAndInsets = false
                    )
                }
            }
        }
    }
}
