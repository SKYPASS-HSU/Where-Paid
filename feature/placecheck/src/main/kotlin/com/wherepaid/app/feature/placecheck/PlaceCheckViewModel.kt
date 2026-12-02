package com.wherepaid.app.feature.placecheck

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wherepaid.app.core.model.KOREA_ZONE
import com.wherepaid.app.core.model.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth

/**
 * S-05 장소 확인. 저장소의 장소 확인 대상과 네트워크 상태를 화면 상태로 합친다. 기기 DB만 쓰므로 오프라인에서도 동작한다.
 * [month](지도에서 고른 달, 기본 이번 달)의 결제만 보여 준다.
 */
class PlaceCheckViewModel(
    repository: TransactionRepository,
    isOnline: Flow<Boolean>,
    today: () -> LocalDate = { LocalDate.now(KOREA_ZONE) },
    month: Flow<YearMonth> = flowOf(YearMonth.now(KOREA_ZONE)),
) : ViewModel() {
    val state: StateFlow<PlaceCheckUiState> =
        combine(repository.observeNeedsPlace(), isOnline, month) { transactions, online, m ->
            toPlaceCheckUiState(transactions, online, today(), m)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlaceCheckUiState())
}
