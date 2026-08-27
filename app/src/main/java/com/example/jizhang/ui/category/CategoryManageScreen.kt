package com.example.jizhang.ui.category

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleSegmentedControl
import com.example.jizhang.ui.common.ColorPickerDialog
import com.example.jizhang.ui.common.EmojiPickerDialog
import com.example.jizhang.ui.common.appleClickable

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CategoryManageScreen(
    onNavigateBack: () -> Unit,
    viewModel: CategoryViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var addingParentId by remember { mutableStateOf<Long?>(null) }
    var isAddingPrimary by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = { Text("分类管理", fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { isAddingPrimary = true },
                containerColor = MaterialTheme.colorScheme.primary,
                shape = CircleShape,
                modifier = Modifier.shadow(elevation = 6.dp, shape = CircleShape)
            ) {
                Icon(Icons.Default.Add, contentDescription = "新增一级分类", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(28.dp))
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Apple 分段选择器
            AppleSegmentedControl(
                items = listOf("支出分类", "收入分类"),
                selectedIndex = if (uiState.selectedType == RecordType.EXPENSE) 0 else 1,
                onSelect = { idx ->
                    viewModel.selectType(if (idx == 0) RecordType.EXPENSE else RecordType.INCOME)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(uiState.categoryTree, key = { it.primary.id }) { group ->
                    AppleCard {
                        Column(modifier = Modifier.padding(16.dp)) {
                            // 一级分类行
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(group.primary.colorArgb).copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(group.primary.icon, fontSize = 20.sp)
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Text(
                                    text = group.primary.name,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                    letterSpacing = (-0.2).sp
                                )

                                IconButton(onClick = { addingParentId = group.primary.id }) {
                                    Icon(Icons.Default.Add, contentDescription = "添加二级分类", tint = MaterialTheme.colorScheme.primary)
                                }

                                IconButton(onClick = { editingCategory = group.primary }) {
                                    Icon(Icons.Default.Edit, contentDescription = "编辑一级分类", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                IconButton(onClick = { viewModel.hideCategory(group.primary.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "隐藏/删除一级分类", tint = MaterialTheme.colorScheme.error)
                                }
                            }

                            // 二级分类 Chips
                            if (group.children.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    group.children.forEach { sub ->
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                                .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${sub.icon} ${sub.name}",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier
                                                    .appleClickable(role = Role.Button, pressedScale = 0.94f) {
                                                        editingCategory = sub
                                                    }
                                                    .padding(vertical = 4.dp, horizontal = 2.dp)
                                            )
                                            IconButton(
                                                onClick = { viewModel.hideCategory(sub.id) },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = "隐藏二级分类 ${sub.name}",
                                                    modifier = Modifier.size(16.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 新增/编辑分类 Dialog
    if (isAddingPrimary || addingParentId != null || editingCategory != null) {
        val target = editingCategory
        var name by remember(target?.id, isAddingPrimary, addingParentId) { mutableStateOf(target?.name ?: "") }
        var icon by remember(target?.id, isAddingPrimary, addingParentId) { mutableStateOf(target?.icon ?: "🍜") }
        var colorArgb by remember(target?.id, isAddingPrimary, addingParentId) { mutableStateOf(target?.colorArgb ?: 0xFF5EA66A.toInt()) }
        var showEmojiPicker by remember(target?.id, isAddingPrimary, addingParentId) { mutableStateOf(false) }
        var showColorPicker by remember(target?.id, isAddingPrimary, addingParentId) { mutableStateOf(false) }

        AlertDialog(
            shape = RoundedCornerShape(22.dp),
            onDismissRequest = {
                isAddingPrimary = false
                addingParentId = null
                editingCategory = null
            },
            title = {
                Text(
                    when {
                        isAddingPrimary -> "新增一级分类"
                        addingParentId != null -> "新增二级分类"
                        else -> "编辑分类"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("分类名称") },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("图标", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .appleClickable(role = Role.Button, pressedScale = 0.9f) { showEmojiPicker = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(icon, fontSize = 24.sp)
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("主题色", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color(colorArgb))
                                    .appleClickable(role = Role.Button, pressedScale = 0.9f) { showColorPicker = true }
                                    .semantics { contentDescription = "选择主题色" }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (name.isNotBlank()) {
                            when {
                                isAddingPrimary -> viewModel.addCategory(null, name, icon, colorArgb)
                                addingParentId != null -> viewModel.addCategory(addingParentId, name, icon, colorArgb)
                                target != null -> viewModel.updateCategory(target.copy(name = name, icon = icon, colorArgb = colorArgb))
                            }
                            isAddingPrimary = false
                            addingParentId = null
                            editingCategory = null
                        }
                    }
                ) {
                    Text("保存", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        isAddingPrimary = false
                        addingParentId = null
                        editingCategory = null
                    }
                ) {
                    Text("取消")
                }
            }
        )

        if (showEmojiPicker) {
            EmojiPickerDialog(
                onDismissRequest = { showEmojiPicker = false },
                onEmojiSelected = { icon = it }
            )
        }

        if (showColorPicker) {
            ColorPickerDialog(
                onDismissRequest = { showColorPicker = false },
                onColorSelected = { colorArgb = it }
            )
        }
    }
}
