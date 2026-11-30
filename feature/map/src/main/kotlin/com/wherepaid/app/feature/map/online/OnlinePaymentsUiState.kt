package com.wherepaid.app.feature.map.online

import com.wherepaid.app.core.designsystem.format.formatShortDateTime
import com.wherepaid.app.core.designsystem.format.formatWon
import com.wherepaid.app.core.model.PlaceStatus
import com.wherepaid.app.core.model.Transaction
import java.time.LocalDate
import java.time.YearMonth

/** S-07 온라인 결제가 그리는 것. */
data class OnlinePaymentsUiState(
    val month: YearMonth,
    val loading: Boolean = true,
    /** "88,900원" 취소 반영 */
    val total: String = "0원",
    val items: List<OnlinePaymentItem> = emptyList(),
) {
    val isEmpty: Boolean get() = !loading && items.isEmpty()
}

data class OnlinePaymentItem(
    val id: String,
    val merchant: String,
    /** "32,400원" */
    val amount: String,
    /** "10.10 22:14 · 하나체크" */
    val detail: String,
)

/** 고른 달의 온라인 결제 (분석서 1-6 "온라인 목록"). 최근 결제가 먼저. */
fun toOnlinePaymentsUiState(month: YearMonth, monthTransactions: List<Transaction>, today: LocalDate): OnlinePaymentsUiState {
    val online = monthTransactions.filter { it.status == PlaceStatus.ONLINE }.sortedByDescending { it.paidAt }
    return OnlinePaymentsUiState(
        month = month,
        loading = false,
        total = formatWon(online.sumOf { it.netAmount }),
        items = online.map { tx ->
            OnlinePaymentItem(
                id = tx.id,
                merchant = tx.merchantRaw,
                amount = formatWon(tx.netAmount),
                detail = listOfNotNull(formatShortDateTime(tx.paidAt, today), tx.cardName).joinToString(" · "),
            )
        },
    )
}
