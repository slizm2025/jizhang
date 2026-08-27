package com.example.jizhang.ui.splash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.repo.RecordRepo
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.util.DateRange
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.YearMonth

data class FluidSplashUiState(
    val yearMonthDisplay: String = "",
    val incomeCents: Long = 0L,
    val expenseCents: Long = 0L,
    val incomeRatio: Float = 0.5f,
    val expenseRatio: Float = 0.5f,
    val quote: String = "致虚极，守静笃；财如流水，盈虚有常。",
    val quoteSub: String = "轻触屏幕 · 踏入茶园"
)

class FluidSplashViewModel(
    private val recordRepo: RecordRepo = ServiceLocator.recordRepo
) : ViewModel() {

    private val _uiState = MutableStateFlow(FluidSplashUiState())
    val uiState: StateFlow<FluidSplashUiState> = _uiState.asStateFlow()

    init {
        loadCurrentMonthStats()
    }

    private fun loadCurrentMonthStats() {
        val nowYm = YearMonth.now(DateRange.zoneId)
        val (from, to) = DateRange.getEpochRange(nowYm)
        val ymDisplay = DateRange.formatYearMonthDisplay(nowYm)

        viewModelScope.launch {
            recordRepo.getSummaryByRange(from, to, null).collect { summary ->
                val inc = summary?.incomeCents ?: 0L
                val exp = summary?.expenseCents ?: 0L
                val total = inc + exp

                val (incRatio, expRatio) = if (total > 0) {
                    val r = (inc.toFloat() / total).coerceIn(0.15f, 0.85f)
                    Pair(r, 1f - r)
                } else {
                    Pair(0.5f, 0.5f)
                }

                val balance = inc - exp
                val (quote, quoteSub) = when {
                    total == 0L -> Pair("清泉初沏，万物待书", "轻触屏幕 · 开启本月记账")
                    inc > 0 && exp == 0L -> Pair("源头活水，清澈充盈", "轻触屏幕 · 踏入茶园")
                    balance > 0 && inc > 0 && (balance.toFloat() / inc) >= 0.5f -> Pair("积水成渊，本月丰盈克制", "轻触屏幕 · 踏入茶园")
                    balance >= 0 -> Pair("流水不腐，收支自得其衡", "轻触屏幕 · 踏入茶园")
                    else -> Pair("泉眼微涸，适时沉淀蓄力", "轻触屏幕 · 踏入茶园")
                }

                _uiState.value = FluidSplashUiState(
                    yearMonthDisplay = ymDisplay,
                    incomeCents = inc,
                    expenseCents = exp,
                    incomeRatio = incRatio,
                    expenseRatio = expRatio,
                    quote = quote,
                    quoteSub = quoteSub
                )
            }
        }
    }
}
