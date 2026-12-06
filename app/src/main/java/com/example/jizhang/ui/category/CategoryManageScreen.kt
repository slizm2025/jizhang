package com.example.jizhang.ui.category

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.AppleSegmentedControl
import com.example.jizhang.ui.common.CategoryAvatar
import com.example.jizhang.ui.common.ColorPickerDialog
import com.example.jizhang.ui.common.CuteIconCatalog
import com.example.jizhang.ui.common.EmojiPickerDialog
import com.example.jizhang.ui.common.appleClickable
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private data class SubDragPrompt(
    val categoryName: String,
    val targetPosition: Int,
    val isDragging: Boolean,
    val hasMoved: Boolean
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CategoryManageScreen(
    onNavigateBack: () -> Unit,
    viewModel: CategoryViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var addingParentId by remember { mutableStateOf<Long?>(null) }
    var isAddingPrimary by remember { mutableStateOf(false) }
    var isGlobalSortMode by remember { mutableStateOf(false) }
    var sortingParentId by remember { mutableStateOf<Long?>(null) }
    var categoryPendingHide by remember { mutableStateOf<CategoryEntity?>(null) }
    var dragPrompt by remember { mutableStateOf<SubDragPrompt?>(null) }

    LaunchedEffect(Unit) {
        viewModel.message.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    // 放置完成后的提示胶囊自动淡出
    LaunchedEffect(dragPrompt) {
        val current = dragPrompt
        if (current != null && !current.isDragging) {
            delay(1800L)
            if (dragPrompt == current) {
                dragPrompt = null
            }
        }
    }

    val isActivelyDragging = dragPrompt?.isDragging == true

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Text(
                        "分类管理",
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
                    TextButton(
                        onClick = {
                            if (sortingParentId != null && !isGlobalSortMode) {
                                sortingParentId = null
                            } else {
                                isGlobalSortMode = !isGlobalSortMode
                                sortingParentId = null
                            }
                            dragPrompt = null
                        }
                    ) {
                        Text(
                            text = if (isGlobalSortMode || sortingParentId != null) "完成" else "排序",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            if (!isGlobalSortMode && !isActivelyDragging) {
                FloatingActionButton(
                    onClick = { isAddingPrimary = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    shape = CircleShape
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "新增一级分类",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            AppleSegmentedControl(
                items = listOf("支出分类", "收入分类"),
                selectedIndex = if (uiState.selectedType == RecordType.EXPENSE) 0 else 1,
                onSelect = { idx ->
                    sortingParentId = null
                    dragPrompt = null
                    viewModel.selectType(if (idx == 0) RecordType.EXPENSE else RecordType.INCOME)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )

            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DragIndicator,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = if (isGlobalSortMode || sortingParentId != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Text(
                    text = when {
                        isGlobalSortMode -> "按住上下拖动排序"
                        sortingParentId != null -> "拖动把手调整顺序"
                        else -> "长按排序 · 轻点编辑"
                    },
                    fontSize = 12.sp,
                    color = if (isGlobalSortMode || sortingParentId != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            // 用 Box 叠放顶部浮动提示胶囊，长按起手时列表不会发生纵向跳动
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (isGlobalSortMode) {
                    // 点击「排序」后仅显示紧凑的一级分类列表，扩大单屏可视与拖动范围，支持直接按住拖动
                    PrimaryCategoryReorderList(
                        selectedType = uiState.selectedType,
                        groups = uiState.categoryTree,
                        onMove = { from, to -> viewModel.movePrimaryCategory(from, to) },
                        onCommitOrder = { ordered -> viewModel.reorderPrimaryCategories(ordered) },
                        onDragPromptChange = { dragPrompt = it },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    LazyColumn(
                        userScrollEnabled = !isActivelyDragging,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = uiState.categoryTree,
                            key = { _, group -> group.primary.id }
                        ) { _, group ->
                            val isSubSorting = sortingParentId == group.primary.id

                            AppleCard {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    // 一级分类行
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CategoryAvatar(
                                            categoryName = group.primary.name,
                                            parentCategoryName = null,
                                            fallbackEmoji = group.primary.icon,
                                            colorArgb = group.primary.colorArgb,
                                            size = 42.dp
                                        )

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = group.primary.name,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = (-0.1).sp
                                            )
                                            if (group.children.isNotEmpty()) {
                                                Text(
                                                    text = "${group.children.size} 个二级分类",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        if (group.children.size >= 2) {
                                            IconButton(
                                                onClick = {
                                                    sortingParentId = if (sortingParentId == group.primary.id) null else group.primary.id
                                                },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.SwapVert,
                                                    contentDescription = "调整二级分类顺序",
                                                    modifier = Modifier.size(19.dp),
                                                    tint = if (sortingParentId == group.primary.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }

                                        IconButton(
                                            onClick = { addingParentId = group.primary.id },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Add,
                                                contentDescription = "添加二级分类",
                                                modifier = Modifier.size(20.dp),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }

                                        IconButton(
                                            onClick = { editingCategory = group.primary },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Edit,
                                                contentDescription = "编辑一级分类",
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        IconButton(
                                            onClick = { categoryPendingHide = group.primary },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "隐藏/删除一级分类",
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }

                                    // 二级分类区域：普通模式支持直接长按拖动放置；单组排序模式为列表拖动+微调
                                    if (group.children.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        if (isSubSorting) {
                                            SubCategoryReorderList(
                                                parentId = group.primary.id,
                                                parentName = group.primary.name,
                                                children = group.children,
                                                onMove = { from, to ->
                                                    viewModel.moveSubCategory(group.primary.id, from, to)
                                                },
                                                onCommitOrder = { ordered ->
                                                    viewModel.reorderSubCategories(group.primary.id, ordered)
                                                },
                                                onDragPromptChange = { dragPrompt = it }
                                            )
                                        } else {
                                            DraggableSubCategoryFlow(
                                                parentId = group.primary.id,
                                                parentName = group.primary.name,
                                                children = group.children,
                                                onEdit = { editingCategory = it },
                                                onRequestHide = { categoryPendingHide = it },
                                                onCommitOrder = { ordered ->
                                                    viewModel.reorderSubCategories(group.primary.id, ordered)
                                                },
                                                onDragPromptChange = { dragPrompt = it }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 顶部悬浮长按拖动提示条（不挤压列表布局）
                androidx.compose.animation.AnimatedVisibility(
                    visible = dragPrompt != null,
                    enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp, start = 20.dp, end = 20.dp)
                        .zIndex(30f)
                ) {
                    dragPrompt?.let { prompt ->
                        DragStatusFloatingPill(prompt = prompt)
                    }
                }
            }
        }
    }

    // 新增/编辑分类 Dialog
    if (isAddingPrimary || addingParentId != null || editingCategory != null) {
        val target = editingCategory
        val isCreating = target == null
        val effectiveParentId = target?.parentId ?: addingParentId
        val dialogParentCategoryName = effectiveParentId?.let { pid ->
            uiState.categoryTree.firstOrNull { it.primary.id == pid }?.primary?.name
        }
        val defaultArtIcon = if (addingParentId != null) "art:breakfast" else "art:food"
        var name by remember(target?.id, isAddingPrimary, addingParentId) { mutableStateOf(target?.name ?: "") }
        var autoFilledName by remember(target?.id, isAddingPrimary, addingParentId) { mutableStateOf<String?>(null) }
        var icon by remember(target?.id, isAddingPrimary, addingParentId) { mutableStateOf(target?.icon ?: defaultArtIcon) }
        var colorArgb by remember(target?.id, isAddingPrimary, addingParentId) { mutableStateOf(target?.colorArgb ?: 0xFF4F9A66.toInt()) }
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
                        onValueChange = { updated ->
                            name = updated
                            if (updated != autoFilledName) {
                                autoFilledName = null
                            }
                        },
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
                                    .appleClickable(role = Role.Button, pressedScale = 0.9f) { showEmojiPicker = true },
                                contentAlignment = Alignment.Center
                            ) {
                                CategoryAvatar(
                                    categoryName = name,
                                    parentCategoryName = dialogParentCategoryName,
                                    fallbackEmoji = icon,
                                    colorArgb = colorArgb,
                                    size = 52.dp
                                )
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
                onEmojiSelected = { selectedIcon ->
                    icon = selectedIcon
                    if (isCreating) {
                        val iconLabel = CuteIconCatalog.findByKey(selectedIcon)?.label
                        if (!iconLabel.isNullOrBlank() && (name.isBlank() || name == autoFilledName)) {
                            name = iconLabel
                            autoFilledName = iconLabel
                        }
                    }
                },
                selectedIcon = CuteIconCatalog.resolveCategoryIcon(
                    iconField = icon,
                    categoryName = name,
                    parentCategoryName = dialogParentCategoryName
                ).key
            )
        }

        if (showColorPicker) {
            ColorPickerDialog(
                onDismissRequest = { showColorPicker = false },
                onColorSelected = { colorArgb = it }
            )
        }
    }

    // 隐藏分类二次确认：一级分类直接确认隐藏；二级分类支持选择「仅隐藏保留记录」或「将历史记录转移至其他二级分类后隐藏」
    categoryPendingHide?.let { cat ->
        val isPrimary = cat.parentId == null
        if (isPrimary) {
            AlertDialog(
                shape = RoundedCornerShape(22.dp),
                onDismissRequest = { categoryPendingHide = null },
                title = { Text("确认隐藏一级分类？", fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "将隐藏一级分类「${cat.name}」及其下全部二级分类。隐藏后不会再出现在记账选择中，但历史流水记录会完整保留。"
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.hideCategory(cat.id, cat.name)
                            categoryPendingHide = null
                        }
                    ) {
                        Text("确认隐藏", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { categoryPendingHide = null }) {
                        Text("取消")
                    }
                }
            )
        } else {
            val parentName = uiState.categoryTree.find { it.primary.id == cat.parentId }?.primary?.name
            HideSubCategoryDialog(
                subCategory = cat,
                parentName = parentName,
                categoryTree = uiState.categoryTree,
                loadRecordCount = { viewModel.countRecordsForCategory(cat.id) },
                onDismiss = { categoryPendingHide = null },
                onHideOnly = {
                    viewModel.hideCategory(cat.id, cat.name)
                    categoryPendingHide = null
                },
                onMigrateAndHide = { target ->
                    viewModel.migrateAndHideSubCategory(source = cat, target = target)
                    categoryPendingHide = null
                }
            )
        }
    }
}

private data class MigrationTargetOption(
    val sub: CategoryEntity,
    val parentName: String,
    val isSameParent: Boolean
)

@Composable
private fun HideSubCategoryDialog(
    subCategory: CategoryEntity,
    parentName: String?,
    categoryTree: List<PrimaryCategoryWithChildren>,
    loadRecordCount: suspend () -> Int,
    onDismiss: () -> Unit,
    onHideOnly: () -> Unit,
    onMigrateAndHide: (target: CategoryEntity) -> Unit
) {
    var recordCount by remember(subCategory.id) { mutableStateOf<Int?>(null) }
    var shouldMigrate by remember(subCategory.id) { mutableStateOf(false) }

    // 同收支类型下除自身外的全部可选二级分类，同父级兄弟分类置顶方便快速选择
    val targetOptions = remember(subCategory.id, categoryTree) {
        val sameParent = mutableListOf<MigrationTargetOption>()
        val otherParents = mutableListOf<MigrationTargetOption>()
        for (group in categoryTree) {
            for (child in group.children) {
                if (child.id == subCategory.id) continue
                val option = MigrationTargetOption(
                    sub = child,
                    parentName = group.primary.name,
                    isSameParent = group.primary.id == subCategory.parentId
                )
                if (option.isSameParent) {
                    sameParent.add(option)
                } else {
                    otherParents.add(option)
                }
            }
        }
        sameParent + otherParents
    }

    var selectedTargetId by remember(subCategory.id, targetOptions) {
        mutableStateOf(targetOptions.firstOrNull()?.sub?.id)
    }

    LaunchedEffect(subCategory.id) {
        recordCount = loadRecordCount()
    }

    val selectedTarget = targetOptions.find { it.sub.id == selectedTargetId }?.sub
    val primaryColor = MaterialTheme.colorScheme.primary

    AlertDialog(
        shape = RoundedCornerShape(22.dp),
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryAvatar(
                    categoryName = subCategory.name,
                    parentCategoryName = parentName,
                    fallbackEmoji = subCategory.icon,
                    colorArgb = subCategory.colorArgb,
                    size = 34.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "删除二级分类「${subCategory.name}」",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    val countLabel = when (val c = recordCount) {
                        null -> "正在查询关联流水…"
                        0 -> "当前暂无关联历史流水"
                        else -> "当前共有 $c 条历史流水记录"
                    }
                    Text(
                        text = countLabel,
                        fontSize = 12.sp,
                        color = if ((recordCount ?: 0) > 0) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // 选项 1：默认，仅隐藏并保留原记录
                val keepSelected = !shouldMigrate
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (keepSelected) primaryColor.copy(alpha = 0.08f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        )
                        .border(
                            width = if (keepSelected) 1.2.dp else 0.5.dp,
                            color = if (keepSelected) primaryColor else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .appleClickable(pressedScale = 0.99f) { shouldMigrate = false }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = keepSelected,
                        onClick = { shouldMigrate = false },
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "仅隐藏该分类，保留原记录",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "原历史流水仍保留在「${subCategory.name}」下，仅不再出现在记账选择中",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.sp
                        )
                    }
                }

                // 选项 2：将历史记录转移至其他二级分类后隐藏
                val canMigrate = targetOptions.isNotEmpty()
                val migrateSelected = shouldMigrate && canMigrate
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (migrateSelected) primaryColor.copy(alpha = 0.08f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        )
                        .border(
                            width = if (migrateSelected) 1.2.dp else 0.5.dp,
                            color = if (migrateSelected) primaryColor else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(14.dp)
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .appleClickable(enabled = canMigrate, pressedScale = 0.99f) {
                                if (canMigrate) {
                                    shouldMigrate = true
                                    if (selectedTargetId == null) {
                                        selectedTargetId = targetOptions.firstOrNull()?.sub?.id
                                    }
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = migrateSelected,
                            onClick = {
                                if (canMigrate) {
                                    shouldMigrate = true
                                    if (selectedTargetId == null) {
                                        selectedTargetId = targetOptions.firstOrNull()?.sub?.id
                                    }
                                }
                            },
                            enabled = canMigrate,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "将历史记录转移至其他二级分类",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (canMigrate) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = when {
                                    !canMigrate -> "当前收支类型下暂无其他可转移的二级分类"
                                    (recordCount ?: 0) > 0 -> "将该分类下 ${recordCount} 条记录一并迁移到目标分类后再隐藏"
                                    else -> "选择目标二级分类（当前无历史记录，确认后将直接隐藏）"
                                },
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 16.sp
                            )
                        }
                    }

                    // 选中转移时展开目标二级分类选择列表
                    if (migrateSelected) {
                        AppleListDivider(startIndent = 12.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            targetOptions.forEachIndexed { idx, opt ->
                                val showSameHeader = idx == 0 && opt.isSameParent
                                val showOtherHeader = !opt.isSameParent && (idx == 0 || targetOptions[idx - 1].isSameParent)
                                if (showSameHeader) {
                                    Text(
                                        text = "同属「${opt.parentName}」",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                } else if (showOtherHeader) {
                                    Text(
                                        text = "其他分类下的二级分类",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = if (idx > 0) 6.dp else 2.dp, bottom = 2.dp)
                                    )
                                }

                                val isChosen = selectedTargetId == opt.sub.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isChosen) primaryColor.copy(alpha = 0.14f)
                                            else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                        )
                                        .border(
                                            width = if (isChosen) 1.dp else 0.5.dp,
                                            color = if (isChosen) primaryColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .appleClickable(pressedScale = 0.98f) {
                                            selectedTargetId = opt.sub.id
                                        }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CategoryAvatar(
                                        categoryName = opt.sub.name,
                                        parentCategoryName = opt.parentName,
                                        fallbackEmoji = opt.sub.icon,
                                        colorArgb = opt.sub.colorArgb,
                                        size = 26.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = opt.sub.name,
                                        fontSize = 13.5.sp,
                                        fontWeight = if (isChosen) FontWeight.SemiBold else FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!opt.isSameParent) {
                                        Text(
                                            text = opt.parentName,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(end = 6.dp)
                                        )
                                    }
                                    if (isChosen) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "已选中",
                                            modifier = Modifier.size(16.dp),
                                            tint = primaryColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !shouldMigrate || selectedTarget != null,
                onClick = {
                    if (shouldMigrate) {
                        selectedTarget?.let(onMigrateAndHide)
                    } else {
                        onHideOnly()
                    }
                }
            ) {
                Text(
                    text = if (shouldMigrate) "转移并隐藏" else "确认隐藏",
                    color = if (!shouldMigrate || selectedTarget != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Composable
private fun DragStatusFloatingPill(prompt: SubDragPrompt) {
    val containerColor = if (prompt.isDragging) {
        MaterialTheme.colorScheme.primary
    } else {
        Color(0xFF2E7D52)
    }
    val contentColor = Color.White

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 10.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (prompt.isDragging) Icons.Default.OpenWith else Icons.Default.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = contentColor
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = when {
                    prompt.isDragging && !prompt.hasMoved ->
                        "已拿起「${prompt.categoryName}」· 拖动到目标位置松手放置"
                    prompt.isDragging ->
                        "正在移动「${prompt.categoryName}」· 松手放置到第 ${prompt.targetPosition} 位"
                    else ->
                        "已将「${prompt.categoryName}」放置到第 ${prompt.targetPosition} 位"
                },
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 普通视图下的二级分类流式胶囊：直接支持「长按拿起 → 随指拖动 → 虚线占位预览 → 松手放置」
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DraggableSubCategoryFlow(
    parentId: Long,
    parentName: String,
    children: List<CategoryEntity>,
    onEdit: (CategoryEntity) -> Unit,
    onRequestHide: (CategoryEntity) -> Unit,
    onCommitOrder: (List<CategoryEntity>) -> Unit,
    onDragPromptChange: (SubDragPrompt?) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val chipBgColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val density = LocalDensity.current

    val workingOrder = remember(parentId) { mutableStateListOf<CategoryEntity>() }
    val itemRects = remember(parentId) { mutableStateMapOf<Long, DragItemRect>() }
    var containerCoords by remember(parentId) { mutableStateOf<LayoutCoordinates?>(null) }

    var draggingId by remember(parentId) { mutableStateOf<Long?>(null) }
    var pendingCommittedIds by remember(parentId) { mutableStateOf<List<Long>?>(null) }
    var pointerPos by remember(parentId) { mutableStateOf(Offset.Zero) }
    var grabOffset by remember(parentId) { mutableStateOf(Offset.Zero) }
    var lastDragEndUptimeMs by remember(parentId) { mutableLongStateOf(0L) }

    val latestChildren by rememberUpdatedState(children)
    val latestOnCommitOrder by rememberUpdatedState(onCommitOrder)
    val latestOnDragPromptChange by rememberUpdatedState(onDragPromptChange)

    LaunchedEffect(pendingCommittedIds) {
        if (pendingCommittedIds != null) {
            delay(1500L)
            pendingCommittedIds = null
        }
    }

    LaunchedEffect(children, draggingId, pendingCommittedIds) {
        if (draggingId == null) {
            val expected = pendingCommittedIds
            val incomingIds = children.map { it.id }
            if (expected != null && incomingIds != expected) {
                // 等待 Room 异步写入回流，避免松手瞬间短暂回弹闪烁
                return@LaunchedEffect
            }
            if (expected != null && incomingIds == expected) {
                pendingCommittedIds = null
            }
            workingOrder.clear()
            workingOrder.addAll(children)
            val validIds = incomingIds.toSet()
            itemRects.keys.retainAll(validIds)
        }
    }

    val liftedScale by animateFloatAsState(
        targetValue = if (draggingId != null) 1.07f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "subChipLiftScale"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { containerCoords = it }
            .pointerInput(parentId) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { downOffset ->
                        if (workingOrder.size < 2) return@detectDragGesturesAfterLongPress
                        val hitId = SubCategoryDragHelper.hitTestItemId(
                            x = downOffset.x,
                            y = downOffset.y,
                            rects = itemRects.values
                        ) ?: return@detectDragGesturesAfterLongPress
                        val hitIndex = workingOrder.indexOfFirst { it.id == hitId }
                        val hitRect = itemRects[hitId]
                        if (hitIndex == -1 || hitRect == null) return@detectDragGesturesAfterLongPress

                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        draggingId = hitId
                        pointerPos = downOffset
                        grabOffset = Offset(downOffset.x - hitRect.left, downOffset.y - hitRect.top)
                        latestOnDragPromptChange(
                            SubDragPrompt(
                                categoryName = workingOrder[hitIndex].name,
                                targetPosition = hitIndex + 1,
                                isDragging = true,
                                hasMoved = false
                            )
                        )
                    },
                    onDrag = { change, dragAmount ->
                        val activeId = draggingId ?: return@detectDragGesturesAfterLongPress
                        change.consume()
                        pointerPos += dragAmount

                        val curIndex = workingOrder.indexOfFirst { it.id == activeId }
                        if (curIndex == -1) return@detectDragGesturesAfterLongPress

                        val targetIndex = SubCategoryDragHelper.findFlowDropTargetIndex(
                            pointerX = pointerPos.x,
                            pointerY = pointerPos.y,
                            orderedIds = workingOrder.map { it.id },
                            draggingId = activeId,
                            rectMap = itemRects
                        )

                        if (targetIndex != curIndex && targetIndex in workingOrder.indices) {
                            val moved = workingOrder.removeAt(curIndex)
                            workingOrder.add(targetIndex, moved)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnDragPromptChange(
                                SubDragPrompt(
                                    categoryName = moved.name,
                                    targetPosition = targetIndex + 1,
                                    isDragging = true,
                                    hasMoved = true
                                )
                            )
                        }
                    },
                    onDragEnd = {
                        val activeId = draggingId ?: return@detectDragGesturesAfterLongPress
                        lastDragEndUptimeMs = SystemClock.uptimeMillis()
                        val finalOrder = workingOrder.toList()
                        val finalIndex = finalOrder.indexOfFirst { it.id == activeId }
                        val movedName = finalOrder.getOrNull(finalIndex)?.name.orEmpty()
                        val orderChanged = finalOrder.map { it.id } != latestChildren.map { it.id }

                        if (orderChanged) {
                            pendingCommittedIds = finalOrder.map { it.id }
                            draggingId = null
                            latestOnCommitOrder(finalOrder)
                            latestOnDragPromptChange(
                                SubDragPrompt(
                                    categoryName = movedName,
                                    targetPosition = finalIndex + 1,
                                    isDragging = false,
                                    hasMoved = true
                                )
                            )
                        } else {
                            draggingId = null
                            latestOnDragPromptChange(null)
                        }
                    },
                    onDragCancel = {
                        lastDragEndUptimeMs = SystemClock.uptimeMillis()
                        draggingId = null
                        workingOrder.clear()
                        workingOrder.addAll(latestChildren)
                        latestOnDragPromptChange(null)
                    }
                )
            }
    ) {
        // 以当前顺序签名作为 key，避免 Compose 1.6 FlowRow 内部移动 keyed 子节点时不触发重排，并确保换位后即时刷新每个芯片的坐标
        val orderSignature = workingOrder.joinToString(",") { it.id.toString() }
        key(orderSignature) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                workingOrder.forEach { sub ->
                    val isBeingDragged = draggingId == sub.id
                    val dashStrokePx = with(density) { 1.4.dp.toPx() }
                    val cornerPx = with(density) { 11.dp.toPx() }

                    Row(
                        modifier = Modifier
                            .onGloballyPositioned { coords ->
                                val parent = containerCoords
                                if (parent != null && parent.isAttached && coords.isAttached) {
                                    val box = parent.localBoundingBoxOf(coords, clipBounds = false)
                                    itemRects[sub.id] = DragItemRect(
                                        id = sub.id,
                                        left = box.left,
                                        top = box.top,
                                        right = box.right,
                                        bottom = box.bottom
                                    )
                                }
                            }
                            .clip(RoundedCornerShape(11.dp))
                            .background(
                                if (isBeingDragged) primaryColor.copy(alpha = 0.08f) else chipBgColor
                            )
                            .drawBehind {
                                if (isBeingDragged) {
                                    drawRoundRect(
                                        color = primaryColor.copy(alpha = 0.65f),
                                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                                        style = Stroke(
                                            width = dashStrokePx,
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                        )
                                    )
                                }
                            }
                            .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .alpha(if (isBeingDragged) 0.22f else 1f)
                                .appleClickable(
                                    enabled = draggingId == null,
                                    role = Role.Button,
                                    pressedScale = 0.95f
                                ) {
                                    if (draggingId == null && SystemClock.uptimeMillis() - lastDragEndUptimeMs > 300L) {
                                        onEdit(sub)
                                    }
                                }
                                .padding(vertical = 2.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryAvatar(
                                categoryName = sub.name,
                                parentCategoryName = parentName,
                                fallbackEmoji = sub.icon,
                                colorArgb = sub.colorArgb,
                                size = 24.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = sub.name,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        IconButton(
                            onClick = {
                                if (draggingId == null && SystemClock.uptimeMillis() - lastDragEndUptimeMs > 300L) {
                                    onRequestHide(sub)
                                }
                            },
                            enabled = draggingId == null,
                            modifier = Modifier
                                .size(28.dp)
                                .alpha(if (isBeingDragged) 0f else if (draggingId != null) 0.35f else 1f)
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "隐藏二级分类 ${sub.name}",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 随手指悬浮移动的浮起胶囊 + 实时目标位次角标
        val activeId = draggingId
        if (activeId != null) {
            val activeIndex = workingOrder.indexOfFirst { it.id == activeId }
            val activeSub = workingOrder.getOrNull(activeIndex)
            if (activeSub != null) {
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (pointerPos.x - grabOffset.x).roundToInt(),
                                y = (pointerPos.y - grabOffset.y).roundToInt()
                            )
                        }
                        .zIndex(20f)
                        .graphicsLayer {
                            scaleX = liftedScale
                            scaleY = liftedScale
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .shadow(12.dp, RoundedCornerShape(12.dp), ambientColor = primaryColor.copy(alpha = 0.25f))
                            .clip(RoundedCornerShape(12.dp))
                            .background(surfaceColor)
                            .border(1.6.dp, primaryColor, RoundedCornerShape(12.dp))
                            .padding(start = 9.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryAvatar(
                            categoryName = activeSub.name,
                            parentCategoryName = parentName,
                            fallbackEmoji = activeSub.icon,
                            colorArgb = activeSub.colorArgb,
                            size = 24.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = activeSub.name,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.DragIndicator,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = primaryColor
                        )
                    }

                    // 悬浮位次提示徽标
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 8.dp, y = (-12).dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(primaryColor)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "第 ${activeIndex + 1} 位",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

/**
 * 排序模式下的纵向二级分类列表：同时支持「整行长按拖动放置」「右侧把手直接拖动」与「上下箭头微调」
 */
@Composable
private fun SubCategoryReorderList(
    parentId: Long,
    parentName: String,
    children: List<CategoryEntity>,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    onCommitOrder: (List<CategoryEntity>) -> Unit,
    onDragPromptChange: (SubDragPrompt?) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val density = LocalDensity.current
    val rowStepPx = with(density) { 46.dp.toPx() }

    val workingOrder = remember(parentId) { mutableStateListOf<CategoryEntity>() }
    val itemRects = remember(parentId) { mutableStateMapOf<Long, DragItemRect>() }
    var containerCoords by remember(parentId) { mutableStateOf<LayoutCoordinates?>(null) }

    var draggingId by remember(parentId) { mutableStateOf<Long?>(null) }
    var pendingCommittedIds by remember(parentId) { mutableStateOf<List<Long>?>(null) }
    var pointerY by remember(parentId) { mutableStateOf(0f) }
    var grabOffsetY by remember(parentId) { mutableStateOf(0f) }

    val latestChildren by rememberUpdatedState(children)
    val latestOnCommitOrder by rememberUpdatedState(onCommitOrder)
    val latestOnDragPromptChange by rememberUpdatedState(onDragPromptChange)
    val latestOnMove by rememberUpdatedState(onMove)

    LaunchedEffect(pendingCommittedIds) {
        if (pendingCommittedIds != null) {
            delay(1500L)
            pendingCommittedIds = null
        }
    }

    LaunchedEffect(children, draggingId, pendingCommittedIds) {
        if (draggingId == null) {
            val expected = pendingCommittedIds
            val incomingIds = children.map { it.id }
            if (expected != null && incomingIds != expected) {
                return@LaunchedEffect
            }
            if (expected != null && incomingIds == expected) {
                pendingCommittedIds = null
            }
            workingOrder.clear()
            workingOrder.addAll(children)
            val validIds = incomingIds.toSet()
            itemRects.keys.retainAll(validIds)
        }
    }

    val liftedScale by animateFloatAsState(
        targetValue = if (draggingId != null) 1.03f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "subRowLiftScale"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { containerCoords = it }
            .pointerInput(parentId) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { downOffset ->
                        if (workingOrder.size < 2) return@detectDragGesturesAfterLongPress
                        val hitId = SubCategoryDragHelper.hitTestItemId(
                            x = downOffset.x,
                            y = downOffset.y,
                            rects = itemRects.values
                        ) ?: return@detectDragGesturesAfterLongPress
                        val hitIndex = workingOrder.indexOfFirst { it.id == hitId }
                        val hitRect = itemRects[hitId]
                        if (hitIndex == -1 || hitRect == null) return@detectDragGesturesAfterLongPress

                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        draggingId = hitId
                        pointerY = downOffset.y
                        grabOffsetY = downOffset.y - hitRect.top
                        latestOnDragPromptChange(
                            SubDragPrompt(
                                categoryName = workingOrder[hitIndex].name,
                                targetPosition = hitIndex + 1,
                                isDragging = true,
                                hasMoved = false
                            )
                        )
                    },
                    onDrag = { change, dragAmount ->
                        val activeId = draggingId ?: return@detectDragGesturesAfterLongPress
                        change.consume()
                        pointerY += dragAmount.y

                        val curIndex = workingOrder.indexOfFirst { it.id == activeId }
                        if (curIndex == -1) return@detectDragGesturesAfterLongPress

                        val targetIndex = SubCategoryDragHelper.findVerticalDropTargetIndex(
                            pointerY = pointerY,
                            orderedIds = workingOrder.map { it.id },
                            draggingId = activeId,
                            rectMap = itemRects
                        )

                        if (targetIndex != curIndex && targetIndex in workingOrder.indices) {
                            val moved = workingOrder.removeAt(curIndex)
                            workingOrder.add(targetIndex, moved)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnDragPromptChange(
                                SubDragPrompt(
                                    categoryName = moved.name,
                                    targetPosition = targetIndex + 1,
                                    isDragging = true,
                                    hasMoved = true
                                )
                            )
                        }
                    },
                    onDragEnd = {
                        val activeId = draggingId ?: return@detectDragGesturesAfterLongPress
                        val finalOrder = workingOrder.toList()
                        val finalIndex = finalOrder.indexOfFirst { it.id == activeId }
                        val movedName = finalOrder.getOrNull(finalIndex)?.name.orEmpty()
                        val orderChanged = finalOrder.map { it.id } != latestChildren.map { it.id }

                        if (orderChanged) {
                            pendingCommittedIds = finalOrder.map { it.id }
                            draggingId = null
                            latestOnCommitOrder(finalOrder)
                            latestOnDragPromptChange(
                                SubDragPrompt(
                                    categoryName = movedName,
                                    targetPosition = finalIndex + 1,
                                    isDragging = false,
                                    hasMoved = true
                                )
                            )
                        } else {
                            draggingId = null
                            latestOnDragPromptChange(null)
                        }
                    },
                    onDragCancel = {
                        draggingId = null
                        workingOrder.clear()
                        workingOrder.addAll(latestChildren)
                        latestOnDragPromptChange(null)
                    }
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .border(
                    0.5.dp,
                    MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(14.dp)
                )
        ) {
            workingOrder.forEachIndexed { index, sub ->
                key(sub.id) {
                    val isBeingDragged = draggingId == sub.id
                    val currentIndex by rememberUpdatedState(index)
                    val latestCount by rememberUpdatedState(workingOrder.size)
                    var handleDragAccumulator by remember(parentId, sub.id) { mutableStateOf(0f) }
                    var handleMoved by remember(parentId, sub.id) { mutableStateOf(false) }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                val parent = containerCoords
                                if (parent != null && parent.isAttached && coords.isAttached) {
                                    val box = parent.localBoundingBoxOf(coords, clipBounds = false)
                                    itemRects[sub.id] = DragItemRect(
                                        id = sub.id,
                                        left = box.left,
                                        top = box.top,
                                        right = box.right,
                                        bottom = box.bottom
                                    )
                                }
                            }
                            .background(if (isBeingDragged) primaryColor.copy(alpha = 0.08f) else Color.Transparent)
                            .alpha(if (isBeingDragged) 0.25f else 1f)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${index + 1}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        CategoryAvatar(
                            categoryName = sub.name,
                            parentCategoryName = parentName,
                            fallbackEmoji = sub.icon,
                            colorArgb = sub.colorArgb,
                            size = 28.dp
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = sub.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )

                        IconButton(
                            onClick = { latestOnMove(index, index - 1) },
                            enabled = index > 0 && draggingId == null,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Default.ArrowUpward,
                                contentDescription = "上移 ${sub.name}",
                                modifier = Modifier.size(16.dp),
                                tint = if (index > 0) primaryColor else MaterialTheme.colorScheme.outlineVariant
                            )
                        }

                        IconButton(
                            onClick = { latestOnMove(index, index + 1) },
                            enabled = index < workingOrder.lastIndex && draggingId == null,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Default.ArrowDownward,
                                contentDescription = "下移 ${sub.name}",
                                modifier = Modifier.size(16.dp),
                                tint = if (index < workingOrder.lastIndex) primaryColor else MaterialTheme.colorScheme.outlineVariant
                            )
                        }

                        // 右侧把手支持直接拖动（无需等待长按）
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .pointerInput(parentId, sub.id) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            handleDragAccumulator = 0f
                                            handleMoved = false
                                            latestOnDragPromptChange(
                                                SubDragPrompt(
                                                    categoryName = sub.name,
                                                    targetPosition = currentIndex + 1,
                                                    isDragging = true,
                                                    hasMoved = false
                                                )
                                            )
                                        },
                                        onDragEnd = {
                                            handleDragAccumulator = 0f
                                            if (handleMoved) {
                                                latestOnDragPromptChange(
                                                    SubDragPrompt(
                                                        categoryName = sub.name,
                                                        targetPosition = currentIndex + 1,
                                                        isDragging = false,
                                                        hasMoved = true
                                                    )
                                                )
                                            } else {
                                                latestOnDragPromptChange(null)
                                            }
                                            handleMoved = false
                                        },
                                        onDragCancel = {
                                            handleDragAccumulator = 0f
                                            handleMoved = false
                                            latestOnDragPromptChange(null)
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            handleDragAccumulator += dragAmount
                                            val cur = currentIndex
                                            val maxIdx = latestCount - 1
                                            if (handleDragAccumulator > rowStepPx && cur < maxIdx) {
                                                handleDragAccumulator -= rowStepPx
                                                handleMoved = true
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                latestOnMove(cur, cur + 1)
                                                latestOnDragPromptChange(
                                                    SubDragPrompt(
                                                        categoryName = sub.name,
                                                        targetPosition = cur + 2,
                                                        isDragging = true,
                                                        hasMoved = true
                                                    )
                                                )
                                            } else if (handleDragAccumulator < -rowStepPx && cur > 0) {
                                                handleDragAccumulator += rowStepPx
                                                handleMoved = true
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                latestOnMove(cur, cur - 1)
                                                latestOnDragPromptChange(
                                                    SubDragPrompt(
                                                        categoryName = sub.name,
                                                        targetPosition = cur,
                                                        isDragging = true,
                                                        hasMoved = true
                                                    )
                                                )
                                            }
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.DragHandle,
                                contentDescription = "拖动调整 ${sub.name} 顺序",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (index < workingOrder.lastIndex) {
                        AppleListDivider(startIndent = 44.dp)
                    }
                }
            }
        }

        // 长按整行拖动时的浮起预览卡片
        val activeId = draggingId
        if (activeId != null) {
            val activeIndex = workingOrder.indexOfFirst { it.id == activeId }
            val activeSub = workingOrder.getOrNull(activeIndex)
            if (activeSub != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(0, (pointerY - grabOffsetY).roundToInt()) }
                        .zIndex(20f)
                        .graphicsLayer {
                            scaleX = liftedScale
                            scaleY = liftedScale
                        }
                        .shadow(10.dp, RoundedCornerShape(12.dp), ambientColor = primaryColor.copy(alpha = 0.25f))
                        .clip(RoundedCornerShape(12.dp))
                        .background(surfaceColor)
                        .border(1.5.dp, primaryColor, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(primaryColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${activeIndex + 1}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    CategoryAvatar(
                        categoryName = activeSub.name,
                        parentCategoryName = parentName,
                        fallbackEmoji = activeSub.icon,
                        colorArgb = activeSub.colorArgb,
                        size = 28.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = activeSub.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "松手放置",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryColor
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        Icons.Default.DragHandle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = primaryColor
                    )
                }
            }
        }
    }
}

/**
 * 一级分类专注排序列表（点击右上角「排序」后仅展示一级分类）：
 * 1. 隐藏所有二级分类，单屏可同时展示十余个一级分类，大幅扩大拖动范围与视野；
 * 2. 支持「按住任意一级分类直接上下拖动」（一屏内全行即时直拖；超出一屏时右侧把手即时直拖、整行长按直拖，且拖至上下边缘自动平滑滚动）；
 * 3. 松手后一次性原子提交顺序至 Room，并带防抖回流守卫杜绝闪烁。
 */
@Composable
private fun PrimaryCategoryReorderList(
    selectedType: Int,
    groups: List<PrimaryCategoryWithChildren>,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    onCommitOrder: (List<CategoryEntity>) -> Unit,
    onDragPromptChange: (SubDragPrompt?) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val density = LocalDensity.current
    val scrollState = rememberScrollState()

    val workingOrder = remember(selectedType) { mutableStateListOf<PrimaryCategoryWithChildren>() }
    val itemRects = remember(selectedType) { mutableStateMapOf<Long, DragItemRect>() }
    var containerCoords by remember(selectedType) { mutableStateOf<LayoutCoordinates?>(null) }
    var viewportHeightPx by remember(selectedType) { mutableFloatStateOf(0f) }

    var draggingId by remember(selectedType) { mutableStateOf<Long?>(null) }
    var pendingCommittedIds by remember(selectedType) { mutableStateOf<List<Long>?>(null) }
    var pointerY by remember(selectedType) { mutableFloatStateOf(0f) }
    var grabOffsetY by remember(selectedType) { mutableFloatStateOf(0f) }

    val latestGroups by rememberUpdatedState(groups)
    val latestOnCommitOrder by rememberUpdatedState(onCommitOrder)
    val latestOnDragPromptChange by rememberUpdatedState(onDragPromptChange)
    val latestOnMove by rememberUpdatedState(onMove)

    LaunchedEffect(pendingCommittedIds) {
        if (pendingCommittedIds != null) {
            delay(1500L)
            pendingCommittedIds = null
        }
    }

    LaunchedEffect(groups, draggingId, pendingCommittedIds) {
        if (draggingId == null) {
            val expected = pendingCommittedIds
            val incomingIds = groups.map { it.primary.id }
            if (expected != null && incomingIds != expected) {
                return@LaunchedEffect
            }
            if (expected != null && incomingIds == expected) {
                pendingCommittedIds = null
            }
            workingOrder.clear()
            workingOrder.addAll(groups)
            val validIds = incomingIds.toSet()
            itemRects.keys.retainAll(validIds)
        }
    }

    fun startDragForId(hitId: Long, localY: Float) {
        if (workingOrder.size < 2) return
        val hitIndex = workingOrder.indexOfFirst { it.primary.id == hitId }
        val hitRect = itemRects[hitId]
        if (hitIndex == -1 || hitRect == null) return

        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        draggingId = hitId
        pointerY = localY
        grabOffsetY = (localY - hitRect.top).coerceIn(0f, hitRect.height)
        latestOnDragPromptChange(
            SubDragPrompt(
                categoryName = workingOrder[hitIndex].primary.name,
                targetPosition = hitIndex + 1,
                isDragging = true,
                hasMoved = false
            )
        )
    }

    fun applyDragDelta(deltaY: Float) {
        val activeId = draggingId ?: return
        val maxY = containerCoords?.size?.height?.toFloat()?.coerceAtLeast(1f) ?: Float.MAX_VALUE
        pointerY = (pointerY + deltaY).coerceIn(0f, maxY)

        val curIndex = workingOrder.indexOfFirst { it.primary.id == activeId }
        if (curIndex == -1) return

        val targetIndex = SubCategoryDragHelper.findVerticalDropTargetIndex(
            pointerY = pointerY,
            orderedIds = workingOrder.map { it.primary.id },
            draggingId = activeId,
            rectMap = itemRects
        )
        if (targetIndex != curIndex && targetIndex in workingOrder.indices) {
            val moved = workingOrder.removeAt(curIndex)
            workingOrder.add(targetIndex, moved)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            latestOnDragPromptChange(
                SubDragPrompt(
                    categoryName = moved.primary.name,
                    targetPosition = targetIndex + 1,
                    isDragging = true,
                    hasMoved = true
                )
            )
        }
    }

    fun finishDrag() {
        val activeId = draggingId ?: return
        val finalOrder = workingOrder.toList()
        val finalIndex = finalOrder.indexOfFirst { it.primary.id == activeId }
        val movedName = finalOrder.getOrNull(finalIndex)?.primary?.name.orEmpty()
        val orderChanged = finalOrder.map { it.primary.id } != latestGroups.map { it.primary.id }

        if (orderChanged) {
            pendingCommittedIds = finalOrder.map { it.primary.id }
            draggingId = null
            latestOnCommitOrder(finalOrder.map { it.primary })
            latestOnDragPromptChange(
                SubDragPrompt(
                    categoryName = movedName,
                    targetPosition = finalIndex + 1,
                    isDragging = false,
                    hasMoved = true
                )
            )
        } else {
            draggingId = null
            latestOnDragPromptChange(null)
        }
    }

    fun cancelDrag() {
        draggingId = null
        workingOrder.clear()
        workingOrder.addAll(latestGroups)
        latestOnDragPromptChange(null)
    }

    // 拖动靠近视口顶部或底部边缘时自动平滑滚动，确保超出一屏也能一次拖到位
    LaunchedEffect(draggingId) {
        if (draggingId == null) return@LaunchedEffect
        val edgeZonePx = with(density) { 64.dp.toPx() }
        val maxStepPerFrame = with(density) { 12.dp.toPx() }
        while (draggingId != null) {
            withFrameNanos {
                // 等待下一帧同步滚动
            }
            if (viewportHeightPx <= 0f || scrollState.maxValue <= 0) continue
            val viewportY = pointerY - scrollState.value
            val scrollDelta = when {
                viewportY < edgeZonePx && scrollState.value > 0 -> {
                    val ratio = ((edgeZonePx - viewportY) / edgeZonePx).coerceIn(0f, 1f)
                    -maxStepPerFrame * ratio
                }
                viewportY > viewportHeightPx - edgeZonePx && scrollState.value < scrollState.maxValue -> {
                    val ratio = ((viewportY - (viewportHeightPx - edgeZonePx)) / edgeZonePx).coerceIn(0f, 1f)
                    maxStepPerFrame * ratio
                }
                else -> 0f
            }
            if (scrollDelta != 0f) {
                val consumed = scrollState.scrollBy(scrollDelta)
                if (consumed != 0f) {
                    applyDragDelta(consumed)
                }
            }
        }
    }

    val liftedScale by animateFloatAsState(
        targetValue = if (draggingId != null) 1.03f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "primaryRowLiftScale"
    )

    // 当全部一级分类可在一屏内完整显示时，整行任意位置按住即可直接拖动；
    // 若超过一屏，整行支持长按直拖、右侧把手随时免长按直拖，兼顾列表滚动与自由拖拽。
    val canDirectDragWholeList = scrollState.maxValue == 0

    Box(
        modifier = modifier
            .onSizeChanged { viewportHeightPx = it.height.toFloat() }
            .verticalScroll(scrollState, enabled = draggingId == null)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 48.dp)
                .onGloballyPositioned { containerCoords = it }
                .pointerInput(selectedType, canDirectDragWholeList) {
                    if (canDirectDragWholeList) {
                        detectVerticalDragGestures(
                            onDragStart = { downOffset ->
                                val hitId = SubCategoryDragHelper.hitTestItemId(
                                    x = downOffset.x,
                                    y = downOffset.y,
                                    rects = itemRects.values
                                ) ?: return@detectVerticalDragGestures
                                startDragForId(hitId, downOffset.y)
                            },
                            onVerticalDrag = { change, dragAmount ->
                                if (draggingId == null) return@detectVerticalDragGestures
                                change.consume()
                                applyDragDelta(dragAmount)
                            },
                            onDragEnd = { finishDrag() },
                            onDragCancel = { cancelDrag() }
                        )
                    } else {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { downOffset ->
                                val hitId = SubCategoryDragHelper.hitTestItemId(
                                    x = downOffset.x,
                                    y = downOffset.y,
                                    rects = itemRects.values
                                ) ?: return@detectDragGesturesAfterLongPress
                                startDragForId(hitId, downOffset.y)
                            },
                            onDrag = { change, dragAmount ->
                                if (draggingId == null) return@detectDragGesturesAfterLongPress
                                change.consume()
                                applyDragDelta(dragAmount.y)
                            },
                            onDragEnd = { finishDrag() },
                            onDragCancel = { cancelDrag() }
                        )
                    }
                }
        ) {
            AppleCard {
                Column(modifier = Modifier.fillMaxWidth()) {
                    workingOrder.forEachIndexed { index, group ->
                        key(group.primary.id) {
                            val isBeingDragged = draggingId == group.primary.id
                            val dashStrokePx = with(density) { 1.3.dp.toPx() }
                            val cornerPx = with(density) { 12.dp.toPx() }
                            var handleCoords by remember(group.primary.id) { mutableStateOf<LayoutCoordinates?>(null) }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onGloballyPositioned { coords ->
                                        val parent = containerCoords
                                        if (parent != null && parent.isAttached && coords.isAttached) {
                                            val box = parent.localBoundingBoxOf(coords, clipBounds = false)
                                            itemRects[group.primary.id] = DragItemRect(
                                                id = group.primary.id,
                                                left = box.left,
                                                top = box.top,
                                                right = box.right,
                                                bottom = box.bottom
                                            )
                                        }
                                    }
                                    .background(
                                        if (isBeingDragged) primaryColor.copy(alpha = 0.08f) else Color.Transparent
                                    )
                                    .drawBehind {
                                        if (isBeingDragged) {
                                            drawRoundRect(
                                                color = primaryColor.copy(alpha = 0.55f),
                                                cornerRadius = CornerRadius(cornerPx, cornerPx),
                                                style = Stroke(
                                                    width = dashStrokePx,
                                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                                )
                                            )
                                        }
                                    }
                                    .alpha(if (isBeingDragged) 0.22f else 1f)
                                    .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // 序号圆标
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${index + 1}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Spacer(modifier = Modifier.width(10.dp))

                                CategoryAvatar(
                                    categoryName = group.primary.name,
                                    parentCategoryName = null,
                                    fallbackEmoji = group.primary.icon,
                                    colorArgb = group.primary.colorArgb,
                                    size = 34.dp
                                )

                                Spacer(modifier = Modifier.width(10.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = group.primary.name,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (group.children.isNotEmpty()) {
                                        Text(
                                            text = "${group.children.size} 个二级分类",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                // 上下微调按钮
                                IconButton(
                                    onClick = { latestOnMove(index, index - 1) },
                                    enabled = index > 0 && draggingId == null,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        Icons.Default.ArrowUpward,
                                        contentDescription = "上移 ${group.primary.name}",
                                        modifier = Modifier.size(16.dp),
                                        tint = if (index > 0) primaryColor else MaterialTheme.colorScheme.outlineVariant
                                    )
                                }

                                IconButton(
                                    onClick = { latestOnMove(index, index + 1) },
                                    enabled = index < workingOrder.lastIndex && draggingId == null,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        Icons.Default.ArrowDownward,
                                        contentDescription = "下移 ${group.primary.name}",
                                        modifier = Modifier.size(16.dp),
                                        tint = if (index < workingOrder.lastIndex) primaryColor else MaterialTheme.colorScheme.outlineVariant
                                    )
                                }

                                // 右侧拖动把手（无论是否超出一屏，按住立即拖动无需等待长按）
                                Box(
                                    modifier = Modifier
                                        .size(width = 44.dp, height = 38.dp)
                                        .onGloballyPositioned { handleCoords = it }
                                        .pointerInput(selectedType, group.primary.id) {
                                            detectVerticalDragGestures(
                                                onDragStart = { downOffset ->
                                                    val localY = run {
                                                        val p = containerCoords
                                                        val h = handleCoords
                                                        if (p != null && h != null && p.isAttached && h.isAttached) {
                                                            p.localPositionOf(h, downOffset).y
                                                        } else {
                                                            itemRects[group.primary.id]?.centerY ?: 0f
                                                        }
                                                    }
                                                    startDragForId(group.primary.id, localY)
                                                },
                                                onVerticalDrag = { change, dragAmount ->
                                                    if (draggingId == null) return@detectVerticalDragGestures
                                                    change.consume()
                                                    applyDragDelta(dragAmount)
                                                },
                                                onDragEnd = { finishDrag() },
                                                onDragCancel = { cancelDrag() }
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.DragHandle,
                                        contentDescription = "按住拖动调整 ${group.primary.name} 顺序",
                                        modifier = Modifier.size(20.dp),
                                        tint = primaryColor.copy(alpha = 0.85f)
                                    )
                                }
                            }

                            if (index < workingOrder.lastIndex) {
                                AppleListDivider(startIndent = 46.dp)
                            }
                        }
                    }
                }
            }

            // 随手指悬浮移动的一级分类浮起卡片
            val activeId = draggingId
            if (activeId != null) {
                val activeIndex = workingOrder.indexOfFirst { it.primary.id == activeId }
                val activeGroup = workingOrder.getOrNull(activeIndex)
                if (activeGroup != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset { IntOffset(0, (pointerY - grabOffsetY).roundToInt()) }
                            .zIndex(20f)
                            .graphicsLayer {
                                scaleX = liftedScale
                                scaleY = liftedScale
                            }
                            .shadow(12.dp, RoundedCornerShape(14.dp), ambientColor = primaryColor.copy(alpha = 0.28f))
                            .clip(RoundedCornerShape(14.dp))
                            .background(surfaceColor)
                            .border(1.6.dp, primaryColor, RoundedCornerShape(14.dp))
                            .padding(start = 14.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(primaryColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${activeIndex + 1}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        CategoryAvatar(
                            categoryName = activeGroup.primary.name,
                            parentCategoryName = null,
                            fallbackEmoji = activeGroup.primary.icon,
                            colorArgb = activeGroup.primary.colorArgb,
                            size = 34.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeGroup.primary.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (activeGroup.children.isNotEmpty()) {
                                Text(
                                    text = "${activeGroup.children.size} 个二级分类",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = "松手放置",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryColor
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            Icons.Default.DragHandle,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = primaryColor
                        )
                    }
                }
            }
        }
    }
}
