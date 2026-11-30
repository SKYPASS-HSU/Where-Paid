package com.wherepaid.app.core.notification

import com.wherepaid.app.core.model.ParsedPayment
import com.wherepaid.app.core.model.PaymentSource
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * 파싱된 결제/취소 알림을 앱의 결제 파이프라인으로 전달한다.
 */
object NotificationPaymentSource : PaymentSource {

    // 파이프라인이 아직 준비되지 않은 경우에도 이벤트를 보관한다.
    private val paymentChannel =
        Channel<ParsedPayment>(Channel.UNLIMITED)

    override val payments: Flow<ParsedPayment> =
        paymentChannel.receiveAsFlow()

    // 개발용 패널에서 결과를 확인하기 위한 별도 Flow.
    private val debugFlow =
        MutableSharedFlow<ParsedPayment>(
            replay = 0,
            extraBufferCapacity = 16,
        )

    val debugPayments: Flow<ParsedPayment> =
        debugFlow.asSharedFlow()

    // 최근 알림의 중복 수신 방지.
    private val seenKeys = LinkedHashSet<String>()

    internal fun emit(
        payment: ParsedPayment,
        isDebugBuild: Boolean,
    ) {
        synchronized(seenKeys) {
            if (payment.dedupeKey in seenKeys) {
                return
            }

            // 전달에 성공한 경우에만 중복 방지 목록에 등록한다.
            if (paymentChannel.trySend(payment).isFailure) {
                return
            }

            seenKeys.add(payment.dedupeKey)

            if (seenKeys.size > 256) {
                seenKeys.remove(seenKeys.first())
            }

            // Debug 빌드에서만 개발용 화면으로 전달한다.
            if (isDebugBuild) {
                debugFlow.tryEmit(payment)
            }
        }
    }
}