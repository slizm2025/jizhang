package com.example.jizhang.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.entity.AccountEntity
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.stats.BehaviorInsightsCalculator
import com.example.jizhang.data.db.entity.TagEntity
import com.example.jizhang.data.repo.AccountRepo
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.RecordRepo
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money
import com.example.jizhang.util.RecordSortOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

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
    val exactNote: Boolean = false,
    val datePreset: DatePreset = DatePreset.ALL,
    val from: Long? = null,
    val to: Long? = null,
    val ledgerId: Long? = null,
    val accountId: Long? = null,       // null=全部账户, -1L=未关联账户, >0=指定账户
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
        if (accountId != null) count++
        if (SearchViewModel.parseAmountOrNull(minAmountStr) != null || SearchViewModel.parseAmountOrNull(maxAmountStr) != null) count++
        return count
    }
}

data class SearchUiState(
    val filter: SearchFilter = SearchFilter(),
    val completedQuery: SearchFilter? = null,
    val ledgers: List<LedgerEntity> = emptyList(),
    val accounts: List<AccountEntity> = emptyList(),
    val accountModeEnabled: Boolean = false,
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
    initialKeyword: String? = null,
    initialAccountId: Long? = null,
    private val accountRepo: AccountRepo = ServiceLocator.accountRepo,
    private val userPreferences: UserPreferences = ServiceLocator.userPreferences,
    exactNote: Boolean = false
) : ViewModel() {

    private val _filter = MutableStateFlow(
        SearchFilter(
            keyword = initialKeyword?.trim().orEmpty(),
            exactNote = exactNote && !initialKeyword.isNullOrBlank(),
            categoryId = initialCategoryId,
            type = initialType,
            from = initialFrom,
            to = initialTo,
            ledgerId = initialLedgerId,
            accountId = initialAccountId,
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
                categoryRepo.allCategories,
                recordRepo.allTags,
                accountRepo.allAccounts,
                userPreferences.accountModeEnabled
            ) { ledgers, allCats, tags, accounts, accountModeEnabled ->
                MetadataBundle(ledgers, allCats, tags, accounts, accountModeEnabled)
            }.collect { (ledgers, allCats, tags, accounts, accountModeEnabled) ->
                // 若通过统计页传入了一级分类（含历史已隐藏分类）id，自动归位到 primaryCategoryId，保证筛选区高亮与二级分类联动一致
                val currentFilter = _filter.value
                var resolvedFilter = currentFilter
                if (currentFilter.primaryCategoryId == null && currentFilter.categoryId != null) {
                    val matched = allCats.find { it.id == currentFilter.categoryId }
                    if (matched != null) {
                        resolvedFilter = if (matched.parentId == null) {
                            currentFilter.copy(primaryCategoryId = matched.id, categoryId = null)
                        } else {
                            currentFilter.copy(primaryCategoryId = matched.parentId, categoryId = matched.id)
                        }
                        _filter.value = resolvedFilter
                    }
                }
                val retainedIds = buildSet {
                    resolvedFilter.primaryCategoryId?.let { add(it) }
                    resolvedFilter.categoryId?.let { id ->
                        add(id)
                        allCats.find { it.id == id }?.parentId?.let { add(it) }
                    }
                }
                val visibleCategories = allCats.filter { !it.hidden || it.id in retainedIds }
                _uiState.update { state ->
                    state.copy(
                        ledgers = ledgers,
                        accounts = accounts,
                        accountModeEnabled = accountModeEnabled,
                        categories = visibleCategories,
                        tags = tags
                    )
                }
            }
        }

        viewModelScope.launch {
            _filter.collect { f ->
                _uiState.update { it.copy(filter = f) }
            }
        }

        viewModelScope.launch {
            var previousQuery: SearchFilter? = null
            val rawResultsFlow = _filter.map { it.queryFilter() }.distinctUntilChanged()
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
                        keyword = if (f.exactNote) null else kw,
                        accountId = f.accountId
                    ).map { list ->
                        val matching = if (f.exactNote && kw != null) {
                            val key = BehaviorInsightsCalculator.normalizeKeyword(kw).lowercase()
                            list.filter { BehaviorInsightsCalculator.normalizeKeyword(it.note).lowercase() == key }
                        } else list
                        f to matching
                    }
                }

            combine(
                rawResultsFlow,
                _filter.map { it.sortOrder }.distinctUntilChanged()
            ) { (query, list), sortOrder ->
                val sorted = RecordSortOrder.sortRecords(list, sortOrder)
                var totalExp = 0L
                var totalInc = 0L
                for (r in sorted) {
                    when (r.type) {
                        RecordType.EXPENSE -> totalExp += r.amountCents
                        RecordType.INCOME -> totalInc += r.amountCents
                    }
                }
                val groups = if (sortOrder == RecordSortOrder.TIME_DESC) {
                    groupRecordsByDay(sorted)
                } else {
                    emptyList()
                }
                SearchResultSnapshot(
                    query = query,
                    results = sorted,
                    dayGroups = groups,
                    totalExpenseCents = totalExp,
                    totalIncomeCents = totalInc
                )
            }.flowOn(Dispatchers.Default)
                .collect { snapshot ->
                    _uiState.update { state ->
                        state.copy(
                            completedQuery = snapshot.query,
                            results = snapshot.results,
                            dayGroups = snapshot.dayGroups,
                            totalExpenseCents = snapshot.totalExpenseCents,
                            totalIncomeCents = snapshot.totalIncomeCents
                        )
                    }
                }
        }
    }

    private data class MetadataBundle(
        val ledgers: List<LedgerEntity>,
        val categories: List<CategoryEntity>,
        val tags: List<TagEntity>,
        val accounts: List<AccountEntity>,
        val accountModeEnabled: Boolean
    )

    private data class SearchResultSnapshot(
        val query: SearchFilter,
        val results: List<RecordWithCategoryAndTags>,
        val dayGroups: List<SearchDayGroup>,
        val totalExpenseCents: Long,
        val totalIncomeCents: Long
    )

    fun applyInitialFilters(categoryId: Long?, type: Int?, from: Long?, to: Long?, ledgerId: Long?) {
        _filter.update {
            it.copy(
                primaryCategoryId = null,
                categoryId = categoryId,
                type = type,
                from = from,
                to = to,
                ledgerId = ledgerId,
                datePreset = resolveDatePreset(from, to)
            )
        }
    }

    fun updateKeyword(keyword: String) {
        _filter.update { it.copy(keyword = keyword, exactNote = false) }
    }

    fun updateLedgerId(id: Long?) {
        _filter.update { it.copy(ledgerId = id) }
    }

    fun updateAccountId(id: Long?) {
        _filter.update { it.copy(accountId = id) }
    }

    fun updatePrimaryCategoryId(id: Long?) {
        _filter.update { it.copy(primaryCategoryId = id, categoryId = null) }
    }

    fun updateCategoryId(id: Long?) {
        _filter.update { it.copy(categoryId = id) }
    }

    fun updateTagId(id: Long?) {
        _filter.update { it.copy(tagId = id) }
    }

    fun updateType(type: Int?) {
        _filter.update { current ->
            if (current.type == type) {
                current
            } else {
                val keepCategory = if (type == null) {
                    true
                } else {
                    val selectedId = current.categoryId ?: current.primaryCategoryId
                    val matched = selectedId?.let { id -> _uiState.value.categories.find { it.id == id } }
                    matched != null && RecordType.acceptsCategory(type, matched.type)
                }
                current.copy(
                    type = type,
                    primaryCategoryId = if (keepCategory) current.primaryCategoryId else null,
                    categoryId = if (keepCategory) current.categoryId else null
                )
            }
        }
    }

    fun updateMinAmount(min: String) {
        _filter.update { it.copy(minAmountStr = min) }
    }

    fun updateMaxAmount(max: String) {
        _filter.update { it.copy(maxAmountStr = max) }
    }

    fun updateSortOrder(order: RecordSortOrder) {
        _filter.update { it.copy(sortOrder = order) }
    }

    fun refreshDate(today: LocalDate = LocalDate.now(DateRange.zoneId)) {
        val preset = _filter.value.datePreset
        if (preset != DatePreset.ALL) updateDatePreset(preset, today)
    }

    fun updateDatePreset(preset: DatePreset, today: LocalDate = LocalDate.now(DateRange.zoneId)) {
        if (preset == DatePreset.CUSTOM) return
        val (from, to) = rangeForPreset(preset, today)
        _filter.update { it.copy(datePreset = preset, from = from, to = to) }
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
            val cents = Money.parseToCentsOrNull(raw) ?: return null
            return cents.takeIf { it >= 0L }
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

        fun rangeForPreset(preset: DatePreset, today: LocalDate = LocalDate.now(DateRange.zoneId)): Pair<Long?, Long?> {
            return when (preset) {
                DatePreset.ALL, DatePreset.CUSTOM -> Pair(null, null)
                DatePreset.TODAY -> DateRange.getDayRange(today)
                DatePreset.WEEK -> DateRange.getWeekRange(today)
                DatePreset.MONTH -> DateRange.getMonthRange(YearMonth.from(today))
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
