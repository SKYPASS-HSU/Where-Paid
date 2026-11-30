package com.wherepaid.app.feature.report

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wherepaid.app.core.model.KOREA_ZONE
import com.wherepaid.app.core.model.MonthlyReportRequest
import com.wherepaid.app.core.model.MonthlyReportRules
import com.wherepaid.app.core.model.ReportResult
import com.wherepaid.app.core.model.ReportWriter
import com.wherepaid.app.core.model.Transaction
import com.wherepaid.app.core.model.TransactionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.YearMonth

/**
 * S-08 월간 리포트. 처음에는 지난달을 보여 준다 (이번 달 리포트는 다음 달 1일에 온다).
 *
 * 칭호·요약은 [ReportWriter]에 월 집계([MonthlyReportRules.request])만 보내 받는다 (NFR-03).
 * 같은 집계로는 다시 부르지 않고, 실패하면 [retry]로만 다시 부른다. 결제가 없는 달은 부르지 않는다.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReportViewModel(
    private val repository: TransactionRepository,
    private val writer: ReportWriter,
    /** 리포트를 본 달. 지도 홈의 "리포트가 도착했어요" 배너를 끈다. */
    private val onSeen: (YearMonth) -> Unit = {},
    today: () -> LocalDate = { LocalDate.now(KOREA_ZONE) },
) : ViewModel() {
    private val thisMonth = YearMonth.from(today())
    private val month = MutableStateFlow(ReportRules.latestMonth(thisMonth))
    private val retries = MutableStateFlow(0)

    private val data = month
        .onEach(onSeen)
        .flatMapLatest { m ->
            combine(repository.observeMonth(m), repository.observeMonth(m.minusMonths(1))) { current, previous ->
                MonthData(m, current, previous)
            }
        }
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    private val summary = combine(
        data.map { it.month to it.request() }.distinctUntilChanged(),
        retries,
    ) { request, _ -> request }
        .flatMapLatest { (m, request) ->
            if (request == null) {
                flowOf<Pair<YearMonth, ReportResult?>>(m to null)
            } else {
                flow<Pair<YearMonth, ReportResult?>> {
                    emit(m to null)
                    emit(m to writer.write(request))
                }
            }
        }

    val state: StateFlow<ReportUiState> = combine(data, summary) { d, (summaryMonth, result) ->
        val summaryState = when {
            d.current.isEmpty() -> SummaryState.None
            summaryMonth != d.month || result == null -> SummaryState.Loading
            else -> ReportRules.summaryOf(result, d.current)
        }
        toReportUiState(d.month, thisMonth, d.current, summaryState)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReportUiState(month.value))

    fun previousMonth() = month.update { if (it > ReportRules.earliestMonth(thisMonth)) it.minusMonths(1) else it }

    fun nextMonth() = month.update { if (it < ReportRules.latestMonth(thisMonth)) it.plusMonths(1) else it }

    /** 요약 오류 카드의 [다시 시도]. */
    fun retry() = retries.update { it + 1 }

    private data class MonthData(val month: YearMonth, val current: List<Transaction>, val previous: List<Transaction>) {
        fun request(): MonthlyReportRequest? =
            if (current.isEmpty()) null else MonthlyReportRules.request(month, current, previous)
    }
}
