package com.wherepaid.app.feature.report

import com.wherepaid.app.core.model.MonthSummary
import com.wherepaid.app.core.model.PlaceStatus
import com.wherepaid.app.core.model.Region
import com.wherepaid.app.core.model.ReportResult
import com.wherepaid.app.core.model.fake.FakeReportWriter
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class ReportTest {
    private val month = YearMonth.of(2026, 10)
    private val thisMonth = month.plusMonths(1)
    private val sample = SampleData.transactions(month)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `합계와 오프라인·온라인, 장소 순위는 취소 반영`() {
        val state = toReportUiState(month, thisMonth, sample, SummaryState.Loading)
        val summary = MonthSummary.of(sample)

        assertEquals(String.format("%,d원", summary.offlineTotal + summary.onlineTotal), state.total)
        assertEquals(String.format("%,d원", summary.offlineTotal), state.offlineTotal)
        assertEquals(summary.places.take(5).map { it.place.name }, state.places.map { it.name })
        assertEquals(1f, state.places.first().fraction)
        assertEquals(state.places.map { it.rank <= 3 }, state.places.map { it.highlighted })
        val top = summary.places.first()
        assertEquals(String.format("%.1f%%", top.total * 100.0 / summary.offlineTotal), state.places.first().share)
    }

    @Test
    fun `기타는 온라인과 장소 미확정`() {
        val state = toReportUiState(month, thisMonth, sample, SummaryState.Loading)
        val online = sample.filter { it.status == PlaceStatus.ONLINE }
        val undecided = sample.filter { it.status != PlaceStatus.ONLINE && it.status != PlaceStatus.MAPPED }

        assertTrue(state.online!!.detail.startsWith("${online.size}건 · "))
        assertTrue(state.online!!.detail.endsWith(" 등"))
        assertEquals(String.format("%,d원", online.sumOf { it.netAmount }), state.online!!.amount)
        assertEquals("${undecided.size}건 · 장소를 정하면 리포트에 반영돼요", state.undecided!!.detail)
    }

    @Test
    fun `많이 쓴 동네는 서울 구 단위 3위까지, 서울 밖은 따로`() {
        val busan = sample.first { it.status == PlaceStatus.MAPPED }
            .copy(id = "busan", amount = 18_500, region = Region("부산광역시", "해운대구"))
        val state = toReportUiState(month, thisMonth, sample + busan, SummaryState.Loading)

        assertTrue(state.districts.size in 1..3)
        assertEquals((1..state.districts.size).toList(), state.districts.map { it.rank })
        assertFalse(state.districts.any { it.name == "해운대구" })
        assertEquals("서울 밖 결제 1건 · 18,500원", state.outsideSeoul)
        assertEquals(5, state.districtLevels[state.districts.first().name])
        assertFalse(state.districtLevels.containsKey("해운대구"))
        assertEquals(state.districts.map { it.name }, state.districtLabels.map { it.district })
    }

    @Test
    fun `지난달까지만 넘기고 결제 없는 달은 빈 상태`() {
        val state = toReportUiState(month, thisMonth, emptyList(), SummaryState.None)
        assertTrue(state.isEmpty)
        assertTrue(state.isLastMonth)
        assertFalse(state.canGoNext)
        assertTrue(state.canGoPrevious)
        val oldest = toReportUiState(ReportRules.earliestMonth(thisMonth), thisMonth, emptyList(), SummaryState.None)
        assertFalse(oldest.canGoPrevious)
        assertFalse(oldest.isLastMonth)
    }

    @Test
    fun `칭호 앞에 그 달 1위 동네를 붙인다`() {
        val ready = ReportRules.summaryOf(ReportResult.Success("카페 순례자", "요약"), sample) as SummaryState.Ready
        assertEquals("성수동", ready.neighborhood)
        assertEquals("성수동 카페 순례자", ready.fullTitle)
        assertEquals("카페 순례자", (ReportRules.summaryOf(ReportResult.Success("카페 순례자", "요약"), emptyList()) as SummaryState.Ready).fullTitle)
    }

    @Test
    fun `지난달 리포트를 열고 월 집계만 한 번 요청한다`() = runTest {
        val writer = FakeReportWriter()
        val seen = mutableListOf<YearMonth>()
        val vm = ReportViewModel(FakeTransactionRepository(sample), writer, onSeen = { seen += it }, today = { thisMonth.atDay(3) })
        val job = launch { vm.state.collect {} }

        val state = vm.state.first { it.summary is SummaryState.Ready }

        assertEquals(month, state.month)
        assertEquals(listOf(month), seen)
        assertEquals(1, writer.requests.size)
        assertEquals(month, writer.requests.single().month)
        job.cancel()
    }

    @Test
    fun `요약 실패면 오류 카드, 다시 시도하면 다시 요청한다`() = runTest {
        val writer = FakeReportWriter(result = ReportResult.Failed)
        val vm = ReportViewModel(FakeTransactionRepository(sample), writer, today = { thisMonth.atDay(3) })
        val job = launch { vm.state.collect {} }

        vm.state.first { it.summary == SummaryState.Failed }
        writer.result = ReportResult.Success("카페 순례자", "요약")
        vm.retry()

        assertTrue(vm.state.first { it.summary is SummaryState.Ready }.summary is SummaryState.Ready)
        assertEquals(2, writer.requests.size)
        job.cancel()
    }

    @Test
    fun `결제 없는 달은 요청하지 않는다`() = runTest {
        val writer = FakeReportWriter()
        val vm = ReportViewModel(FakeTransactionRepository(sample), writer, today = { thisMonth.atDay(3) })
        val job = launch { vm.state.collect {} }
        vm.state.first { it.summary is SummaryState.Ready }

        vm.previousMonth()
        val empty = vm.state.first { it.month == month.minusMonths(1) && !it.loading }

        assertTrue(empty.isEmpty)
        assertEquals(SummaryState.None, empty.summary)
        assertEquals(1, writer.requests.size)
        assertNull(empty.online)
        job.cancel()
    }
}
