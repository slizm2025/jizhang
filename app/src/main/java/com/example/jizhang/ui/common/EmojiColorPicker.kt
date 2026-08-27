package com.example.jizhang.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val PRESET_EMOJIS = listOf(
    // 餐饮 / 食品
    "🍜", "🍚", "🥐", "🍱", "🍲", "☕", "🧃", "🥦", "🍺", "🍎", "🍰", "🍔",
    // 交通 / 出行
    "🚗", "🚕", "🚌", "🚇", "🚄", "✈️", "🚲", "🛵", "⛽", "🅿️", "🛣️", "🚢",
    // 购物 / 数码 / 生活
    "🛒", "🛍️", "🧴", "👔", "👗", "📱", "💻", "📺", "🛋️", "💄", "👟", "⌚",
    // 居住 / 居家
    "🏠", "🔑", "🏦", "🏢", "⚡", "💧", "🔥", "📶", "🧹", "🛏️", "🚪", "🪴",
    // 医疗 / 健康
    "💊", "🩺", "📋", "🦷", "🏥", "🛡️", "🩹", "💉", "🧬", "🧴", "🧪", "🩻",
    // 娱乐 / 休闲 / 运动
    "🎮", "🎬", "🎟️", "🏖️", "🏋️", "🎵", "🎧", "📷", "⚽", "🏸", "🎨", "🎪",
    // 人情 / 社交 / 节日
    "🎁", "🧧", "🍻", "💌", "💐", "🎉", "🎈", "🎂", "💍", "🤝", "💐", "🎀",
    // 学习 / 办公
    "📚", "📖", "🎓", "📜", "✏️", "📐", "💻", "💼", "📝", "📊", "📁", "🗂️",
    // 宠物 / 亲子
    "🐾", "🐱", "🐶", "🥫", "✂️", "👶", "🍼", "🧸", "👕", "🧩", "🚼", "🚲",
    // 汽车 / 维修 / 其他 / 财务
    "🔧", "🛢️", "📑", "🎫", "📦", "🏷️", "💰", "💵", "💳", "📈", "🏆", "⏱️",
    "🧾", "🔄", "🏧", "🪙", "💎", "🔒"
).distinct()

val PRESET_COLORS = listOf(
    0xFF2F7A4B.toInt(), // Tea leaf
    0xFF5EA66A.toInt(), // Young shoot
    0xFF3D8B7A.toInt(), // Celadon
    0xFF7CBC8A.toInt(), // Moonleaf
    0xFFD96B5C.toInt(), // Clay coral
    0xFFE0A04A.toInt(), // Honey amber
    0xFF5BA8B5.toInt(), // Stream
    0xFF7A6B9A.toInt(), // Wisteria
    0xFFD67A8C.toInt(), // Blossom
    0xFFC4A574.toInt(), // Bamboo husk
    0xFF6B8574.toInt(), // Quiet sage
    0xFF8D6E63.toInt()  // Soil
)

@Composable
fun EmojiPickerDialog(
    onDismissRequest: () -> Unit,
    onEmojiSelected: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("选择图标") },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                items(PRESET_EMOJIS) { emoji ->
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                onEmojiSelected(emoji)
                                onDismissRequest()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = emoji, fontSize = 24.sp)
                    }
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

@Composable
fun ColorPickerDialog(
    onDismissRequest: () -> Unit,
    onColorSelected: (Int) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("选择颜色") },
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
