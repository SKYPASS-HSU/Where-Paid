package com.wherepaid.app.pipeline

import com.wherepaid.app.core.model.LocationProvider
import com.wherepaid.app.core.model.LocationResult
import com.wherepaid.app.core.model.ParsedPayment
import com.wherepaid.app.core.model.PaymentKind
import com.wherepaid.app.core.model.PaymentSource
import com.wherepaid.app.core.model.PlaceResolver
import com.wherepaid.app.core.model.PlaceStatus
import com.wherepaid.app.core.model.Transaction
import com.wherepaid.app.core.model.TransactionRepository
import com.wherepaid.app.core.model.UnmatchedReason
import com.wherepaid.app.core.model.UserDesignation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * 결제 알림 → 위치 1회 측정 → 저장 → 장소 판정 (분석서 FR-01, FR-02, 오프라인 동작 4-2).
 *
 * 판정 순서표 (FR-02):
 * 1. 사용자 지정: 이 가맹점을 [온라인 결제예요]로 정했으면 온라인 (위치를 재지 않는다)
 * 2. PG사 리스트: 결제대행사 가맹점명이면 온라인 (위치를 재지 않는다)
 * 3. 위치 신뢰: 측정 실패 → 매칭실패함(위치를 못 받았어요), 오차 100 m 초과·인터넷 재연결 2분 안 → 매칭실패함
 * 4. 학습기록: 사용자가 이 가맹점명으로 고른 매장이 있으면 그 매장
 * 5. 별칭사전 + 반경 300 m 검색 ([PlaceResolver.resolve]): 1곳 지도 핀, 2곳+ 느낌표 핀, 0곳 매칭실패함,
 *    인터넷 오류면 매칭 대기로 두고 인터넷이 돌아오면 다시 찾는다 ([researchPending])
 *
 * 취소 알림은 원래 결제에 붙이고, 결제 실패 알림은 기록하지 않는다.
 * 알림 대기열([PaymentSource.payments])은 한 곳에서만 받아야 해서 앱 전체에서 하나만 만들고 [start]도 한 번만 부른다.
 */
class PaymentPipeline(
    private val source: PaymentSource,
    private val location: LocationProvider,
    private val repository: TransactionRepository,
    private val resolver: PlaceResolver,
    /** 결제대행사(PG) 가맹점명인지 (:core:place의 MerchantNames.isPaymentGateway). */
    private val isPaymentGateway: (String) -> Boolean,
    /** 인터넷 연결 여부 (NetworkMonitor.isOnline). */
    private val isOnline: Flow<Boolean>,
    private val now: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    /** 인터넷이 다시 연결된 시각. 그 뒤 2분 안에 받은 알림은 밀려 온 것일 수 있어 위치를 믿지 않는다. */
    @Volatile
    private var reconnectedAt: Long? = null

    /** 새 결제 판정과 매칭 대기 재검색이 같은 결제를 동시에 고치지 않게 한다. */
    private val matching = Mutex()

    /** 알림 수신과 인터넷 재연결 감시를 시작한다. 앱이 켜질 때 한 번만 부른다. */
    fun start(scope: CoroutineScope) {
        scope.launch {
            source.payments.collect { payment -> keepGoing { handle(payment) } }
        }
        scope.launch {
            var wasOnline: Boolean? = null
            isOnline.collect { online ->
                if (online && wasOnline == false) reconnectedAt = now()
                wasOnline = online
                // 앱이 켜질 때(처음 값)와 다시 연결될 때 매칭 대기를 다시 찾는다.
                if (online) keepGoing { researchPending() }
            }
        }
    }

    /** 알림 1건 처리. */
    internal suspend fun handle(payment: ParsedPayment) {
        when (payment.kind) {
            PaymentKind.FAILED -> Unit
            PaymentKind.CANCEL -> payment.merchant?.trim()?.takeIf { it.isNotEmpty() }?.let {
                repository.addCancellation(it, payment.amount, payment.receivedAt)
            }
            PaymentKind.PAYMENT -> record(payment)
        }
    }

    /** 매칭 대기 결제를 다시 찾는다. 인터넷이 아직 안 되면 남은 것은 다음 연결 때 찾는다. */
    internal suspend fun researchPending() = matching.withLock {
        for (tx in repository.pendingSearch()) {
            if (tx.location == null) {
                repository.updateMatch(tx.id, PlaceStatus.UNMATCHED, null, emptyList(), UnmatchedReason.NO_LOCATION)
                continue
            }
            if (!match(tx)) break
        }
    }

    private suspend fun record(payment: ParsedPayment) {
        val merchant = payment.merchant?.trim().orEmpty()
        val base = Transaction(
            id = newId(),
            amount = payment.amount,
            merchantRaw = merchant,
            cardName = payment.cardName,
            payType = payment.payType,
            paidAt = payment.receivedAt,
            dedupeKey = payment.dedupeKey,
            location = null,
            locationAccuracyM = null,
            region = null,
            status = PlaceStatus.PENDING_SEARCH,
            place = null,
            candidates = emptyList(),
            unmatchedReason = null,
            cancellations = emptyList(),
        )

        // 1~2단계: 온라인 결제는 위치를 재지 않는다.
        if (merchant.isNotEmpty() && isOnlineMerchant(merchant)) {
            repository.add(base.copy(status = PlaceStatus.ONLINE))
            return
        }
        if (merchant.isEmpty()) {
            repository.add(base.unmatched(UnmatchedReason.NO_RESULT))
            return
        }

        // 3단계: 위치 1회 측정과 신뢰
        val captured = location.capture()
        if (captured !is LocationResult.Success) {
            repository.add(base.unmatched(UnmatchedReason.NO_LOCATION))
            return
        }
        val located = base.copy(location = captured.latLng, locationAccuracyM = captured.accuracyM)
        if (!isTrusted(captured.accuracyM, payment.receivedAt)) {
            repository.add(located.unmatched(UnmatchedReason.UNTRUSTED_LOCATION))
            return
        }

        // 매칭 대기로 먼저 저장하고(앱이 중간에 꺼져도 남는다) 4~5단계로 상태를 정한다.
        if (!repository.add(located)) return
        matching.withLock { match(located) }
    }

    private suspend fun isOnlineMerchant(merchant: String): Boolean =
        when (repository.designation(merchant)) {
            UserDesignation.ONLINE -> true
            UserDesignation.OFFLINE -> false
            null -> isPaymentGateway(merchant)
        }

    private fun isTrusted(accuracyM: Float?, receivedAt: Long): Boolean {
        if (accuracyM != null && accuracyM > MAX_ACCURACY_M) return false
        val reconnected = reconnectedAt ?: return true
        return receivedAt - reconnected !in 0..RECONNECT_GRACE_MS
    }

    /**
     * 4~5단계. 상태를 정했으면 true, 인터넷 오류로 매칭 대기에 남겼으면 false.
     * [matching]을 잡은 상태에서 부른다.
     */
    private suspend fun match(tx: Transaction): Boolean {
        repository.learnedPlace(tx.merchantRaw)?.let { learned ->
            repository.updateMatch(tx.id, PlaceStatus.MAPPED, learned, emptyList(), null)
            return true
        }
        val places = try {
            resolver.resolve(tx.merchantRaw, tx.location)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return false
        }
        when (places.size) {
            0 -> repository.updateMatch(tx.id, PlaceStatus.UNMATCHED, null, emptyList(), UnmatchedReason.NO_RESULT)
            1 -> repository.updateMatch(tx.id, PlaceStatus.MAPPED, places.single(), emptyList(), null)
            else -> repository.updateMatch(tx.id, PlaceStatus.AMBIGUOUS, null, places, null)
        }
        return true
    }

    /** 한 건이 실패해도 다음 알림은 계속 받는다. */
    private suspend fun keepGoing(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 알림 원문은 남기지 않는다 (팀 규칙). 이 결제는 기록되지 않거나 매칭 대기로 남는다.
        }
    }

    private fun Transaction.unmatched(reason: UnmatchedReason) =
        copy(status = PlaceStatus.UNMATCHED, unmatchedReason = reason)

    companion object {
        /** 위치 신뢰 기준: 오차 100 m 초과면 믿지 않는다 (분석서 FR-02). */
        const val MAX_ACCURACY_M = 100f

        /** 인터넷 재연결 뒤 이 시간 안에 받은 알림은 위치를 믿지 않는다 (분석서 FR-02). */
        const val RECONNECT_GRACE_MS = 2 * 60 * 1000L
    }
}
