package com.example.jizhang.ui.list

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.jizhang.R
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.appleClickable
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
    onSelectYearMonth: (YearMonth) -> Unit,
    onEditRecord: (Long) -> Unit,
    onLongClickRecord: (RecordWithCategoryAndTags) -> Unit,
    onAddRecordForDate: (LocalDate) -> Unit
) {
    val today = remember { LocalDate.now(DateRange.zoneId) }
    val currentYm = remember(today) { YearMonth.from(today) }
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
    val showTodayJump = yearMonth != currentYm || selectedDate != today
    var dragAccumulated by remember(yearMonth) { mutableFloatStateOf(0f) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 月历热力图卡片（支持左右按钮 & 手势滑动切月）
        item(key = "calendar_grid_card") {
            AppleCard(
                modifier = Modifier.pointerInput(yearMonth) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccumulated = 0f },
                        onHorizontalDrag = { _, dragAmount -> dragAccumulated += dragAmount },
                        onDragEnd = {
                            if (dragAccumulated > 90f) {
                                onSelectYearMonth(yearMonth.minusMonths(1))
                            } else if (dragAccumulated < -90f && yearMonth.isBefore(currentYm.plusMonths(1))) {
                                onSelectYearMonth(yearMonth.plusMonths(1))
                            }
                            dragAccumulated = 0f
                        }
                    )
                }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp)
                ) {
                    // 顶部一行：左（< 月份 > + 今），右（茶芽零消费天数 + 连签）
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .appleClickable(role = Role.Button, pressedScale = 0.9f) {
                                        onSelectYearMonth(yearMonth.minusMonths(1))
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.ChevronLeft,
                                    contentDescription = "上个月",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "${yearMonth.year}.${yearMonth.monthValue}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val canGoNext = yearMonth.isBefore(currentYm.plusMonths(1))
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (canGoNext) {
                                            Modifier.appleClickable(role = Role.Button, pressedScale = 0.9f) {
                                                onSelectYearMonth(yearMonth.plusMonths(1))
                                            }
                                        } else Modifier
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.ChevronRight,
                                    contentDescription = "下个月",
                                    modifier = Modifier.size(18.dp),
                                    tint = if (canGoNext) MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
                                )
                            }
                            if (showTodayJump) {
                                Spacer(modifier = Modifier.width(2.dp))
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                        .appleClickable(role = Role.Button, pressedScale = 0.9f) {
                                            onSelectYearMonth(currentYm)
                                            selectedDate = today
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "今",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        // 右侧：茶芽徽章 + 天数（有连签时附带连签微标）
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isDark) Color(0xFF1A3526) else Color(0xFFE6F3EC)
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_cal_zero_leaf),
                                contentDescription = "零消费",
                                modifier = Modifier.size(14.dp),
                                contentScale = ContentScale.Fit
                            )
                            Text(
                                text = buildString {
                                    append("${grid.zeroSpendDaysCount}天")
                                    if (grid.zeroSpendStreakDays >= 2) {
                                        append(" · 连${grid.zeroSpendStreakDays}天")
                                    }
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isDark) Moonleaf else TeaLeaf
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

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

                    Spacer(modifier = Modifier.height(10.dp))

                    // 底部纯图形热力图例（零文字负担）
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HeatmapLegendRow(isDark = isDark)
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

        // 3. 选中日期流水明细或 3D 茶盏零消费勋章
        item(key = "selected_day_records_${selectedDate}") {
            if (selectedRecords.isEmpty()) {
                val isFuture = selectedDate.isAfter(today)
                AppleCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Image(
                            painter = painterResource(
                                id = if (isFuture) R.drawable.ic_setting_recurring else R.drawable.ic_cal_zero_badge
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(46.dp),
                            contentScale = ContentScale.Fit
                        )
                        Text(
                            text = if (isFuture) "静候此日到来" else "今日零消费 · 静享清欢",
                            fontFamily = FontFamily.Serif,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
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
        cell.isFuture -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f)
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
                        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                    }
                    // 去掉负号，热力暖色本身表达支出语义，数字更从容清晰
                    Text(
                        text = CalendarHeatmapHelper.formatCompactExpense(cell.expenseCents),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = amountColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        lineHeight = 12.sp
                    )
                }
                cell.heatLevel == SpendHeatLevel.ZERO_SPEND -> {
                    // 以图表意：迷你 3D 双叶茶芽替代生硬汉字「零」
                    Image(
                        painter = painterResource(id = R.drawable.ic_cal_zero_leaf),
                        contentDescription = "零消费日",
                        modifier = Modifier.size(14.dp),
                        contentScale = ContentScale.Fit
                    )
                }
                else -> {
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }
        }
    }
}

@Composable
private fun HeatmapLegendRow(isDark: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_cal_zero_leaf),
            contentDescription = "零消费",
            modifier = Modifier.size(13.dp),
            contentScale = ContentScale.Fit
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
        Image(
            painter = painterResource(id = R.drawable.ic_cal_heat_spark),
            contentDescription = "高消费",
            modifier = Modifier.size(13.dp),
            contentScale = ContentScale.Fit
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
