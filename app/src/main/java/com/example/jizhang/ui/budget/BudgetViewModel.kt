package com.example.jizhang.ui.budget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.repo.BudgetRepo
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.StatsRepo
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.LedgerSelection
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.YearMonth
import kotlin.math.roundToLong

internal fun isOverBudget(usedCents: Long, budgetCents: Long): Boolean = usedCents > budgetCents

data class BudgetCategoryItem(
    val budgetId: Long,
    val ledgerId: Long,
    val categoryId: Long,
    val name: String,
    val icon: String,
    val colorArgb: Int,
    val budgetCents: Long,
    val usedCents: Long
)

data class BudgetUiState(
    val selectedYearMonth: YearMonth = YearMonth.now(DateRange.zoneId),
    val totalBudgetId: Long? = null,
    val totalBudgetCents: Long = 0L,
    val totalUsedCents: Long = 0L,
    val projectedCents: Long? = null,
    val totalBudgetLedgerId: Long? = null,
    val hasGlobalTotalBudget: Boolean = false,
    val categoryBudgets: List<BudgetCategoryItem> = emptyList(),
    val availableCategories: List<CategoryEntity> = emptyList(),
    val currentLedgerId: Long? = null,
    val ledgers: List<com.example.jizhang.data.db.entity.LedgerEntity> = emptyList()
)

class BudgetViewModel(
    private val budgetRepo: BudgetRepo = ServiceLocator.budgetRepo,
    private val statsRepo: StatsRepo = ServiceLocator.statsRepo,
    private val categoryRepo: CategoryRepo = ServiceLocator.categoryRepo,
    private val userPreferences: UserPreferences = ServiceLocator.userPreferences,
    private val ledgerRepo: LedgerRepo = ServiceLocator.ledgerRepo
) : ViewModel() {

    private val _selectedYm = MutableStateFlow(YearMonth.now(DateRange.zoneId))
    private val asOf = MutableStateFlow(System.currentTimeMillis())

    fun refreshProjection(now: Long = System.currentTimeMillis()) { asOf.value = now }
    private val _selectedLedgerId = MutableStateFlow<Long?>(null)
    private var userManuallySelectedLedger = false
    private val _uiState = MutableStateFlow(BudgetUiState())
    val uiState: StateFlow<BudgetUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val savedLedgerId = userPreferences.currentLedgerId.first()
            if (!userManuallySelectedLedger) {
                _selectedLedgerId.value = savedLedgerId
            }
            observeBudgets()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeBudgets() {
        viewModelScope.launch {
            combine(_selectedYm, _selectedLedgerId, ledgerRepo.activeLedgers) { ym, ledgerId, ledgers ->
                val effectiveLedgerId = LedgerSelection.forOverview(ledgerId, ledgers)
                Triple(ym, effectiveLedgerId, ledgers)
            }
                .distinctUntilChanged()
                .flatMapLatest { (ym, selectedLedgerId, ledgers) ->
                    val ymInt = ym.year * 100 + ym.monthValue
                    val (from, to) = DateRange.getMonthRange(ym)

                    val expensesFlow = if (selectedLedgerId == null) {
                        statsRepo.sumByPrimaryCategory(RecordType.EXPENSE, from, to, null).map { it to it }
                    } else {
                        combine(
                            statsRepo.sumByPrimaryCategory(RecordType.EXPENSE, from, to, selectedLedgerId),
                            statsRepo.sumByPrimaryCategory(RecordType.EXPENSE, from, to, null)
                        ) { ledgerCat, allCat -> ledgerCat to allCat }
                    }
                    val summariesFlow = asOf.flatMapLatest { now ->
                        budgetRepo.spendingByLedger(from, to, now).map { DateRange.toLocalDate(now) to it }
                    }

                    combine(
                        budgetRepo.getBudgetsForMonth(ymInt, selectedLedgerId ?: 0L),
                        expensesFlow,
                        summariesFlow,
                        categoryRepo.getCategoriesByType(RecordType.EXPENSE)
                    ) { budgets, expenses, summaries, categories ->
                        val (ledgerCatExpenses, allCatExpenses) = expenses
                        val (today, spendingByLedger) = summaries
                        val ledgerExpenseMap = ledgerCatExpenses.associateBy { it.categoryId }
                        val allExpenseMap = allCatExpenses.associateBy { it.categoryId }

                        val effectiveBudgets = budgets.groupBy { it.categoryId }.values.map { candidates ->
                            val chosen = candidates.firstOrNull { it.ledgerId == (selectedLedgerId ?: 0L) }
                                ?: candidates.firstOrNull { it.ledgerId == 0L }
                                ?: candidates.first()
                            Triple(chosen, chosen.amountCents, chosen.ledgerId == 0L)
                        }

                        val totalBudgetRow = effectiveBudgets.firstOrNull { it.first.categoryId == 0L }
                        val hasGlobalTotalBudget = budgets.any { it.categoryId == 0L && it.ledgerId == 0L }
                        val totalBudget = totalBudgetRow?.second ?: 0L
                        val scope = selectedLedgerId.takeUnless { totalBudgetRow?.third == true }
                        val spending = spendingByLedger.filter { scope == null || it.ledgerId == scope }
                        val totalUsed = spending.sumOf { it.totalCents }
                        val projected = if (YearMonth.from(today) == ym) {
                            val occurred = spending.sumOf { it.occurredCents }
                            val future = totalUsed - occurred
                            (occurred.toDouble() * ym.lengthOfMonth() / today.dayOfMonth).roundToLong() + future
                        } else null
                        val catBudgetItems = effectiveBudgets.filter { it.first.categoryId != 0L }.map { (b, amount, useAllLedgers) ->
                            val usedMap = if (useAllLedgers) allExpenseMap else ledgerExpenseMap
                            val used = usedMap[b.categoryId]?.totalCents ?: 0L
                            BudgetCategoryItem(
                                budgetId = b.id,
                                ledgerId = b.ledgerId,
                                categoryId = b.categoryId,
                                name = b.categoryName ?: "未知分类",
                                icon = b.categoryIcon ?: "📦",
                                colorArgb = b.categoryColor ?: 0xFF9E9E9E.toInt(),
                                budgetCents = amount,
                                usedCents = used
                            )
                        }

                        BudgetUiState(
                            selectedYearMonth = ym,
                            totalBudgetId = totalBudgetRow?.first?.id,
                            totalBudgetCents = totalBudget,
                            totalUsedCents = totalUsed,
                            projectedCents = projected,
                            totalBudgetLedgerId = totalBudgetRow?.first?.ledgerId,
                            hasGlobalTotalBudget = hasGlobalTotalBudget,
                            categoryBudgets = catBudgetItems,
                            availableCategories = categories,
                            currentLedgerId = selectedLedgerId,
                            ledgers = ledgers
                        )
                    }
                }.collect { state ->
                    _uiState.value = state
                }
        }
    }

    fun selectLedger(ledgerId: Long?) {
        userManuallySelectedLedger = true
        _selectedLedgerId.value = ledgerId
    }

    fun selectYearMonth(ym: YearMonth) {
        _selectedYm.value = ym
    }

    fun setBudget(categoryId: Long, amountCents: Long, ledgerId: Long = _uiState.value.currentLedgerId ?: 0L) {
        viewModelScope.launch {
            val ymInt = _selectedYm.value.year * 100 + _selectedYm.value.monthValue
            budgetRepo.setBudget(
                ledgerId = ledgerId,
                categoryId = categoryId,
                yearMonth = ymInt,
                amountCents = amountCents
            )
            ServiceLocator.notifyCloudDataChangedIfInitialized()
        }
    }

    fun deleteBudget(id: Long) {
        viewModelScope.launch {
            budgetRepo.deleteBudget(id)
            ServiceLocator.notifyCloudDataChangedIfInitialized()
        }
    }
}
