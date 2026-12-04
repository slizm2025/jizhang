package com.example.jizhang.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.profile.UserProfile
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.RecordRepo
import com.example.jizhang.data.repo.StatsRepo
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.LedgerSelection
import com.example.jizhang.util.RecordSortOrder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

enum class ListViewMode {
    LIST,
    CALENDAR
}

data class DayGroupRecords(
    val dateStr: String,
    val dayOfWeekStr: String,
    val totalExpenseCents: Long,
    val totalIncomeCents: Long,
    val records: List<RecordWithCategoryAndTags>
)

data class ListUiState(
    val currentLedgerId: Long? = null,
    val currentYearMonth: YearMonth = YearMonth.now(DateRange.zoneId),
    val ledgers: List<LedgerEntity> = emptyList(),
    val dayGroups: List<DayGroupRecords> = emptyList(),
    val sortedRecords: List<RecordWithCategoryAndTags> = emptyList(),
    val sortOrder: RecordSortOrder = RecordSortOrder.TIME_DESC,
    val viewMode: ListViewMode = ListViewMode.LIST,
    val monthExpenseCents: Long = 0L,
    val monthIncomeCents: Long = 0L,
    val unbackedDays: Int = 0,
    val showBackupBanner: Boolean = false,
    val userProfile: UserProfile = UserProfile(),
    val pendingRecurringCount: Int = 0,
    val activeRecurringCount: Int = 0
)

class ListViewModel(
    private val recordRepo: RecordRepo = ServiceLocator.recordRepo,
    private val ledgerRepo: LedgerRepo = ServiceLocator.ledgerRepo,
    private val statsRepo: StatsRepo = ServiceLocator.statsRepo,
    private val userPreferences: UserPreferences = ServiceLocator.userPreferences
) : ViewModel() {

    private val _selectedYm = MutableStateFlow(YearMonth.now(DateRange.zoneId))
    private val _selectedCalendarDate = MutableStateFlow<LocalDate?>(null)
    val selectedCalendarDate = _selectedCalendarDate.asStateFlow()
    private val _sortOrder = MutableStateFlow(RecordSortOrder.TIME_DESC)
    private val _viewMode = MutableStateFlow(ListViewMode.LIST)
    private val _uiState = MutableStateFlow(ListUiState())
    val uiState: StateFlow<ListUiState> = _uiState.asStateFlow()

    init {
        observeData()
    }

    private data class QueryParams(
        val ledgerId: Long?,
        val ledgers: List<LedgerEntity>,
        val ym: YearMonth,
        val unbackedDays: Int,
        val showBanner: Boolean
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeData() {
        viewModelScope.launch {
            combine(
                ledgerRepo.activeLedgers,
                userPreferences.currentLedgerId,
                _selectedYm,
                userPreferences.lastBackupTime
            ) { ledgers, savedLedgerId, ym, lastBackup ->
                val activeLedgerId = LedgerSelection.forOverview(savedLedgerId, ledgers)
                val now = System.currentTimeMillis()
                val daysUnbacked = if (lastBackup == 0L) 0 else ((now - lastBackup) / (1000 * 60 * 60 * 24)).toInt().coerceAtLeast(0)
                val showBanner = lastBackup == 0L || daysUnbacked >= 7
                QueryParams(activeLedgerId, ledgers, ym, daysUnbacked, showBanner)
            }.distinctUntilChanged().flatMapLatest { params ->
                val (from, to) = DateRange.getMonthRange(params.ym)
                val controlsFlow = combine(_sortOrder, _viewMode, userPreferences.recurringBills) { sortOrder, viewMode, bills ->
                    Triple(sortOrder, viewMode, bills)
                }
                combine(
                    recordRepo.getRecordsByRange(from, to, params.ledgerId),
                    statsRepo.getSummaryByRange(from, to, params.ledgerId),
                    controlsFlow,
                    userPreferences.userProfile
                ) { records, summary, controls, profile ->
                    val (sortOrder, viewMode, recurringBills) = controls
                    val today = LocalDate.now(DateRange.zoneId).toEpochDay()
                    // Room already returns records by descending date and id.
                    val sorted = if (sortOrder == RecordSortOrder.TIME_DESC || viewMode == ListViewMode.CALENDAR) {
                        records
                    } else RecordSortOrder.sortRecords(records, sortOrder)
                    val dayGroups = if (viewMode == ListViewMode.LIST && sortOrder == RecordSortOrder.TIME_DESC) {
                        groupRecordsByDay(records)
                    } else emptyList()
                    ListUiState(
                        currentLedgerId = params.ledgerId,
                        currentYearMonth = params.ym,
                        ledgers = params.ledgers,
                        dayGroups = dayGroups,
                        sortedRecords = sorted,
                        sortOrder = sortOrder,
                        viewMode = viewMode,
                        monthExpenseCents = summary?.expenseCents ?: 0L,
                        monthIncomeCents = summary?.incomeCents ?: 0L,
                        unbackedDays = params.unbackedDays,
                        showBackupBanner = params.showBanner,
                        userProfile = profile,
                        pendingRecurringCount = recurringBills.count { it.enabled && !it.autoRecord && it.nextDueEpochDay <= today },
                        activeRecurringCount = recurringBills.count { it.enabled }
                    )
                }
            }.flowOn(Dispatchers.Default).collect { newState ->
                _uiState.value = newState
            }
        }
    }

    private fun groupRecordsByDay(records: List<RecordWithCategoryAndTags>): List<DayGroupRecords> {
        val grouped = records.groupBy { DateRange.formatDate(it.occurredAt) }
        return grouped.map { (dateStr, list) ->
            var dayExpense = 0L
            var dayIncome = 0L
            for (r in list) {
                if (r.type == RecordType.EXPENSE) dayExpense += r.amountCents
                if (r.type == RecordType.INCOME) dayIncome += r.amountCents
            }
            DayGroupRecords(
                dateStr = dateStr,
                dayOfWeekStr = Instant.ofEpochMilli(list.first().occurredAt)
                    .atZone(DateRange.zoneId)
                    .dayOfWeek
                    .getDisplayName(TextStyle.SHORT, Locale.CHINA),
                totalExpenseCents = dayExpense,
                totalIncomeCents = dayIncome,
                records = list
            )
        }
    }

    fun selectLedger(ledgerId: Long?) {
        viewModelScope.launch {
            userPreferences.setCurrentLedgerId(ledgerId)
        }
    }

    fun selectYearMonth(yearMonth: YearMonth) {
        if (_selectedYm.value != yearMonth) _selectedCalendarDate.value = null
        _selectedYm.value = yearMonth
    }

    fun selectCalendarDate(date: LocalDate) {
        _selectedYm.value = YearMonth.from(date)
        _selectedCalendarDate.value = date
    }

    fun selectSortOrder(order: RecordSortOrder) {
        _sortOrder.value = order
    }

    fun selectViewMode(mode: ListViewMode) {
        _viewMode.value = mode
    }

    fun deleteRecord(id: Long) {
        viewModelScope.launch {
            recordRepo.deleteRecord(id)
            ServiceLocator.notifyCloudDataChangedIfInitialized()
        }
    }
}
