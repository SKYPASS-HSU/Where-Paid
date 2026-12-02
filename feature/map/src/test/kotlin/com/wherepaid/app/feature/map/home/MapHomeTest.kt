package com.wherepaid.app.feature.map.home

import com.wherepaid.app.core.model.Cancellation
import com.wherepaid.app.core.model.LocationFailure
import com.wherepaid.app.core.model.LocationResult
import com.wherepaid.app.core.model.PlaceStatus
import com.wherepaid.app.core.model.UnmatchedReason
import com.wherepaid.app.core.model.fake.FakeLocationProvider
import com.wherepaid.app.core.model.fake.FakePlaceResolver
import com.wherepaid.app.core.model.fake.FakeTransactionRepository
import com.wherepaid.app.core.model.fake.SampleData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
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
class MapHomeTest {
    private val month = YearMonth.of(2026, 10)
    private val sample = SampleData.transactions(month)

    private val location = FakeLocationProvider()
    private val resolver = FakePlaceResolver()

    private fun viewModel() = MapHomeViewModel(
        FakeTransactionRepository(sample), MutableStateFlow(MapSignals()), location, resolver, currentMonth = { month },
    )

    /** 일회성 신호(카메라·안내)는 다시 보내지 않으므로, 동작 전에 바로 받기 시작한다. 테스트가 끝나면 저절로 멈춘다. */
    private fun TestScope.collect(block: suspend () -> Unit) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { block() }
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `핀 지름은 금액에 비례하고 32~80 사이`() {
        assertEquals(80f, pinDiameterDp(61_500, 61_500), 0.01f)
        assertEquals(40f, pinDiameterDp(20_000, 40_000), 0.01f) // 절반 금액 → 지름 절반
        assertEquals(32f, pinDiameterDp(100, 61_500), 0.01f) // 아무리 작아도 32
        assertEquals(32f, pinDiameterDp(0, 0), 0.01f)
    }

    @Test
    fun `핀 순위는 모두 지도 이름표 위, 느낌표 큰 매장 작은 매장 회색 순`() {
        val here = SampleData.SEONGSU
        val ambiguous = MapPin.Ambiguous("a", here)
        val big = MapPin.Store("p1", here, "스타벅스", "6만", 80f, 60_000)
        val small = MapPin.Store("p2", here, "CU", "1천", 32f, 1_000)
        val unmatched = MapPin.Unmatched("u", here, "홍길동상회", "12,000원", 0L)

        val ranks = listOf(ambiguous, big, small, unmatched).map(::pinRank)
        assertEquals(ranks.sortedDescending(), ranks)
        assertTrue(ranks.all { it >= PIN_RANK_BASE })
    }

    @Test
    fun `매장 토글은 그 구의 매장이 다 보이는 가운데와 줌`() {
        val one = MapZoomLevels.storeView(listOf(SampleData.starbucksSeongsu.latLng), 360, 400)!!
        assertEquals(SampleData.starbucksSeongsu.latLng, one.first)
        assertEquals(MapZoomLevels.STORE_VIEW_MAX, one.second)

        // 성수 매장 두 곳(약 100 m) → 가깝게, 성수~광화문(약 7 km) → L3에서 가장 멀리
        val near = MapZoomLevels.storeView(listOf(SampleData.starbucksSeongsu.latLng, SampleData.oliveyoungSeongsu.latLng), 360, 400)!!
        assertEquals(MapZoomLevels.STORE_VIEW_MAX, near.second)
        val far = MapZoomLevels.storeView(listOf(SampleData.starbucksSeongsu.latLng, SampleData.kyoboGwanghwamun.latLng), 360, 400)!!
        assertEquals(MapZoomLevels.STORE_VIEW_MIN, far.second)
        assertTrue(far.second > MapZoomLevels.DISTRICT_MAX) // 매장 핀이 보이는 줌

        assertNull(MapZoomLevels.storeView(emptyList(), 360, 400))
    }

    @Test
    fun `이름표는 브랜드만`() {
        assertEquals("스타벅스", brandName("스타벅스 성수역점"))
        assertEquals("CU", brandName("CU 한성대점"))
        assertEquals("홍길동상회", brandName("홍길동상회"))
    }

    @Test
    fun `매장 핀은 매장별 합계, 느낌표 핀은 결제 위치`() {
        val state = toMapHomeUiState(month, sample, needsPlaceCount = 6, signals = MapSignals())

        val stores = state.pins.filterIsInstance<MapPin.Store>()
        val starbucks = stores.first { it.placeId == SampleData.starbucksSeongsu.id }
        assertEquals("스타벅스", starbucks.name)
        assertEquals("3.1만", starbucks.amount) // 31,300원 (취소 반영)
        assertEquals(80f, starbucks.diameterDp, 0.01f) // 그 달 가장 많이 쓴 매장
        assertEquals(sample.count { it.status == PlaceStatus.AMBIGUOUS }, state.pins.count { it is MapPin.Ambiguous })
        assertEquals(6, state.needsPlaceCount)
        assertFalse(state.isEmpty)
    }

    @Test
    fun `매장 못 찾은 결제는 결제 위치에 회색 핀`() {
        val pins = toMapHomeUiState(month, sample, 0, MapSignals()).pins.filterIsInstance<MapPin.Unmatched>()
        val hong = sample.first { it.merchantRaw == "홍길동상회" }

        val pin = pins.first { it.transactionId == hong.id }
        assertEquals(hong.location, pin.latLng)
        assertEquals("홍길동상회", pin.merchant)
        assertEquals("12,000원", pin.amount)
        // 위치를 못 받은 결제, 매칭 대기는 찍지 않는다
        assertFalse(pins.any { it.merchant == "(주)케이에프씨코리" })
        assertFalse(pins.any { it.merchant == "씨유 영등포아크로타" })
        assertEquals(sample.count { it.showsUnmatchedPin() }, pins.size)
    }

    @Test
    fun `기억 안 나요로 넘긴 결제와 전액 취소된 결제는 회색 핀이 없다`() {
        val hong = sample.first { it.merchantRaw == "홍길동상회" }
        val forgotten = hong.copy(unmatchedReason = UnmatchedReason.FORGOTTEN)
        val canceled = hong.copy(cancellations = listOf(Cancellation(hong.amount, hong.paidAt + 1)))

        assertFalse(forgotten.showsUnmatchedPin())
        assertFalse(canceled.showsUnmatchedPin())
        assertTrue(hong.showsUnmatchedPin())
    }

    @Test
    fun `총액은 취소 반영, 온라인이 없으면 null`() {
        val state = toMapHomeUiState(month, sample, 0, MapSignals())
        val online = sample.filter { it.status == PlaceStatus.ONLINE }.sumOf { it.netAmount }
        assertEquals(String.format("%,d원", online), state.onlineTotal)

        val offlineOnly = toMapHomeUiState(month, sample.filter { it.status != PlaceStatus.ONLINE }, 0, MapSignals())
        assertNull(offlineOnly.onlineTotal)
    }

    @Test
    fun `결제가 없으면 빈 상태`() {
        val state = toMapHomeUiState(month, emptyList(), 0, MapSignals())
        assertTrue(state.isEmpty)
        assertTrue(state.pins.isEmpty())
        assertEquals("0원", state.offlineTotal)
    }

    @Test
    fun `배너는 하나만, 자동 기록 꺼짐이 가장 우선`() {
        val all = MapSignals(autoRecordEnabled = false, locationAlwaysAllowed = false, arrivedReport = month, isOnline = false)
        assertEquals(MapBannerKind.AutoRecordOff, bannerFor(all))
        assertEquals(MapBannerKind.LocationNotAlways, bannerFor(all.copy(autoRecordEnabled = true)))
        assertEquals(MapBannerKind.ReportArrived, bannerFor(all.copy(autoRecordEnabled = true, locationAlwaysAllowed = true)))
        assertEquals(MapBannerKind.Offline, bannerFor(MapSignals(isOnline = false)))
        assertNull(bannerFor(MapSignals()))
    }

    @Test
    fun `달을 바꾸면 그 달 결제로 다시 계산한다`() = runTest {
        val vm = viewModel()
        val job = launch { vm.state.collect {} }

        assertFalse(vm.state.first { !it.loading }.isEmpty)
        vm.selectMonth(month.minusMonths(1))
        val previous = vm.state.first { it.month == month.minusMonths(1) }
        assertTrue(previous.isEmpty)
        assertEquals(12, vm.selectableMonths.size)
        job.cancel()
    }

    @Test
    fun `내 위치는 한 번 재서 점을 찍고 그곳으로 지도를 옮긴다`() = runTest {
        val vm = viewModel()
        val moves = mutableListOf<CameraMove>()
        collect { vm.camera.collect { moves += it } }

        vm.locate()

        val here = (location.result as LocationResult.Success).latLng
        assertEquals(here, vm.tools.value.myLocation)
        assertFalse(vm.tools.value.locating)
        assertEquals(listOf(CameraMove(here, MapHomeViewModel.LOCATE_ZOOM)), moves)
        assertTrue(vm.tools.value.markers.any { it is MapMarker.MyLocation })
    }

    @Test
    fun `위치를 못 받으면 지도는 그대로 두고 안내만`() = runTest {
        location.result = LocationResult.Failure(LocationFailure.NO_PERMISSION)
        val vm = viewModel()
        val moves = mutableListOf<CameraMove>()
        val messages = mutableListOf<String>()
        collect { vm.camera.collect { moves += it } }
        collect { vm.messages.collect { messages += it } }

        vm.locate()

        assertNull(vm.tools.value.myLocation)
        assertTrue(moves.isEmpty())
        assertEquals(listOf(MapToolsRules.locateFailedMessage(LocationFailure.NO_PERMISSION)), messages)
    }

    @Test
    fun `장소를 검색해 고르면 검색을 닫고 그곳으로 옮겨 표시한다`() = runTest {
        val vm = viewModel()
        val moves = mutableListOf<CameraMove>()
        collect { vm.camera.collect { moves += it } }
        val target = SampleData.places.first()

        vm.openSearch()
        vm.changeQuery(target.name)
        vm.search(near = null)
        val search = vm.tools.value.search
        assertEquals(SearchStatus.Done, search.status)
        assertTrue(search.results.any { it.id == target.id })

        vm.pick(target)
        assertFalse(vm.tools.value.search.open)
        assertEquals(target, vm.tools.value.searched)
        assertEquals(CameraMove(target.latLng, MapHomeViewModel.SEARCH_ZOOM), moves.last())

        vm.clearSearched()
        assertTrue(vm.tools.value.markers.none { it is MapMarker.Searched })
    }

    @Test
    fun `인터넷이 없으면 검색 실패, 빈 검색어는 찾지 않는다`() = runTest {
        val vm = viewModel()
        vm.changeQuery("   ")
        vm.search(near = null)
        assertEquals(SearchStatus.Idle, vm.tools.value.search.status)

        resolver.offline = true
        vm.changeQuery("스타벅스")
        vm.search(near = null)
        assertEquals(SearchStatus.Failed, vm.tools.value.search.status)
    }
}
