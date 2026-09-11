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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

enum class TimeGranularity(val label: String) {
    DAY("日"),
    WEEK("周"),
    MONTH("月")
}

data class DayTrendItem(
    val date: LocalDate,
    val dayLabel: String,
    val expenseCents: Long,
    val incomeCents: Long
)

data class ComparisonData(
    val currentPeriodExpense: Long,
    val previousPeriodExpense: Long,
    val previousPeriodLabel: String,
    val growthPercent: Double? // 相比前一周期增长百分比
)

data class StatsUiState(
    val currentLedgerId: Long? = null,
    val granularity: TimeGranularity = TimeGranularity.MONTH,
    val selectedDate: LocalDate = LocalDate.now(DateRange.zoneId),
    val selectedYearMonth: YearMonth = YearMonth.now(DateRange.zoneId),
    val dateRangeFrom: Long = 0L,
    val dateRangeTo: Long = 0L,
    val displayDateText: String = "",
    val selectedType: Int = RecordType.EXPENSE, // 0=支出 1=收入
    val ledgers: List<LedgerEntity> = emptyList(),
    val categoryRanks: List<CategorySumRow> = emptyList(),
    val totalAmountCents: Long = 0L,
    val trendMonths: List<MonthSumRow> = emptyList(),
    val trendWeekDays: List<DayTrendItem> = emptyList(),
    val comparison: ComparisonData = ComparisonData(0, 0, "上期", null),
    val topExpenses: List<RecordWithCategoryAndTags> = emptyList()
)

class StatsViewModel(
    private val statsRepo: StatsRepo = ServiceLocator.statsRepo,
    private val ledgerRepo: LedgerRepo = ServiceLocator.ledgerRepo,
    private val userPreferences: UserPreferences = ServiceLocator.userPreferences
) : ViewModel() {

    private val _granularity = MutableStateFlow(TimeGranularity.MONTH)
    private val _selectedDate = MutableStateFlow(LocalDate.now(DateRange.zoneId))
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
            val timeFlow = combine(_granularity, _selectedDate, _selectedYm) { gran, date, ym ->
                Triple(gran, date, ym)
            }

            combine(
                _selectedLedgerId,
                timeFlow,
                _selectedType,
                ledgerRepo.activeLedgers
            ) { ledgerId, (gran, date, ym), type, ledgers ->
                Params(ledgerId, gran, date, ym, type, ledgers)
            }.flatMapLatest { p ->
                val (from, to, prevFrom, prevTo, prevLabel, displayText) = calculateRanges(p.gran, p.date, p.ym)

                // 聚合当前期与对比期
                val summariesFlow = combine(
                    statsRepo.getSummaryByRange(from, to, p.ledgerId),
                    statsRepo.getSummaryByRange(prevFrom, prevTo, p.ledgerId)
                ) { curSummary, prevSummary ->
                    Pair(curSummary?.expenseCents ?: 0L, prevSummary?.expenseCents ?: 0L)
                }

                // 针对不同颗粒度分别构建走势图数据源
                val trendMonthsFlow = if (p.gran == TimeGranularity.MONTH) {
                    val trendStart = p.ym.minusMonths(11).atDay(1).atStartOfDay(DateRange.zoneId).toInstant().toEpochMilli()
                    statsRepo.sumByMonth(trendStart, to, p.ledgerId).map { rows ->
                        val byMonth = rows.associateBy { it.ym }
                        (0 until 12).reversed().map { offset ->
                            val month = p.ym.minusMonths(offset.toLong())
                            val key = "${month.year}${month.monthValue.toString().padStart(2, '0')}"
                            byMonth[key] ?: MonthSumRow(key, 0L, 0L)
                        }
                    }
                } else {
                    MutableStateFlow(emptyList())
                }

                val trendWeekDaysFlow = if (p.gran == TimeGranularity.WEEK) {
                    val weekDays = DateRange.getWeekDays(p.date)
                    val dayFlows = weekDays.map { d ->
                        val (dStart, dEnd) = DateRange.getDayRange(d)
                        statsRepo.getSummaryByRange(dStart, dEnd, p.ledgerId).map { summary ->
                            val label = when (d.dayOfWeek.value) {
                                1 -> "一"
                                2 -> "二"
                                3 -> "三"
                                4 -> "四"
                                5 -> "五"
                                6 -> "六"
                                7 -> "日"
                                else -> ""
                            }
                            DayTrendItem(
                                date = d,
                                dayLabel = label,
                                expenseCents = summary?.expenseCents ?: 0L,
                                incomeCents = summary?.incomeCents ?: 0L
                            )
                        }
                    }
                    combine(dayFlows) { items -> items.toList() }
                } else {
                    MutableStateFlow(emptyList())
                }

                combine(
                    statsRepo.sumByPrimaryCategory(p.type, from, to, p.ledgerId),
                    trendMonthsFlow,
                    trendWeekDaysFlow,
                    summariesFlow,
                    statsRepo.getTopExpenses(from, to, p.ledgerId, limit = 10)
                ) { catRanks, trendMonths, trendWeekDays, summaries, tops ->
                    val total = catRanks.sumOf { it.totalCents }
                    val (curExp, prevExp) = summaries
                    val momPercent = if (prevExp > 0) ((curExp - prevExp).toDouble() / prevExp) * 100 else null

                    StatsUiState(
                        currentLedgerId = p.ledgerId,
                        granularity = p.gran,
                        selectedDate = p.date,
                        selectedYearMonth = p.ym,
                        dateRangeFrom = from,
                        dateRangeTo = to,
                        displayDateText = displayText,
                        selectedType = p.type,
                        ledgers = p.ledgers,
                        categoryRanks = catRanks,
                        totalAmountCents = total,
                        trendMonths = trendMonths,
                        trendWeekDays = trendWeekDays,
                        comparison = ComparisonData(
                            currentPeriodExpense = curExp,
                            previousPeriodExpense = prevExp,
                            previousPeriodLabel = prevLabel,
                            growthPercent = momPercent
                        ),
                        topExpenses = tops
                    )
                }
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    private data class Params(
        val ledgerId: Long?,
        val gran: TimeGranularity,
        val date: LocalDate,
        val ym: YearMonth,
        val type: Int,
        val ledgers: List<LedgerEntity>
    )

    private data class RangeResult(
        val from: Long,
        val to: Long,
        val prevFrom: Long,
        val prevTo: Long,
        val prevLabel: String,
        val displayText: String
    )

    private fun calculateRanges(
        gran: TimeGranularity,
        date: LocalDate,
        ym: YearMonth
    ): RangeResult {
        return when (gran) {
            TimeGranularity.DAY -> {
                val (from, to) = DateRange.getDayRange(date)
                val (prevFrom, prevTo) = DateRange.getDayRange(date.minusDays(1))
                RangeResult(
                    from = from,
                    to = to,
                    prevFrom = prevFrom,
                    prevTo = prevTo,
                    prevLabel = "较昨日",
                    displayText = DateRange.formatDayDisplay(date)
                )
            }
            TimeGranularity.WEEK -> {
                val (from, to) = DateRange.getWeekRange(date)
                val (prevFrom, prevTo) = DateRange.getWeekRange(date.minusWeeks(1))
                RangeResult(
                    from = from,
                    to = to,
                    prevFrom = prevFrom,
                    prevTo = prevTo,
                    prevLabel = "较上周",
                    displayText = DateRange.formatWeekDisplay(date)
                )
            }
            TimeGranularity.MONTH -> {
                val (from, to) = DateRange.getMonthRange(ym)
                val (prevFrom, prevTo) = DateRange.getMonthRange(ym.minusMonths(1))
                RangeResult(
                    from = from,
                    to = to,
                    prevFrom = prevFrom,
                    prevTo = prevTo,
                    prevLabel = "较上月",
                    displayText = DateRange.formatYearMonthDisplay(ym)
                )
            }
        }
    }

    fun selectGranularity(gran: TimeGranularity) {
        _granularity.value = gran
    }

    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
        _selectedYm.value = YearMonth.of(date.year, date.monthValue)
    }

    fun navigatePrevious() {
        when (_granularity.value) {
            TimeGranularity.DAY -> {
                val newDate = _selectedDate.value.minusDays(1)
                selectDate(newDate)
            }
            TimeGranularity.WEEK -> {
                val newDate = _selectedDate.value.minusWeeks(1)
                selectDate(newDate)
            }
            TimeGranularity.MONTH -> {
                val newYm = _selectedYm.value.minusMonths(1)
                _selectedYm.value = newYm
                _selectedDate.value = newYm.atDay(1)
            }
        }
    }

    fun navigateNext() {
        when (_granularity.value) {
            TimeGranularity.DAY -> {
                val newDate = _selectedDate.value.plusDays(1)
                selectDate(newDate)
            }
            TimeGranularity.WEEK -> {
                val newDate = _selectedDate.value.plusWeeks(1)
                selectDate(newDate)
            }
            TimeGranularity.MONTH -> {
                val newYm = _selectedYm.value.plusMonths(1)
                _selectedYm.value = newYm
                _selectedDate.value = newYm.atDay(1)
            }
        }
    }

    fun selectLedger(ledgerId: Long?) {
        _selectedLedgerId.value = ledgerId
    }

    fun selectYearMonth(ym: YearMonth) {
        _selectedYm.value = ym
        _selectedDate.value = ym.atDay(1)
    }

    fun selectType(type: Int) {
        _selectedType.value = type
    }
}
