package com.example.jizhang.ui.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.db.entity.TagEntity
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.RecordRepo
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.util.Money
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RecordUiState(
    val editingRecordId: Long? = null,
    val type: Int = RecordType.EXPENSE,
    val amountInput: String = "0",
    val selectedLedgerId: Long = 0,
    val selectedPrimaryCategoryId: Long = 0,
    val selectedCategoryId: Long = 0,
    val occurredAt: Long = System.currentTimeMillis(),
    val note: String = "",
    val selectedTagIds: Set<Long> = emptySet(),
    val ledgers: List<LedgerEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val isSaved: Boolean = false
)

class RecordViewModel(
    private val recordRepo: RecordRepo = ServiceLocator.recordRepo,
    private val ledgerRepo: LedgerRepo = ServiceLocator.ledgerRepo,
    private val categoryRepo: CategoryRepo = ServiceLocator.categoryRepo,
    private val userPreferences: UserPreferences = ServiceLocator.userPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(RecordUiState())
    val uiState: StateFlow<RecordUiState> = _uiState.asStateFlow()

    private val _message = MutableSharedFlow<String>()
    @Volatile private var isSaving = false
    val message: SharedFlow<String> = _message.asSharedFlow()

    /**
     * 初始化任务的句柄。loadRecordForEdit 必须先 join 它，否则两个协程会竞争 _uiState：
     * 若初始化后完成，它会把编辑中记录的分类/账本重置成默认值。
     */
    private val initJob: Job = viewModelScope.launch { loadInitialData() }

    private suspend fun loadInitialData() {
        val ledgers = ledgerRepo.activeLedgers.first()
        val currentLedgerId = userPreferences.currentLedgerId.first() ?: ledgers.firstOrNull()?.id ?: 0L
        val tags = recordRepo.allTags.first()
        val categories = categoryRepo.getCategoriesByType(_uiState.value.type).first()
        val primaryCat = categories.firstOrNull { it.parentId == null }
        val defaultCategory = if (primaryCat != null) {
            categories.firstOrNull { it.parentId == primaryCat.id } ?: primaryCat
        } else {
            categories.firstOrNull()
        }

        _uiState.update {
            it.copy(
                ledgers = ledgers,
                selectedLedgerId = currentLedgerId,
                tags = tags,
                categories = categories,
                selectedPrimaryCategoryId = primaryCat?.id ?: 0L,
                selectedCategoryId = defaultCategory?.id ?: 0L
            )
        }
    }

    fun loadRecordForEdit(recordId: Long) {
        viewModelScope.launch {
            initJob.join()
            val record = recordRepo.getRecordById(recordId) ?: return@launch
            val tags = recordRepo.getTagsForRecordSync(recordId).map { it.id }.toSet()
            val categories = categoryRepo.getCategoriesByType(record.type).first()
            val selectedCat = categories.find { it.id == record.categoryId }
            val primaryId = if (selectedCat?.parentId != null) {
                selectedCat.parentId
            } else {
                selectedCat?.id ?: categories.firstOrNull { it.parentId == null }?.id ?: 0L
            }

            _uiState.update {
                it.copy(
                    editingRecordId = recordId,
                    type = record.type,
                    amountInput = Money.formatCentsPlain(record.amountCents),
                    selectedLedgerId = record.ledgerId,
                    selectedPrimaryCategoryId = primaryId,
                    selectedCategoryId = record.categoryId,
                    occurredAt = record.occurredAt,
                    note = record.note,
                    selectedTagIds = tags,
                    categories = categories
                )
            }
        }
    }

    fun setType(type: Int) {
        viewModelScope.launch {
            val categories = categoryRepo.getCategoriesByType(type).first()
            val primaryCat = categories.firstOrNull { it.parentId == null }
            val defaultCategory = if (primaryCat != null) {
                categories.firstOrNull { it.parentId == primaryCat.id } ?: primaryCat
            } else {
                categories.firstOrNull()
            }
            _uiState.update {
                it.copy(
                    type = type,
                    categories = categories,
                    selectedPrimaryCategoryId = primaryCat?.id ?: 0L,
                    selectedCategoryId = defaultCategory?.id ?: 0L
                )
            }
        }
    }

    fun selectPrimaryCategory(primaryId: Long) {
        val categories = _uiState.value.categories
        val subCategories = categories.filter { it.parentId == primaryId }
        val targetCat = subCategories.firstOrNull() ?: categories.find { it.id == primaryId }
        _uiState.update {
            it.copy(
                selectedPrimaryCategoryId = primaryId,
                selectedCategoryId = targetCat?.id ?: primaryId
            )
        }
    }

    fun setAmountInput(amount: String) {
        _uiState.update { it.copy(amountInput = amount) }
    }

    fun setLedgerId(id: Long) {
        _uiState.update { it.copy(selectedLedgerId = id) }
    }

    fun setCategoryId(id: Long) {
        _uiState.update { it.copy(selectedCategoryId = id) }
    }

    fun setOccurredAt(time: Long) {
        _uiState.update { it.copy(occurredAt = time) }
    }

    fun setNote(note: String) {
        _uiState.update { it.copy(note = note) }
    }

    fun toggleTag(tagId: Long) {
        _uiState.update { state ->
            val updated = state.selectedTagIds.toMutableSet()
            if (updated.contains(tagId)) {
                updated.remove(tagId)
            } else {
                updated.add(tagId)
            }
            state.copy(selectedTagIds = updated)
        }
    }

    fun saveRecord() {
        if (isSaving) return
        val state = _uiState.value
        val amountCents = Money.parseToCents(state.amountInput)
        // 失败时必须给出提示：静默 return 会让人反复点「完成」却不知道发生了什么。
        if (amountCents <= 0) {
            viewModelScope.launch { _message.emit("请输入大于 0 的金额") }
            return
        }
        if (state.selectedCategoryId == 0L) {
            viewModelScope.launch { _message.emit("请选择一个分类") }
            return
        }
        if (state.selectedLedgerId == 0L) {
            viewModelScope.launch { _message.emit("请选择一个账本") }
            return
        }

        isSaving = true
        viewModelScope.launch {
            try {
                if (state.editingRecordId != null) {
                recordRepo.updateRecord(
                    recordId = state.editingRecordId,
                    ledgerId = state.selectedLedgerId,
                    categoryId = state.selectedCategoryId,
                    amountCents = amountCents,
                    type = state.type,
                    occurredAt = state.occurredAt,
                    note = state.note,
                    imagePath = null,
                    tagIds = state.selectedTagIds.toList()
                )
            } else {
                recordRepo.insertRecord(
                    ledgerId = state.selectedLedgerId,
                    categoryId = state.selectedCategoryId,
                    amountCents = amountCents,
                    type = state.type,
                    occurredAt = state.occurredAt,
                    note = state.note,
                    imagePath = null,
                    tagIds = state.selectedTagIds.toList()
                )
            }
                _uiState.update { it.copy(isSaved = true) }
            } finally {
                isSaving = false
            }
        }
    }
}
