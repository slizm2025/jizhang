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
import com.example.jizhang.util.RecordSortOrder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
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
    val maxAmountStr: String = "",
    val sortOrder: RecordSortOrder = RecordSortOrder.TIME_DESC
) {
    internal fun queryFilter() = copy(sortOrder = RecordSortOrder.TIME_DESC)

    internal fun shouldDebounceAfter(previous: SearchFilter?): Boolean {
        if (previous == null) return false
        val textChanged = keyword != previous.keyword || minAmountStr != previous.minAmountStr ||
            maxAmountStr != previous.maxAmountStr
        return textChanged && (keyword.isNotEmpty() || minAmountStr.isNotEmpty() || maxAmountStr.isNotEmpty()) &&
            previous.copy(keyword = keyword, minAmountStr = minAmountStr, maxAmountStr = maxAmountStr) == this
    }

    fun activeFilterCount(): Int {
        var count = 0
        if (datePreset != DatePreset.ALL) count++
        if (type != null) count++
        if (primaryCategoryId != null || categoryId != null) count++
        if (tagId != null) count++
        if (ledgerId != null) count++
        if (minAmountStr.isNotBlank() || maxAmountStr.isNotBlank()) count++
        return count
    }
}

data class SearchUiState(
    val filter: SearchFilter = SearchFilter(),
    val completedQuery: SearchFilter? = null,
    val ledgers: List<LedgerEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val results: List<RecordWithCategoryAndTags> = emptyList(),
    val dayGroups: List<SearchDayGroup> = emptyList(),
    val totalExpenseCents: Long = 0L,
    val totalIncomeCents: Long = 0L
)

class SearchViewModel(
    private val recordRepo: RecordRepo = ServiceLocator.recordRepo,
    private val ledgerRepo: LedgerRepo = ServiceLocator.ledgerRepo,
    private val categoryRepo: CategoryRepo = ServiceLocator.categoryRepo,
    initialCategoryId: Long? = null,
    initialType: Int? = null,
    initialFrom: Long? = null,
    initialTo: Long? = null,
    initialLedgerId: Long? = null,
    initialKeyword: String? = null
) : ViewModel() {

    private val _filter = MutableStateFlow(
        SearchFilter(
            keyword = initialKeyword?.trim().orEmpty(),
            categoryId = initialCategoryId,
            type = initialType,
            from = initialFrom,
            to = initialTo,
            ledgerId = initialLedgerId,
            datePreset = resolveDatePreset(initialFrom, initialTo)
        )
    )
    private val _uiState = MutableStateFlow(SearchUiState(filter = _filter.value))
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    init {
        loadMetadataAndObserve()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun loadMetadataAndObserve() {
        viewModelScope.launch {
            combine(
                ledgerRepo.allLedgers,
                categoryRepo.allActiveCategories,
                recordRepo.allTags
            ) { ledgers, cats, tags ->
                Triple(ledgers, cats, tags)
            }.collect { (ledgers, cats, tags) ->
                // 若通过统计页传入了一级分类 id，自动归位到 primaryCategoryId，保证筛选区高亮与二级分类联动一致
                val currentFilter = _filter.value
                if (currentFilter.primaryCategoryId == null && currentFilter.categoryId != null) {
                    val matched = cats.find { it.id == currentFilter.categoryId }
                    if (matched != null) {
                        _filter.value = if (matched.parentId == null) {
                            currentFilter.copy(primaryCategoryId = matched.id, categoryId = null)
                        } else {
                            currentFilter.copy(primaryCategoryId = matched.parentId, categoryId = matched.id)
                        }
                    }
                }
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
            var previousQuery: SearchFilter? = null
            _filter.map { it.queryFilter() }.distinctUntilChanged()
                .flatMapLatest { f ->
                    val debounceText = f.shouldDebounceAfter(previousQuery)
                    previousQuery = f
                    if (debounceText) delay(200)
                    val minCents = parseAmountOrNull(f.minAmountStr)
                    val maxCents = parseAmountOrNull(f.maxAmountStr)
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
                    ).map { list -> f to list }
                }.collect { (query, list) ->
                    val currentSort = _filter.value.sortOrder
                    val sorted = RecordSortOrder.sortRecords(list, currentSort)
                    var totalExp = 0L
                    var totalInc = 0L
                    for (r in sorted) {
                        when (r.type) {
                            RecordType.EXPENSE -> totalExp += r.amountCents
                            RecordType.INCOME -> totalInc += r.amountCents
                        }
                    }
                    _uiState.value = _uiState.value.copy(
                        completedQuery = query,
                        results = sorted,
                        dayGroups = groupRecordsByDay(sorted),
                        totalExpenseCents = totalExp,
                        totalIncomeCents = totalInc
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

    fun updateSortOrder(order: RecordSortOrder) {
        _filter.value = _filter.value.copy(sortOrder = order)
        val reSorted = RecordSortOrder.sortRecords(_uiState.value.results, order)
        _uiState.value = _uiState.value.copy(
            results = reSorted,
            dayGroups = groupRecordsByDay(reSorted)
        )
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
        _filter.value = SearchFilter(sortOrder = _filter.value.sortOrder)
    }

    companion object {
        internal fun parseAmountOrNull(raw: String): Long? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.none(Char::isDigit)) return null
            return Money.parseToCents(trimmed)
        }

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
