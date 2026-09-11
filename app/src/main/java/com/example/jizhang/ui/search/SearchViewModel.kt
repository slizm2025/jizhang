package com.example.jizhang.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.db.entity.TagEntity
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.RecordRepo
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class DatePreset {
    ALL,
    TODAY,
    WEEK,
    MONTH,
    CUSTOM
}

data class SearchDayGroup(
    val dateKey: String,
    val dateStr: String,
    val dayOfWeekStr: String,
    val totalExpenseCents: Long,
    val totalIncomeCents: Long,
    val records: List<RecordWithCategoryAndTags>
)

data class SearchFilter(
    val keyword: String = "",
    val datePreset: DatePreset = DatePreset.ALL,
    val from: Long? = null,
    val to: Long? = null,
    val ledgerId: Long? = null,
    val primaryCategoryId: Long? = null,
    val categoryId: Long? = null,
    val tagId: Long? = null,
    val type: Int? = null,
    val minAmountStr: String = "",
    val maxAmountStr: String = ""
)

data class SearchUiState(
    val filter: SearchFilter = SearchFilter(),
    val ledgers: List<LedgerEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val results: List<RecordWithCategoryAndTags> = emptyList(),
    val dayGroups: List<SearchDayGroup> = emptyList()
)

class SearchViewModel(
    private val recordRepo: RecordRepo = ServiceLocator.recordRepo,
    private val ledgerRepo: LedgerRepo = ServiceLocator.ledgerRepo,
    private val categoryRepo: CategoryRepo = ServiceLocator.categoryRepo,
    initialCategoryId: Long? = null,
    initialType: Int? = null,
    initialFrom: Long? = null,
    initialTo: Long? = null,
    initialLedgerId: Long? = null
) : ViewModel() {

    private val _filter = MutableStateFlow(
        SearchFilter(
            categoryId = initialCategoryId,
            type = initialType,
            from = initialFrom,
            to = initialTo,
            ledgerId = initialLedgerId,
            datePreset = resolveDatePreset(initialFrom, initialTo)
        )
    )
    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    init {
        loadMetadataAndObserve()
    }

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    private fun loadMetadataAndObserve() {
        viewModelScope.launch {
            combine(
                ledgerRepo.allLedgers,
                categoryRepo.allActiveCategories,
                recordRepo.allTags
            ) { ledgers, cats, tags ->
                Triple(ledgers, cats, tags)
            }.collect { (ledgers, cats, tags) ->
                _uiState.value = _uiState.value.copy(
                    ledgers = ledgers,
                    categories = cats,
                    tags = tags
                )
            }
        }

        viewModelScope.launch {
            _filter.collect { f ->
                _uiState.value = _uiState.value.copy(filter = f)
            }
        }

        viewModelScope.launch {
            _filter
                .debounce(300)
                .distinctUntilChanged()
                .flatMapLatest { f ->
                    val minCents = if (f.minAmountStr.isNotBlank()) Money.parseToCents(f.minAmountStr) else null
                    val maxCents = if (f.maxAmountStr.isNotBlank()) Money.parseToCents(f.maxAmountStr) else null
                    val kw = f.keyword.trim().ifEmpty { null }
                    val targetCategoryId = f.categoryId ?: f.primaryCategoryId

                    recordRepo.searchRecords(
                        ledgerId = f.ledgerId,
                        categoryId = targetCategoryId,
                        tagId = f.tagId,
                        type = f.type,
                        minAmount = minCents,
                        maxAmount = maxCents,
                        from = f.from,
                        to = f.to,
                        keyword = kw
                    )
                }.collect { list ->
                    _uiState.value = _uiState.value.copy(
                        results = list,
                        dayGroups = groupRecordsByDay(list)
                    )
                }
        }
    }

    fun applyInitialFilters(categoryId: Long?, type: Int?, from: Long?, to: Long?, ledgerId: Long?) {
        _filter.value = _filter.value.copy(
            categoryId = categoryId,
            type = type,
            from = from,
            to = to,
            ledgerId = ledgerId,
            datePreset = resolveDatePreset(from, to)
        )
    }

    fun updateKeyword(keyword: String) {
        _filter.value = _filter.value.copy(keyword = keyword)
    }

    fun updateLedgerId(id: Long?) {
        _filter.value = _filter.value.copy(ledgerId = id)
    }

    fun updatePrimaryCategoryId(id: Long?) {
        _filter.value = _filter.value.copy(primaryCategoryId = id, categoryId = null)
    }

    fun updateCategoryId(id: Long?) {
        _filter.value = _filter.value.copy(categoryId = id)
    }

    fun updateTagId(id: Long?) {
        _filter.value = _filter.value.copy(tagId = id)
    }

    fun updateType(type: Int?) {
        _filter.value = _filter.value.copy(type = type)
    }

    fun updateMinAmount(min: String) {
        _filter.value = _filter.value.copy(minAmountStr = min)
    }

    fun updateMaxAmount(max: String) {
        _filter.value = _filter.value.copy(maxAmountStr = max)
    }

    fun updateDatePreset(preset: DatePreset) {
        if (preset == DatePreset.CUSTOM) return
        val (from, to) = rangeForPreset(preset)
        _filter.value = _filter.value.copy(datePreset = preset, from = from, to = to)
    }

    fun updateCustomDateRange(fromDate: LocalDate, toDate: LocalDate) {
        val (from, to) = DateRange.getInclusiveDateRange(fromDate, toDate)
        _filter.value = _filter.value.copy(datePreset = DatePreset.CUSTOM, from = from, to = to)
    }

    fun clearFilters() {
        _filter.value = SearchFilter()
    }

    companion object {
        fun resolveDatePreset(from: Long?, to: Long?): DatePreset {
            if (from == null && to == null) return DatePreset.ALL
            val today = DateRange.todayRange()
            if (from == today.first && to == today.second) return DatePreset.TODAY
            val week = DateRange.currentWeekRange()
            if (from == week.first && to == week.second) return DatePreset.WEEK
            val month = DateRange.currentMonthRange()
            if (from == month.first && to == month.second) return DatePreset.MONTH
            return DatePreset.CUSTOM
        }

        fun rangeForPreset(preset: DatePreset): Pair<Long?, Long?> {
            return when (preset) {
                DatePreset.ALL, DatePreset.CUSTOM -> Pair(null, null)
                DatePreset.TODAY -> {
                    val range = DateRange.todayRange()
                    Pair(range.first, range.second)
                }
                DatePreset.WEEK -> {
                    val range = DateRange.currentWeekRange()
                    Pair(range.first, range.second)
                }
                DatePreset.MONTH -> {
                    val range = DateRange.currentMonthRange()
                    Pair(range.first, range.second)
                }
            }
        }

        fun groupRecordsByDay(records: List<RecordWithCategoryAndTags>): List<SearchDayGroup> {
            return records
                .groupBy { DateRange.formatDate(it.occurredAt) }
                .map { (dateStr, list) ->
                    var dayExpense = 0L
                    var dayIncome = 0L
                    for (r in list) {
                        when (r.type) {
                            RecordType.EXPENSE -> dayExpense += r.amountCents
                            RecordType.INCOME -> dayIncome += r.amountCents
                        }
                    }
                    SearchDayGroup(
                        dateKey = dateStr,
                        dateStr = dateStr,
                        dayOfWeekStr = DateRange.dayOfWeekShort(list.first().occurredAt),
                        totalExpenseCents = dayExpense,
                        totalIncomeCents = dayIncome,
                        records = list
                    )
                }
                .sortedByDescending { it.dateKey }
        }
    }
}
