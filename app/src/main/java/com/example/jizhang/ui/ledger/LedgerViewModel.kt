package com.example.jizhang.ui.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.db.entity.LedgerEntity
import com.example.jizhang.data.repo.LedgerRepo
import com.example.jizhang.di.ServiceLocator
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LedgerUiState(
    val ledgers: List<LedgerEntity> = emptyList()
)

class LedgerViewModel(
    private val ledgerRepo: LedgerRepo = ServiceLocator.ledgerRepo
) : ViewModel() {

    private val _uiState = MutableStateFlow(LedgerUiState())
    val uiState: StateFlow<LedgerUiState> = _uiState.asStateFlow()

    private val _message = MutableSharedFlow<String>()
    val message: SharedFlow<String> = _message.asSharedFlow()

    init {
        loadLedgers()
    }

    private fun loadLedgers() {
        viewModelScope.launch {
            ledgerRepo.allLedgers.collect { list ->
                _uiState.value = LedgerUiState(ledgers = list)
            }
        }
    }

    fun addLedger(name: String, icon: String, colorArgb: Int) {
        viewModelScope.launch {
            ledgerRepo.createLedger(name, icon, colorArgb)
            ServiceLocator.notifyCloudDataChangedIfInitialized()
        }
    }

    fun updateLedger(ledger: LedgerEntity) {
        viewModelScope.launch {
            ledgerRepo.updateLedger(ledger)
            ServiceLocator.notifyCloudDataChangedIfInitialized()
        }
    }

    fun toggleArchive(ledger: LedgerEntity) {
        viewModelScope.launch {
            val targetArchived = !ledger.archived
            val updated = ledgerRepo.archiveLedgerGuarded(ledger.id, targetArchived)
            if (!updated && targetArchived) {
                _message.emit("至少需要保留一个未归档账本")
                return@launch
            }
            if (updated) {
                ServiceLocator.notifyCloudDataChangedIfInitialized()
            }
        }
    }
}
