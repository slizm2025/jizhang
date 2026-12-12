package com.example.jizhang.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.db.dao.AccountWithBalance
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags
import com.example.jizhang.data.db.dao.TransferWithAccountNames
import com.example.jizhang.data.db.entity.AccountAdjustmentEntity
import com.example.jizhang.data.db.entity.AccountEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.repo.AccountDeleteResult
import com.example.jizhang.data.repo.AccountRepo
import com.example.jizhang.data.repo.RecordRepo
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.util.DateRange
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import java.time.YearMonth

sealed class AccountTimelineItem(
    val stableKey: String,
    val occurredAt: Long
) {
    data class RecordItem(val record: RecordWithCategoryAndTags) :
        AccountTimelineItem("rec_${record.id}", record.occurredAt)

    data class TransferItem(
        val transfer: TransferWithAccountNames,
        val isIncoming: Boolean
    ) : AccountTimelineItem("tr_${transfer.id}", transfer.occurredAt)

    data class AdjustmentItem(val adjustment: AccountAdjustmentEntity) :
        AccountTimelineItem("adj_${adjustment.id}", adjustment.occurredAt)
}

data class AccountDayGroup(
    val dateKey: String,
    val dateStr: String,
    val dayOfWeekStr: String,
    val items: List<AccountTimelineItem>
)

data class AccountDetailUiState(
    val accountWithBalance: AccountWithBalance? = null,
    val allActiveAccounts: List<AccountWithBalance> = emptyList(),
    val allAccounts: List<AccountWithBalance> = emptyList(),
    val dayGroups: List<AccountDayGroup> = emptyList(),
    val monthInflowCents: Long = 0L,
    val monthOutflowCents: Long = 0L,
    val totalItemCount: Int = 0,
    val isLoading: Boolean = true,
    val isDeleted: Boolean = false
)

class AccountDetailViewModel(
    private val accountId: Long,
    private val accountRepo: AccountRepo = ServiceLocator.accountRepo,
    private val recordRepo: RecordRepo = ServiceLocator.recordRepo,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    private val _isDeleted = MutableStateFlow(false)
    private val _uiState = MutableStateFlow(AccountDetailUiState())
    val uiState: StateFlow<AccountDetailUiState> = _uiState.asStateFlow()

    private val _message = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val message: SharedFlow<String> = _message.asSharedFlow()

    init {
        viewModelScope.launch {
            combine(
                accountRepo.allAccountsWithBalance,
                recordRepo.getRecordsByAccount(accountId),
                accountRepo.getTransfersForAccount(accountId),
                accountRepo.getAdjustmentsForAccount(accountId),
                _isDeleted
            ) { allAccounts, records, transfers, adjustments, isDeleted ->
                val accountWithBalance = allAccounts.find { it.account.id == accountId }
                val nowMillis = nowProvider()
                val currentMonth = YearMonth.from(DateRange.toLocalDate(nowMillis))
                val (monthStart, monthEnd) = DateRange.getMonthRange(currentMonth)
                var monthIn = 0L
                var monthOut = 0L

                val timeline = buildList<AccountTimelineItem>(records.size + transfers.size + adjustments.size) {
                    for (r in records) {
                        add(AccountTimelineItem.RecordItem(r))
                        if (r.occurredAt >= monthStart && r.occurredAt < monthEnd && r.occurredAt <= nowMillis) {
                            when (r.type) {
                                RecordType.INCOME -> monthIn += r.amountCents
                                RecordType.EXPENSE -> monthOut += r.amountCents
                            }
                        }
                    }
                    for (t in transfers) {
                        val incoming = t.toAccountId == accountId
                        add(AccountTimelineItem.TransferItem(t, isIncoming = incoming))
                        if (t.occurredAt >= monthStart && t.occurredAt < monthEnd && t.occurredAt <= nowMillis) {
                            if (incoming) {
                                monthIn += t.amountCents
                            } else {
                                monthOut += t.amountCents + t.feeCents
                            }
                        }
                    }
                    for (a in adjustments) {
                        add(AccountTimelineItem.AdjustmentItem(a))
                    }
                }.sortedWith(compareByDescending<AccountTimelineItem> { it.occurredAt }.thenByDescending { it.stableKey })

                val groups = timeline
                    .groupBy { DateRange.formatDate(it.occurredAt) }
                    .map { (dateKey, dayItems) ->
                        val sampleTs = dayItems.first().occurredAt
                        val localDate = DateRange.toLocalDate(sampleTs)
                        AccountDayGroup(
                            dateKey = dateKey,
                            dateStr = "${localDate.monthValue}月${localDate.dayOfMonth}日",
                            dayOfWeekStr = DateRange.dayOfWeekShort(sampleTs),
                            items = dayItems
                        )
                    }

                AccountDetailUiState(
                    accountWithBalance = accountWithBalance,
                    allActiveAccounts = allAccounts.filter { !it.account.archived },
                    allAccounts = allAccounts,
                    dayGroups = groups,
                    monthInflowCents = monthIn,
                    monthOutflowCents = monthOut,
                    totalItemCount = timeline.size,
                    isLoading = false,
                    isDeleted = isDeleted
                )
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    fun updateAccount(account: AccountEntity) {
        viewModelScope.launch {
            runCatching { accountRepo.updateAccount(account) }
                .onSuccess { _message.emit("已更新账户信息") }
                .onFailure { _message.emit(it.message ?: "更新失败") }
        }
    }

    fun toggleArchive(account: AccountEntity) {
        viewModelScope.launch {
            val target = !account.archived
            val ok = accountRepo.archiveAccountGuarded(account.id, target)
            if (ok) {
                _message.emit(if (target) "已归档账户" else "已恢复账户")
            } else {
                _message.emit("至少需要保留一个活跃账户")
            }
        }
    }

    fun deleteAccount(account: AccountEntity) {
        viewModelScope.launch {
            when (accountRepo.deleteAccountIfUnused(account.id)) {
                AccountDeleteResult.DELETED -> {
                    _isDeleted.value = true
                    _message.emit("已删除账户「${account.name}」")
                    _uiState.update { it.copy(isDeleted = true) }
                }
                AccountDeleteResult.HAS_REFERENCES -> _message.emit("该账户有历史记录，或被周期账单、身份设置引用。请先解除引用或改用「归档」")
                AccountDeleteResult.LAST_ACTIVE_ACCOUNT -> _message.emit("至少需要保留一个活跃账户")
                AccountDeleteResult.NOT_FOUND -> _message.emit("账户不存在")
            }
        }
    }

    fun calibrateBalance(targetBalanceCents: Long, note: String) {
        viewModelScope.launch {
            runCatching {
                accountRepo.calibrateBalance(accountId, targetBalanceCents, note = note)
            }.onSuccess { delta ->
                _message.emit(if (delta == 0L) "余额已一致，无需校准" else "余额已校准")
            }.onFailure {
                _message.emit(it.message ?: "校准失败")
            }
        }
    }

    fun deleteAdjustment(adjustmentId: Long) {
        viewModelScope.launch {
            runCatching { accountRepo.deleteAdjustment(adjustmentId) }
                .onSuccess { _message.emit("已撤销该笔余额校准") }
                .onFailure { _message.emit(it.message ?: "撤销失败") }
        }
    }

    fun refreshBalances() {
        accountRepo.refreshBalances()
    }

    suspend fun saveTransfer(
        transferId: Long? = null,
        fromAccountId: Long,
        toAccountId: Long,
        amountCents: Long,
        feeCents: Long,
        occurredAt: Long,
        note: String, expected: TransferWithAccountNames? = null
    ) = viewModelScope.async {
        accountRepo.saveTransfer(transferId, fromAccountId, toAccountId, amountCents, feeCents, occurredAt, note, expected)
        _message.emit(if (transferId == null) "转账成功" else "已更新转账记录")
    }.await()

    suspend fun deleteTransfer(expected: TransferWithAccountNames) = viewModelScope.async {
        accountRepo.deleteTransfer(expected)
        _message.emit("已删除转账记录")
    }.await()

    class Factory(private val accountId: Long) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AccountDetailViewModel(accountId) as T
        }
    }
}
