package com.example.jizhang.ui.record

import android.widget.Toast
import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.ui.common.AppleSegmentedControl
import com.example.jizhang.ui.common.LocalReducedMotion
import com.example.jizhang.ui.common.NumericKeyboard
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.util.DateRange
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRecordScreen(
    recordId: Long? = null,
    onNavigateBack: () -> Unit,
    viewModel: RecordViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var isKeyboardMinimized by remember { mutableStateOf(false) }

    LaunchedEffect(recordId) {
        if (recordId != null && recordId > 0) {
            viewModel.loadRecordForEdit(recordId)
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
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp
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

                // 账本选择胶囊
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            RoundedCornerShape(12.dp)
                        )
                        .appleClickable(role = Role.Button, pressedScale = 0.94f) {
                            val nextIndex = (uiState.ledgers.indexOfFirst { it.id == uiState.selectedLedgerId } + 1) % uiState.ledgers.size.coerceAtLeast(1)
                            if (uiState.ledgers.isNotEmpty()) {
                                viewModel.setLedgerId(uiState.ledgers[nextIndex].id)
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    val currentLedger = uiState.ledgers.find { it.id == uiState.selectedLedgerId }
                    Text(
                        text = "${currentLedger?.icon ?: "📖"} ${currentLedger?.name ?: "账本"}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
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
                    Text(
                        text = DateRange.formatDate(uiState.occurredAt),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // 备注输入框与标签水平滚动条（单行合并或极简展示，彻底节省顶部空间）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = uiState.note,
                    onValueChange = { viewModel.setNote(it) },
                    placeholder = { Text("添加备注...", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .width(130.dp)
                        .height(38.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp)
                )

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
                                Text(text = primaryCat.icon, fontSize = 13.sp)
                                Spacer(modifier = Modifier.width(4.dp))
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

                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(displayList, key = { it.id }) { cat ->
                        val isSelected = uiState.selectedCategoryId == cat.id
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    else MaterialTheme.colorScheme.surface
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 0.5.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .appleClickable(role = Role.RadioButton, pressedScale = 0.92f) {
                                    viewModel.setCategoryId(cat.id)
                                }
                                .padding(vertical = 4.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(cat.colorArgb).copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = cat.icon, fontSize = 16.sp)
                            }
                            Spacer(modifier = Modifier.height(2.dp))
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

            // 当前选中的二级分类，传给键盘顶部实时展示
            val currentSelectedCategory = uiState.categories.find { it.id == uiState.selectedCategoryId }
            val categoryHint = if (currentSelectedCategory != null) {
                "${currentSelectedCategory.icon} ${currentSelectedCategory.name}"
            } else null

            // 底部数字键盘（顶部实时显示输入与计算结果）
            NumericKeyboard(
                amountInput = uiState.amountInput,
                onInputChanged = { viewModel.setAmountInput(it) },
                onConfirm = { viewModel.saveRecord() },
                isMinimized = isKeyboardMinimized,
                onToggleMinimize = { isKeyboardMinimized = !isKeyboardMinimized },
                categoryHint = categoryHint
            )
        }
    }
}
