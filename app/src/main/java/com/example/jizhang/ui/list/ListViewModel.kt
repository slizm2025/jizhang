package com.example.jizhang.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.dao.MonthSumRow
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.RecordRepo
import com.example.jizhang.data.repo.StatsRepo
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.util.DateRange
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.Instant
import java.time.format.TextStyle
import java.util.Locale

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
    val monthExpenseCents: Long = 0L,
    val monthIncomeCents: Long = 0L,
    val unbackedDays: Int = 0,
    val showBackupBanner: Boolean = false
)

class ListViewModel(
    private val recordRepo: RecordRepo = ServiceLocator.recordRepo,
    private val ledgerRepo: LedgerRepo = ServiceLocator.ledgerRepo,
    private val statsRepo: StatsRepo = ServiceLocator.statsRepo,
    private val userPreferences: UserPreferences = ServiceLocator.userPreferences
) : ViewModel() {

    private val _selectedYm = MutableStateFlow(YearMonth.now(DateRange.zoneId))
    private val _uiState = MutableStateFlow(ListUiState())
    val uiState: StateFlow<ListUiState> = _uiState.asStateFlow()

    init {
        observeData()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeData() {
        viewModelScope.launch {
            // 监听账本与当前偏好
            combine(
                ledgerRepo.activeLedgers,
                userPreferences.currentLedgerId,
                _selectedYm,
                userPreferences.lastBackupTime
            ) { ledgers, savedLedgerId, ym, lastBackup ->
                val activeLedgerId = if (savedLedgerId != null && ledgers.any { it.id == savedLedgerId }) {
                    savedLedgerId
                } else {
                    ledgers.firstOrNull()?.id
                }

                // 备份超期检查（超过 7 天提示）
                val now = System.currentTimeMillis()
                val daysUnbacked = if (lastBackup == 0L) 0 else ((now - lastBackup) / (1000 * 60 * 60 * 24)).toInt()
                val showBanner = lastBackup == 0L || daysUnbacked >= 7

                Pair(activeLedgerId, Triple(ledgers, ym, Pair(daysUnbacked, showBanner)))
            }.flatMapLatest { (ledgerId, triple) ->
                val (ledgers, ym, backupInfo) = triple
                val (from, to) = DateRange.getMonthRange(ym)
                
                combine(
                    recordRepo.getRecordsByRange(from, to, ledgerId),
                    statsRepo.getSummaryByRange(from, to, ledgerId)
                ) { records, summary ->
                    val dayGroups = groupRecordsByDay(records)
                    ListUiState(
                        currentLedgerId = ledgerId,
                        currentYearMonth = ym,
                        ledgers = ledgers,
                        dayGroups = dayGroups,
                        monthExpenseCents = summary?.expenseCents ?: 0L,
                        monthIncomeCents = summary?.incomeCents ?: 0L,
                        unbackedDays = backupInfo.first,
                        showBackupBanner = backupInfo.second
                    )
                }
            }.collect { newState ->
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
                if (r.type == 0) dayExpense += r.amountCents
                if (r.type == 1) dayIncome += r.amountCents
            }
            DayGroupRecords(
                dateStr = dateStr,
                dayOfWeekStr = Instant.ofEpochMilli(list.first().occurredAt).atZone(DateRange.zoneId).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.CHINA),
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
        _selectedYm.value = yearMonth
    }

    fun deleteRecord(id: Long) {
        viewModelScope.launch {
            recordRepo.deleteRecord(id)
        }
    }
}
