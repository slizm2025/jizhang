package com.example.jizhang.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.db.dao.AccountWithBalance
import com.example.jizhang.data.db.entity.AccountEntity
import com.example.jizhang.data.repo.AccountDeleteResult
import com.example.jizhang.data.repo.AccountRepo
import com.example.jizhang.di.ServiceLocator
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccountListUiState(
    val activeAccounts: List<AccountWithBalance> = emptyList(),
    val archivedAccounts: List<AccountWithBalance> = emptyList(),
    val totalAssetsCents: Long = 0L,
    val excludedAssetsCents: Long = 0L,
    val includedActiveCount: Int = 0,
    val isLoading: Boolean = true
)

class AccountViewModel(
    private val accountRepo: AccountRepo = ServiceLocator.accountRepo
) : ViewModel() {

    private val _uiState = MutableStateFlow(AccountListUiState())
    val uiState: StateFlow<AccountListUiState> = _uiState.asStateFlow()

    private val _message = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val message: SharedFlow<String> = _message.asSharedFlow()

    init {
        viewModelScope.launch {
            accountRepo.allAccountsWithBalance.collect { all ->
                val active = all.filter { !it.account.archived }
                val archived = all.filter { it.account.archived }
                val included = active.filter { it.account.includeInTotal }
                val excluded = active.filter { !it.account.includeInTotal }
                _uiState.update {
                    it.copy(
                        activeAccounts = active,
                        archivedAccounts = archived,
                        totalAssetsCents = included.sumOf { item -> item.balanceCents },
                        excludedAssetsCents = excluded.sumOf { item -> item.balanceCents },
                        includedActiveCount = included.size,
                        isLoading = false
                    )
                }
            }
        }
    }

    fun createAccount(
        name: String,
        icon: String,
        colorArgb: Int,
        initialBalanceCents: Long,
        includeInTotal: Boolean
    ) {
        viewModelScope.launch {
            runCatching {
                accountRepo.createAccount(
                    name = name,
                    icon = icon,
                    colorArgb = colorArgb,
                    initialBalanceCents = initialBalanceCents,
                    includeInTotal = includeInTotal
                )
            }.onSuccess {
                _message.emit("已添加账户「${name.trim()}」")
            }.onFailure {
                _message.emit(it.message ?: "创建账户失败")
            }
        }
    }

    fun updateAccount(account: AccountEntity) {
        viewModelScope.launch {
            runCatching {
                accountRepo.updateAccount(account)
            }.onSuccess {
                _message.emit("已更新账户「${account.name.trim()}」")
            }.onFailure {
                _message.emit(it.message ?: "更新账户失败")
            }
        }
    }

    fun toggleArchive(account: AccountEntity) {
        viewModelScope.launch {
            val targetArchived = !account.archived
            val ok = accountRepo.archiveAccountGuarded(account.id, targetArchived)
            if (ok) {
                _message.emit(if (targetArchived) "已归档账户「${account.name}」" else "已恢复账户「${account.name}」")
            } else {
                _message.emit("开启账户模式时至少需要保留一个活跃账户")
            }
        }
    }

    fun deleteAccount(account: AccountEntity) {
        viewModelScope.launch {
            when (accountRepo.deleteAccountIfUnused(account.id)) {
                AccountDeleteResult.DELETED -> _message.emit("已删除账户「${account.name}」")
                AccountDeleteResult.HAS_REFERENCES -> _message.emit("该账户已有历史流水或转账记录，请改用「归档」保留历史")
                AccountDeleteResult.LAST_ACTIVE_ACCOUNT -> _message.emit("至少需要保留一个活跃账户")
                AccountDeleteResult.NOT_FOUND -> _message.emit("账户不存在")
            }
        }
    }

    fun saveTransfer(
        transferId: Long? = null,
        fromAccountId: Long,
        toAccountId: Long,
        amountCents: Long,
        feeCents: Long,
        occurredAt: Long,
        note: String
    ) {
        viewModelScope.launch {
            runCatching {
                if (transferId == null) {
                    accountRepo.createTransfer(
                        fromAccountId = fromAccountId,
                        toAccountId = toAccountId,
                        amountCents = amountCents,
                        feeCents = feeCents,
                        occurredAt = occurredAt,
                        note = note
                    )
                } else {
                    accountRepo.updateTransfer(
                        transferId = transferId,
                        fromAccountId = fromAccountId,
                        toAccountId = toAccountId,
                        amountCents = amountCents,
                        feeCents = feeCents,
                        occurredAt = occurredAt,
                        note = note
                    )
                }
            }.onSuccess {
                _message.emit(if (transferId == null) "转账成功" else "已更新转账记录")
            }.onFailure {
                _message.emit(it.message ?: "转账失败")
            }
        }
    }

    fun deleteTransfer(transferId: Long) {
        viewModelScope.launch {
            runCatching {
                accountRepo.deleteTransfer(transferId)
            }.onSuccess {
                _message.emit("已删除转账记录")
            }.onFailure {
                _message.emit(it.message ?: "删除转账失败")
            }
        }
    }

    fun calibrateBalance(accountId: Long, targetBalanceCents: Long, note: String) {
        viewModelScope.launch {
            runCatching {
                accountRepo.calibrateBalance(
                    accountId = accountId,
                    targetBalanceCents = targetBalanceCents,
                    note = note
                )
            }.onSuccess { delta ->
                if (delta == 0L) {
                    _message.emit("余额已一致，无需校准")
                } else {
                    _message.emit("余额已校准")
                }
            }.onFailure {
                _message.emit(it.message ?: "余额校准失败")
            }
        }
    }
}
