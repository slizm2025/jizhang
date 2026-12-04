package com.example.jizhang.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val PRESET_EMOJIS = listOf(
    "🍜", "🍚", "🥐", "🍱", "🍲", "☕", "🧃", "🥦", "🍺", "🍎", "🍰", "🍔",
    "🚗", "🚕", "🚌", "🚇", "🚄", "✈️", "🚲", "🛵", "⛽", "🅿️", "🛣️", "🚢",
    "🛒", "🛍️", "🧴", "👔", "👗", "📱", "💻", "📺", "🛋️", "💄", "👟", "⌚",
    "🏠", "🔑", "🏦", "🏢", "⚡", "💧", "🔥", "📶", "🧹", "🛏️", "🚪", "🪴",
    "💊", "🩺", "📋", "🦷", "🏥", "🛡️", "🩹", "💉", "🧬", "🧪", "🩻",
    "🎮", "🎬", "🎟️", "🏖️", "🏋️", "🎵", "🎧", "📷", "⚽", "🏸", "🎨", "🎪",
    "🎁", "🧧", "🍻", "💌", "💐", "🎉", "🎈", "🎂", "💍", "🤝", "🎀",
    "📚", "📖", "🎓", "📜", "✏️", "📐", "💼", "📝", "📊", "📁", "🗂️",
    "🐾", "🐱", "🐶", "🥫", "✂️", "👶", "🍼", "🧸", "👕", "🧩", "🚼",
    "🔧", "🛢️", "📑", "🎫", "📦", "🏷️", "💰", "💵", "💳", "📈", "🏆", "⏱️",
    "🧾", "🔄", "🏧", "🪙", "💎", "🔒"
).distinct()

val PRESET_COLORS = listOf(
    0xFF266A46.toInt(), // Deep Tea
    0xFF4F9A66.toInt(), // Young Shoot
    0xFF3C7A72.toInt(), // Celadon
    0xFF7CC292.toInt(), // Moonleaf
    0xFFC85549.toInt(), // Terracotta Coral
    0xFFC98A32.toInt(), // Honey Amber
    0xFF549CA8.toInt(), // Stream
    0xFF736694.toInt(), // Wisteria
    0xFFCC7183.toInt(), // Blossom
    0xFFC4A574.toInt(), // Bamboo Husk
    0xFF64766C.toInt(), // Quiet Sage
    0xFF8D6E63.toInt()  // Soil
)

/**
 * 统一可爱图标选择器：
 * 与全站展示完全共用 CuteIconBadge，按日常场景分组浏览（同时保留 Emoji 兼容分组）。
 */
@Composable
fun EmojiPickerDialog(
    onDismissRequest: () -> Unit,
    onEmojiSelected: (String) -> Unit,
    selectedIcon: String? = null
) {
    var selectedGroup by remember { mutableStateOf("全部") }

    AlertDialog(
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismissRequest,
        title = {
            Text(
                "选择图标",
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 场景分类横向胶囊栏
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CuteIconCatalog.groups.forEach { group ->
                        val isSelected = selectedGroup == group
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                )
                                .appleClickable(role = Role.Tab, pressedScale = 0.95f) {
                                    selectedGroup = group
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = group,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (selectedGroup == "Emoji") {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(5),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(310.dp)
                    ) {
                        items(PRESET_EMOJIS) { emoji ->
                            val isChosen = selectedIcon == emoji
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isChosen) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    )
                                    .border(
                                        width = if (isChosen) 1.5.dp else 0.5.dp,
                                        color = if (isChosen) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        onEmojiSelected(emoji)
                                        onDismissRequest()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = emoji, fontSize = 22.sp)
                            }
                        }
                    }
                } else {
                    val entries = remember(selectedGroup) {
                        if (selectedGroup == "全部") CuteIconCatalog.allEntries
                        else CuteIconCatalog.allEntries.filter { it.group == selectedGroup }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(330.dp)
                    ) {
                        items(entries, key = { it.key }) { entry ->
                            val isChosen = selectedIcon == entry.key
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isChosen) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                        else Color.Transparent
                                    )
                                    .border(
                                        width = if (isChosen) 1.5.dp else 0.dp,
                                        color = if (isChosen) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .appleClickable(role = Role.Button, pressedScale = 0.93f) {
                                        onEmojiSelected(entry.key)
                                        onDismissRequest()
                                    }
                                    .padding(vertical = 5.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CuteIconBadge(entry = entry, size = 44.dp)
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = entry.label,
                                    fontSize = 10.sp,
                                    color = if (isChosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (isChosen) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) {
                Text("关闭", fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
fun ColorPickerDialog(
    onDismissRequest: () -> Unit,
    onColorSelected: (Int) -> Unit
) {
    AlertDialog(
        shape = RoundedCornerShape(22.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismissRequest,
        title = {
            Text(
                "选择颜色",
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                items(PRESET_COLORS) { colorArgb ->
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(colorArgb))
                            .clickable {
                                onColorSelected(colorArgb)
                                onDismissRequest()
                            }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) {
                Text("取消")
            }
        }
    )
}
