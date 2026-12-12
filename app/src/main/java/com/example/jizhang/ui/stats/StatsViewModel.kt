package com.example.jizhang.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.dao.AccountSumRow
import com.example.jizhang.data.db.dao.CategorySumRow
import com.example.jizhang.data.db.dao.MonthSumRow
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.entity.AccountEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.repo.AccountRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.StatsRepo
import com.example.jizhang.data.stats.BehaviorInsights
import com.example.jizhang.data.stats.BehaviorInsightsCalculator
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.LedgerSelection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields

enum class TimeGranularity(val label: String) {
    DAY("日"),
    WEEK("周"),
    MONTH("月"),
    YEAR("年")
}

data class DayTrendItem(
    val date: LocalDate,
    val dayLabel: String,
    val expenseCents: Long,
    val incomeCents: Long
)

data class YearMonthSummaryItem(
    val yearMonth: YearMonth,
    val monthNumber: Int,
    val incomeCents: Long,
    val expenseCents: Long
) {
    val balanceCents: Long get() = incomeCents - expenseCents
    val hasRecords: Boolean get() = incomeCents > 0L || expenseCents > 0L
}

data class ComparisonData(
    val currentPeriodExpense: Long,
    val previousPeriodExpense: Long,
    val previousPeriodLabel: String,
    val growthPercent: Double? // 相比前一周期增长百分比
)

data class StatsUiState(
    val currentLedgerId: Long? = null,
    val currentAccountId: Long? = null,
    val accountModeEnabled: Boolean = false,
    val accounts: List<AccountEntity> = emptyList(),
    val accountRanks: List<AccountSumRow> = emptyList(),
    val granularity: TimeGranularity = TimeGranularity.MONTH,
    val selectedDate: LocalDate = LocalDate.now(DateRange.zoneId),
    val selectedYearMonth: YearMonth = YearMonth.now(DateRange.zoneId),
    val selectedYear: Int = LocalDate.now(DateRange.zoneId).year,
    val dateRangeFrom: Long = 0L,
    val dateRangeTo: Long = 0L,
    val displayDateText: String = "",
    val selectedType: Int = RecordType.EXPENSE, // 0=支出 1=收入
    val ledgers: List<LedgerEntity> = emptyList(),
    val categoryRanks: List<CategorySumRow> = emptyList(),
    val totalAmountCents: Long = 0L,
    val periodExpenseCents: Long = 0L,
    val periodIncomeCents: Long = 0L,
    val trendMonths: List<MonthSumRow> = emptyList(),
    val yearMonthlyBreakdown: List<YearMonthSummaryItem> = emptyList(),
    val trendWeekDays: List<DayTrendItem> = emptyList(),
    val trendMonthDays: List<DayTrendItem> = emptyList(),
    val comparison: ComparisonData = ComparisonData(0, 0, "上期", null),
    val topExpenses: List<RecordWithCategoryAndTags> = emptyList(),
    val behaviorInsights: BehaviorInsights? = null
)

class StatsViewModel(
    private val statsRepo: StatsRepo = ServiceLocator.statsRepo,
    private val ledgerRepo: LedgerRepo = ServiceLocator.ledgerRepo,
    private val userPreferences: UserPreferences = ServiceLocator.userPreferences,
    private val accountRepo: AccountRepo = ServiceLocator.accountRepo
) : ViewModel() {

    private val _granularity = MutableStateFlow(TimeGranularity.MONTH)
    val selectedGranularity = _granularity.asStateFlow()
    private val dates = MutableStateFlow(DateSelection(LocalDate.now(DateRange.zoneId)))
    private val _selectedType = MutableStateFlow(RecordType.EXPENSE)
    val selectedType = _selectedType.asStateFlow()
    private val _selectedLedgerId = MutableStateFlow<Long?>(null)
    private val _selectedAccountId = MutableStateFlow<Long?>(null)
    private val _latteThresholdCents = MutableStateFlow(3000L)

    private val _uiState = MutableStateFlow(StatsUiState())
    val uiState: StateFlow<StatsUiState> = _uiState.asStateFlow()

    init {
        observeInitialSettings()
        observeStats()
    }

    private fun observeInitialSettings() {
        viewModelScope.launch {
            userPreferences.currentLedgerId
                .distinctUntilChanged()
                .collect { id ->
                    _selectedLedgerId.value = id
                }
        }
    }

    private data class DateSelection(val today: LocalDate, val selected: LocalDate = today)

    private data class PeriodSummaries(
        val curExpense: Long,
        val curIncome: Long,
        val prevExpense: Long,
        val lastYearExpense: Long
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeStats() {
        viewModelScope.launch {
            val timeFlow = combine(_granularity, dates, ::Pair)

            val accountScopeFlow = combine(
                userPreferences.accountModeEnabled,
                accountRepo.allAccounts,
                _selectedAccountId
            ) { enabled, accounts, accountId ->
                val effectiveAccountId = if (enabled && accountId != null && accounts.any { it.id == accountId }) {
                    accountId
                } else {
                    null
                }
                Triple(enabled, accounts.filter { !it.archived || it.id == effectiveAccountId }, effectiveAccountId)
            }

            combine(
                _selectedLedgerId,
                timeFlow,
                _selectedType,
                ledgerRepo.activeLedgers,
                accountScopeFlow
            ) { ledgerId, (gran, selection), type, ledgers, (accountModeEnabled, accounts, effectiveAccountId) ->
                val effectiveLedgerId = LedgerSelection.forOverview(ledgerId, ledgers)
                Params(
                    ledgerId = effectiveLedgerId,
                    accountId = effectiveAccountId,
                    accountModeEnabled = accountModeEnabled,
                    accounts = accounts,
                    gran = gran,
                    date = selection.selected,
                    today = selection.today,
                    type = type,
                    ledgers = ledgers
                )
            }.flatMapLatest { p ->
                val (from, to, prevFrom, prevTo, prevLabel, displayText) = calculateRanges(p.gran, p.date, p.today)
                val (yoyFrom, yoyTo, yoyLabel) = calculateYoYRange(p.gran, p.date, p.ym, p.year)

                val summariesFlow = combine(
                    statsRepo.getSummaryByRange(from, to, p.ledgerId, p.accountId),
                    statsRepo.getSummaryByRange(prevFrom, prevTo, p.ledgerId, p.accountId),
                    statsRepo.getSummaryByRange(yoyFrom, yoyTo, p.ledgerId, p.accountId)
                ) { curSummary, prevSummary, yoySummary ->
                    PeriodSummaries(
                        curExpense = curSummary?.expenseCents ?: 0L,
                        curIncome = curSummary?.incomeCents ?: 0L,
                        prevExpense = prevSummary?.expenseCents ?: 0L,
                        lastYearExpense = yoySummary?.expenseCents ?: 0L
                    )
                }

                // 月度：近12个月走势；年度：该年 1~12 月完整明细
                val trendAndYearFlow = when (p.gran) {
                    TimeGranularity.MONTH -> {
                        val trendStart = p.ym.minusMonths(11).atDay(1).atStartOfDay(DateRange.zoneId).toInstant().toEpochMilli()
                        statsRepo.sumByMonth(trendStart, to, p.ledgerId, p.accountId).map { rows ->
                            val byMonth = rows.associateBy { it.ym }
                            val months = (0 until 12).reversed().map { offset ->
                                val month = p.ym.minusMonths(offset.toLong())
                                val key = "${month.year}${month.monthValue.toString().padStart(2, '0')}"
                                byMonth[key] ?: MonthSumRow(key, 0L, 0L)
                            }
                            Pair(months, emptyList<YearMonthSummaryItem>())
                        }
                    }
                    TimeGranularity.YEAR -> {
                        statsRepo.sumByMonth(from, to, p.ledgerId, p.accountId).map { rows ->
                            val byMonth = rows.associateBy { it.ym }
                            val monthRows = (1..12).map { m ->
                                val key = "${p.year}${m.toString().padStart(2, '0')}"
                                byMonth[key] ?: MonthSumRow(key, 0L, 0L)
                            }
                            val breakdown = (1..12).map { m ->
                                val key = "${p.year}${m.toString().padStart(2, '0')}"
                                val row = byMonth[key]
                                YearMonthSummaryItem(
                                    yearMonth = YearMonth.of(p.year, m),
                                    monthNumber = m,
                                    incomeCents = row?.incomeCents ?: 0L,
                                    expenseCents = row?.expenseCents ?: 0L
                                )
                            }
                            Pair(monthRows, breakdown)
                        }
                    }
                    else -> MutableStateFlow(Pair(emptyList(), emptyList()))
                }

                val trendDaysFlow = if (p.gran == TimeGranularity.WEEK) {
                    val weekDays = DateRange.getWeekDays(p.date)
                    val dayFlows = weekDays.map { d ->
                        val (dStart, dEnd) = DateRange.getDayRange(d)
                        statsRepo.getSummaryByRange(dStart, dEnd, p.ledgerId, p.accountId).map { summary ->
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
                } else if (p.gran == TimeGranularity.MONTH) {
                    statsRepo.sumByDay(p.ym, p.ledgerId, p.accountId).map { rows ->
                        val byDay = rows.associateBy { it.ym.toInt() }
                        val last = if (p.ym == YearMonth.from(p.today)) {
                            maxOf(p.today.dayOfMonth, byDay.keys.maxOrNull() ?: 0)
                        } else p.ym.lengthOfMonth()
                        (1..last).map { day ->
                            val row = byDay[day]
                            DayTrendItem(p.ym.atDay(day), day.toString(), row?.expenseCents ?: 0L, row?.incomeCents ?: 0L)
                        }
                    }
                } else {
                    MutableStateFlow(emptyList())
                }

                val accountRanksFlow = if (p.accountModeEnabled && p.accountId == null) {
                    statsRepo.sumByAccount(p.type, from, to, p.ledgerId)
                } else {
                    MutableStateFlow(emptyList())
                }

                val coreStatsFlow = combine(
                    combine(
                        statsRepo.sumByPrimaryCategory(p.type, from, to, p.ledgerId, p.accountId),
                        accountRanksFlow,
                        ::Pair
                    ),
                    trendAndYearFlow,
                    trendDaysFlow,
                    summariesFlow,
                    statsRepo.getTopExpenses(from, to, p.ledgerId, limit = 10, accountId = p.accountId)
                ) { (catRanks, acctRanks), (trendMonths, yearBreakdown), days, summaries, tops ->
                    val total = catRanks.sumOf { it.totalCents }
                    val momPercent = if (summaries.prevExpense > 0) {
                        ((summaries.curExpense - summaries.prevExpense).toDouble() / summaries.prevExpense) * 100
                    } else null

                    StatsUiState(
                        currentLedgerId = p.ledgerId,
                        currentAccountId = p.accountId,
                        accountModeEnabled = p.accountModeEnabled,
                        accounts = p.accounts,
                        accountRanks = acctRanks,
                        granularity = p.gran,
                        selectedDate = p.date,
                        selectedYearMonth = p.ym,
                        selectedYear = p.year,
                        dateRangeFrom = from,
                        dateRangeTo = to,
                        displayDateText = displayText,
                        selectedType = p.type,
                        ledgers = p.ledgers,
                        categoryRanks = catRanks,
                        totalAmountCents = total,
                        periodExpenseCents = summaries.curExpense,
                        periodIncomeCents = summaries.curIncome,
                        trendMonths = trendMonths,
                        yearMonthlyBreakdown = yearBreakdown,
                        trendWeekDays = if (p.gran == TimeGranularity.WEEK) days else emptyList(),
                        trendMonthDays = if (p.gran == TimeGranularity.MONTH) days else emptyList(),
                        comparison = ComparisonData(
                            currentPeriodExpense = summaries.curExpense,
                            previousPeriodExpense = summaries.prevExpense,
                            previousPeriodLabel = prevLabel,
                            growthPercent = momPercent
                        ),
                        topExpenses = tops
                    ) to summaries.lastYearExpense
                }

                coreStatsFlow.distinctUntilChanged().transformLatest { (baseState, lastYearExpense) ->
                    emit(baseState)
                    if (p.type != RecordType.EXPENSE) return@transformLatest
                    val recent3Avg = if (p.gran == TimeGranularity.MONTH && baseState.trendMonths.size >= 2) {
                        // trendMonths 最后一项是当月，取前面最多 3 个有数据的月份求均值作为新账号兜底基线
                        val prevMonths = baseState.trendMonths.dropLast(1).takeLast(3).filter { it.expenseCents > 0L }
                        if (prevMonths.isNotEmpty()) prevMonths.sumOf { it.expenseCents } / prevMonths.size else 0L
                    } else {
                        0L
                    }
                    val insightsFlow = combine(
                        statsRepo.getRecordsByRange(from, to, p.ledgerId, p.accountId),
                        _latteThresholdCents
                    ) { periodRecords, latteThreshold ->
                        val insights = BehaviorInsightsCalculator.analyze(
                            records = periodRecords,
                            periodFromMillis = from,
                            periodToMillis = to,
                            latteThresholdCents = latteThreshold,
                            samePeriodLastYearExpenseCents = lastYearExpense,
                            yoyLabel = yoyLabel,
                            recent3MonthAvgExpenseCents = recent3Avg
                        )
                        baseState.copy(behaviorInsights = insights)
                    }
                    emitAll(insightsFlow.flowOn(Dispatchers.Default))
                }
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    private data class Params(
        val ledgerId: Long?,
        val accountId: Long?,
        val accountModeEnabled: Boolean,
        val accounts: List<AccountEntity>,
        val gran: TimeGranularity,
        val date: LocalDate,
        val today: LocalDate,
        val type: Int,
        val ledgers: List<LedgerEntity>
    ) {
        val ym = YearMonth.from(date)
        val year = date.year
    }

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
        today: LocalDate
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
                    displayText = DateRange.formatDayDisplay(date, today)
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
                val ym = YearMonth.from(date)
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
            TimeGranularity.YEAR -> {
                val year = date.year
                val (from, to) = DateRange.getYearRange(year)
                val (prevFrom, prevTo) = DateRange.getYearRange(year - 1)
                RangeResult(
                    from = from,
                    to = to,
                    prevFrom = prevFrom,
                    prevTo = prevTo,
                    prevLabel = "较上年",
                    displayText = DateRange.formatYearDisplay(year)
                )
            }
        }
    }

    fun selectGranularity(gran: TimeGranularity) {
        _granularity.value = gran
    }

    fun refreshDate(today: LocalDate = LocalDate.now(DateRange.zoneId)) {
        val (previous, selected) = dates.value
        if (today == previous) return
        val followingCurrentPeriod = when (_granularity.value) {
            TimeGranularity.DAY -> selected == previous
            TimeGranularity.WEEK -> DateRange.getWeekRange(selected) == DateRange.getWeekRange(previous)
            TimeGranularity.MONTH -> YearMonth.from(selected) == YearMonth.from(previous)
            TimeGranularity.YEAR -> selected.year == previous.year
        }
        dates.value = DateSelection(today, if (followingCurrentPeriod) today else selected)
    }

    fun selectDate(date: LocalDate) {
        dates.value = dates.value.copy(selected = date)
    }

    fun selectYear(year: Int) {
        selectDate(LocalDate.of(year, dates.value.selected.monthValue, 1))
    }

    fun jumpToMonth(ym: YearMonth) {
        selectYearMonth(ym)
        _granularity.value = TimeGranularity.MONTH
    }

    fun navigatePrevious() {
        val date = dates.value.selected
        when (_granularity.value) {
            TimeGranularity.DAY -> selectDate(date.minusDays(1))
            TimeGranularity.WEEK -> selectDate(date.minusWeeks(1))
            TimeGranularity.MONTH -> selectYearMonth(YearMonth.from(date).minusMonths(1))
            TimeGranularity.YEAR -> selectYear(date.year - 1)
        }
    }

    fun navigateNext() {
        val date = dates.value.selected
        when (_granularity.value) {
            TimeGranularity.DAY -> selectDate(date.plusDays(1))
            TimeGranularity.WEEK -> selectDate(date.plusWeeks(1))
            TimeGranularity.MONTH -> selectYearMonth(YearMonth.from(date).plusMonths(1))
            TimeGranularity.YEAR -> selectYear(date.year + 1)
        }
    }

    fun selectLedger(ledgerId: Long?) {
        _selectedLedgerId.value = ledgerId
    }

    fun selectYearMonth(ym: YearMonth) {
        selectDate(ym.atDay(1))
    }

    fun selectType(type: Int) {
        _selectedType.value = type
    }

    fun selectLatteThreshold(thresholdCents: Long) {
        _latteThresholdCents.value = thresholdCents
    }

    val includeZeroExpenseMonths: StateFlow<Boolean> = userPreferences.includeZeroExpenseMonths
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun setIncludeZeroExpenseMonths(include: Boolean) {
        viewModelScope.launch { userPreferences.setIncludeZeroExpenseMonths(include) }
    }

    fun selectAccount(accountId: Long?) {
        _selectedAccountId.value = accountId
    }

    private fun calculateYoYRange(
        gran: TimeGranularity,
        date: LocalDate,
        ym: YearMonth,
        year: Int
    ): Triple<Long, Long, String> = when (gran) {
        TimeGranularity.DAY -> {
            val (f, t) = DateRange.getDayRange(date.minusYears(1))
            Triple(f, t, "去年同日")
        }
        TimeGranularity.WEEK -> {
            val iso = WeekFields.ISO
            val previousYear = date.get(iso.weekBasedYear()) - 1
            // December 28 always falls in the last ISO week of its week-based year.
            val lastWeek = LocalDate.of(previousYear, 12, 28).get(iso.weekOfWeekBasedYear())
            val week = minOf(date.get(iso.weekOfWeekBasedYear()), lastWeek)
            val anchor = LocalDate.of(previousYear, 1, 4).with(iso.weekOfWeekBasedYear(), week.toLong())
            val (f, t) = DateRange.getWeekRange(anchor)
            Triple(f, t, "去年同周")
        }
        TimeGranularity.MONTH -> {
            val (f, t) = DateRange.getMonthRange(ym.minusYears(1))
            Triple(f, t, "去年同月")
        }
        TimeGranularity.YEAR -> {
            val (f, t) = DateRange.getYearRange(year - 1)
            Triple(f, t, "去年全年")
        }
    }
}
