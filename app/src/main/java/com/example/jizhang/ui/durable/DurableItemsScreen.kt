package com.example.jizhang.ui.durable

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.jizhang.R
import com.example.jizhang.data.durable.DurableCategory
import com.example.jizhang.data.durable.DurableCostCalculator
import com.example.jizhang.data.durable.DurableItem
import com.example.jizhang.data.durable.DurableItemController
import com.example.jizhang.data.durable.DurableItemMetrics
import com.example.jizhang.data.durable.DurablePortfolioSummary
import com.example.jizhang.data.durable.DurableSortOption
import com.example.jizhang.data.durable.DurableStatus
import com.example.jizhang.data.durable.DurableTrackingMode
import com.example.jizhang.data.durable.WarrantyState
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleDropdownMenu
import com.example.jizhang.ui.common.AppleDropdownMenuItem
import com.example.jizhang.ui.common.AppleSegmentedControl
import com.example.jizhang.ui.common.TeaDatePickerDialog
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.theme.ClayCoral
import com.example.jizhang.ui.theme.HoneyAmber
import com.example.jizhang.ui.theme.TeaLeaf
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong

private data class DurableIconOption(
    val key: String,
    val label: String,
    @DrawableRes val resId: Int,
    val accentTint: Color
)

private val DURABLE_ICON_OPTIONS = listOf(
    DurableIconOption("phone", "手机", R.drawable.ic_durable_phone, Color(0xFF34875B)),
    DurableIconOption("laptop", "电脑", R.drawable.ic_durable_laptop, Color(0xFF3C7A72)),
    DurableIconOption("audio", "耳机", R.drawable.ic_durable_audio, Color(0xFF7D63A8)),
    DurableIconOption("appliance", "家电", R.drawable.ic_durable_appliance, Color(0xFF3C7A72)),
    DurableIconOption("fashion", "服饰", R.drawable.ic_durable_fashion, Color(0xFFC98A32)),
    DurableIconOption("transport", "出行", R.drawable.ic_durable_transport, Color(0xFF567EA8)),
    DurableIconOption("box", "收纳", R.drawable.ic_durable_box, Color(0xFF7B857D))
)

private fun resolveDurableIconOption(iconKey: String, category: DurableCategory): DurableIconOption {
    val targetKey = iconKey.ifBlank { category.defaultIconKey }
    return DURABLE_ICON_OPTIONS.find { it.key == targetKey }
        ?: DURABLE_ICON_OPTIONS.find { it.key == category.defaultIconKey }
        ?: DURABLE_ICON_OPTIONS.last()
}

private data class DurableTemplate(
    val title: String,
    val subtitle: String,
    val category: DurableCategory,
    val trackingMode: DurableTrackingMode,
    val lifespanDays: Int?,
    val iconKey: String = category.defaultIconKey
)

private val DURABLE_TEMPLATES = listOf(
    DurableTemplate("主力手机", "3年 · 按天折算", DurableCategory.DIGITAL, DurableTrackingMode.BY_DAY, 1095, "phone"),
    DurableTemplate("无线耳机", "2年 · 按天折算", DurableCategory.HOBBY, DurableTrackingMode.BY_DAY, 730, "audio"),
    DurableTemplate("笔记本电脑", "4年 · 按天折算", DurableCategory.DIGITAL, DurableTrackingMode.BY_DAY, 1460, "laptop"),
    DurableTemplate("冲锋衣 / 装备", "按次打卡计费", DurableCategory.FASHION, DurableTrackingMode.BY_USE, null, "fashion")
)

private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DurableItemsScreen(
    onNavigateBack: () -> Unit,
    controller: DurableItemController = ServiceLocator.durableController
) {
    val items by controller.items.collectAsState(initial = emptyList())
    val today = remember { LocalDate.now(DateRange.zoneId) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var selectedStatus by remember { mutableStateOf(DurableStatus.ACTIVE) }
    var sortOption by remember { mutableStateOf(DurableSortOption.UNIT_COST_DESC) }
    var showSortDropdown by remember { mutableStateOf(false) }

    var editingItem by remember { mutableStateOf<DurableItem?>(null) }
    var showCreateEditor by remember { mutableStateOf(false) }
    var templateSeed by remember { mutableStateOf<DurableTemplate?>(null) }
    var retiringItem by remember { mutableStateOf<DurableItem?>(null) }

    val summary = remember(items, today) { DurableCostCalculator.summarize(items, today) }
    val displayedMetrics = remember(items, selectedStatus, sortOption, today) {
        val evaluated = items
            .filter { it.status == selectedStatus }
            .map { DurableCostCalculator.evaluate(it, today) }
        DurableCostCalculator.sortMetrics(evaluated, sortOption)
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
                        "耐用品库",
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
                onClick = {
                    templateSeed = null
                    editingItem = null
                    showCreateEditor = true
                },
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = "添加耐用品")
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. 顶部汇总卡
            item(key = "durable_hero") {
                DurableSummaryHeroCard(summary = summary)
            }

            // 2. 状态切换 + 排序条
            item(key = "durable_controls") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AppleSegmentedControl(
                        items = listOf(
                            "服役中 (${summary.activeCount})",
                            "已退役 (${summary.retiredCount})"
                        ),
                        selectedIndex = if (selectedStatus == DurableStatus.ACTIVE) 0 else 1,
                        onSelect = { idx ->
                            selectedStatus = if (idx == 0) DurableStatus.ACTIVE else DurableStatus.RETIRED
                        },
                        modifier = Modifier.weight(1f),
                        height = 36.dp
                    )

                    Box {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                                .appleClickable(role = Role.DropdownList, pressedScale = 0.95f) {
                                    showSortDropdown = true
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Sort,
                                contentDescription = "排序",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = sortOption.label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AppleDropdownMenu(
                            expanded = showSortDropdown,
                            onDismissRequest = { showSortDropdown = false }
                        ) {
                            DurableSortOption.entries.forEach { opt ->
                                AppleDropdownMenuItem(
                                    text = opt.label,
                                    isSelected = opt == sortOption,
                                    onClick = {
                                        sortOption = opt
                                        showSortDropdown = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 3. 物品列表或空状态快捷模板
            if (displayedMetrics.isEmpty()) {
                item(key = "durable_empty") {
                    DurableEmptyCard(
                        isRetiredTab = selectedStatus == DurableStatus.RETIRED,
                        onPickTemplate = { tpl ->
                            templateSeed = tpl
                            editingItem = null
                            showCreateEditor = true
                        }
                    )
                }
            } else {
                items(displayedMetrics, key = { it.item.id }) { metrics ->
                    DurableItemCard(
                        metrics = metrics,
                        onClick = { editingItem = metrics.item },
                        onIncrementUse = {
                            scope.launch {
                                controller.incrementUseCount(metrics.item.id, 1)
                                Toast.makeText(context, "${metrics.item.name} 使用次数 +1", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }
    }

    // 新增 / 编辑弹窗
    if (showCreateEditor || editingItem != null) {
        DurableItemEditorDialog(
            initialItem = editingItem,
            template = if (editingItem == null) templateSeed else null,
            today = today,
            onDismiss = {
                showCreateEditor = false
                editingItem = null
                templateSeed = null
            },
            onSave = { item ->
                scope.launch {
                    controller.upsertItem(item)
                    Toast.makeText(context, "已保存「${item.name}」", Toast.LENGTH_SHORT).show()
                }
                showCreateEditor = false
                editingItem = null
                templateSeed = null
            },
            onDelete = { item ->
                scope.launch {
                    controller.deleteItem(item.id)
                    Toast.makeText(context, "已删除「${item.name}」", Toast.LENGTH_SHORT).show()
                }
                editingItem = null
            },
            onRequestRetire = { item ->
                editingItem = null
                retiringItem = item
            },
            onReactivate = { item ->
                scope.launch {
                    controller.reactivateItem(item.id)
                    Toast.makeText(context, "已恢复「${item.name}」为服役中", Toast.LENGTH_SHORT).show()
                }
                editingItem = null
            }
        )
    }

    // 退役 / 二手回血弹窗
    retiringItem?.let { item ->
        RetireDurableDialog(
            item = item,
            today = today,
            onDismiss = { retiringItem = null },
            onConfirm = { retiredDay, resaleCents ->
                scope.launch {
                    controller.retireItem(item.id, retiredDay, resaleCents)
                    Toast.makeText(context, "「${item.name}」已归入退役档案", Toast.LENGTH_SHORT).show()
                }
                retiringItem = null
            }
        )
    }
}

@Composable
private fun DurableSummaryHeroCard(summary: DurablePortfolioSummary) {
    AppleCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    Text(
                        text = "在用总日均成本",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "¥${Money.formatCents(summary.activeTotalDailyCostCents)}",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum")
                        )
                        Text(
                            text = " / 天",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                }

                if (summary.activeCount > 0) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(TeaLeaf.copy(alpha = 0.12f))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "服役 ${summary.activeCount} 件",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TeaLeaf
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SummaryKpiItem(
                    label = "在用总投入",
                    value = "¥${Money.formatCents(summary.activeGrossCostCents)}",
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                SummaryKpiItem(
                    label = "二手累计回血",
                    value = "¥${Money.formatCents(summary.totalRecoveredCents)}",
                    valueColor = if (summary.totalRecoveredCents > 0L) TeaLeaf else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                SummaryKpiItem(
                    label = "保修临期",
                    value = if (summary.expiringWarrantyCount > 0) "${summary.expiringWarrantyCount} 件" else "无",
                    valueColor = if (summary.expiringWarrantyCount > 0) HoneyAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(0.75f)
                )
            }
        }
    }
}

@Composable
private fun SummaryKpiItem(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
        )
    }
}

@Composable
private fun DurableItemCard(
    metrics: DurableItemMetrics,
    onClick: () -> Unit,
    onIncrementUse: () -> Unit
) {
    val item = metrics.item
    val iconOpt = remember(item.iconKey, item.category) {
        resolveDurableIconOption(item.iconKey, item.category)
    }
    val purchaseDateStr = remember(item.purchaseEpochDay) {
        LocalDate.ofEpochDay(item.purchaseEpochDay).format(DATE_FMT)
    }

    AppleCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .appleClickable(role = Role.Button, pressedScale = 0.985f) { onClick() }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(iconOpt.accentTint.copy(alpha = 0.13f)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = iconOpt.resId),
                        contentDescription = item.category.label,
                        modifier = Modifier.size(32.dp),
                        contentScale = ContentScale.Fit
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.name,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (metrics.isPaidBack) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "已回本",
                                tint = TeaLeaf,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    val usageText = when (item.trackingMode) {
                        DurableTrackingMode.BY_DAY -> "$purchaseDateStr · 已用 ${metrics.ownedDays} 天"
                        DurableTrackingMode.BY_USE -> "$purchaseDateStr · 已用 ${item.useCount} 次"
                    }
                    Text(
                        text = usageText,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "¥${Money.formatCents(metrics.unitCostCents)}",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (metrics.isPaidBack) TeaLeaf else MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum")
                        )
                        Text(
                            text = metrics.unitSuffix,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                    val priceHint = if (item.status == DurableStatus.RETIRED && item.resalePriceCents > 0L) {
                        "净 ¥${Money.formatCents(metrics.netCostCents)}"
                    } else {
                        "¥${Money.formatCents(metrics.grossCostCents)}"
                    }
                    Text(
                        text = priceHint,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                    )
                }
            }

            // 标签徽章行 + 按次模式的 +1 快捷按钮
            val showResaleBadge = item.status == DurableStatus.RETIRED && item.resalePriceCents > 0L
            val hasBadges = metrics.warrantyState != WarrantyState.NONE ||
                item.extraCostCents > 0L ||
                showResaleBadge ||
                (item.status == DurableStatus.ACTIVE && item.trackingMode == DurableTrackingMode.BY_USE)

            if (hasBadges) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (metrics.warrantyState) {
                            WarrantyState.IN_WARRANTY -> MiniPill(
                                text = "保内 ${metrics.warrantyDaysRemaining}天",
                                color = TeaLeaf,
                                icon = Icons.Default.VerifiedUser
                            )
                            WarrantyState.EXPIRING_SOON -> MiniPill(
                                text = if (metrics.warrantyDaysRemaining == 0L) "今日过保" else "将过保 ${metrics.warrantyDaysRemaining}天",
                                color = HoneyAmber,
                                icon = Icons.Default.VerifiedUser
                            )
                            WarrantyState.EXPIRED -> MiniPill(
                                text = "已过保",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            WarrantyState.NONE -> Unit
                        }
                        if (item.extraCostCents > 0L) {
                            MiniPill(
                                text = "附加 ¥${Money.formatCents(item.extraCostCents)}",
                                color = HoneyAmber
                            )
                        }
                        if (showResaleBadge) {
                            MiniPill(
                                text = "回血 ¥${Money.formatCents(item.resalePriceCents)}",
                                color = TeaLeaf
                            )
                        }
                    }

                    if (item.status == DurableStatus.ACTIVE && item.trackingMode == DurableTrackingMode.BY_USE) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(TeaLeaf.copy(alpha = 0.14f))
                                .appleClickable(role = Role.Button, pressedScale = 0.92f) { onIncrementUse() }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "+1 次",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TeaLeaf
                            )
                        }
                    }
                }
            }

            // 回本进度细条
            metrics.paybackProgress?.let { progress ->
                val pct = (progress * 100f).toInt().coerceIn(0, 100)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (metrics.isPaidBack) "已达成目标回本" else "物尽其用进度",
                            fontSize = 11.sp,
                            color = if (metrics.isPaidBack) TeaLeaf else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "$pct%",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (metrics.isPaidBack) TeaLeaf else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.coerceIn(0f, 1f))
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(if (metrics.isPaidBack) TeaLeaf else HoneyAmber)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPill(
    text: String,
    color: Color,
    icon: ImageVector? = null
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(11.dp))
        }
        Text(text = text, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = color)
    }
}

@Composable
private fun DurableEmptyCard(
    isRetiredTab: Boolean,
    onPickTemplate: (DurableTemplate) -> Unit
) {
    AppleCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(TeaLeaf.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_durable_box),
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    contentScale = ContentScale.Fit
                )
            }
            Text(
                text = if (isRetiredTab) "暂无已退役物品" else "记录你的第一件耐用品",
                fontFamily = FontFamily.Serif,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (isRetiredTab) {
                    "点开服役中物品可登记退役与二手回血"
                } else {
                    "按天或按次折算真实成本，越用越有回本感"
                },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!isRetiredTab) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DURABLE_TEMPLATES.chunked(2).forEach { rowTemplates ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowTemplates.forEach { tpl ->
                                val iconOpt = resolveDurableIconOption(tpl.iconKey, tpl.category)
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f))
                                        .appleClickable(role = Role.Button, pressedScale = 0.96f) {
                                            onPickTemplate(tpl)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(iconOpt.accentTint.copy(alpha = 0.13f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            painter = painterResource(id = iconOpt.resId),
                                            contentDescription = null,
                                            modifier = Modifier.size(25.dp),
                                            contentScale = ContentScale.Fit
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(tpl.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        Text(tpl.subtitle, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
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

@Composable
private fun DurableItemEditorDialog(
    initialItem: DurableItem?,
    template: DurableTemplate?,
    today: LocalDate,
    onDismiss: () -> Unit,
    onSave: (DurableItem) -> Unit,
    onDelete: (DurableItem) -> Unit,
    onRequestRetire: (DurableItem) -> Unit,
    onReactivate: (DurableItem) -> Unit
) {
    val context = LocalContext.current
    val isEdit = initialItem != null

    var name by remember { mutableStateOf(initialItem?.name ?: template?.title.orEmpty()) }
    var category by remember { mutableStateOf(initialItem?.category ?: template?.category ?: DurableCategory.DIGITAL) }
    var selectedIconKey by remember {
        mutableStateOf(
            initialItem?.iconKey?.ifBlank { initialItem.category.defaultIconKey }
                ?: template?.iconKey
                ?: DurableCategory.DIGITAL.defaultIconKey
        )
    }
    var trackingMode by remember {
        mutableStateOf(initialItem?.trackingMode ?: template?.trackingMode ?: DurableTrackingMode.BY_DAY)
    }
    var priceText by remember {
        mutableStateOf(
            initialItem?.purchasePriceCents?.takeIf { it > 0L }?.let { Money.formatCentsPlain(it) }.orEmpty()
        )
    }
    var extraCostText by remember {
        mutableStateOf(
            initialItem?.extraCostCents?.takeIf { it > 0L }?.let { Money.formatCentsPlain(it) }.orEmpty()
        )
    }
    var purchaseDate by remember {
        mutableStateOf(
            initialItem?.let { LocalDate.ofEpochDay(it.purchaseEpochDay) } ?: today
        )
    }
    var lifespanDays by remember {
        mutableStateOf(initialItem?.targetLifespanDays ?: template?.lifespanDays)
    }
    var warrantyEndDate by remember {
        mutableStateOf(initialItem?.warrantyEndEpochDay?.let { LocalDate.ofEpochDay(it) })
    }
    var useCountText by remember {
        mutableStateOf((initialItem?.useCount ?: 1).toString())
    }
    var note by remember { mutableStateOf(initialItem?.note.orEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showPurchaseDatePicker by remember { mutableStateOf(false) }
    var showWarrantyDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEdit) "编辑耐用品" else "新增耐用品",
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("物品名称") },
                    placeholder = { Text("如 iPhone 16 Pro / Sony 耳机") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // 分类 2x3 图文网格（点击分类自动匹配对应默认 3D 图标）
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DurableCategory.entries.chunked(3).forEach { rowCats ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowCats.forEach { cat ->
                                val selected = cat == category
                                val opt = resolveDurableIconOption(cat.defaultIconKey, cat)
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (selected) opt.accentTint.copy(alpha = 0.14f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
                                        )
                                        .border(
                                            0.85.dp,
                                            if (selected) opt.accentTint else Color.Transparent,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .appleClickable(role = Role.RadioButton) {
                                            category = cat
                                            selectedIconKey = cat.defaultIconKey
                                        }
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Image(
                                        painter = painterResource(id = opt.resId),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        contentScale = ContentScale.Fit
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = cat.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) opt.accentTint else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // 3D 物品图标点选条（支持自由微调如数码分类下选「电脑」或「手机」）
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("物品图标", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DURABLE_ICON_OPTIONS.forEach { opt ->
                            val isPicked = opt.key == selectedIconKey
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(
                                        if (isPicked) opt.accentTint.copy(alpha = 0.16f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                                    )
                                    .border(
                                        1.dp,
                                        if (isPicked) opt.accentTint else Color.Transparent,
                                        RoundedCornerShape(11.dp)
                                    )
                                    .appleClickable(role = Role.RadioButton, pressedScale = 0.94f) {
                                        selectedIconKey = opt.key
                                    }
                                    .padding(horizontal = 9.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Image(
                                    painter = painterResource(id = opt.resId),
                                    contentDescription = opt.label,
                                    modifier = Modifier.size(26.dp),
                                    contentScale = ContentScale.Fit
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = opt.label,
                                    fontSize = 10.sp,
                                    fontWeight = if (isPicked) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isPicked) opt.accentTint else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 计费模式切换
                AppleSegmentedControl(
                    items = DurableTrackingMode.entries.map { it.label },
                    selectedIndex = if (trackingMode == DurableTrackingMode.BY_DAY) 0 else 1,
                    onSelect = { idx ->
                        trackingMode = if (idx == 0) DurableTrackingMode.BY_DAY else DurableTrackingMode.BY_USE
                    },
                    modifier = Modifier.fillMaxWidth(),
                    height = 34.dp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("购入价 (元)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = extraCostText,
                        onValueChange = { extraCostText = it },
                        label = { Text("附加花费") },
                        placeholder = { Text("配件/维修") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (trackingMode == DurableTrackingMode.BY_USE) {
                    OutlinedTextField(
                        value = useCountText,
                        onValueChange = { useCountText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("已使用次数") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // 购入日期
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .appleClickable(role = Role.Button) {
                            showPurchaseDatePicker = true
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(15.dp), tint = TeaLeaf)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("购入日期", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(purchaseDate.format(DATE_FMT), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                // 目标服役年限（按天模式）
                if (trackingMode == DurableTrackingMode.BY_DAY) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("目标回本周期（可选）", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val options = listOf<Pair<String, Int?>>("不设" to null, "1年" to 365, "2年" to 730, "3年" to 1095, "5年" to 1825)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            options.forEach { (label, days) ->
                                val selected = lifespanDays == days
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) TeaLeaf.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                        .appleClickable(role = Role.RadioButton) { lifespanDays = days }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) TeaLeaf else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // 保修到期快捷设置
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("保修到期（可选）", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (warrantyEndDate != null) {
                            Text(
                                text = warrantyEndDate!!.format(DATE_FMT),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TeaLeaf
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val chips = listOf(
                            "无" to { warrantyEndDate = null },
                            "+1年" to { warrantyEndDate = purchaseDate.plusYears(1) },
                            "+2年" to { warrantyEndDate = purchaseDate.plusYears(2) },
                            "自选" to {
                                showWarrantyDatePicker = true
                            }
                        )
                        chips.forEach { (label, action) ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    .appleClickable(role = Role.Button) { action() }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（可选）") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (initialItem != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (initialItem.status == DurableStatus.ACTIVE) {
                                    onRequestRetire(initialItem)
                                } else {
                                    onReactivate(initialItem)
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (initialItem.status == DurableStatus.ACTIVE) "退役 / 回血" else "恢复服役",
                                fontSize = 12.sp
                            )
                        }
                        OutlinedButton(
                            onClick = { confirmDelete = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(0.65f)
                        ) {
                            Text("删除", fontSize = 12.sp, color = ClayCoral)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedName = name.trim()
                    val priceCents = parseYuanToCents(priceText)
                    if (trimmedName.isEmpty()) {
                        Toast.makeText(context, "请填写物品名称", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (priceCents == null || priceCents <= 0L) {
                        Toast.makeText(context, "请输入有效的购入金额", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val extraCents = if (extraCostText.isBlank()) {
                        0L
                    } else {
                        val parsedExtra = parseYuanToCents(extraCostText)
                        if (parsedExtra == null) {
                            Toast.makeText(context, "请输入有效的附加花费金额", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        parsedExtra
                    }
                    val parsedUses = useCountText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                    val saved = (initialItem ?: DurableItem(
                        name = trimmedName,
                        purchasePriceCents = priceCents,
                        purchaseEpochDay = purchaseDate.toEpochDay()
                    )).copy(
                        name = trimmedName,
                        category = category,
                        iconKey = selectedIconKey,
                        trackingMode = trackingMode,
                        purchasePriceCents = priceCents,
                        extraCostCents = extraCents,
                        purchaseEpochDay = purchaseDate.toEpochDay(),
                        warrantyEndEpochDay = warrantyEndDate?.toEpochDay(),
                        targetLifespanDays = if (trackingMode == DurableTrackingMode.BY_DAY) lifespanDays else null,
                        useCount = parsedUses,
                        note = note.trim()
                    )
                    onSave(saved)
                },
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("保存", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )

    if (showPurchaseDatePicker) {
        TeaDatePickerDialog(
            initialDate = purchaseDate,
            title = "选择购入日期",
            onDismiss = { showPurchaseDatePicker = false },
            onConfirm = { picked ->
                purchaseDate = picked
                showPurchaseDatePicker = false
            }
        )
    }

    if (showWarrantyDatePicker) {
        TeaDatePickerDialog(
            initialDate = warrantyEndDate ?: purchaseDate.plusYears(1),
            title = "选择保修到期日",
            onDismiss = { showWarrantyDatePicker = false },
            onConfirm = { picked ->
                warrantyEndDate = picked
                showWarrantyDatePicker = false
            }
        )
    }

    if (confirmDelete && initialItem != null) {
        AlertDialog(
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除「${initialItem.name}」？", fontWeight = FontWeight.Bold) },
            text = { Text("仅从耐用品库移除，不影响日常记账流水。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete(initialItem)
                }) {
                    Text("确认删除", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun RetireDurableDialog(
    item: DurableItem,
    today: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (retiredEpochDay: Long, resalePriceCents: Long) -> Unit
) {
    var retiredDate by remember { mutableStateOf(today) }
    var showRetireDatePicker by remember { mutableStateOf(false) }
    var resaleText by remember {
        mutableStateOf(item.resalePriceCents.takeIf { it > 0L }?.let { Money.formatCentsPlain(it) }.orEmpty())
    }
    val context = LocalContext.current

    val previewCents = parseYuanToCents(resaleText) ?: 0L
    val previewMetrics = remember(item, retiredDate, previewCents) {
        DurableCostCalculator.evaluate(
            item.copy(
                status = DurableStatus.RETIRED,
                retiredEpochDay = retiredDate.toEpochDay().coerceAtLeast(item.purchaseEpochDay),
                resalePriceCents = previewCents
            ),
            today
        )
    }

    AlertDialog(
        shape = RoundedCornerShape(22.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = {
            Text("退役与二手回血", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("登记「${item.name}」停止服役，将锁定最终持有天数与真实净成本：", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .appleClickable(role = Role.Button) {
                            showRetireDatePicker = true
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("退役日期", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(retiredDate.format(DATE_FMT), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                OutlinedTextField(
                    value = resaleText,
                    onValueChange = { resaleText = it },
                    label = { Text("二手卖出回血金额 (元，可选)") },
                    placeholder = { Text("0.00") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(TeaLeaf.copy(alpha = 0.10f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "最终服役 ${previewMetrics.ownedDays} 天 · 净成本 ¥${Money.formatCents(previewMetrics.netCostCents)}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TeaLeaf
                    )
                    Text(
                        text = "最终折合 ¥${Money.formatCents(previewMetrics.unitCostCents)}${previewMetrics.unitSuffix}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val resaleCents = if (resaleText.isBlank()) {
                        0L
                    } else {
                        val parsedResale = parseYuanToCents(resaleText)
                        if (parsedResale == null) {
                            Toast.makeText(context, "请输入有效的回血金额", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        parsedResale
                    }
                    onConfirm(retiredDate.toEpochDay(), resaleCents)
                },
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("确认退役", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )

    if (showRetireDatePicker) {
        TeaDatePickerDialog(
            initialDate = retiredDate,
            title = "选择退役日期",
            onDismiss = { showRetireDatePicker = false },
            onConfirm = { picked ->
                retiredDate = picked
                showRetireDatePicker = false
            }
        )
    }
}

internal fun parseYuanToCents(raw: String): Long? {
    val cents = Money.parseToCentsOrNull(raw) ?: return null
    if (cents < 0L || cents > MAX_DURABLE_AMOUNT_CENTS) return null
    return cents
}

private const val MAX_DURABLE_AMOUNT_CENTS = 100_000_000_00L // 上限 1 亿元，避免大件总成本求和溢出
