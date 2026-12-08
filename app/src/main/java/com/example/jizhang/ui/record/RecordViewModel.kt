package com.example.jizhang.ui.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.datastore.UserPreferences
import com.example.jizhang.data.db.entity.AccountEntity
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.db.entity.RecordEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.db.entity.TagEntity
import com.example.jizhang.data.repo.AccountRepo
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.data.repo.RecordRepo
import com.example.jizhang.data.repo.RecordUpdateResult
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.ui.common.evaluateSimpleExpression
import com.example.jizhang.util.DateRange
import com.example.jizhang.util.Money
import com.example.jizhang.util.LedgerSelection
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CancellationException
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

sealed interface RecordEditConflict {
    data object Deleted : RecordEditConflict
    data object ModifiedExternally : RecordEditConflict
}

data class RecordUiState(
    val editingRecordId: Long? = null,
    val type: Int = RecordType.EXPENSE,
    val amountInput: String = "0",
    val selectedLedgerId: Long = 0,
    val selectedPrimaryCategoryId: Long = 0,
    val selectedCategoryId: Long = 0,
    val occurredAt: Long = System.currentTimeMillis(),
    val note: String = "",
    val imagePath: String? = null,
    val selectedTagIds: Set<Long> = emptySet(),
    val ledgers: List<LedgerEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val accountModeEnabled: Boolean = false,
    val accounts: List<AccountEntity> = emptyList(),
    val selectedAccountId: Long? = null,
    val editingLegacyUnassignedAccount: Boolean = false,
    val editConflict: RecordEditConflict? = null,
    val isSaved: Boolean = false,
    val isLoading: Boolean = true
)

class RecordViewModel(
    private val recordRepo: RecordRepo = ServiceLocator.recordRepo,
    private val ledgerRepo: LedgerRepo = ServiceLocator.ledgerRepo,
    private val categoryRepo: CategoryRepo = ServiceLocator.categoryRepo,
    private val userPreferences: UserPreferences = ServiceLocator.userPreferences,
    private val accountRepo: AccountRepo = ServiceLocator.accountRepo
) : ViewModel() {

    private val _uiState = MutableStateFlow(RecordUiState())
    val uiState: StateFlow<RecordUiState> = _uiState.asStateFlow()

    private val _message = MutableSharedFlow<String>(extraBufferCapacity = 8)
    @Volatile private var isSaving = false
    val message: SharedFlow<String> = _message.asSharedFlow()
    private var originalRecord: RecordEntity? = null
    private var originalTagIds: Set<Long>? = null
    private var typeJob: Job? = null
    private var typeGeneration = 0L
    private var initialDateApplied = false
    private var initialAccountApplied = false
    private var pendingInitialAccountId: Long? = null

    /**
     * 初始化任务的句柄。loadRecordForEdit 必须先 join 它，否则两个协程会竞争 _uiState：
     * 若初始化后完成，它会把编辑中记录的分类/账本重置成默认值。
     */
    private val initJob: Job = viewModelScope.launch { loadInitialData() }

    private suspend fun loadInitialData() {
        val ledgers = ledgerRepo.activeLedgers.first()
        val currentLedgerId = LedgerSelection.forNewRecord(userPreferences.currentLedgerId.first(), ledgers)
        val tags = recordRepo.allTags.first()
        val categories = RecordFormOptions.categories(categoryRepo.allCategories.first(), _uiState.value.type)
        val defaultCategory = RecordFormOptions.defaultCategory(categories)
        val accountModeEnabled = userPreferences.accountModeEnabled.first()
        val activeAccounts = accountRepo.activeAccounts.first()
        val lastUsedAccountId = userPreferences.lastUsedAccountId.first()
        val defaultAccountId = if (!accountModeEnabled) {
            null
        } else {
            pendingInitialAccountId?.takeIf { id -> activeAccounts.any { it.id == id } }
                ?: lastUsedAccountId?.takeIf { id -> activeAccounts.any { it.id == id } }
                ?: activeAccounts.firstOrNull()?.id
        }

        _uiState.update {
            it.copy(
                ledgers = ledgers,
                selectedLedgerId = currentLedgerId,
                tags = tags,
                categories = categories,
                selectedPrimaryCategoryId = defaultCategory?.parentId ?: defaultCategory?.id ?: 0L,
                selectedCategoryId = defaultCategory?.id ?: 0L,
                accountModeEnabled = accountModeEnabled,
                accounts = activeAccounts,
                selectedAccountId = if (it.editingRecordId != null) it.selectedAccountId else defaultAccountId,
                isLoading = it.editingRecordId != null
            )
        }
    }

    fun setInitialAccountId(accountId: Long) {
        if (initialAccountApplied || _uiState.value.editingRecordId != null) return
        initialAccountApplied = true
        pendingInitialAccountId = accountId
        val state = _uiState.value
        if (state.accountModeEnabled && state.accounts.any { it.id == accountId }) {
            _uiState.update { it.copy(selectedAccountId = accountId) }
        }
    }

    fun loadRecordForEdit(recordId: Long, forceReload: Boolean = false) {
        if (!forceReload && _uiState.value.editingRecordId == recordId) return
        _uiState.update { it.copy(editingRecordId = recordId, editConflict = null, isLoading = true) }
        viewModelScope.launch {
            initJob.join()
            val record = recordRepo.getRecordById(recordId)
            if (record == null) {
                _uiState.update { it.copy(isLoading = false, editConflict = RecordEditConflict.Deleted) }
                _message.emit("记录已不存在，请返回列表")
                return@launch
            }
            originalRecord = record
            val tags = recordRepo.getTagsForRecordSync(recordId).map { it.id }.toSet()
            originalTagIds = tags
            val categories = RecordFormOptions.categories(categoryRepo.allCategories.first(), record.type, record.categoryId)
            val ledgers = ledgerRepo.allLedgers.first().filter { !it.archived || it.id == record.ledgerId }
            val accounts = accountRepo.allAccounts.first().filter { !it.archived || it.id == record.accountId }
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
                    imagePath = record.imagePath,
                    selectedTagIds = tags,
                    categories = categories,
                    ledgers = ledgers,
                    accounts = accounts,
                    selectedAccountId = record.accountId,
                    editingLegacyUnassignedAccount = record.type != RecordType.EXCLUDE && record.accountId == null,
                    editConflict = null,
                    isLoading = false
                )
            }
        }
    }

    fun reloadEditingRecord() {
        val id = _uiState.value.editingRecordId ?: return
        loadRecordForEdit(id, forceReload = true)
    }

    fun dismissEditConflict() {
        _uiState.update { it.copy(editConflict = null) }
    }

    fun setType(type: Int) {
        typeJob?.cancel()
        val generation = ++typeGeneration
        _uiState.update { it.copy(isLoading = true) }
        typeJob = viewModelScope.launch {
            try {
                val retainedId = originalRecord?.takeIf { it.type == type }?.categoryId
                val categories = RecordFormOptions.categories(categoryRepo.allCategories.first(), type, retainedId)
                val defaultCategory = categories.find { it.id == _uiState.value.selectedCategoryId }
                    ?: RecordFormOptions.defaultCategory(categories)
                val current = _uiState.value
                val shouldPreselectAccount = type != RecordType.EXCLUDE &&
                    current.accountModeEnabled &&
                    current.selectedAccountId == null &&
                    !(current.editingRecordId != null && current.editingLegacyUnassignedAccount)
                val preselectedAccountId = if (shouldPreselectAccount) {
                    val activeAccounts = current.accounts.filter { !it.archived }
                    val lastUsed = userPreferences.lastUsedAccountId.first()
                    lastUsed?.takeIf { id -> activeAccounts.any { it.id == id } }
                        ?: activeAccounts.firstOrNull()?.id
                } else {
                    current.selectedAccountId
                }
                if (typeGeneration != generation) return@launch
                _uiState.update {
                    it.copy(
                        type = type,
                        categories = categories,
                        selectedPrimaryCategoryId = defaultCategory?.parentId ?: defaultCategory?.id ?: 0L,
                        selectedCategoryId = defaultCategory?.id ?: 0L,
                        selectedAccountId = if (it.selectedAccountId == null) preselectedAccountId else it.selectedAccountId,
                        isLoading = false
                    )
                }
            } finally {
                if (typeGeneration == generation) {
                    _uiState.update { it.copy(isLoading = false) }
                }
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

    fun setAccountId(id: Long?) {
        _uiState.update { it.copy(selectedAccountId = id) }
    }

    fun setCategoryId(id: Long) {
        _uiState.update { it.copy(selectedCategoryId = id) }
    }

    fun setOccurredAt(time: Long) {
        _uiState.update { it.copy(occurredAt = time) }
    }

    fun setOccurredDateTime(date: LocalDate, time: LocalTime) {
        val millis = date.atTime(time).atZone(DateRange.zoneId).toInstant().toEpochMilli()
        _uiState.update { it.copy(occurredAt = millis) }
    }

    fun setInitialDateEpochDay(epochDay: Long) {
        if (initialDateApplied || _uiState.value.editingRecordId != null) return
        val date = LocalDate.ofEpochDay(epochDay)
        val today = LocalDate.now(DateRange.zoneId)
        val millis = if (date == today) {
            System.currentTimeMillis()
        } else {
            date.atTime(LocalTime.of(12, 0)).atZone(DateRange.zoneId).toInstant().toEpochMilli()
        }
        initialDateApplied = true
        _uiState.update { it.copy(occurredAt = millis) }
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
        if (state.isLoading || state.isSaved) return
        val evaluatedInput = evaluateSimpleExpression(state.amountInput)
        val parsedAmountCents = Money.parseToCentsOrNull(evaluatedInput)
        if (parsedAmountCents == null) {
            viewModelScope.launch { _message.emit("金额超出允许范围，请重新输入") }
            return
        }
        val amountCents = parsedAmountCents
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
        val requiresAccount = state.accountModeEnabled &&
            state.type != RecordType.EXCLUDE &&
            !(state.editingRecordId != null && state.editingLegacyUnassignedAccount)
        if (requiresAccount && state.selectedAccountId == null) {
            viewModelScope.launch { _message.emit("请选择一个账户") }
            return
        }

        isSaving = true
        viewModelScope.launch {
            try {
                val ledger = ledgerRepo.getLedgerById(state.selectedLedgerId)
                val retainingOriginalLedger = originalRecord?.ledgerId == state.selectedLedgerId
                if (ledger == null || (ledger.archived && !retainingOriginalLedger)) {
                    _message.emit("该账本已归档或不存在，请选择其他账本")
                    return@launch
                }
                val category = categoryRepo.getCategoryById(state.selectedCategoryId)
                if (category == null || (category.hidden && originalRecord?.categoryId != category.id)) {
                    _message.emit("该分类已隐藏或不存在，请选择其他分类")
                    return@launch
                }
                val categoryCompatible = RecordType.acceptsCategory(state.type, category.type) ||
                    (state.type == RecordType.EXCLUDE && originalRecord?.categoryId == category.id)
                if (!categoryCompatible) {
                    _message.emit("所选分类与当前收支类型不匹配，请重新选择")
                    return@launch
                }
                val resolvedAccountId: Long? = if (!state.accountModeEnabled) {
                    null
                } else if (state.type == RecordType.EXCLUDE) {
                    null
                } else {
                    val acctId = state.selectedAccountId
                    if (acctId != null) {
                        val acct = accountRepo.getAccountById(acctId)
                        val retainingOriginalAccount = originalRecord?.accountId == acctId
                        if (acct == null || (acct.archived && !retainingOriginalAccount)) {
                            _message.emit("该账户已归档或不存在，请选择其他账户")
                            return@launch
                        }
                        acctId
                    } else {
                        null
                    }
                }
                if (state.editingRecordId != null) {
                    val result = recordRepo.updateRecord(
                        recordId = state.editingRecordId,
                        ledgerId = state.selectedLedgerId,
                        categoryId = state.selectedCategoryId,
                        amountCents = amountCents,
                        type = state.type,
                        occurredAt = state.occurredAt,
                        note = state.note,
                        imagePath = state.imagePath,
                        tagIds = state.selectedTagIds.toList(),
                        accountId = resolvedAccountId,
                        preserveExistingAccount = !state.accountModeEnabled && state.type != RecordType.EXCLUDE,
                        expectedOriginal = originalRecord,
                        expectedTagIds = originalTagIds
                    )
                    when (result) {
                        RecordUpdateResult.Updated -> Unit
                        RecordUpdateResult.NotFound -> {
                            _uiState.update { it.copy(editConflict = RecordEditConflict.Deleted) }
                            _message.emit("原记录已被删除，未能保存修改")
                            return@launch
                        }
                        is RecordUpdateResult.Conflict -> {
                            _uiState.update { it.copy(editConflict = RecordEditConflict.ModifiedExternally) }
                            _message.emit("该记录已被云同步或其他操作修改，请刷新核对后再保存")
                            return@launch
                        }
                    }
                } else {
                    recordRepo.insertRecord(
                        ledgerId = state.selectedLedgerId,
                        categoryId = state.selectedCategoryId,
                        amountCents = amountCents,
                        type = state.type,
                        occurredAt = state.occurredAt,
                        note = state.note,
                        imagePath = state.imagePath,
                        tagIds = state.selectedTagIds.toList(),
                        accountId = resolvedAccountId
                    )
                }
                _uiState.update { it.copy(isSaved = true) }
                ServiceLocator.notifyCloudDataChangedIfInitialized()
                if (state.accountModeEnabled && resolvedAccountId != null) {
                    val savedAcct = accountRepo.getAccountById(resolvedAccountId)
                    if (savedAcct != null && !savedAcct.archived) {
                        userPreferences.setLastUsedAccountId(resolvedAccountId)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.emit(if (_uiState.value.isSaved) "流水已保存，更新偏好失败: ${e.message}" else "保存失败: ${e.message}")
            } finally {
                isSaving = false
            }
        }
    }
}
