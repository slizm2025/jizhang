package com.example.jizhang.ui.ledger

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Unarchive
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.ColorPickerDialog
import com.example.jizhang.ui.common.CuteIconCatalog
import com.example.jizhang.ui.common.EmojiPickerDialog
import com.example.jizhang.ui.common.LedgerAvatar
import com.example.jizhang.ui.common.appleClickable

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerManageScreen(
    onNavigateBack: () -> Unit,
    viewModel: LedgerViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var editingLedger by remember { mutableStateOf<LedgerEntity?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.message.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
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
                        "账本管理",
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
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { isCreatingNew = true },
                containerColor = MaterialTheme.colorScheme.primary,
                shape = CircleShape,
                modifier = Modifier.shadow(elevation = 6.dp, shape = CircleShape)
            ) {
                Icon(Icons.Default.Add, contentDescription = "新增账本", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(28.dp))
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                AppleCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        uiState.ledgers.forEachIndexed { index, ledger ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LedgerAvatar(
                                    ledgerName = ledger.name,
                                    fallbackEmoji = ledger.icon,
                                    colorArgb = ledger.colorArgb,
                                    size = 44.dp
                                )

                                Spacer(modifier = Modifier.width(14.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ledger.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (ledger.archived) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                    )
                                    if (ledger.archived) {
                                        Text("已归档", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                                    }
                                }

                                IconButton(onClick = { editingLedger = ledger }) {
                                    Icon(Icons.Default.Edit, contentDescription = "编辑", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                IconButton(onClick = { viewModel.toggleArchive(ledger) }) {
                                    Icon(
                                        if (ledger.archived) Icons.Default.Unarchive else Icons.Default.Archive,
                                        contentDescription = if (ledger.archived) "取消归档" else "归档",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (index < uiState.ledgers.size - 1) {
                                AppleListDivider(startIndent = 72.dp)
                            }
                        }
                    }
                }
            }
        }
    }

    // 新增/编辑账本弹窗
    if (isCreatingNew || editingLedger != null) {
        var name by remember(editingLedger?.id, isCreatingNew) { mutableStateOf(editingLedger?.name ?: "") }
        var icon by remember(editingLedger?.id, isCreatingNew) { mutableStateOf(editingLedger?.icon ?: "art:ledger_daily") }
        var colorArgb by remember(editingLedger?.id, isCreatingNew) { mutableStateOf(editingLedger?.colorArgb ?: 0xFF266A46.toInt()) }
        var showEmojiPicker by remember(editingLedger?.id, isCreatingNew) { mutableStateOf(false) }
        var showColorPicker by remember(editingLedger?.id, isCreatingNew) { mutableStateOf(false) }

        AlertDialog(
            shape = RoundedCornerShape(22.dp),
            onDismissRequest = {
                isCreatingNew = false
                editingLedger = null
            },
            title = { Text(if (isCreatingNew) "新增账本" else "编辑账本", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("账本名称") },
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
                        // 图标选择触发（与主界面完全一致）
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("图标", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .appleClickable(role = Role.Button, pressedScale = 0.9f) { showEmojiPicker = true },
                                contentAlignment = Alignment.Center
                            ) {
                                LedgerAvatar(
                                    ledgerName = name,
                                    fallbackEmoji = icon,
                                    colorArgb = colorArgb,
                                    size = 52.dp
                                )
                            }
                        }

                        // 颜色选择触发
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
                            if (isCreatingNew) {
                                viewModel.addLedger(name, icon, colorArgb)
                            } else editingLedger?.let {
                                viewModel.updateLedger(it.copy(name = name, icon = icon, colorArgb = colorArgb))
                            }
                            isCreatingNew = false
                            editingLedger = null
                        }
                    }
                ) {
                    Text("保存", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        isCreatingNew = false
                        editingLedger = null
                    }
                ) {
                    Text("取消")
                }
            }
        )

        if (showEmojiPicker) {
            EmojiPickerDialog(
                onDismissRequest = { showEmojiPicker = false },
                onEmojiSelected = { icon = it },
                selectedIcon = CuteIconCatalog.resolveLedgerIcon(icon, name).key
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
