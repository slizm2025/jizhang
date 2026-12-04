package com.example.jizhang.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.theme.ClayCoral
import com.example.jizhang.ui.theme.Moonleaf
import com.example.jizhang.ui.theme.TeaLeaf
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money
import java.time.LocalDate
import java.time.YearMonth

private val WEEKDAY_LABELS = listOf("一", "二", "三", "四", "五", "六", "日")

@Composable
fun CalendarBillView(
    yearMonth: YearMonth,
    records: List<RecordWithCategoryAndTags>,
    onEditRecord: (Long) -> Unit,
    onLongClickRecord: (RecordWithCategoryAndTags) -> Unit,
    onAddRecordForDate: (LocalDate) -> Unit
) {
    val today = remember { LocalDate.now(DateRange.zoneId) }
    val grid = remember(yearMonth, records, today) {
        CalendarHeatmapHelper.buildMonthGrid(yearMonth, records, today)
    }

    var selectedDate by remember(yearMonth) {
        mutableStateOf(
            CalendarHeatmapHelper.defaultSelectedDate(yearMonth, grid.recordsByDate, today)
        )
    }
    LaunchedEffect(yearMonth) {
        if (YearMonth.from(selectedDate) != yearMonth) {
            selectedDate = CalendarHeatmapHelper.defaultSelectedDate(yearMonth, grid.recordsByDate, today)
        }
    }

    val selectedRecords = remember(grid, selectedDate) {
        grid.recordsByDate[selectedDate].orEmpty().sortedByDescending { it.occurredAt }
    }
    val selectedDayExpense = remember(selectedRecords) {
        selectedRecords.filter { it.type == RecordType.EXPENSE }.sumOf { it.amountCents }
    }
    val selectedDayIncome = remember(selectedRecords) {
        selectedRecords.filter { it.type == RecordType.INCOME }.sumOf { it.amountCents }
    }
    val isDark = isSystemInDarkTheme()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 月历热力图卡片
        item(key = "calendar_grid_card") {
            AppleCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp)
                ) {
                    // 顶部：零消费打卡统计 & 热力色阶图例
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isDark) Color(0xFF1A3526) else Color(0xFFE4F2EA)
                                )
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Eco,
                                contentDescription = null,
                                tint = if (isDark) Moonleaf else TeaLeaf,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "零消费打卡 ${grid.zeroSpendDaysCount} 天",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isDark) Moonleaf else TeaLeaf
                            )
                        }

                        HeatmapLegendRow(isDark = isDark)
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // 星期栏
                    Row(modifier = Modifier.fillMaxWidth()) {
                        WEEKDAY_LABELS.forEach { label ->
                            Text(
                                text = label,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // 日历网格
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        grid.weeks.forEach { week ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                week.forEach { cell ->
                                    if (cell == null) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    } else {
                                        CalendarDayTile(
                                            cell = cell,
                                            isSelected = cell.date == selectedDate,
                                            isDark = isDark,
                                            modifier = Modifier.weight(1f),
                                            onClick = { selectedDate = cell.date }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. 选中日期明细头
        item(key = "selected_day_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = DateRange.formatDayDisplay(selectedDate),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (selectedDayExpense > 0L || selectedDayIncome > 0L) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (selectedDayExpense > 0L) {
                                Text(
                                    text = "支 ¥${Money.formatCents(selectedDayExpense)}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (selectedDayIncome > 0L) {
                                Text(
                                    text = "收 ¥${Money.formatCents(selectedDayIncome)}",
                                    fontSize = 12.sp,
                                    color = if (isDark) Moonleaf else TeaLeaf
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                        .appleClickable(role = Role.Button, pressedScale = 0.95f) {
                            onAddRecordForDate(selectedDate)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "记这天",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // 3. 选中日期流水明细或零消费打卡提示
        item(key = "selected_day_records_${selectedDate}") {
            if (selectedRecords.isEmpty()) {
                val isFuture = selectedDate.isAfter(today)
                AppleCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isFuture) MaterialTheme.colorScheme.surfaceVariant
                                    else if (isDark) Color(0xFF1A3526) else Color(0xFFE4F2EA)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Eco,
                                contentDescription = null,
                                tint = if (isFuture) MaterialTheme.colorScheme.onSurfaceVariant
                                else if (isDark) Moonleaf else TeaLeaf,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isFuture) "这一天还未到来" else "当日零消费，静享清欢",
                                fontFamily = FontFamily.Serif,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isFuture) {
                                    "可点击右上角「记这天」提前记录计划收支"
                                } else {
                                    "无任何支出记录，已计入本月零消费打卡"
                                },
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                AppleCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        selectedRecords.forEachIndexed { index, record ->
                            RecordRowItem(
                                record = record,
                                showDatePrefix = false,
                                onClick = { onEditRecord(record.id) },
                                onLongClick = { onLongClickRecord(record) }
                            )
                            if (index < selectedRecords.lastIndex) {
                                AppleListDivider(startIndent = 68.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayTile(
    cell: CalendarDayCell,
    isSelected: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bgColor = heatTileColor(cell.heatLevel, isDark)
    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        cell.isToday -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        else -> Color.Transparent
    }
    val borderWidth = when {
        isSelected -> 1.5.dp
        cell.isToday -> 1.dp
        else -> 0.dp
    }

    val dayTextColor = when {
        cell.isFuture -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        cell.isToday || isSelected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .then(
                if (borderWidth > 0.dp) {
                    Modifier.border(borderWidth, borderColor, RoundedCornerShape(10.dp))
                } else {
                    Modifier
                }
            )
            .appleClickable(role = Role.Button, pressedScale = 0.94f) { onClick() }
            .padding(horizontal = 2.dp, vertical = 4.dp)
    ) {
        // 右上角收入小绿点
        if (cell.incomeCents > 0L) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 2.dp)
                    .size(4.5.dp)
                    .clip(CircleShape)
                    .background(if (isDark) Moonleaf else TeaLeaf)
            )
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${cell.dayOfMonth}",
                fontSize = 12.sp,
                fontWeight = if (cell.isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                color = dayTextColor,
                lineHeight = 14.sp
            )

            when {
                cell.expenseCents > 0L -> {
                    val amountColor = when (cell.heatLevel) {
                        SpendHeatLevel.PEAK -> if (isDark) Color(0xFFFFCFC8) else Color(0xFF8C2A20)
                        SpendHeatLevel.HIGH -> if (isDark) Color(0xFFFADBB8) else Color(0xFF7B4414)
                        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
                    }
                    Text(
                        text = "-${CalendarHeatmapHelper.formatCompactExpense(cell.expenseCents)}",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        color = amountColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        lineHeight = 11.sp
                    )
                }
                cell.heatLevel == SpendHeatLevel.ZERO_SPEND -> {
                    Text(
                        text = "零",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        color = (if (isDark) Moonleaf else TeaLeaf).copy(alpha = 0.78f),
                        lineHeight = 11.sp
                    )
                }
                else -> {
                    Spacer(modifier = Modifier.height(11.dp))
                }
            }
        }
    }
}

@Composable
private fun HeatmapLegendRow(isDark: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = "零",
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        listOf(
            SpendHeatLevel.ZERO_SPEND,
            SpendHeatLevel.LOW,
            SpendHeatLevel.MEDIUM,
            SpendHeatLevel.HIGH,
            SpendHeatLevel.PEAK
        ).forEach { level ->
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(heatTileColor(level, isDark))
            )
        }
        Text(
            text = "高",
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun heatTileColor(level: SpendHeatLevel, isDark: Boolean): Color {
    return if (isDark) {
        when (level) {
            SpendHeatLevel.FUTURE -> Color(0xFF1B2720).copy(alpha = 0.45f)
            SpendHeatLevel.ZERO_SPEND -> Color(0xFF1A3526)
            SpendHeatLevel.LOW -> Color(0xFF332B1A)
            SpendHeatLevel.MEDIUM -> Color(0xFF4B3A1D)
            SpendHeatLevel.HIGH -> Color(0xFF613B24)
            SpendHeatLevel.PEAK -> Color(0xFF75342E)
        }
    } else {
        when (level) {
            SpendHeatLevel.FUTURE -> Color(0xFFF3F6F4)
            SpendHeatLevel.ZERO_SPEND -> Color(0xFFE6F3EC)
            SpendHeatLevel.LOW -> Color(0xFFFAF1DB)
            SpendHeatLevel.MEDIUM -> Color(0xFFF4DFAF)
            SpendHeatLevel.HIGH -> Color(0xFFEEBF8E)
            SpendHeatLevel.PEAK -> Color(0xFFE9A395)
        }
    }
}
