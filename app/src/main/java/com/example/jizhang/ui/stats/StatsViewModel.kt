package com.example.jizhang.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.dao.CategorySumRow
import com.example.jizhang.data.db.dao.MonthSumRow
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.StatsRepo
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.util.DateRange
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import java.time.YearMonth
import kotlinx.coroutines.flow.map

data class ComparisonData(
    val currentMonthExpense: Long,
    val lastMonthExpense: Long,
    val lastYearMonthExpense: Long,
    val momGrowthPercent: Double?, // 环比增长百分比
    val yoyGrowthPercent: Double?  // 同比增长百分比
)

data class StatsUiState(
    val currentLedgerId: Long? = null,
    val selectedYearMonth: YearMonth = YearMonth.now(DateRange.zoneId),
    val selectedType: Int = RecordType.EXPENSE, // 0=支出 1=收入
    val ledgers: List<LedgerEntity> = emptyList(),
    val categoryRanks: List<CategorySumRow> = emptyList(),
    val totalAmountCents: Long = 0L,
    val trendMonths: List<MonthSumRow> = emptyList(),
    val comparison: ComparisonData = ComparisonData(0, 0, 0, null, null),
    val topExpenses: List<RecordWithCategoryAndTags> = emptyList()
)

class StatsViewModel(
    private val statsRepo: StatsRepo = ServiceLocator.statsRepo,
    private val ledgerRepo: LedgerRepo = ServiceLocator.ledgerRepo,
    private val userPreferences: UserPreferences = ServiceLocator.userPreferences
) : ViewModel() {

    private val _selectedYm = MutableStateFlow(YearMonth.now(DateRange.zoneId))
    private val _selectedType = MutableStateFlow(RecordType.EXPENSE)
    private val _selectedLedgerId = MutableStateFlow<Long?>(null)

    private val _uiState = MutableStateFlow(StatsUiState())
    val uiState: StateFlow<StatsUiState> = _uiState.asStateFlow()

    init {
        observeInitialSettings()
        observeStats()
    }

    private fun observeInitialSettings() {
        viewModelScope.launch {
            userPreferences.currentLedgerId.collect { id ->
                _selectedLedgerId.value = id
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeStats() {
        viewModelScope.launch {
            combine(
                _selectedLedgerId,
                _selectedYm,
                _selectedType,
                ledgerRepo.activeLedgers
            ) { ledgerId, ym, type, ledgers ->
                Triple(ledgerId, Pair(ym, type), ledgers)
            }.flatMapLatest { (ledgerId, pair, ledgers) ->
                val (ym, type) = pair
                val (from, to) = DateRange.getMonthRange(ym)
                val (lastMonthFrom, lastMonthTo) = DateRange.getMonthRange(ym.minusMonths(1))
                val (lastYearFrom, lastYearTo) = DateRange.getMonthRange(ym.minusYears(1))

                // 近 12 个月时间段
                val trendStart = ym.minusMonths(11).atDay(1).atStartOfDay(DateRange.zoneId).toInstant().toEpochMilli()

                // kotlinx.coroutines 的 combine 带类型重载最多支持 5 个 Flow，
                // 故先把三个「月度汇总」合成一个 Flow，再参与外层的 5 元 combine。
                val summariesFlow = combine(
                    statsRepo.getSummaryByRange(from, to, ledgerId),
                    statsRepo.getSummaryByRange(lastMonthFrom, lastMonthTo, ledgerId),
                    statsRepo.getSummaryByRange(lastYearFrom, lastYearTo, ledgerId)
                ) { curSummary, lastSummary, lastYearSummary ->
                    Triple(
                        curSummary?.expenseCents ?: 0L,
                        lastSummary?.expenseCents ?: 0L,
                        lastYearSummary?.expenseCents ?: 0L
                    )
                }

                combine(
                    statsRepo.sumByPrimaryCategory(type, from, to, ledgerId),
                    statsRepo.sumByMonth(trendStart, to, ledgerId).map { rows ->
                        val byMonth = rows.associateBy { it.ym }
                        (0 until 12).reversed().map { offset ->
                            val month = ym.minusMonths(offset.toLong())
                            val key = "${month.year}${month.monthValue.toString().padStart(2, '0')}"
                            byMonth[key] ?: MonthSumRow(key, 0L, 0L)
                        }
                    },
                    summariesFlow,
                    statsRepo.getTopExpenses(from, to, ledgerId, limit = 10)
                ) { catRanks, trend, summaries, tops ->
                    val total = catRanks.sumOf { it.totalCents }
                    val (curExp, lastExp, lastYearExp) = summaries

                    val momPercent = if (lastExp > 0) ((curExp - lastExp).toDouble() / lastExp) * 100 else null
                    val yoyPercent = if (lastYearExp > 0) ((curExp - lastYearExp).toDouble() / lastYearExp) * 100 else null

                    StatsUiState(
                        currentLedgerId = ledgerId,
                        selectedYearMonth = ym,
                        selectedType = type,
                        ledgers = ledgers,
                        categoryRanks = catRanks,
                        totalAmountCents = total,
                        trendMonths = trend,
                        comparison = ComparisonData(
                            currentMonthExpense = curExp,
                            lastMonthExpense = lastExp,
                            lastYearMonthExpense = lastYearExp,
                            momGrowthPercent = momPercent,
                            yoyGrowthPercent = yoyPercent
                        ),
                        topExpenses = tops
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

    fun selectType(type: Int) {
        _selectedType.value = type
    }
}
