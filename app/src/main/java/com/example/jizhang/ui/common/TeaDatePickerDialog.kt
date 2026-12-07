package com.example.jizhang.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.jizhang.util.DateRange
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val WEEKDAY_HEADERS = listOf("一", "二", "三", "四", "五", "六", "日")
private val PICKER_HEADER_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日")
private val TIME_PRESETS = listOf(
    "早间" to LocalTime.of(8, 30),
    "午间" to LocalTime.of(12, 0),
    "晚间" to LocalTime.of(19, 0),
    "深夜" to LocalTime.of(23, 0)
)

/**
 * 「素雅茶笺」定制日期选择器弹窗，替代原生系统 DatePickerDialog，保持与全站日历/卡片完全一致的视觉语言。
 * 传入 [initialTime] 与 [onConfirmDateTime] 时同时支持精确消费时段/时分选择。
 */
@Composable
fun TeaDatePickerDialog(
    initialDate: LocalDate,
    title: String = "选择日期",
    initialTime: LocalTime? = null,
    onConfirmDateTime: ((LocalDate, LocalTime) -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit = {}
) {
    val today = remember { LocalDate.now(DateRange.zoneId) }
    var selectedDate by remember(initialDate) { mutableStateOf(initialDate) }
    var selectedTime by remember(initialTime) { mutableStateOf(initialTime ?: LocalTime.NOON) }
    var displayMonth by remember(initialDate) { mutableStateOf(YearMonth.from(initialDate)) }
    var pickingYear by remember { mutableStateOf(false) }
    val showTimePicker = initialTime != null && onConfirmDateTime != null

    val yearList = remember(today) {
        ((today.year - 12)..(today.year + 8)).toList().reversed()
    }

    AlertDialog(
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (showTimePicker) {
                            "${selectedDate.format(PICKER_HEADER_FMT)} ${String.format(Locale.US, "%02d:%02d", selectedTime.hour, selectedTime.minute)}"
                        } else {
                            selectedDate.format(PICKER_HEADER_FMT)
                        },
                        fontFamily = FontFamily.Serif,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // 一键跳回今天
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                        .appleClickable(role = Role.Button, pressedScale = 0.94f) {
                            selectedDate = today
                            if (showTimePicker) {
                                selectedTime = LocalTime.now(DateRange.zoneId).withSecond(0).withNano(0)
                            }
                            displayMonth = YearMonth.from(today)
                            pickingYear = false
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "今天",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 月份 / 年份导航条
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { displayMonth = displayMonth.minusMonths(1) },
                        enabled = !pickingYear,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "上个月",
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .appleClickable(role = Role.Button, pressedScale = 0.96f) {
                                pickingYear = !pickingYear
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (pickingYear) "选择年份 · ${displayMonth.year}年" else "${displayMonth.year}年 ${displayMonth.monthValue}月 ▾",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    IconButton(
                        onClick = { displayMonth = displayMonth.plusMonths(1) },
                        enabled = !pickingYear,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "下个月",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (pickingYear) {
                    // 年份快捷网格（方便快速回选 1~5 年前购入的旧大件或未来保修年份）
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(224.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(yearList, key = { it }) { yr ->
                            val isSelected = yr == displayMonth.year
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    )
                                    .appleClickable(role = Role.Button, pressedScale = 0.95f) {
                                        val clampedDay = selectedDate.dayOfMonth.coerceAtMost(
                                            YearMonth.of(yr, displayMonth.monthValue).lengthOfMonth()
                                        )
                                        displayMonth = YearMonth.of(yr, displayMonth.monthValue)
                                        selectedDate = LocalDate.of(yr, displayMonth.monthValue, clampedDay)
                                        pickingYear = false
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${yr}年",
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                } else {
                    // 星期表头（周一起始）
                    Row(modifier = Modifier.fillMaxWidth()) {
                        WEEKDAY_HEADERS.forEach { dayName ->
                            Text(
                                text = dayName,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // 月历网格（最多 6 行）
                    val firstDayOfMonth = displayMonth.atDay(1)
                    val leadingEmpty = firstDayOfMonth.dayOfWeek.value - 1 // Monday=1 -> 0
                    val daysInMonth = displayMonth.lengthOfMonth()
                    val cells = buildList<LocalDate?> {
                        repeat(leadingEmpty) { add(null) }
                        for (d in 1..daysInMonth) {
                            add(displayMonth.atDay(d))
                        }
                        while (size % 7 != 0) add(null)
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        cells.chunked(7).forEach { week ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                week.forEach { date ->
                                    if (date == null) {
                                        Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                                    } else {
                                        val isSelected = date == selectedDate
                                        val isToday = date == today
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isSelected -> MaterialTheme.colorScheme.primary
                                                        isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                                        else -> Color.Transparent
                                                    }
                                                )
                                                .then(
                                                    if (isToday && !isSelected) {
                                                        Modifier.border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), CircleShape)
                                                    } else Modifier
                                                )
                                                .appleClickable(role = Role.Button, pressedScale = 0.90f) {
                                                    selectedDate = date
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = date.dayOfMonth.toString(),
                                                fontSize = 13.sp,
                                                fontWeight = when {
                                                    isSelected -> FontWeight.Bold
                                                    isToday -> FontWeight.SemiBold
                                                    else -> FontWeight.Normal
                                                },
                                                color = when {
                                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                                    isToday -> MaterialTheme.colorScheme.primary
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                },
                                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (showTimePicker) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Schedule,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "消费时间",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                TimeStepperButton("-") {
                                    selectedTime = selectedTime.withHour((selectedTime.hour + 23) % 24)
                                }
                                Text(
                                    text = String.format(Locale.US, "%02d", selectedTime.hour),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                                )
                                TimeStepperButton("+") {
                                    selectedTime = selectedTime.withHour((selectedTime.hour + 1) % 24)
                                }
                                Text(":", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                TimeStepperButton("-") {
                                    selectedTime = selectedTime.withMinute((selectedTime.minute + 55) % 60)
                                }
                                Text(
                                    text = String.format(Locale.US, "%02d", selectedTime.minute),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                                )
                                TimeStepperButton("+") {
                                    selectedTime = selectedTime.withMinute((selectedTime.minute + 5) % 60)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TIME_PRESETS.forEach { (label, presetTime) ->
                                val active = selectedTime.hour == presetTime.hour && selectedTime.minute == presetTime.minute
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (active) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surface
                                        )
                                        .appleClickable(role = Role.Button, pressedScale = 0.94f) {
                                            selectedTime = presetTime
                                        }
                                        .padding(vertical = 5.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (showTimePicker) {
                        onConfirmDateTime?.invoke(selectedDate, selectedTime)
                    } else {
                        onConfirm(selectedDate)
                    }
                },
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("确定", fontWeight = FontWeight.SemiBold)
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
private fun TimeStepperButton(
    symbol: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .appleClickable(role = Role.Button, pressedScale = 0.9f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (symbol == "+") Icons.Default.Add else Icons.Default.Remove,
            contentDescription = if (symbol == "+") "增加" else "减少",
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onSurface
        )
    }
}
