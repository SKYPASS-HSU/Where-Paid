package com.wherepaid.app.feature.map.online

import com.wherepaid.app.core.model.PlaceStatus
import com.wherepaid.app.core.model.UnmatchedReason
import com.wherepaid.app.core.model.UserDesignation
import com.wherepaid.app.core.model.fake.FakeTransactionRepository
import com.wherepaid.app.core.model.fake.SampleData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class OnlinePaymentsTest {
    private val month = YearMonth.of(2026, 10)
    private val sample = SampleData.transactions(month)
    private val online = sample.filter { it.status == PlaceStatus.ONLINE }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `온라인 결제만 최근 순, 합계는 취소 반영`() {
        val state = toOnlinePaymentsUiState(month, sample, month.atDay(12))

        assertEquals(online.size, state.items.size)
        assertEquals(online.sortedByDescending { it.paidAt }.map { it.id }, state.items.map { it.id })
        assertEquals(String.format("%,d원", online.sumOf { it.netAmount }), state.total)
        assertEquals("10.10 22:14 · 하나체크", state.items.first { it.merchant == "쿠팡" }.detail)
        assertFalse(state.isEmpty)
    }

    @Test
    fun `온라인 결제가 없으면 빈 상태와 0원`() {
        val state = toOnlinePaymentsUiState(month, sample.filter { it.status != PlaceStatus.ONLINE }, month.atDay(12))
        assertTrue(state.isEmpty)
        assertEquals("0원", state.total)
    }

    @Test
    fun `오프라인이에요는 매칭실패함 + 오프라인 지정으로 옮긴다`() = runTest {
        val repository = FakeTransactionRepository(sample)
        val vm = OnlinePaymentsViewModel(repository, month, today = { month.atDay(12) })
        val job = launch { vm.state.collect {} }
        val coupang = online.first { it.merchantRaw == "쿠팡" }

        vm.markOffline(coupang.id).join()

        val tx = repository.get(coupang.id)!!
        assertEquals(PlaceStatus.UNMATCHED, tx.status)
        assertEquals(UnmatchedReason.MARKED_OFFLINE, tx.unmatchedReason)
        assertEquals(UserDesignation.OFFLINE, repository.designation("쿠팡"))
        assertFalse(vm.state.first { it.items.size == online.size - 1 }.items.any { it.id == coupang.id })
        job.cancel()
    }
}
