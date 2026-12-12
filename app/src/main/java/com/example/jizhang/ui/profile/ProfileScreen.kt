package com.example.jizhang.ui.profile

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import com.example.jizhang.R
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.profile.UserIdentityMode
import com.example.jizhang.ui.common.AccountInlineIcon
import com.example.jizhang.ui.common.AppleCard
import com.example.jizhang.ui.common.AppleDropdownMenu
import com.example.jizhang.ui.common.AppleDropdownMenuItem
import com.example.jizhang.ui.common.AppleListDivider
import com.example.jizhang.ui.common.AppleSectionHeader
import com.example.jizhang.ui.common.TopBarScrollDivider
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.theme.LocalTeaColors
import com.example.jizhang.util.Money

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    onNavigateBack: () -> Unit,
    viewModel: ProfileViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val teaColors = LocalTeaColors.current

    LaunchedEffect(Unit) {
        viewModel.message.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        Text(
                            "身份与收入模式",
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    }
                )
                TopBarScrollDivider(visible = listState.canScrollBackward)
            }
        }
    ) { paddingValues ->
        if (!uiState.isLoaded) {
            LinearProgressIndicator(Modifier.padding(paddingValues).fillMaxWidth())
            return@Scaffold
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 身份模式二选一卡片（3D 泥塑主图已直观表意，省去冗长导语）
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IdentityModeCard(
                        iconRes = R.drawable.ic_art_mode_student,
                        title = "学生模式",
                        selected = uiState.mode == UserIdentityMode.STUDENT,
                        onClick = { viewModel.selectMode(UserIdentityMode.STUDENT) },
                        modifier = Modifier.weight(1f)
                    )
                    IdentityModeCard(
                        iconRes = R.drawable.ic_art_mode_career,
                        title = "职场模式",
                        selected = uiState.mode == UserIdentityMode.CAREER,
                        onClick = { viewModel.selectMode(UserIdentityMode.CAREER) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                AnimatedContent(
                    targetState = uiState.mode,
                    transitionSpec = { fadeIn().togetherWith(fadeOut()) },
                    label = "IdentityModeContent"
                ) { mode ->
                    if (mode == UserIdentityMode.STUDENT) {
                        val categories by viewModel.incomeCategories.collectAsState(initial = emptyList())
                        StudentModeContent(
                            uiState = uiState,
                            categories = categories,
                            onAllowanceChange = viewModel::updateAllowance,
                            onAllowanceDayChange = viewModel::updateAllowanceDay,
                            onSelectIncomeAccount = viewModel::selectIncomeAccount,
                            onSave = viewModel::saveProfile,
                            onRecordAllowance = { viewModel.recordCurrentMonthIncome(allowanceCategoryId = it) },
                            onSyncBudget = viewModel::syncAllowanceToMonthlyBudget
                        )
                    } else {
                        CareerModeContent(
                            uiState = uiState,
                            viewModel = viewModel
                        )
                    }
                }
            }

            if (!uiState.isFirstSetup) {
                item {
                    AppleCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .appleClickable(role = Role.Button, pressedScale = 0.98f) {
                                    viewModel.disableIdentityMode(onDisabled = onNavigateBack)
                                }
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "关闭身份模式",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = teaColors.expense
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "隐藏首页身份栏，已填配置保留",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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

@Composable
private fun IdentityModeCard(
    @DrawableRes iconRes: Int,
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val bgColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(bgColor)
            .border(
                width = if (selected) 1.5.dp else 0.75.dp,
                color = borderColor,
                shape = RoundedCornerShape(18.dp)
            )
            .appleClickable(role = Role.RadioButton, pressedScale = 0.96f) { onClick() }
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Image(
                painter = painterResource(id = iconRes),
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(44.dp)
            )
            if (selected) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = "已选中",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = title,
            fontSize = 16.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun StudentModeContent(
    uiState: ProfileUiState,
    categories: List<CategoryEntity>,
    onAllowanceChange: (String) -> Unit,
    onAllowanceDayChange: (String) -> Unit,
    onSelectIncomeAccount: (Long?) -> Unit,
    onSave: () -> Unit,
    onRecordAllowance: (Long?) -> Unit,
    onSyncBudget: () -> Unit
) {
    val allowanceCents = Money.parseToCents(uiState.allowanceInput).coerceAtLeast(0L)
    val dailyEstimate = allowanceCents / 30L
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val candidates = allowanceCandidates(categories)
    val category = if (selectedId == null) candidates.singleOrNull() else categories.find { it.id == selectedId }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 概览预览卡
        AppleCard {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "月生活费",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "¥${Money.formatCents(allowanceCents)}",
                    fontSize = 32.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    letterSpacing = (-0.5).sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("日均", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "¥${Money.formatCents(dailyEstimate)} / 天",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // 参数设置卡
        AppleCard {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppleSectionHeader(title = "生活费配置")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProfileNumberField(
                        value = uiState.allowanceInput,
                        onValueChange = onAllowanceChange,
                        label = "月生活费",
                        prefix = "¥ ",
                        modifier = Modifier.weight(2f)
                    )
                    ProfileNumberField(
                        value = uiState.allowanceDayInput,
                        onValueChange = onAllowanceDayChange,
                        label = "发放日 (号)",
                        modifier = Modifier.weight(1f)
                    )
                }

                // 常用档位快捷选择
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("1500", "2000", "2500", "3000").forEach { preset ->
                        QuickPresetPill(
                            label = "¥$preset",
                            selected = uiState.allowanceInput == preset,
                            onClick = { onAllowanceChange(preset) }
                        )
                    }
                }

                if (uiState.accountModeEnabled && uiState.accounts.isNotEmpty()) {
                    AppleListDivider(startIndent = 0.dp)
                    IncomeAccountSelectorRow(
                        accounts = uiState.accounts,
                        selectedAccountId = uiState.defaultIncomeAccountId,
                        showArchivedWarning = uiState.configuredAccountArchived && uiState.defaultIncomeAccountId == null,
                        onSelect = onSelectIncomeAccount
                    )
                }
            }
        }

        // 操作按钮组
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryActionButton(
                text = "保存配置",
                onClick = onSave
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("本次入账分类", fontSize = 14.sp)
                IncomeCategoryPicker(
                    categories, category, "生活费收入分类",
                    if (candidates.isEmpty() && selectedId == null) "新建生活费分类" else "选择生活费收入分类"
                ) { selectedId = it }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SecondaryActionButton(
                    text = if (uiState.hasRecordedThisMonth) "再次入账" else "一键入账",
                    onClick = { onRecordAllowance(selectedId ?: category?.id) },
                    modifier = Modifier.weight(1f)
                )
                SecondaryActionButton(
                    text = "同步预算",
                    onClick = onSyncBudget,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun IncomeCategoryPicker(
    categories: List<CategoryEntity>,
    selected: CategoryEntity?,
    label: String,
    placeholder: String,
    onSelect: (Long) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }, enabled = categories.isNotEmpty()) {
            Text(selected?.name ?: placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false))
            Icon(Icons.Default.ArrowDropDown, contentDescription = label)
        }
        AppleDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            categories.forEach { item ->
                val parent = categories.find { it.id == item.parentId }
                AppleDropdownMenuItem(text = if (parent == null) item.name else "${parent.name} / ${item.name}",
                    isSelected = item.id == selected?.id,
                    onClick = { onSelect(item.id); expanded = false })
            }
        }
    }
}

@Composable
private fun CareerModeContent(
    uiState: ProfileUiState,
    viewModel: ProfileViewModel
) {
    val breakdown = uiState.salaryBreakdown
    var salaryInput by rememberSaveable { mutableStateOf<String?>(null) }
    salaryInput?.let { input ->
        val cents = Money.parseToCentsOrNull(input)?.takeIf { it > 0 }
        val categories by viewModel.incomeCategories.collectAsState(initial = emptyList())
        var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
        val category = if (selectedId == null) defaultSalaryCategory(categories)
            else categories.find { it.id == selectedId }
        AlertDialog(
            onDismissRequest = { salaryInput = null },
            title = { Text("确认实发工资") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = input, onValueChange = {
                        if (it.matches(Regex("[0-9]*([.][0-9]{0,2})?"))) salaryInput = it
                    }, label = { Text("实际到账金额（元）") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    IncomeCategoryPicker(categories, category, "选择工资收入分类", "选择工资收入分类") { selectedId = it }
                }
            },
            confirmButton = { TextButton(enabled = cents != null && category != null, onClick = {
                salaryInput = null
                viewModel.recordCurrentMonthIncome(cents, category?.id)
            }) { Text("确认入账") } },
            dismissButton = { TextButton(onClick = { salaryInput = null }) { Text("取消") } }
        )
    }
    val gross = breakdown.grossSalaryCents.coerceAtLeast(1L)
    val netRatio = (breakdown.netSalaryCents.toFloat() / gross).coerceIn(0f, 1f)
    val socialRatio = (breakdown.totalSocialAndFundCents.toFloat() / gross).coerceIn(0f, 1f)
    val taxRatio = (breakdown.personalTaxCents.toFloat() / gross).coerceIn(0f, 1f)
    val otherRatio = (breakdown.otherDeductionCents.toFloat() / gross).coerceIn(0f, 1f)

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 实发薪资概览卡
        AppleCard {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "预计月实发",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "到手率 ${((breakdown.netSalaryCents.toDouble() / gross) * 100).toInt()}%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "¥${Money.formatCents(breakdown.netSalaryCents)}",
                    fontSize = 32.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    letterSpacing = (-0.5).sp
                )

                Spacer(modifier = Modifier.height(14.dp))

                // 薪资构成比例条
                val careerTea = LocalTeaColors.current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (netRatio > 0.01f) {
                        Box(modifier = Modifier.weight(netRatio).height(8.dp).background(careerTea.income))
                    }
                    if (socialRatio > 0.01f) {
                        Box(modifier = Modifier.weight(socialRatio).height(8.dp).background(MaterialTheme.colorScheme.secondary))
                    }
                    if (taxRatio > 0.01f) {
                        Box(modifier = Modifier.weight(taxRatio).height(8.dp).background(careerTea.warning))
                    }
                    if (otherRatio > 0.01f) {
                        Box(modifier = Modifier.weight(otherRatio).height(8.dp).background(careerTea.expense))
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 扣除明细一行三列
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    BreakdownMiniItem(
                        dotColor = careerTea.income,
                        label = "税前月薪",
                        value = "¥${Money.formatCents(breakdown.grossSalaryCents)}"
                    )
                    BreakdownMiniItem(
                        dotColor = MaterialTheme.colorScheme.secondary,
                        label = "五险一金",
                        value = "-¥${Money.formatCents(breakdown.totalSocialAndFundCents)}"
                    )
                    BreakdownMiniItem(
                        dotColor = careerTea.warning,
                        label = "预估个税",
                        value = "-¥${Money.formatCents(breakdown.personalTaxCents)}"
                    )
                }
            }
        }

        // 基本薪资配置
        AppleCard {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppleSectionHeader(title = "基础薪资")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProfileNumberField(
                        value = uiState.grossSalaryInput,
                        onValueChange = viewModel::updateGrossSalary,
                        label = "税前月薪",
                        prefix = "¥ ",
                        modifier = Modifier.weight(2f)
                    )
                    ProfileNumberField(
                        value = uiState.salaryDayInput,
                        onValueChange = viewModel::updateSalaryDay,
                        label = "发薪日 (号)",
                        modifier = Modifier.weight(1f)
                    )
                }
                ProfileNumberField(
                    value = uiState.socialBaseInput,
                    onValueChange = viewModel::updateSocialBase,
                    label = "缴费基数",
                    prefix = "¥ ",
                    placeholder = "留空默认同税前",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 五险一金个人缴纳比例
        AppleCard {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppleSectionHeader(
                    title = "五险一金",
                    trailing = {
                        Text(
                            text = "-¥${Money.formatCents(breakdown.totalSocialAndFundCents)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProfileNumberField(
                        value = uiState.pensionRateInput,
                        onValueChange = viewModel::updatePensionRate,
                        label = "养老保险 (%)",
                        helperText = "-¥${Money.formatCents(breakdown.pensionCents)}",
                        modifier = Modifier.weight(1f)
                    )
                    ProfileNumberField(
                        value = uiState.medicalRateInput,
                        onValueChange = viewModel::updateMedicalRate,
                        label = "医疗保险 (%)",
                        helperText = "-¥${Money.formatCents(breakdown.medicalCents)}",
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProfileNumberField(
                        value = uiState.unemploymentRateInput,
                        onValueChange = viewModel::updateUnemploymentRate,
                        label = "失业保险 (%)",
                        helperText = "-¥${Money.formatCents(breakdown.unemploymentCents)}",
                        modifier = Modifier.weight(1f)
                    )
                    ProfileNumberField(
                        value = uiState.housingFundRateInput,
                        onValueChange = viewModel::updateHousingFundRate,
                        label = "住房公积金 (%)",
                        helperText = "-¥${Money.formatCents(breakdown.housingFundCents)}",
                        modifier = Modifier.weight(1f)
                    )
                }

                // 公积金常用比例快捷切换
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("公积金", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    listOf("5", "7", "8", "10", "12").forEach { rate ->
                        QuickPresetPill(
                            label = "$rate%",
                            selected = uiState.housingFundRateInput == rate,
                            onClick = { viewModel.updateHousingFundRate(rate) }
                        )
                    }
                }

                ProfileNumberField(
                    value = uiState.medicalExtraInput,
                    onValueChange = viewModel::updateMedicalExtra,
                    label = "补充医疗",
                    prefix = "¥ ",
                    placeholder = "0",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 个税专项附加扣除与其他扣除
        AppleCard {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppleSectionHeader(
                    title = "个税与其他扣除",
                    trailing = {
                        Text(
                            text = "个税 -¥${Money.formatCents(breakdown.personalTaxCents)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = LocalTeaColors.current.warning
                        )
                    }
                )
                ProfileNumberField(
                    value = uiState.specialDeductionInput,
                    onValueChange = viewModel::updateSpecialDeduction,
                    label = "专项附加扣除 / 月",
                    prefix = "¥ ",
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickPresetPill("租房 +1500", selected = false) { viewModel.addSpecialDeductionPreset(1500L) }
                    QuickPresetPill("房贷 +1000", selected = false) { viewModel.addSpecialDeductionPreset(1000L) }
                    QuickPresetPill("子女/婴幼儿 +2000", selected = false) { viewModel.addSpecialDeductionPreset(2000L) }
                    QuickPresetPill("赡养 +3000", selected = false) { viewModel.addSpecialDeductionPreset(3000L) }
                    QuickPresetPill("清零", selected = false) { viewModel.updateSpecialDeduction("0") }
                }

                AppleListDivider(startIndent = 0.dp)

                ProfileNumberField(
                    value = uiState.otherDeductionInput,
                    onValueChange = viewModel::updateOtherDeduction,
                    label = "其他扣除 / 月",
                    prefix = "¥ ",
                    placeholder = "工会 / 餐费 / 商险",
                    modifier = Modifier.fillMaxWidth()
                )

                if (uiState.accountModeEnabled && uiState.accounts.isNotEmpty()) {
                    AppleListDivider(startIndent = 0.dp)
                    IncomeAccountSelectorRow(
                        accounts = uiState.accounts,
                        selectedAccountId = uiState.defaultIncomeAccountId,
                        showArchivedWarning = uiState.configuredAccountArchived && uiState.defaultIncomeAccountId == null,
                        onSelect = viewModel::selectIncomeAccount
                    )
                }
            }
        }

        // 操作按钮
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryActionButton(
                text = "保存配置",
                onClick = viewModel::saveProfile
            )
            SecondaryActionButton(
                text = if (uiState.hasRecordedThisMonth) "再次入账" else "一键入账",
                onClick = { salaryInput = Money.formatCentsPlain(breakdown.netSalaryCents) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun IncomeAccountSelectorRow(
    accounts: List<com.example.jizhang.data.db.entity.AccountEntity>,
    selectedAccountId: Long?,
    showArchivedWarning: Boolean = false,
    onSelect: (Long?) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "入账账户",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (showArchivedWarning) {
            Text(
                text = "原入账账户已归档，请重新选择后再入账",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = LocalTeaColors.current.expense
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            accounts.forEach { acct ->
                val selected = acct.id == selectedAccountId
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        )
                        .appleClickable(pressedScale = 0.96f) { onSelect(acct.id) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AccountInlineIcon(icon = acct.icon, name = acct.name, size = 16.dp)
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = acct.name,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun BreakdownMiniItem(
    dotColor: Color,
    label: String,
    value: String
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ProfileNumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    prefix: String? = null,
    placeholder: String? = null,
    helperText: String? = null
) {
    Column(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = { input ->
                val filtered = input.filter { it.isDigit() || it == '.' }
                if (filtered.count { it == '.' } <= 1) {
                    onValueChange(filtered)
                }
            },
            label = { Text(label, fontSize = 12.sp) },
            prefix = prefix?.let { p -> { Text(p, fontSize = 13.sp, fontWeight = FontWeight.Medium) } },
            placeholder = placeholder?.let { p -> { Text(p, fontSize = 12.sp) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.fillMaxWidth()
        )
        if (helperText != null) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = helperText,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}

@Composable
private fun QuickPresetPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            )
            .appleClickable(role = Role.Button, pressedScale = 0.94f) { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primary)
            .appleClickable(role = Role.Button, pressedScale = 0.97f) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimary
        )
    }
}

@Composable
private fun SecondaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
            .border(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .appleClickable(role = Role.Button, pressedScale = 0.97f) { onClick() }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1
        )
    }
}
