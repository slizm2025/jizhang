package com.example.jizhang.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.backup.BackupRestore
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.entity.AccountEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.profile.UserIdentityMode
import com.example.jizhang.data.profile.UserProfile
import com.example.jizhang.data.repo.AccountRepo
import com.example.jizhang.data.repo.BudgetRepo
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.RecordRepo
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.LedgerSelection
import com.example.jizhang.util.Money
import com.example.jizhang.util.SalaryBreakdown
import com.example.jizhang.util.SalaryCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

data class ProfileUiState(
    val mode: UserIdentityMode = UserIdentityMode.STUDENT,
    val isFirstSetup: Boolean = true,
    // 学生模式输入
    val allowanceInput: String = "2000",
    val allowanceDayInput: String = "1",
    // 职场模式输入
    val grossSalaryInput: String = "10000",
    val socialBaseInput: String = "",
    val pensionRateInput: String = "8",
    val medicalRateInput: String = "2",
    val medicalExtraInput: String = "3",
    val unemploymentRateInput: String = "0.5",
    val housingFundRateInput: String = "7",
    val specialDeductionInput: String = "0",
    val otherDeductionInput: String = "0",
    val salaryDayInput: String = "10",
    val lastAutoRecordedYm: Int = 0,
    val salaryBreakdown: SalaryBreakdown = SalaryCalculator.calculate(UserProfile()),
    val isSubmitting: Boolean = false,
    val isLoaded: Boolean = false,
    val accountModeEnabled: Boolean = false,
    val accounts: List<AccountEntity> = emptyList(),
    val defaultIncomeAccountId: Long? = null,
    val configuredAccountArchived: Boolean = false
) {
    val currentYmInt: Int get() = DateRange.currentYearMonthInt()
    val hasRecordedThisMonth: Boolean get() = lastAutoRecordedYm == currentYmInt
}

class ProfileViewModel(
    private val userPreferences: UserPreferences = ServiceLocator.userPreferences,
    private val recordRepo: RecordRepo = ServiceLocator.recordRepo,
    private val categoryRepo: CategoryRepo = ServiceLocator.categoryRepo,
    private val ledgerRepo: LedgerRepo = ServiceLocator.ledgerRepo,
    private val budgetRepo: BudgetRepo = ServiceLocator.budgetRepo,
    private val accountRepo: AccountRepo = ServiceLocator.accountRepo,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val savePostedProfile: suspend (UserProfile) -> Unit = userPreferences::saveUserProfile
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private val _message = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val message: SharedFlow<String> = _message.asSharedFlow()
    private var staleArchivedAccountId: Long? = null

    init {
        viewModelScope.launch {
            val saved = userPreferences.userProfile.first()
            val accountModeEnabled = userPreferences.accountModeEnabled.first()
            val accounts = accountRepo.activeAccounts.first()
            val effectiveMode = if (saved.mode == UserIdentityMode.UNSET) {
                UserIdentityMode.STUDENT
            } else {
                saved.mode
            }
            val savedAccountId = saved.defaultIncomeAccountId
            val resolvedAccountId = when {
                savedAccountId == null -> accounts.firstOrNull()?.id
                accounts.any { it.id == savedAccountId } -> savedAccountId
                else -> null
            }
            val archivedConfiguredAccount = savedAccountId != null && resolvedAccountId == null
            staleArchivedAccountId = if (archivedConfiguredAccount) savedAccountId else null
            val initial = ProfileUiState(
                mode = effectiveMode,
                isLoaded = true,
                isFirstSetup = saved.mode == UserIdentityMode.UNSET,
                allowanceInput = formatYuanInput(saved.monthlyAllowanceCents),
                allowanceDayInput = saved.allowanceDayOfMonth.toString(),
                grossSalaryInput = formatYuanInput(saved.grossSalaryCents),
                socialBaseInput = if (saved.socialSecurityBaseCents > 0L) formatYuanInput(saved.socialSecurityBaseCents) else "",
                pensionRateInput = formatPercentInput(saved.pensionRatePercent),
                medicalRateInput = formatPercentInput(saved.medicalRatePercent),
                medicalExtraInput = formatYuanInput(saved.medicalExtraCents),
                unemploymentRateInput = formatPercentInput(saved.unemploymentRatePercent),
                housingFundRateInput = formatPercentInput(saved.housingFundRatePercent),
                specialDeductionInput = formatYuanInput(saved.specialAdditionalDeductionCents),
                otherDeductionInput = formatYuanInput(saved.otherDeductionCents),
                salaryDayInput = saved.salaryDayOfMonth.toString(),
                lastAutoRecordedYm = saved.lastAutoRecordedYm,
                accountModeEnabled = accountModeEnabled,
                accounts = accounts,
                defaultIncomeAccountId = resolvedAccountId,
                configuredAccountArchived = archivedConfiguredAccount
            )
            _uiState.value = initial.copy(
                salaryBreakdown = SalaryCalculator.calculate(toProfile(initial))
            )
        }
    }

    fun selectMode(mode: UserIdentityMode) {
        updateState { it.copy(mode = mode) }
    }

    fun updateAllowance(v: String) = updateState { it.copy(allowanceInput = v) }
    fun updateAllowanceDay(v: String) = updateState { it.copy(allowanceDayInput = v.filter(Char::isDigit).take(2)) }
    fun updateGrossSalary(v: String) = updateState { it.copy(grossSalaryInput = v) }
    fun updateSocialBase(v: String) = updateState { it.copy(socialBaseInput = v) }
    fun updatePensionRate(v: String) = updateState { it.copy(pensionRateInput = v) }
    fun updateMedicalRate(v: String) = updateState { it.copy(medicalRateInput = v) }
    fun updateMedicalExtra(v: String) = updateState { it.copy(medicalExtraInput = v) }
    fun updateUnemploymentRate(v: String) = updateState { it.copy(unemploymentRateInput = v) }
    fun updateHousingFundRate(v: String) = updateState { it.copy(housingFundRateInput = v) }
    fun updateSpecialDeduction(v: String) = updateState { it.copy(specialDeductionInput = v) }
    fun addSpecialDeductionPreset(addYuan: Long) {
        val curCents = Money.parseToCents(_uiState.value.specialDeductionInput).coerceAtLeast(0L)
        val nextCents = curCents + addYuan * 100L
        updateState { it.copy(specialDeductionInput = formatYuanInput(nextCents)) }
    }
    fun updateOtherDeduction(v: String) = updateState { it.copy(otherDeductionInput = v) }
    fun updateSalaryDay(v: String) = updateState { it.copy(salaryDayInput = v.filter(Char::isDigit).take(2)) }
    fun selectIncomeAccount(accountId: Long?) {
        if (accountId != null) {
            staleArchivedAccountId = null
        }
        updateState {
            it.copy(
                defaultIncomeAccountId = accountId,
                configuredAccountArchived = if (accountId != null) false else it.configuredAccountArchived
            )
        }
    }

    private fun updateState(transform: (ProfileUiState) -> ProfileUiState) {
        _uiState.update { current ->
            val updated = transform(current)
            updated.copy(salaryBreakdown = SalaryCalculator.calculate(toProfile(updated)))
        }
    }

    fun saveProfile() {
        if (!_uiState.value.isLoaded) return
        viewModelScope.launch {
            val profile = toProfile(_uiState.value)
            userPreferences.saveUserProfile(profile)
            ServiceLocator.notifyCloudDataChangedIfInitialized()
            _uiState.update { it.copy(isFirstSetup = false) }
            val label = if (profile.mode == UserIdentityMode.STUDENT) "学生模式" else "职场模式"
            _message.emit("已保存为「$label」")
        }
    }

    fun disableIdentityMode(onDisabled: () -> Unit = {}) {
        if (!_uiState.value.isLoaded) return
        viewModelScope.launch {
            val disabledProfile = toProfile(_uiState.value).copy(mode = UserIdentityMode.UNSET)
            userPreferences.saveUserProfile(disabledProfile)
            ServiceLocator.notifyCloudDataChangedIfInitialized()
            _uiState.update { it.copy(isFirstSetup = true) }
            _message.emit("已关闭身份模式（已填配置已保留）")
            onDisabled()
        }
    }

    fun syncAllowanceToMonthlyBudget() {
        if (!_uiState.value.isLoaded) return
        viewModelScope.launch {
            if (_uiState.value.isSubmitting) return@launch
            _uiState.update { it.copy(isSubmitting = true) }
            try {
                val state = _uiState.value
                val allowanceCents = Money.parseToCents(state.allowanceInput)
                if (allowanceCents <= 0L) {
                    _message.emit("请先输入有效的每月生活费金额")
                    return@launch
                }
                val ledgers = ledgerRepo.activeLedgers.first()
                val savedLedgerId = userPreferences.currentLedgerId.first()
                val effectiveLedgerId = LedgerSelection.forOverview(savedLedgerId, ledgers)
                val today = Instant.ofEpochMilli(nowProvider()).atZone(DateRange.zoneId).toLocalDate()
                val ymInt = today.year * 100 + today.monthValue
                BackupRestore.withExclusiveAccess {
                    budgetRepo.setBudget(
                        ledgerId = effectiveLedgerId ?: 0L,
                        categoryId = 0L,
                        yearMonth = ymInt,
                        amountCents = allowanceCents
                    )
                    userPreferences.saveUserProfile(toProfile(state))
                }
                ServiceLocator.notifyCloudDataChangedIfInitialized()
                _uiState.update { it.copy(isFirstSetup = false) }
                val scopeLabel = if (effectiveLedgerId == null) {
                    "全部账本"
                } else {
                    ledgers.find { it.id == effectiveLedgerId }?.name ?: "当前账本"
                }
                _message.emit("已将 ¥${Money.formatCents(allowanceCents)} 设为「$scopeLabel」本月总预算")
            } catch (e: Exception) {
                _message.emit("同步预算失败: ${e.message}")
            } finally {
                _uiState.update { it.copy(isSubmitting = false) }
            }
        }
    }

    fun recordCurrentMonthIncome() {
        if (!_uiState.value.isLoaded) return
        viewModelScope.launch {
            if (_uiState.value.isSubmitting) return@launch
            _uiState.update { it.copy(isSubmitting = true) }
            try {
                val state = _uiState.value
                val profile = toProfile(state)
                val ledgers = ledgerRepo.activeLedgers.first()
                val ledgerId = LedgerSelection.forNewRecord(userPreferences.currentLedgerId.first(), ledgers)
                if (ledgerId == 0L) {
                    _message.emit("未找到可用账本，请先创建账本")
                    return@launch
                }

                val nowMillis = nowProvider()
                val today = Instant.ofEpochMilli(nowMillis).atZone(DateRange.zoneId).toLocalDate()
                val ym = YearMonth.from(today)
                val ymLabel = DateRange.formatYearMonthDisplay(ym)
                val ymInt = today.year * 100 + today.monthValue
                val incomeCategories = categoryRepo.getCategoriesByType(RecordType.INCOME).first()
                val targetAccountId: Long? = if (state.accountModeEnabled) {
                    val activeAccounts = accountRepo.activeAccounts.first()
                    val selectedId = state.defaultIncomeAccountId
                    if (selectedId == null) {
                        _message.emit(
                            if (state.configuredAccountArchived) "原入账账户已归档，请先重新选择入账账户"
                            else "请先选择入账账户"
                        )
                        return@launch
                    }
                    val activeMatch = activeAccounts.find { it.id == selectedId }
                    if (activeMatch == null) {
                        staleArchivedAccountId = selectedId
                        _uiState.update {
                            it.copy(
                                accounts = activeAccounts,
                                defaultIncomeAccountId = null,
                                configuredAccountArchived = true
                            )
                        }
                        _message.emit("所选入账账户已归档或不存在，请先重新选择")
                        return@launch
                    }
                    activeMatch.id
                } else {
                    null
                }

                val student = profile.mode == UserIdentityMode.STUDENT
                val amountCents: Long
                val note: String
                if (student) {
                    amountCents = profile.monthlyAllowanceCents
                    if (amountCents <= 0L) {
                        _message.emit("请先填写大于 0 的生活费金额")
                        return@launch
                    }
                    note = "${ymLabel}固定生活费"
                } else {
                    val breakdown = SalaryCalculator.calculate(profile)
                    if (breakdown.netSalaryCents <= 0L) {
                        _message.emit("预计到手工资需大于 0，请检查薪资与扣除项")
                        return@launch
                    }
                    amountCents = breakdown.netSalaryCents
                    note = buildString {
                        append("${ymLabel}实发工资（税前¥${Money.formatCents(breakdown.grossSalaryCents)}")
                        if (breakdown.totalSocialAndFundCents > 0L) {
                            append("，五险一金-¥${Money.formatCents(breakdown.totalSocialAndFundCents)}")
                        }
                        if (breakdown.personalTaxCents > 0L) {
                            append("，个税-¥${Money.formatCents(breakdown.personalTaxCents)}")
                        }
                        if (breakdown.otherDeductionCents > 0L) {
                            append("，其他扣除-¥${Money.formatCents(breakdown.otherDeductionCents)}")
                        }
                        append("）")
                    }
                }
                val warning = BackupRestore.withExclusiveAccess {
                    val categoryId = if (student) resolveStudentIncomeCategoryId(incomeCategories) else resolveSalaryCategoryId(incomeCategories)
                    val day = if (student) profile.allowanceDayOfMonth else profile.salaryDayOfMonth
                    recordRepo.insertRecord(
                        ledgerId = ledgerId, categoryId = categoryId, amountCents = amountCents,
                        type = RecordType.INCOME, occurredAt = resolveOccurredAt(ym, day, nowMillis, today),
                        note = note, imagePath = null, tagIds = emptyList(), accountId = targetAccountId
                    )
                    _uiState.update { it.copy(isFirstSetup = false, lastAutoRecordedYm = ymInt) }
                    try {
                        savePostedProfile(profile.copy(lastAutoRecordedYm = ymInt))
                        ""
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        "；个人设置未保存，无需再次入账"
                    }
                }
                ServiceLocator.notifyCloudDataChangedIfInitialized()
                val label = if (student) "生活费" else "实发工资"
                _message.emit("已入账$ymLabel$label ¥${Money.formatCents(amountCents)}$warning")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.emit("入账失败: ${e.message}")
            } finally {
                _uiState.update { it.copy(isSubmitting = false) }
            }
        }
    }

    private suspend fun resolveStudentIncomeCategoryId(
        incomeCategories: List<com.example.jizhang.data.db.entity.CategoryEntity>
    ): Long {
        val existing = incomeCategories.find { it.name.contains("生活费") }
        if (existing != null) return existing.id
        val incomePrimary = incomeCategories.firstOrNull { it.parentId == null }
        if (incomePrimary != null) {
            return categoryRepo.addCategory(
                parentId = incomePrimary.id,
                name = "生活费",
                icon = "art:allowance",
                colorArgb = incomePrimary.colorArgb,
                type = RecordType.INCOME
            )
        }
        return incomeCategories.firstOrNull { it.parentId != null }?.id
            ?: incomeCategories.firstOrNull()?.id
            ?: categoryRepo.addCategory(null, "生活费", "art:allowance", 0xFF4F9A66.toInt(), RecordType.INCOME)
    }

    private suspend fun resolveSalaryCategoryId(
        incomeCategories: List<com.example.jizhang.data.db.entity.CategoryEntity>
    ): Long {
        return incomeCategories.find { it.name == "工资" }?.id
            ?: error("请先在分类管理中添加可用的工资收入分类")
    }

    private fun resolveOccurredAt(
        ym: YearMonth,
        configuredDay: Int,
        nowMillis: Long,
        today: LocalDate
    ): Long {
        val clampedDay = configuredDay.coerceIn(1, ym.lengthOfMonth())
        val targetDate = if (clampedDay <= today.dayOfMonth) ym.atDay(clampedDay) else today
        return if (targetDate == today) {
            nowMillis
        } else {
            targetDate.atTime(9, 0).atZone(DateRange.zoneId).toInstant().toEpochMilli()
        }
    }

    private fun toProfile(state: ProfileUiState): UserProfile {
        return UserProfile(
            mode = state.mode,
            monthlyAllowanceCents = Money.parseToCents(state.allowanceInput).coerceAtLeast(0L),
            allowanceDayOfMonth = state.allowanceDayInput.toIntOrNull()?.coerceIn(1, 31) ?: 1,
            grossSalaryCents = Money.parseToCents(state.grossSalaryInput).coerceAtLeast(0L),
            socialSecurityBaseCents = if (state.socialBaseInput.isBlank()) 0L else Money.parseToCents(state.socialBaseInput).coerceAtLeast(0L),
            pensionRatePercent = state.pensionRateInput.toDoubleOrNull()?.coerceIn(0.0, 50.0) ?: 0.0,
            medicalRatePercent = state.medicalRateInput.toDoubleOrNull()?.coerceIn(0.0, 50.0) ?: 0.0,
            medicalExtraCents = Money.parseToCents(state.medicalExtraInput).coerceAtLeast(0L),
            unemploymentRatePercent = state.unemploymentRateInput.toDoubleOrNull()?.coerceIn(0.0, 20.0) ?: 0.0,
            housingFundRatePercent = state.housingFundRateInput.toDoubleOrNull()?.coerceIn(0.0, 24.0) ?: 0.0,
            specialAdditionalDeductionCents = Money.parseToCents(state.specialDeductionInput).coerceAtLeast(0L),
            otherDeductionCents = Money.parseToCents(state.otherDeductionInput).coerceAtLeast(0L),
            salaryDayOfMonth = state.salaryDayInput.toIntOrNull()?.coerceIn(1, 31) ?: 10,
            lastAutoRecordedYm = state.lastAutoRecordedYm,
            defaultIncomeAccountId = state.defaultIncomeAccountId ?: staleArchivedAccountId
        )
    }

    private fun formatYuanInput(cents: Long): String {
        if (cents <= 0L) return "0"
        return if (cents % 100L == 0L) (cents / 100L).toString() else Money.formatCentsPlain(cents)
    }

    private fun formatPercentInput(percent: Double): String {
        return if (percent == percent.toLong().toDouble()) percent.toLong().toString() else percent.toString()
    }
}
