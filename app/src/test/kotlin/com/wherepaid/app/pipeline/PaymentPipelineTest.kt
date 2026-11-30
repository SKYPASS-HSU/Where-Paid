package com.wherepaid.app.pipeline

import com.wherepaid.app.core.model.LatLng
import com.wherepaid.app.core.model.LocationFailure
import com.wherepaid.app.core.model.LocationProvider
import com.wherepaid.app.core.model.LocationResult
import com.wherepaid.app.core.model.ParsedPayment
import com.wherepaid.app.core.model.PaymentKind
import com.wherepaid.app.core.model.PaymentSource
import com.wherepaid.app.core.model.Place
import com.wherepaid.app.core.model.PlaceResolver
import com.wherepaid.app.core.model.PlaceStatus
import com.wherepaid.app.core.model.Transaction
import com.wherepaid.app.core.model.UnmatchedReason
import com.wherepaid.app.core.model.fake.FakeTransactionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** 판정 순서표(분석서 FR-02)와 매칭 대기 재검색(4-2)을 가짜 구현으로 확인한다. 가맹점·좌표는 테스트용 값이다. */
@OptIn(ExperimentalCoroutinesApi::class)
class PaymentPipelineTest {
    private val here = LatLng(37.5000, 127.0000)
    private val storeA = Place("p-a", "테스트커피 본점", LatLng(37.5001, 127.0001), "음식점 > 카페", "서울 테스트구 테스트동 1")
    private val storeB = Place("p-b", "테스트커피 2호점", LatLng(37.5003, 127.0002), "음식점 > 카페", "서울 테스트구 테스트동 2")

    private val repository = FakeTransactionRepository(emptyList())
    private val location = CountingLocation(LocationResult.Success(here, accuracyM = 15f))
    private val resolver = StubResolver()
    private val source = StubSource()
    private val online = MutableStateFlow(true)
    private var clock = 1_000_000L
    private var nextId = 0

    private val pipeline = PaymentPipeline(
        source = source,
        location = location,
        repository = repository,
        resolver = resolver,
        isPaymentGateway = { it.contains("테스트페이먼츠") },
        isOnline = online,
        now = { clock },
        newId = { "tx-${++nextId}" },
    )

    private fun payment(
        merchant: String? = "테스트커피",
        amount: Long = 4_500,
        kind: PaymentKind = PaymentKind.PAYMENT,
        at: Long = clock,
    ) = ParsedPayment(kind, amount, "테스트카드", merchant, "일시불", at, "key-${at}-${merchant}-${kind}-${amount}")

    private suspend fun saved(id: String = "tx-1"): Transaction = repository.get(id)!!

    @Test
    fun `결제 실패는 기록하지 않는다`() = runTest {
        pipeline.handle(payment(kind = PaymentKind.FAILED))

        assertNull(repository.get("tx-1"))
        assertEquals(0, location.calls)
    }

    @Test
    fun `PG사 가맹점은 위치를 재지 않고 온라인으로 둔다`() = runTest {
        pipeline.handle(payment(merchant = "테스트페이먼츠"))

        assertEquals(PlaceStatus.ONLINE, saved().status)
        assertEquals(0, location.calls)
        assertEquals(0, resolver.calls)
    }

    @Test
    fun `사용자가 온라인으로 정한 가맹점은 온라인으로 둔다`() = runTest {
        pipeline.handle(payment(at = 1))
        repository.markOnline("tx-1")
        location.calls = 0

        pipeline.handle(payment(at = 2))

        assertEquals(PlaceStatus.ONLINE, saved("tx-2").status)
        assertEquals(0, location.calls)
    }

    @Test
    fun `사용자가 오프라인으로 정했으면 PG사 이름이어도 장소를 찾는다`() = runTest {
        pipeline.handle(payment(merchant = "테스트페이먼츠", at = 1))
        repository.markOffline("tx-1")
        resolver.result = listOf(storeA)

        pipeline.handle(payment(merchant = "테스트페이먼츠", at = 2))

        assertEquals(PlaceStatus.MAPPED, saved("tx-2").status)
    }

    @Test
    fun `위치를 못 받으면 매칭실패함`() = runTest {
        location.result = LocationResult.Failure(LocationFailure.TIMEOUT)

        pipeline.handle(payment())

        assertEquals(PlaceStatus.UNMATCHED, saved().status)
        assertEquals(UnmatchedReason.NO_LOCATION, saved().unmatchedReason)
        assertEquals(0, resolver.calls)
    }

    @Test
    fun `오차 100 m 초과면 위치를 믿지 않는다`() = runTest {
        location.result = LocationResult.Success(here, accuracyM = 150f)

        pipeline.handle(payment())

        assertEquals(UnmatchedReason.UNTRUSTED_LOCATION, saved().unmatchedReason)
        assertEquals(here, saved().location)
        assertEquals(0, resolver.calls)
    }

    @Test
    fun `학습기록이 있으면 검색하지 않고 그 매장으로 핀을 만든다`() = runTest {
        pipeline.handle(payment(at = 1))
        repository.choosePlace("tx-1", storeB)
        resolver.calls = 0

        pipeline.handle(payment(at = 2))

        assertEquals(PlaceStatus.MAPPED, saved("tx-2").status)
        assertEquals(storeB, saved("tx-2").place)
        assertEquals(0, resolver.calls)
    }

    @Test
    fun `검색 결과 1곳이면 지도 핀, 2곳이면 느낌표 핀, 0곳이면 매칭실패함`() = runTest {
        resolver.result = listOf(storeA)
        pipeline.handle(payment(at = 1))
        assertEquals(PlaceStatus.MAPPED, saved("tx-1").status)
        assertEquals(storeA, saved("tx-1").place)
        assertEquals(here, saved("tx-1").location)

        resolver.result = listOf(storeA, storeB)
        pipeline.handle(payment(at = 2))
        assertEquals(PlaceStatus.AMBIGUOUS, saved("tx-2").status)
        assertEquals(listOf(storeA, storeB), saved("tx-2").candidates)

        resolver.result = emptyList()
        pipeline.handle(payment(at = 3))
        assertEquals(PlaceStatus.UNMATCHED, saved("tx-3").status)
        assertEquals(UnmatchedReason.NO_RESULT, saved("tx-3").unmatchedReason)
    }

    @Test
    fun `인터넷 오류면 매칭 대기로 두고 재검색 때 찾는다`() = runTest {
        resolver.fail = true
        pipeline.handle(payment())
        assertEquals(PlaceStatus.PENDING_SEARCH, saved().status)
        assertEquals(here, saved().location)

        resolver.fail = false
        resolver.result = listOf(storeA)
        pipeline.researchPending()

        assertEquals(PlaceStatus.MAPPED, saved().status)
        assertTrue(repository.pendingSearch().isEmpty())
    }

    @Test
    fun `같은 알림이 두 번 와도 한 번만 기록한다`() = runTest {
        val p = payment()
        pipeline.handle(p)
        pipeline.handle(p)

        assertEquals(PlaceStatus.UNMATCHED, saved("tx-1").status)
        assertNull(repository.get("tx-2"))
    }

    @Test
    fun `취소는 원래 결제에 붙고 결제는 하나로 남는다`() = runTest {
        resolver.result = listOf(storeA)
        pipeline.handle(payment(amount = 4_500, at = 1))

        pipeline.handle(payment(amount = 4_500, kind = PaymentKind.CANCEL, at = 2))

        assertEquals(0L, saved().netAmount)
        assertNull(repository.get("tx-2"))
        assertEquals(1, location.calls)
    }

    @Test
    fun `인터넷이 다시 연결되면 매칭 대기를 다시 찾고, 2분 안에 받은 알림의 위치는 믿지 않는다`() = runTest {
        pipeline.start(backgroundScope)
        runCurrent()

        // 오프라인에서 결제 → 매칭 대기
        online.value = false
        runCurrent()
        resolver.fail = true
        source.flow.emit(payment(at = clock))
        runCurrent()
        assertEquals(PlaceStatus.PENDING_SEARCH, saved("tx-1").status)

        // 다시 연결 → 자동 재검색
        resolver.fail = false
        resolver.result = listOf(storeA)
        clock += 60_000
        online.value = true
        runCurrent()
        assertEquals(PlaceStatus.MAPPED, saved("tx-1").status)

        // 재연결 1분 뒤에 도착한 알림은 밀려 온 것일 수 있어 위치를 믿지 않는다
        clock += 60_000
        source.flow.emit(payment(at = clock))
        runCurrent()
        assertEquals(UnmatchedReason.UNTRUSTED_LOCATION, saved("tx-2").unmatchedReason)

        // 2분이 지나면 다시 믿는다
        clock += 120_000
        source.flow.emit(payment(at = clock))
        runCurrent()
        assertEquals(PlaceStatus.MAPPED, saved("tx-3").status)
    }

    private class CountingLocation(var result: LocationResult) : LocationProvider {
        var calls = 0
        override suspend fun capture(): LocationResult {
            calls++
            return result
        }
    }

    private class StubResolver : PlaceResolver {
        var result: List<Place> = emptyList()
        var fail = false
        var calls = 0
        override suspend fun resolve(merchant: String, near: LatLng?): List<Place> {
            calls++
            if (fail) throw IOException("오프라인 (테스트)")
            return result
        }

        override suspend fun search(query: String, near: LatLng?): List<Place> = result
    }

    private class StubSource : PaymentSource {
        val flow = MutableSharedFlow<ParsedPayment>()
        override val payments = flow
    }
}
