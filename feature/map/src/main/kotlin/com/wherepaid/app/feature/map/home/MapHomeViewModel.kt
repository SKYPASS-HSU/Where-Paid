package com.wherepaid.app.feature.map.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wherepaid.app.core.model.KOREA_ZONE
import com.wherepaid.app.core.model.LatLng
import com.wherepaid.app.core.model.LocationProvider
import com.wherepaid.app.core.model.LocationResult
import com.wherepaid.app.core.model.Place
import com.wherepaid.app.core.model.PlaceResolver
import com.wherepaid.app.core.model.TransactionRepository
import com.wherepaid.app.core.model.yearMonthOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.YearMonth

/**
 * S-02 지도 홈. 고른 달의 결제, 장소 확인 대상 수, 배너 신호를 화면 상태로 합친다.
 * 모두 기기 DB 값이라 오프라인에서도 핀과 총액이 나온다 (분석서 NFR-02).
 *
 * 분석서 밖에서 추가한 지도 도구 두 가지 ([tools]):
 * - ⊙ 내 위치: 누를 때 한 번만 잰다 (실시간 추적 없음). 위치는 화면에만 쓰고 저장하지 않는다.
 * - 장소 검색: 카카오 장소 검색(S-06과 같은 [PlaceResolver.search])으로 찾아 그곳으로 지도를 옮긴다.
 *   결제 기록과는 상관없고 저장하지 않는다.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MapHomeViewModel(
    repository: TransactionRepository,
    signals: Flow<MapSignals>,
    private val location: LocationProvider,
    private val resolver: PlaceResolver,
    currentMonth: () -> YearMonth = { YearMonth.now(KOREA_ZONE) },
    /** 고른 달. 장소 확인 탭·하단 탭 숫자와 같이 쓰도록 앱이 넘긴다 (지도에서 바꾸면 장소 확인도 그 달). */
    private val month: MutableStateFlow<YearMonth> = MutableStateFlow(currentMonth()),
) : ViewModel() {
    /** 월 선택 목록: 이번 달부터 11개월 전까지. */
    val selectableMonths: List<YearMonth> = (0L until 12L).map { currentMonth().minusMonths(it) }

    val state: StateFlow<MapHomeUiState> = combine(
        month,
        month.flatMapLatest { repository.observeMonth(it) },
        repository.observeNeedsPlace(),
        signals,
    ) { m, transactions, needsPlace, s ->
        // "장소 확인이 필요한 결제" 칩도 그 달 것만 센다 (장소 확인 탭과 같은 기준)
        toMapHomeUiState(m, transactions, needsPlace.count { yearMonthOf(it.paidAt) == m }, s)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MapHomeUiState(month.value))

    private val _tools = MutableStateFlow(MapToolsUi())

    /** 내 위치·장소 검색 상태. */
    val tools: StateFlow<MapToolsUi> = _tools.asStateFlow()

    private val _camera = MutableSharedFlow<CameraMove>(extraBufferCapacity = 1)

    /** 지도를 옮길 곳. 화면(Route)이 받아 카메라를 움직인다. */
    val camera: SharedFlow<CameraMove> = _camera.asSharedFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)

    /** 잠깐 띄울 안내 (토스트). */
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var searchJob: Job? = null

    fun selectMonth(value: YearMonth) {
        month.value = value
    }

    /** ⊙: 위치를 한 번 재고 그곳으로 지도를 옮긴다. 재는 중에는 다시 누를 수 없다. */
    fun locate() {
        if (_tools.value.locating) return
        _tools.update { it.copy(locating = true) }
        viewModelScope.launch {
            val result = try {
                location.capture()
            } finally {
                _tools.update { it.copy(locating = false) }
            }
            when (result) {
                is LocationResult.Success -> {
                    _tools.update { it.copy(myLocation = result.latLng) }
                    _camera.tryEmit(CameraMove(result.latLng, LOCATE_ZOOM))
                }
                is LocationResult.Failure -> _messages.tryEmit(MapToolsRules.locateFailedMessage(result.reason))
            }
        }
    }

    fun openSearch() = _tools.update { it.copy(search = it.search.copy(open = true)) }

    fun closeSearch() {
        searchJob?.cancel()
        _tools.update { it.copy(search = it.search.copy(open = false, status = SearchStatus.Idle)) }
    }

    /**
     * 검색어가 바뀌면 입력이 [SEARCH_DEBOUNCE_MS] 멈췄을 때 자동으로 찾는다 (네이버지도처럼).
     * 키보드마다 검색 키가 안 보일 때가 있어서 [search]를 따로 누르지 않아도 되게 한다.
     */
    fun changeQuery(value: String, near: LatLng? = null) {
        _tools.update { it.copy(search = it.search.copy(query = value)) }
        searchJob?.cancel()
        if (value.isBlank()) {
            _tools.update { it.copy(search = it.search.copy(status = SearchStatus.Idle, results = emptyList())) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            search(near)
        }
    }

    /**
     * 검색. [near]는 지금 지도 가운데 (네이버지도처럼 보고 있는 곳 가까운 순).
     * 지도 가운데를 모르면 내 위치, 그것도 없으면 카카오 기본 순서.
     */
    fun search(near: LatLng?) {
        val query = _tools.value.search.query.trim()
        if (query.isEmpty()) return
        searchJob?.cancel()
        _tools.update { it.copy(search = it.search.copy(status = SearchStatus.Loading, results = emptyList())) }
        searchJob = viewModelScope.launch {
            val next = try {
                val places = resolver.search(query, near ?: _tools.value.myLocation)
                _tools.value.search.copy(status = SearchStatus.Done, results = places)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _tools.value.search.copy(status = SearchStatus.Failed, results = emptyList())
            }
            _tools.update { it.copy(search = next) }
        }
    }

    /** 결과를 고르면 검색을 닫고 그곳으로 지도를 옮겨 표시한다. */
    fun pick(place: Place) {
        _tools.update { it.copy(searched = place, search = it.search.copy(open = false)) }
        _camera.tryEmit(CameraMove(place.latLng, SEARCH_ZOOM))
    }

    /** 검색으로 찍은 표시를 지운다. */
    fun clearSearched() = _tools.update { it.copy(searched = null) }

    companion object {
        const val LOCATE_ZOOM = 16
        const val SEARCH_ZOOM = 17
        const val SEARCH_DEBOUNCE_MS = 400L
    }
}

/** 지도 카메라를 [center]로, 줌 [zoomLevel]로. */
data class CameraMove(val center: LatLng, val zoomLevel: Int)
