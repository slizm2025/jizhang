package com.example.jizhang.ui.stats

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleDropdownMenu
import com.example.jizhang.ui.common.AppleDropdownMenuItem
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.AppleSegmentedControl
import com.example.jizhang.ui.common.LocalReducedMotion
import com.example.jizhang.ui.common.MoneyText
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.theme.ExpenseRed
import com.example.jizhang.ui.theme.IncomeGreen
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToSearch: (Long, Int, Long, Long, Long?) -> Unit,
    viewModel: StatsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var showLedgerDropdown by remember { mutableStateOf(false) }
    var showMonthDropdown by remember { mutableStateOf(false) }
    var selectedHighlightCatId by remember { mutableStateOf<Long?>(null) }
    val isReducedMotion = LocalReducedMotion.current

    // Apple 物理弹簧图表入场动效
    val animationProgress = remember { Animatable(0f) }
    LaunchedEffect(uiState.selectedYearMonth, uiState.selectedType, uiState.currentLedgerId, isReducedMotion) {
        selectedHighlightCatId = null
        if (isReducedMotion) {
            animationProgress.snapTo(1f)
        } else {
            animationProgress.snapTo(0f)
            animationProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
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
                        "财务透视",
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Serif,
                        fontSize = 20.sp,
                        letterSpacing = (-0.3).sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    // 范围切换胶囊：当前账本 / 全部汇总
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .appleClickable(role = Role.DropdownList, pressedScale = 0.94f) { showLedgerDropdown = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val currentLedger = uiState.ledgers.find { it.id == uiState.currentLedgerId }
                        Text(
                            text = if (uiState.currentLedgerId == null) "全部账本" else currentLedger?.name ?: "账本",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = "切换账本",
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        AppleDropdownMenu(
                            expanded = showLedgerDropdown,
                            onDismissRequest = { showLedgerDropdown = false }
                        ) {
                            AppleDropdownMenuItem(
                                text = "全部账本汇总",
                                icon = "📚",
                                isSelected = uiState.currentLedgerId == null,
                                onClick = {
                                    viewModel.selectLedger(null)
                                    showLedgerDropdown = false
                                }
                            )
                            uiState.ledgers.forEach { ledger ->
                                AppleDropdownMenuItem(
                                    text = ledger.name,
                                    icon = ledger.icon,
                                    isSelected = uiState.currentLedgerId == ledger.id,
                                    onClick = {
                                        viewModel.selectLedger(ledger.id)
                                        showLedgerDropdown = false
                                    }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. 月份切换与收支分段控制器 (Header Toolbar)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .appleClickable(role = Role.DropdownList, pressedScale = 0.94f) { showMonthDropdown = true }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = DateRange.formatYearMonthDisplay(uiState.selectedYearMonth),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = "切换月份",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        AppleDropdownMenu(
                            expanded = showMonthDropdown,
                            onDismissRequest = { showMonthDropdown = false }
                        ) {
                            DateRange.getRecentMonths(12).forEach { ym ->
                                AppleDropdownMenuItem(
                                    text = DateRange.formatYearMonthDisplay(ym),
                                    isSelected = uiState.selectedYearMonth == ym,
                                    onClick = {
                                        viewModel.selectYearMonth(ym)
                                        showMonthDropdown = false
                                    }
                                )
                            }
                        }
                    }

                    // Apple 标准胶囊分段选择器
                    AppleSegmentedControl(
                        items = listOf("支出", "收入"),
                        selectedIndex = if (uiState.selectedType == RecordType.EXPENSE) 0 else 1,
                        onSelect = { idx ->
                            viewModel.selectType(if (idx == 0) RecordType.EXPENSE else RecordType.INCOME)
                        },
                        modifier = Modifier.width(140.dp)
                    )
                }
            }

            // 2. 主视觉签名：多维环形统计罗盘 (Signature Category Ring Dial)
            item {
                AppleCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (uiState.selectedType == RecordType.EXPENSE) "支出结构分布" else "收入来源构成",
                                fontSize = 16.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (uiState.categoryRanks.isNotEmpty()) {
                                Text(
                                    text = "${uiState.categoryRanks.size} 个分类",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        if (uiState.totalAmountCents > 0) {
                            Box(modifier = Modifier.size(210.dp), contentAlignment = Alignment.Center) {
                                val baseTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                val ranks = uiState.categoryRanks
                                val totalCents = uiState.totalAmountCents
                                val highlightCat = ranks.find { it.categoryId == selectedHighlightCatId }

                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = buildString {
                                                append(if (uiState.selectedType == RecordType.EXPENSE) "月度支出分类占比。" else "月度收入分类占比。")
                                                ranks.take(8).forEach { item ->
                                                    val percent = (item.totalCents.toDouble() / totalCents) * 100
                                                    append("${item.categoryName} ${String.format(Locale.getDefault(), "%.1f", percent)}%。")
                                                }
                                            }
                                        }
                                        .pointerInput(ranks, totalCents) {
                                            detectTapGestures { offset ->
                                                val dx = offset.x - size.width / 2f
                                                val dy = offset.y - size.height / 2f
                                                val radius = kotlin.math.sqrt(dx * dx + dy * dy)
                                                val strokePx = 28.dp.toPx()
                                                val outer = minOf(size.width, size.height) / 2f
                                                val inner = outer - strokePx
                                                if (radius in inner..outer) {
                                                    var angle = Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                                                    if (angle < 0) angle += 360f
                                                    var accumulated = 0f
                                                    val tapped = ranks.firstOrNull { item ->
                                                        accumulated += (item.totalCents.toFloat() / totalCents) * 360f
                                                        angle <= accumulated
                                                    }
                                                    if (tapped != null) {
                                                        selectedHighlightCatId = if (selectedHighlightCatId == tapped.categoryId) null else tapped.categoryId
                                                    }
                                                } else {
                                                    selectedHighlightCatId = null
                                                }
                                            }
                                        }
                                ) {
                                    val strokeWidth = 26.dp.toPx()
                                    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                                    val arcTopLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)

                                    // 底环背景槽
                                    drawArc(
                                        color = baseTrackColor,
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        topLeft = arcTopLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokeWidth)
                                    )

                                    var startAngle = -90f
                                    val progress = animationProgress.value
                                    for (item in ranks) {
                                        val sweep = (item.totalCents.toFloat() / totalCents) * 360f * progress
                                        val isHighlighted = selectedHighlightCatId == item.categoryId
                                        val isDimmed = selectedHighlightCatId != null && !isHighlighted
                                        val arcColor = Color(item.colorArgb).copy(alpha = if (isDimmed) 0.25f else 1f)
                                        val actualStroke = if (isHighlighted) strokeWidth + 4.dp.toPx() else strokeWidth

                                        if (sweep > 0.5f) {
                                            drawArc(
                                                color = arcColor,
                                                startAngle = startAngle,
                                                sweepAngle = (sweep - 1.5f).coerceAtLeast(0.1f),
                                                useCenter = false,
                                                topLeft = if (isHighlighted) Offset(actualStroke / 2f - 2.dp.toPx(), actualStroke / 2f - 2.dp.toPx()) else arcTopLeft,
                                                size = if (isHighlighted) Size(size.width - actualStroke + 4.dp.toPx(), size.height - actualStroke + 4.dp.toPx()) else arcSize,
                                                style = Stroke(width = actualStroke, cap = StrokeCap.Round)
                                            )
                                        }
                                        startAngle += sweep
                                    }
                                }

                                // 环心数据展示
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .padding(horizontal = 24.dp)
                                        .appleClickable(role = Role.Button, pressedScale = 0.95f) {
                                            if (highlightCat != null) {
                                                val (from, to) = DateRange.getMonthRange(uiState.selectedYearMonth)
                                                onNavigateToSearch(highlightCat.categoryId, uiState.selectedType, from, to, uiState.currentLedgerId)
                                            }
                                        }
                                ) {
                                    if (highlightCat != null) {
                                        Text(
                                            text = "${highlightCat.icon} ${highlightCat.categoryName}",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(highlightCat.colorArgb)
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "¥${Money.formatCents(highlightCat.totalCents)}",
                                            fontSize = 20.sp,
                                            fontFamily = FontFamily.Serif,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            letterSpacing = (-0.5).sp
                                        )
                                        Text(
                                            text = "占比 ${String.format(Locale.getDefault(), "%.1f", (highlightCat.totalCents.toDouble() / totalCents) * 100)}%",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        Text(
                                            text = if (uiState.selectedType == RecordType.EXPENSE) "月度总支出" else "月度总收入",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = "¥${Money.formatCents(totalCents)}",
                                            fontSize = 22.sp,
                                            fontFamily = FontFamily.Serif,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            letterSpacing = (-0.5).sp
                                        )
                                        Text(
                                            text = "点击环段可聚焦",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                        )
                                    }
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "本月暂无收支记录",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }

            // 3. 消费节奏对比 (环比/同比微指标卡)
            if (uiState.selectedType == RecordType.EXPENSE) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 上月环比卡片
                        AppleCard(modifier = Modifier.weight(1f)) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    "上月环比",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "¥${Money.formatCents(uiState.comparison.lastMonthExpense)}",
                                    fontSize = 16.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                val mom = uiState.comparison.momGrowthPercent
                                if (mom != null) {
                                    val isIncreased = mom > 0
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (isIncreased) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                                                else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            if (isIncreased) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp),
                                            tint = if (isIncreased) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = "${if (isIncreased) "+" else ""}${String.format(Locale.getDefault(), "%.1f", mom)}%",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isIncreased) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                } else {
                                    Text("无对比基准", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        // 去年同月同比卡片
                        AppleCard(modifier = Modifier.weight(1f)) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    "去年同比",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "¥${Money.formatCents(uiState.comparison.lastYearMonthExpense)}",
                                    fontSize = 16.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                val yoy = uiState.comparison.yoyGrowthPercent
                                if (yoy != null) {
                                    val isIncreased = yoy > 0
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (isIncreased) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                                                else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            if (isIncreased) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp),
                                            tint = if (isIncreased) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = "${if (isIncreased) "+" else ""}${String.format(Locale.getDefault(), "%.1f", yoy)}%",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isIncreased) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                } else {
                                    Text("无对比基准", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            // 4. 贝塞尔渐变收支走势图 (12-Month Smooth Area Curve)
            item {
                AppleCard {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "12 个月收支走势",
                                fontSize = 16.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(ExpenseRed))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("支出", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(IncomeGreen))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("收入", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        if (uiState.trendMonths.isNotEmpty()) {
                            val maxVal = uiState.trendMonths.maxOfOrNull { Math.max(it.expenseCents, it.incomeCents) } ?: 1L
                            val progress = animationProgress.value
                            val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)

                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(145.dp)
                            ) {
                                val w = size.width
                                val h = size.height
                                val dataCount = uiState.trendMonths.size
                                val stepX = w / (dataCount - 1).coerceAtLeast(1)
                                val maxCents = if (maxVal <= 0L) 1L else maxVal

                                // 绘制水平参考虚线
                                val dashedEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                                for (i in 1..3) {
                                    val y = h * (i / 4f)
                                    drawLine(
                                        color = gridLineColor,
                                        start = Offset(0f, y),
                                        end = Offset(w, y),
                                        strokeWidth = 1.dp.toPx(),
                                        pathEffect = dashedEffect
                                    )
                                }

                                val expensePoints = uiState.trendMonths.mapIndexed { i, m ->
                                    val px = i * stepX
                                    val py = h - ((m.expenseCents.toFloat() / maxCents) * (h * 0.8f) * progress) - 10f
                                    Offset(px, py)
                                }

                                val incomePoints = uiState.trendMonths.mapIndexed { i, m ->
                                    val px = i * stepX
                                    val py = h - ((m.incomeCents.toFloat() / maxCents) * (h * 0.8f) * progress) - 10f
                                    Offset(px, py)
                                }

                                // 绘制平滑贝塞尔面积与曲线
                                fun drawSmoothAreaAndLine(points: List<Offset>, strokeColor: Color) {
                                    if (points.size < 2) return
                                    val linePath = Path()
                                    val areaPath = Path()
                                    linePath.moveTo(points[0].x, points[0].y)
                                    areaPath.moveTo(points[0].x, h)
                                    areaPath.lineTo(points[0].x, points[0].y)

                                    for (i in 0 until points.size - 1) {
                                        val p0 = points[i]
                                        val p1 = points[i + 1]
                                        val cx = (p0.x + p1.x) / 2f
                                        linePath.cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                                        areaPath.cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                                    }

                                    areaPath.lineTo(points.last().x, h)
                                    areaPath.close()

                                    // 柔和渐变底色
                                    drawPath(
                                        path = areaPath,
                                        brush = Brush.verticalGradient(
                                            colors = listOf(strokeColor.copy(alpha = 0.22f), strokeColor.copy(alpha = 0.02f)),
                                            startY = 0f,
                                            endY = h
                                        )
                                    )

                                    // 曲线描边
                                    drawPath(
                                        path = linePath,
                                        color = strokeColor,
                                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    )

                                    // 重点标注末端光点
                                    val lastPoint = points.last()
                                    drawCircle(color = Color.White, radius = 4.dp.toPx(), center = lastPoint)
                                    drawCircle(color = strokeColor, radius = 2.5.dp.toPx(), center = lastPoint)
                                }

                                drawSmoothAreaAndLine(incomePoints, IncomeGreen)
                                drawSmoothAreaAndLine(expensePoints, ExpenseRed)
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                uiState.trendMonths.forEach { month ->
                                    val currentYmStr = uiState.selectedYearMonth.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMM"))
                                    val isCurrentMonth = month.ym == currentYmStr
                                    Text(
                                        text = month.ym.takeLast(2).trimStart('0') + "月",
                                        fontSize = 10.sp,
                                        fontWeight = if (isCurrentMonth) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isCurrentMonth) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            Text("暂无走势数据", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // 5. 分类排行榜（Apple 胶囊渐变条与金银铜质感徽标）
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "分类金额排行",
                        fontSize = 16.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp
                    )
                    Text(
                        "点击条目搜明细",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                AppleCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (uiState.categoryRanks.isNotEmpty()) {
                            uiState.categoryRanks.forEachIndexed { index, item ->
                                val percent = if (uiState.totalAmountCents > 0) (item.totalCents.toDouble() / uiState.totalAmountCents) * 100 else 0.0
                                val rankBadgeBg = when (index) {
                                    0 -> Color(0xFFFFD54F).copy(alpha = 0.25f) // 金
                                    1 -> Color(0xFFB0BEC5).copy(alpha = 0.25f) // 银
                                    2 -> Color(0xFFFFAB91).copy(alpha = 0.25f) // 铜
                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                }
                                val rankBadgeText = when (index) {
                                    0 -> Color(0xFFC78100)
                                    1 -> Color(0xFF546E7A)
                                    2 -> Color(0xFFBF360C)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .appleClickable(role = Role.Button, pressedScale = 0.98f) {
                                            val (from, to) = DateRange.getMonthRange(uiState.selectedYearMonth)
                                            onNavigateToSearch(item.categoryId, uiState.selectedType, from, to, uiState.currentLedgerId)
                                        }
                                        .padding(vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // 排名徽章
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(rankBadgeBg),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "${index + 1}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = rankBadgeText
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

                                        // 分类图标底圈
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Color(item.colorArgb).copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(item.icon, fontSize = 16.sp)
                                        }

                                        Spacer(modifier = Modifier.width(10.dp))

                                        Text(
                                            item.categoryName,
                                            modifier = Modifier.weight(1f),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )

                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "¥${Money.formatCents(item.totalCents)}",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${String.format(Locale.getDefault(), "%.1f", percent)}%",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    // 自定义圆角渐变进度条
                                    val catColor = Color(item.colorArgb)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(3.5.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(((percent / 100.0) * animationProgress.value).toFloat().coerceIn(0f, 1f))
                                                .height(7.dp)
                                                .clip(RoundedCornerShape(3.5.dp))
                                                .background(
                                                    Brush.horizontalGradient(
                                                        listOf(catColor.copy(alpha = 0.75f), catColor)
                                                    )
                                                )
                                        )
                                    }
                                }
                            }
                        } else {
                            Text("当月无分类排行数据", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        }
                    }
                }
            }

            // 6. 单笔最大支出 Top 10
            if (uiState.selectedType == RecordType.EXPENSE && uiState.topExpenses.isNotEmpty()) {
                item {
                    Text(
                        "单笔大额支出 Top 10",
                        fontSize = 16.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp
                    )
                }

                item {
                    AppleCard {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            uiState.topExpenses.forEachIndexed { index, r ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(ExpenseRed.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(r.categoryIcon, fontSize = 17.sp)
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            r.categoryName,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (r.note.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(1.dp))
                                            Text(
                                                r.note,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    MoneyText(
                                        amountCents = r.amountCents,
                                        type = r.type,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (index < uiState.topExpenses.size - 1) {
                                    AppleListDivider(startIndent = 64.dp)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }
}
