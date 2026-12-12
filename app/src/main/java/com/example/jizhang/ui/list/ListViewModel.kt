package com.example.jizhang.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.dao.AccountWithBalance
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.dao.TransferWithAccountNames
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.profile.UserProfile
import com.example.jizhang.data.recurring.needsAttention
import com.example.jizhang.data.recurring.setupNeeded
import com.example.jizhang.data.repo.AccountRepo
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.RecordRepo
import com.example.jizhang.data.repo.StatsRepo
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.LedgerSelection
import com.example.jizhang.util.RecordSortOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

enum class ListViewMode {
    LIST,
    CALENDAR
}

sealed class HomeTimelineEntry(
    val stableKey: String,
    val occurredAt: Long,
    val amountCents: Long
) {
    data class RecordEntry(val record: RecordWithCategoryAndTags) :
        HomeTimelineEntry("r_${record.id}", record.occurredAt, record.amountCents)

    data class TransferEntry(val transfer: TransferWithAccountNames) :
        HomeTimelineEntry("t_${transfer.id}", transfer.occurredAt, transfer.amountCents)
}

data class DayGroupRecords(
    val dateStr: String,
    val dayOfWeekStr: String,
    val totalExpenseCents: Long,
    val totalIncomeCents: Long,
    val records: List<RecordWithCategoryAndTags>
)

data class MixedDayGroup(
    val dateStr: String,
    val dayOfWeekStr: String,
    val totalExpenseCents: Long,
    val totalIncomeCents: Long,
    val entries: List<HomeTimelineEntry>
)

data class ListUiState(
    val currentLedgerId: Long? = null,
    val currentYearMonth: YearMonth = YearMonth.now(DateRange.zoneId),
    val ledgers: List<LedgerEntity> = emptyList(),
    val dayGroups: List<DayGroupRecords> = emptyList(),
    val mixedDayGroups: List<MixedDayGroup> = emptyList(),
    val sortedTimelineEntries: List<HomeTimelineEntry> = emptyList(),
    val sortedRecords: List<RecordWithCategoryAndTags> = emptyList(),
    val visibleEntryCount: Int = 0,
    val calendarGrid: CalendarMonthGrid? = null,
    val sortOrder: RecordSortOrder = RecordSortOrder.TIME_DESC,
    val viewMode: ListViewMode = ListViewMode.LIST,
    val monthExpenseCents: Long = 0L,
    val monthIncomeCents: Long = 0L,
    val unbackedDays: Int = 0,
    val showBackupBanner: Boolean = false,
    val userProfile: UserProfile = UserProfile(),
    val pendingRecurringCount: Int = 0,
    val activeRecurringCount: Int = 0,
    val accountModeEnabled: Boolean = false,
    val activeAccountsWithBalance: List<AccountWithBalance> = emptyList(),
    val allAccountsWithBalance: List<AccountWithBalance> = emptyList()
)

class ListViewModel(
    private val recordRepo: RecordRepo = ServiceLocator.recordRepo,
    private val ledgerRepo: LedgerRepo = ServiceLocator.ledgerRepo,
    private val statsRepo: StatsRepo = ServiceLocator.statsRepo,
    private val userPreferences: UserPreferences = ServiceLocator.userPreferences,
    private val accountRepo: AccountRepo = ServiceLocator.accountRepo,
    private val categoryRepo: CategoryRepo = ServiceLocator.categoryRepo
) : ViewModel() {

    private data class HomePeriod(val today: LocalDate, val month: YearMonth = YearMonth.from(today))

    private val period = MutableStateFlow(HomePeriod(LocalDate.now(DateRange.zoneId)))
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
        val period: HomePeriod,
        val unbackedDays: Int,
        val showBanner: Boolean,
        val accountModeEnabled: Boolean
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeData() {
        viewModelScope.launch {
            combine(
                ledgerRepo.activeLedgers,
                userPreferences.currentLedgerId,
                period,
                userPreferences.lastBackupTime,
                userPreferences.accountModeEnabled
            ) { ledgers, savedLedgerId, homePeriod, lastBackup, accountModeEnabled ->
                val activeLedgerId = LedgerSelection.forOverview(savedLedgerId, ledgers)
                val now = System.currentTimeMillis()
                val daysUnbacked = if (lastBackup == 0L) 0 else ((now - lastBackup) / (1000 * 60 * 60 * 24)).toInt().coerceAtLeast(0)
                val showBanner = lastBackup == 0L || daysUnbacked >= 7
                QueryParams(activeLedgerId, ledgers, homePeriod, daysUnbacked, showBanner, accountModeEnabled)
            }.distinctUntilChanged().flatMapLatest { params ->
                val (currentDate, month) = params.period
                val (from, to) = DateRange.getMonthRange(month)
                val controlsFlow = combine(
                    _sortOrder, _viewMode, userPreferences.recurringBills, categoryRepo.allCategories
                ) { sortOrder, viewMode, bills, categories ->
                    Triple(sortOrder, viewMode, bills to categories.associateBy(CategoryEntity::id))
                }
                val transfersFlow = if (params.accountModeEnabled && params.ledgerId == null) {
                    accountRepo.getTransfersByRange(from, to)
                } else {
                    flowOf(emptyList())
                }
                val accountsFlow = if (params.accountModeEnabled) {
                    accountRepo.allAccountsWithBalance
                } else {
                    flowOf(emptyList())
                }
                val accountDataFlow = combine(transfersFlow, accountsFlow) { transfers, accts ->
                    Triple(transfers, accts.filter { !it.account.archived }, accts)
                }
                var calendarRecords: List<RecordWithCategoryAndTags>? = null
                var calendarGrid: CalendarMonthGrid? = null
                combine(
                    recordRepo.getRecordsByRange(from, to, params.ledgerId),
                    statsRepo.getSummaryByRange(from, to, params.ledgerId),
                    controlsFlow,
                    userPreferences.userProfile,
                    accountDataFlow
                ) { records, summary, controls, profile, (transfers, activeAccounts, allAccounts) ->
                    val (sortOrder, viewMode, recurringData) = controls
                    val (recurringBills, categoriesById) = recurringData
                    val today = currentDate.toEpochDay()
                    if (viewMode == ListViewMode.CALENDAR && calendarRecords !== records) {
                        calendarGrid = CalendarHeatmapHelper.buildMonthGrid(month, records, currentDate)
                        calendarRecords = records
                    }
                    val sorted = if (sortOrder == RecordSortOrder.TIME_DESC || viewMode == ListViewMode.CALENDAR) {
                        records
                    } else RecordSortOrder.sortRecords(records, sortOrder)
                    val dayGroups = if (viewMode == ListViewMode.LIST && sortOrder == RecordSortOrder.TIME_DESC) {
                        groupRecordsByDay(records)
                    } else emptyList()
                    val isMixedMode = params.accountModeEnabled && params.ledgerId == null
                    val mixedDayGroups = if (
                        isMixedMode &&
                        viewMode == ListViewMode.LIST &&
                        sortOrder == RecordSortOrder.TIME_DESC
                    ) {
                        groupMixedByDay(records, transfers)
                    } else emptyList()
                    val sortedTimelineEntries = if (
                        isMixedMode &&
                        viewMode == ListViewMode.LIST &&
                        sortOrder != RecordSortOrder.TIME_DESC
                    ) {
                        sortMixedEntries(records, transfers, sortOrder)
                    } else emptyList()
                    ListUiState(
                        currentLedgerId = params.ledgerId,
                        currentYearMonth = month,
                        ledgers = params.ledgers,
                        dayGroups = dayGroups,
                        mixedDayGroups = mixedDayGroups,
                        sortedTimelineEntries = sortedTimelineEntries,
                        sortedRecords = sorted,
                        visibleEntryCount = records.size + if (viewMode == ListViewMode.LIST) transfers.size else 0,
                        calendarGrid = if (viewMode == ListViewMode.CALENDAR) calendarGrid else null,
                        sortOrder = sortOrder,
                        viewMode = viewMode,
                        monthExpenseCents = summary?.expenseCents ?: 0L,
                        monthIncomeCents = summary?.incomeCents ?: 0L,
                        unbackedDays = params.unbackedDays,
                        showBackupBanner = params.showBanner,
                        userProfile = profile,
                        pendingRecurringCount = recurringBills.count { bill ->
                            val setupNeeded = bill.setupNeeded(
                                ledgerAvailable = params.ledgers.any { it.id == bill.ledgerId },
                                category = categoriesById[bill.categoryId],
                                accountModeEnabled = params.accountModeEnabled,
                                accountAvailable = activeAccounts.any { it.account.id == bill.accountId }
                            )
                            bill.needsAttention(today, setupNeeded)
                        },
                        activeRecurringCount = recurringBills.count { it.enabled },
                        accountModeEnabled = params.accountModeEnabled,
                        activeAccountsWithBalance = activeAccounts,
                        allAccountsWithBalance = allAccounts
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

    internal fun sortMixedEntries(
        records: List<RecordWithCategoryAndTags>,
        transfers: List<TransferWithAccountNames>,
        order: RecordSortOrder
    ): List<HomeTimelineEntry> {
        val merged = buildList<HomeTimelineEntry>(records.size + transfers.size) {
            records.forEach { add(HomeTimelineEntry.RecordEntry(it)) }
            transfers.forEach { add(HomeTimelineEntry.TransferEntry(it)) }
        }
        return when (order) {
            RecordSortOrder.TIME_DESC -> merged.sortedWith(
                compareByDescending<HomeTimelineEntry> { it.occurredAt }
                    .thenByDescending { it.stableKey }
            )
            RecordSortOrder.AMOUNT_DESC -> merged.sortedWith(
                compareByDescending<HomeTimelineEntry> { it.amountCents }
                    .thenByDescending { it.occurredAt }
                    .thenByDescending { it.stableKey }
            )
            RecordSortOrder.AMOUNT_ASC -> merged.sortedWith(
                compareBy<HomeTimelineEntry> { it.amountCents }
                    .thenByDescending { it.occurredAt }
                    .thenByDescending { it.stableKey }
            )
        }
    }

    private fun groupMixedByDay(
        records: List<RecordWithCategoryAndTags>,
        transfers: List<TransferWithAccountNames>
    ): List<MixedDayGroup> {
        val merged = buildList<HomeTimelineEntry>(records.size + transfers.size) {
            records.forEach { add(HomeTimelineEntry.RecordEntry(it)) }
            transfers.forEach { add(HomeTimelineEntry.TransferEntry(it)) }
        }.sortedWith(compareByDescending<HomeTimelineEntry> { it.occurredAt }.thenByDescending { it.stableKey })

        return merged
            .groupBy { DateRange.formatDate(it.occurredAt) }
            .map { (dateStr, list) ->
                var dayExpense = 0L
                var dayIncome = 0L
                for (entry in list) {
                    if (entry is HomeTimelineEntry.RecordEntry) {
                        val r = entry.record
                        if (r.type == RecordType.EXPENSE) dayExpense += r.amountCents
                        if (r.type == RecordType.INCOME) dayIncome += r.amountCents
                    }
                }
                MixedDayGroup(
                    dateStr = dateStr,
                    dayOfWeekStr = Instant.ofEpochMilli(list.first().occurredAt)
                        .atZone(DateRange.zoneId)
                        .dayOfWeek
                        .getDisplayName(TextStyle.SHORT, Locale.CHINA),
                    totalExpenseCents = dayExpense,
                    totalIncomeCents = dayIncome,
                    entries = list
                )
            }
    }

    fun selectLedger(ledgerId: Long?) {
        viewModelScope.launch {
            userPreferences.setCurrentLedgerId(ledgerId)
        }
    }

    fun refreshDate(today: LocalDate = LocalDate.now(DateRange.zoneId)) {
        val previous = period.value
        if (today == previous.today) return
        val selected = _selectedCalendarDate.value
        val followingToday = previous.month == YearMonth.from(previous.today) &&
            (_viewMode.value == ListViewMode.LIST || selected == null || selected == previous.today)
        if (followingToday) _selectedCalendarDate.value = null
        period.value = if (followingToday) HomePeriod(today) else previous.copy(today = today)
    }

    fun selectYearMonth(yearMonth: YearMonth) {
        if (period.value.month != yearMonth) _selectedCalendarDate.value = null
        period.value = period.value.copy(month = yearMonth)
    }

    fun selectCalendarDate(date: LocalDate) {
        period.value = period.value.copy(month = YearMonth.from(date))
        _selectedCalendarDate.value = date
    }

    fun selectSortOrder(order: RecordSortOrder) {
        _sortOrder.value = order
    }

    fun selectViewMode(mode: ListViewMode) {
        _viewMode.value = mode
    }

    suspend fun deleteRecord(record: RecordWithCategoryAndTags): Boolean {
        val deleted = recordRepo.deleteRecord(record.id, record)
        if (deleted) ServiceLocator.notifyCloudDataChangedIfInitialized()
        return deleted
    }

    suspend fun saveTransfer(
        transferId: Long?,
        fromAccountId: Long,
        toAccountId: Long,
        amountCents: Long,
        feeCents: Long,
        occurredAt: Long,
        note: String, expected: TransferWithAccountNames? = null
    ) = viewModelScope.async {
        accountRepo.saveTransfer(transferId, fromAccountId, toAccountId, amountCents, feeCents, occurredAt, note, expected)
    }.await()

    suspend fun deleteTransfer(expected: TransferWithAccountNames) = viewModelScope.async {
        accountRepo.deleteTransfer(expected)
    }.await()
}
