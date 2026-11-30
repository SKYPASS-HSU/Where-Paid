package com.wherepaid.app.feature.map.online

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wherepaid.app.core.model.KOREA_ZONE
import com.wherepaid.app.core.model.TransactionRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/**
 * S-07 온라인 결제. 지도 홈에서 고른 달의 온라인 목록.
 * [오프라인이에요] → 매칭실패함 + 오프라인 지정 (분석서 2-3). 그 결제는 장소 확인 탭으로 옮겨 간다.
 */
class OnlinePaymentsViewModel(
    private val repository: TransactionRepository,
    month: YearMonth,
    today: () -> LocalDate = { LocalDate.now(KOREA_ZONE) },
) : ViewModel() {
    val state: StateFlow<OnlinePaymentsUiState> = repository.observeMonth(month)
        .map { toOnlinePaymentsUiState(month, it, today()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OnlinePaymentsUiState(month))

    fun markOffline(transactionId: String) = viewModelScope.launch { repository.markOffline(transactionId) }
}
