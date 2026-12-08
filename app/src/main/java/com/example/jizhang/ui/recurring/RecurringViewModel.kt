package com.example.jizhang.ui.recurring

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.entity.AccountEntity
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.recurring.CountdownBadge
import com.example.jizhang.data.recurring.CountdownUrgency
import com.example.jizhang.data.recurring.RecurrenceFrequency
import com.example.jizhang.data.recurring.RecurringBill
import com.example.jizhang.data.recurring.RecurringBillController
import com.example.jizhang.data.recurring.RecurringScheduleCalculator
import com.example.jizhang.data.recurring.RecurringSummary
import com.example.jizhang.data.recurring.needsAttention
import com.example.jizhang.data.recurring.setupNeeded
import com.example.jizhang.data.repo.AccountRepo
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.LedgerSelection
import com.example.jizhang.util.Money
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class RecurringBillDisplayItem(
    val bill: RecurringBill,
    val categoryName: String,
    val parentCategoryName: String?,
    val categoryIcon: String,
    val categoryColor: Int,
    val ledgerName: String,
    val monthlyNormalizedCents: Long,
    val countdown: CountdownBadge,
    val nextDueDateText: String,
    val shortDueDateText: String,
    val cycleProgress: Float,
    val recordedSummaryText: String?,
    val isPendingConfirm: Boolean,
    val setupNeeded: String? = null,
    val frequencyLabel: String
)

enum class RecurringFilterType(val label: String) {
    ALL("全部"),
    EXPENSE("固定支出"),
    INCOME("固定收入")
}

data class RecurringUiState(
    val summary: RecurringSummary = RecurringSummary(),
    val items: List<RecurringBillDisplayItem> = emptyList(),
    val filterType: RecurringFilterType = RecurringFilterType.ALL,
    val ledgers: List<LedgerEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val defaultLedgerId: Long = 0L,
    val accountModeEnabled: Boolean = false,
    val accounts: List<AccountEntity> = emptyList(),
    val defaultAccountId: Long? = null
) {
    val filteredItems: List<RecurringBillDisplayItem>
        get() = when (filterType) {
            RecurringFilterType.ALL -> items
            RecurringFilterType.EXPENSE -> items.filter { it.bill.type == RecordType.EXPENSE }
            RecurringFilterType.INCOME -> items.filter { it.bill.type == RecordType.INCOME }
        }

    val pendingItems: List<RecurringBillDisplayItem>
        get() = filteredItems.filter { it.isPendingConfirm }

    val activeUpcomingItems: List<RecurringBillDisplayItem>
        get() = filteredItems.filter { it.bill.enabled && !it.isPendingConfirm }

    val pausedItems: List<RecurringBillDisplayItem>
        get() = filteredItems.filter { !it.bill.enabled }
}

class RecurringViewModel(
    private val controller: RecurringBillController = ServiceLocator.recurringController,
    private val categoryRepo: CategoryRepo = ServiceLocator.categoryRepo,
    private val ledgerRepo: LedgerRepo = ServiceLocator.ledgerRepo,
    private val userPreferences: UserPreferences = ServiceLocator.userPreferences,
    private val accountRepo: AccountRepo = ServiceLocator.accountRepo
) : ViewModel() {

    private val _filterType = MutableStateFlow(RecurringFilterType.ALL)
    private val _today = MutableStateFlow(LocalDate.now(DateRange.zoneId))
    private val _uiState = MutableStateFlow(RecurringUiState())
    val uiState: StateFlow<RecurringUiState> = _uiState.asStateFlow()

    private val _message = MutableSharedFlow<String>()
    val message: SharedFlow<String> = _message.asSharedFlow()

    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val shortDateFormatter = DateTimeFormatter.ofPattern("MM/dd")

    init {
        observeData()
        viewModelScope.launch {
            val autoCount = controller.processDueAutoBills()
            if (autoCount > 0) {
                _message.emit("已自动入账 $autoCount 笔到期周期账单")
                controller.clearAutoInsertedNotice()
            }
        }
    }

    fun refreshDate() {
        val nowDate = LocalDate.now(DateRange.zoneId)
        if (_today.value != nowDate) {
            _today.value = nowDate
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeData() {
        viewModelScope.launch {
            val accountMetaFlow = combine(
                userPreferences.accountModeEnabled,
                accountRepo.activeAccounts,
                userPreferences.lastUsedAccountId
            ) { enabled, accounts, lastUsed ->
                Triple(enabled, accounts, lastUsed)
            }
            _today.flatMapLatest { today ->
                combine(
                    combine(controller.bills, controller.monthlyPaid(today), ::Pair),
                    categoryRepo.allCategories,
                    ledgerRepo.activeLedgers,
                    combine(userPreferences.currentLedgerId, _filterType, ::Pair),
                    accountMetaFlow
                ) { (bills, paid), categories, ledgers, (savedLedgerId, filterType), (accountModeEnabled, accounts, lastUsedAccountId) ->
                    val todayEpoch = today.toEpochDay()
                    val categoryMap = categories.associateBy { it.id }
                    val ledgerMap = ledgers.associateBy { it.id }
                    val sorted = RecurringScheduleCalculator.sortBillsForDisplay(bills, todayEpoch)
                    val summary = RecurringScheduleCalculator.calculateSummary(bills, today, paid)
                    val defaultLedgerId = LedgerSelection.forNewRecord(savedLedgerId, ledgers)
                    val defaultAccountId = if (!accountModeEnabled) {
                        null
                    } else {
                        lastUsedAccountId?.takeIf { id -> accounts.any { it.id == id } }
                            ?: accounts.firstOrNull()?.id
                    }

                    val displayItems = sorted.map { bill ->
                        val cat = categoryMap[bill.categoryId]
                        val parentCat = cat?.parentId?.let { categoryMap[it] }
                        val ledger = ledgerMap[bill.ledgerId]
                        val dueDate = LocalDate.ofEpochDay(bill.nextDueEpochDay)
                        val dow = dueDate.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.CHINA)
                        val setupNeeded = bill.setupNeeded(
                            ledgerAvailable = ledger != null,
                            category = cat,
                            accountModeEnabled = accountModeEnabled,
                            accountAvailable = accounts.any { it.id == bill.accountId }
                        )
                        val cycleProgress = RecurringScheduleCalculator.cycleProgressRatio(
                            nextDueEpochDay = bill.nextDueEpochDay,
                            todayEpochDay = todayEpoch,
                            frequency = bill.frequency,
                            interval = bill.interval,
                            anchorDayOfMonth = bill.anchorDayOfMonth
                        )
                        val recordedText = if (bill.recordedCount > 0) {
                            "累计 ${bill.recordedCount} 期 · ¥${Money.formatCents(bill.recordedTotalCents)}"
                        } else null

                        RecurringBillDisplayItem(
                            bill = bill,
                            categoryName = cat?.name ?: "未分类",
                            parentCategoryName = parentCat?.name,
                            categoryIcon = cat?.icon ?: "🔄",
                            categoryColor = cat?.colorArgb ?: 0xFF266A46.toInt(),
                            ledgerName = ledger?.name ?: "账本已归档",
                            monthlyNormalizedCents = RecurringScheduleCalculator.monthlyNormalizedCents(
                                bill.amountCents,
                                bill.frequency,
                                bill.interval
                            ),
                            countdown = setupNeeded?.let { CountdownBadge(it, CountdownUrgency.OVERDUE_PENDING) }
                                ?: RecurringScheduleCalculator.formatCountdown(
                                nextDueEpochDay = bill.nextDueEpochDay,
                                todayEpochDay = todayEpoch,
                                autoRecord = bill.autoRecord
                            ),
                            nextDueDateText = "${dueDate.format(dateFormatter)} $dow",
                            shortDueDateText = dueDate.format(shortDateFormatter),
                            cycleProgress = cycleProgress,
                            recordedSummaryText = recordedText,
                            isPendingConfirm = bill.needsAttention(todayEpoch, setupNeeded),
                            setupNeeded = setupNeeded,
                            frequencyLabel = bill.frequency.describe(bill.interval)
                        )
                    }

                    RecurringUiState(
                        summary = summary.copy(duePendingCount = displayItems.count { it.isPendingConfirm }),
                        items = displayItems,
                        filterType = filterType,
                        ledgers = ledgers,
                        categories = categories.filter { !it.hidden },
                        defaultLedgerId = defaultLedgerId,
                        accountModeEnabled = accountModeEnabled,
                        accounts = accounts,
                        defaultAccountId = defaultAccountId
                    )
                }
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    fun selectFilter(filter: RecurringFilterType) {
        _filterType.value = filter
    }

    fun saveBill(bill: RecurringBill, isNew: Boolean, originalDue: Long) {
        viewModelScope.launch {
            try {
                controller.upsertBill(bill, originalDue.takeUnless { isNew })
            } catch (e: IllegalArgumentException) {
                _message.emit(e.message ?: "周期账单无效")
                return@launch
            }
            val autoCount = if (bill.enabled && bill.autoRecord) {
                controller.processDueAutoBills()
            } else {
                0
            }
            val msg = when {
                autoCount > 0 -> "已保存，并自动入账 $autoCount 笔到期账单"
                isNew -> "已添加周期账单「${bill.title}」"
                else -> "已更新「${bill.title}」"
            }
            _message.emit(msg)
        }
    }

    fun confirmBill(bill: RecurringBill) {
        viewModelScope.launch {
            val ok = controller.confirmBillOnce(bill.id, expectedDue = bill.nextDueEpochDay)
            if (ok) {
                _message.emit("已入账「${bill.title}」，并推进至下个周期")
            } else {
                _message.emit("未入账，请检查到期日、账本、分类及账户")
            }
        }
    }

    fun skipCycle(bill: RecurringBill) {
        viewModelScope.launch {
            val ok = controller.skipCurrentCycle(bill.id, bill.nextDueEpochDay)
            if (ok) {
                _message.emit("已跳过「${bill.title}」本期")
            }
        }
    }

    fun toggleEnabled(bill: RecurringBill, enabled: Boolean) {
        viewModelScope.launch {
            val today = LocalDate.now(DateRange.zoneId)
            val skippedPausedCycles = enabled && !bill.enabled && bill.nextDueEpochDay < today.toEpochDay()
            controller.toggleEnabled(bill.id, enabled, today)
            if (enabled && bill.autoRecord) {
                val autoCount = controller.processDueAutoBills(today)
                when {
                    autoCount > 0 -> _message.emit("已重新启用并自动入账 $autoCount 笔")
                    skippedPausedCycles -> _message.emit("已恢复「${bill.title}」（已跳过暂停期间）")
                }
            } else if (skippedPausedCycles) {
                _message.emit("已恢复「${bill.title}」（已跳过暂停期间）")
            }
        }
    }

    fun deleteBill(bill: RecurringBill) {
        viewModelScope.launch {
            controller.deleteBill(bill.id)
            _message.emit("已删除「${bill.title}」")
        }
    }

    /**
     * 为快捷模板智能匹配现有分类（如 AI / VPS / 居住 / 薪资）。
     */
    fun findSuggestedCategoryId(type: Int, keywords: List<String>): Long {
        val active = _uiState.value.categories.filter { it.type == type }
        for (keyword in keywords) {
            val matchSub = active.firstOrNull {
                it.parentId != null && it.name.contains(keyword, ignoreCase = true)
            }
            if (matchSub != null) return matchSub.id
            val matchPrimary = active.firstOrNull {
                it.parentId == null && it.name.contains(keyword, ignoreCase = true)
            }
            if (matchPrimary != null) {
                val firstChild = active.firstOrNull { it.parentId == matchPrimary.id }
                return firstChild?.id ?: matchPrimary.id
            }
        }
        return active.firstOrNull { it.parentId != null }?.id
            ?: active.firstOrNull()?.id
            ?: 0L
    }
}
