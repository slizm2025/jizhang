package com.example.jizhang.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.TagEntity
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.RecordRepo
import com.example.jizhang.di.ServiceLocator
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

data class SearchFilter(
    val keyword: String = "",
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
    val results: List<RecordWithCategoryAndTags> = emptyList()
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

    private val _filter = MutableStateFlow(SearchFilter(
        categoryId = initialCategoryId,
        type = initialType,
        from = initialFrom,
        to = initialTo,
        ledgerId = initialLedgerId
    ))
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
                    _uiState.value = _uiState.value.copy(results = list)
                }
        }
    }

    fun applyInitialFilters(categoryId: Long?, type: Int?, from: Long?, to: Long?, ledgerId: Long?) {
        _filter.value = _filter.value.copy(categoryId = categoryId, type = type, from = from, to = to, ledgerId = ledgerId)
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

    fun clearFilters() {
        _filter.value = SearchFilter()
    }
}
