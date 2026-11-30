package com.wherepaid.app.core.notification

import com.wherepaid.app.core.model.ParsedPayment
import com.wherepaid.app.core.model.PaymentKind
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

class NotificationPaymentSourceTest {

    @Test
    fun paymentsAreBufferedAndDeduplicated() = runBlocking {
        val first = ParsedPayment(
            kind = PaymentKind.PAYMENT,
            amount = 10000L,
            cardName = "테스트카드",
            merchant = "테스트매장",
            payType = "일시불",
            receivedAt = System.currentTimeMillis(),
            dedupeKey = UUID.randomUUID().toString(),
        )

        // 같은 매장, 같은 금액의 별도 결제
        val second = first.copy(
            dedupeKey = UUID.randomUUID().toString(),
        )

        // 구독자가 없는 상태에서 결제 전달
        NotificationPaymentSource.emit(first, false)

        // 동일한 알림 재전달 (중복)
        NotificationPaymentSource.emit(first, false)

        // 별개의 결제 전달
        NotificationPaymentSource.emit(second, false)

        // 나중에 구독을 시작해도 결제를 받을 수 있어야 한다.
        val received = withTimeout(3000L) {
            NotificationPaymentSource.payments
                .take(2)
                .toList()
        }

        assertEquals(listOf(first, second), received)
    }
}