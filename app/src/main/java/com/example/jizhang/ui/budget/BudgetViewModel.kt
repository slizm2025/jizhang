package com.example.jizhang.ui.budget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.repo.BudgetRepo
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.StatsRepo
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.LedgerSelection
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import java.time.YearMonth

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
    val totalBudgetCents: Long = 0L,
    val totalUsedCents: Long = 0L,
    val categoryBudgets: List<BudgetCategoryItem> = emptyList(),
    val availableCategories: List<CategoryEntity> = emptyList(),
    val currentLedgerId: Long? = null,
    val ledgers: List<com.example.jizhang.data.db.entity.LedgerEntity> = emptyList()
)

class BudgetViewModel(
    private val budgetRepo: BudgetRepo = ServiceLocator.budgetRepo,
    private val statsRepo: StatsRepo = ServiceLocator.statsRepo,
    private val categoryRepo: CategoryRepo = ServiceLocator.categoryRepo,
    private val userPreferences: UserPreferences = ServiceLocator.userPreferences
) : ViewModel() {

    private val _selectedYm = MutableStateFlow(YearMonth.now(DateRange.zoneId))
    private val _selectedLedgerId = MutableStateFlow<Long?>(null)
    private val _uiState = MutableStateFlow(BudgetUiState())
    val uiState: StateFlow<BudgetUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            _selectedLedgerId.value = userPreferences.currentLedgerId.first()
        }
        observeBudgets()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeBudgets() {
        viewModelScope.launch {
            combine(_selectedYm, _selectedLedgerId, ServiceLocator.ledgerRepo.activeLedgers) { ym, ledgerId, ledgers ->
                val effectiveLedgerId = LedgerSelection.forOverview(ledgerId, ledgers)
                Triple(ym, effectiveLedgerId, ledgers)
            }
                .flatMapLatest { (ym, selectedLedgerId, ledgers) ->
                val ymInt = ym.year * 100 + ym.monthValue
                val (from, to) = DateRange.getMonthRange(ym)

                val expensesFlow = combine(
                    statsRepo.sumByPrimaryCategory(RecordType.EXPENSE, from, to, selectedLedgerId),
                    statsRepo.sumByPrimaryCategory(RecordType.EXPENSE, from, to, null)
                ) { ledgerCat, allCat -> ledgerCat to allCat }
                val summariesFlow = combine(
                    statsRepo.getSummaryByRange(from, to, selectedLedgerId),
                    statsRepo.getSummaryByRange(from, to, null)
                ) { ledgerSum, allSum -> ledgerSum to allSum }

                combine(
                    budgetRepo.getBudgetsForMonth(ymInt, selectedLedgerId ?: 0L),
                    expensesFlow,
                    summariesFlow,
                    categoryRepo.getCategoriesByType(RecordType.EXPENSE)
                ) { budgets, expenses, summaries, categories ->
                    val (ledgerCatExpenses, allCatExpenses) = expenses
                    val (ledgerSummary, allSummary) = summaries
                    val ledgerExpenseMap = ledgerCatExpenses.associateBy { it.categoryId }
                    val allExpenseMap = allCatExpenses.associateBy { it.categoryId }

                    // 每个分类只取一条生效预算：账本预算优先，否则用全局（ledgerId = 0）预算。
                    //
                    // 这里刻意不做「把多个账本的预算加总成一行」的聚合：一行数字对应多条底层记录时，
                    // 编辑会写到其中一条而界面显示另一条的合计，表现为「改了没反应」；删除也只删掉一条。
                    // 「全部账本」视图因此只查 ledgerId = 0 的全局预算，各账本的单独预算在对应账本里看。
                    val effectiveBudgets = budgets.groupBy { it.categoryId }.values.map { candidates ->
                        val chosen = candidates.firstOrNull { it.ledgerId == (selectedLedgerId ?: 0L) }
                            ?: candidates.firstOrNull { it.ledgerId == 0L }
                            ?: candidates.first()
                        Triple(chosen, chosen.amountCents, chosen.ledgerId == 0L)
                    }

                    val totalBudgetRow = effectiveBudgets.firstOrNull { it.first.categoryId == 0L }
                    val totalBudget = totalBudgetRow?.second ?: 0L
                    val totalUsed = if (totalBudgetRow?.third == true) {
                        allSummary?.expenseCents ?: 0L
                    } else {
                        ledgerSummary?.expenseCents ?: 0L
                    }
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
                        totalBudgetCents = totalBudget,
                        totalUsedCents = totalUsed,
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
        }
    }

    fun deleteBudget(id: Long) {
        viewModelScope.launch {
            budgetRepo.deleteBudget(id)
        }
    }
}
