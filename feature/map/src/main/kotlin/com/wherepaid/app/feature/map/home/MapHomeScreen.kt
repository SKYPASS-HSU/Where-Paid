package com.wherepaid.app.feature.map.home

import androidx.compose.foundation.Canvas
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.wherepaid.app.core.designsystem.component.HairlineDivider
import com.wherepaid.app.core.designsystem.component.LocateButton
import com.wherepaid.app.core.designsystem.component.MapSearchBar
import com.wherepaid.app.core.designsystem.component.SearchField
import com.wherepaid.app.core.designsystem.component.SkeletonRow
import com.wherepaid.app.core.model.LocationProvider
import com.wherepaid.app.core.model.Place
import com.wherepaid.app.core.model.PlaceResolver
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wherepaid.app.core.designsystem.component.BannerTone
import com.wherepaid.app.core.designsystem.component.CountPill
import com.wherepaid.app.core.designsystem.component.MapBanner
import com.wherepaid.app.core.designsystem.component.StatusBadge
import com.wherepaid.app.core.designsystem.component.ZoomControls
import com.wherepaid.app.core.designsystem.component.RegionLegend
import com.wherepaid.app.core.designsystem.component.SegmentedToggle
import com.wherepaid.app.core.model.LatLng
import com.wherepaid.app.feature.map.region.KoreaRegionsCache
import com.wherepaid.app.feature.map.region.RegionKeys
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.wherepaid.app.core.designsystem.component.floatingShadow
import com.wherepaid.app.core.designsystem.theme.WherePaidShapes
import com.wherepaid.app.core.designsystem.theme.WherePaidTheme
import com.wherepaid.app.core.model.TransactionRepository
import com.wherepaid.app.feature.map.detail.PinDetailRoute
import com.wherepaid.app.core.model.fake.SampleData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.YearMonth

/**
 * S-02 지도 홈 (탭 1). 저장소·신호와 연결된 진입점.
 *
 * @param onOpenCandidates 느낌표 핀 → S-04 후보 고르기 (결제 id). 매장 핀의 S-03 핀 상세는 이 화면이 직접 띄운다.
 * @param onChangePlace 핀 상세의 [장소 변경], 회색 ? 핀 시트의 [매장 찾기] → S-06 매장 찾기 (결제 id)
 * @param onOpenOnline 카드의 "지도에 없어요 ›" → S-07 온라인 결제
 * @param onOpenPlaceCheck "장소 확인이 필요한 결제" 칩 → 탭 2
 * @param onBannerAction 배너 오른쪽 버튼 (켜기 / 설정 / 보기)
 * @param location ⊙ 내 위치 버튼이 한 번 잴 때
 * @param resolver 장소 검색 (S-06과 같은 카카오 장소 검색)
 * @param selectedMonth 고른 달. 앱이 장소 확인 탭과 같이 쓴다.
 * @param mapHolder 지도 엔진. 탭을 오가도 지도가 다시 뜨지 않게 앱 내비게이션에서 [rememberKakaoMapHolder]로 만들고,
 *   지도 화면 [KakaoMapSurface]를 내비게이션 화면들 뒤에 놓는다. 이 화면은 그 위에 카드·버튼을 그린다.
 */
@Composable
fun MapHomeRoute(
    repository: TransactionRepository,
    signals: Flow<MapSignals>,
    location: LocationProvider,
    resolver: PlaceResolver,
    onOpenCandidates: (String) -> Unit,
    onChangePlace: (String) -> Unit,
    onOpenOnline: (YearMonth) -> Unit,
    onOpenPlaceCheck: () -> Unit,
    onBannerAction: (MapBannerKind) -> Unit,
    mapHolder: KakaoMapHolder,
    selectedMonth: MutableStateFlow<YearMonth>,
    modifier: Modifier = Modifier,
) {
    val viewModel: MapHomeViewModel = viewModel {
        MapHomeViewModel(repository, signals, location, resolver, month = selectedMonth)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tools by viewModel.tools.collectAsStateWithLifecycle()
    val controller = mapHolder.controller
    val toastContext = LocalContext.current
    LaunchedEffect(viewModel) { viewModel.camera.collect { controller.moveTo(it.center, it.zoomLevel) } }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { Toast.makeText(toastContext, it, Toast.LENGTH_SHORT).show() }
    }
    BackHandler(enabled = tools.search.open, onBack = viewModel::closeSearch)
    // 빈 상태 카드(60:7)를 ✕로 닫으면 그 달에는 다시 띄우지 않는다. 달을 바꾸면 다시 보인다.
    var emptyCardClosed by rememberSaveable(state.month) { mutableStateOf(false) }
    var selectedPlaceId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedUnmatchedId by rememberSaveable { mutableStateOf<String?>(null) }

    // 줌 L1·L2 (개발 참고 §1): 줌 단계는 카메라 줌 레벨로만 정한다.
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val shapes by produceState(KoreaRegionsCache.cached) { value = KoreaRegionsCache.get(context) }
    val zoom = MapZoomLevels.of(controller.zoomLevel)
    var pickedDistrict by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedDistrict = pickedDistrict?.takeIf { state.regions.district(it) != null }
        ?: state.regions.districts.firstOrNull()?.key
    fun districtCenter(key: String?): LatLng = key?.let { shapes?.get(it)?.label } ?: SEOUL_CITY_HALL

    MapHomeScreen(
        state = state,
        region = regionUi(state.regions, zoom, selectedDistrict),
        onSelectZoom = { target ->
            when (target) {
                // 그 구의 매장이 다 보이게 (구 정보가 없으면 그 달 매장 핀 전부)
                MapZoom.Store -> {
                    val points = selectedDistrict?.let { state.regions.district(it)?.placePoints }.orEmpty()
                        .ifEmpty { state.pins.filterIsInstance<MapPin.Store>().map { it.latLng } }
                    val view = MapZoomLevels.storeView(
                        points,
                        viewWidthDp = configuration.screenWidthDp,
                        viewHeightDp = configuration.screenHeightDp - SUMMARY_CARD_SPACE_DP - STORE_VIEW_BOTTOM_SPACE_DP,
                    )
                    controller.moveTo(view?.first ?: districtCenter(selectedDistrict), view?.second ?: STORE_VIEW_ZOOM)
                }
                else -> controller.moveTo(districtCenter(selectedDistrict), MapZoomLevels.DISTRICT_VIEW)
            }
        },
        onOpenPlace = { selectedPlaceId = it },
        onShowCountry = { controller.moveTo(KOREA_CENTER, MapZoomLevels.COUNTRY_VIEW) },
        selectableMonths = viewModel.selectableMonths,
        onSelectMonth = viewModel::selectMonth,
        onOpenOnline = { onOpenOnline(state.month) },
        onOpenPlaceCheck = onOpenPlaceCheck,
        onBannerAction = onBannerAction,
        onZoomIn = { controller.zoomIn() },
        onZoomOut = { controller.zoomOut() },
        tools = tools,
        onLocate = viewModel::locate,
        onOpenSearch = viewModel::openSearch,
        onCloseSearch = viewModel::closeSearch,
        onQueryChange = { viewModel.changeQuery(it, controller.center()) },
        onSearch = { viewModel.search(controller.center()) },
        onPickPlace = viewModel::pick,
        onClearSearched = viewModel::clearSearched,
        emptyCardClosed = emptyCardClosed,
        onCloseEmptyCard = { emptyCardClosed = true },
        modifier = modifier,
        map = { mapModifier ->
            KakaoMapLayer(
                pins = state.pins,
                cameraKey = state.month,
                selectedPlaceId = selectedPlaceId,
                holder = mapHolder,
                onPinClick = { pin ->
                    when (pin) {
                        is MapPin.Store -> selectedPlaceId = pin.placeId
                        is MapPin.Ambiguous -> onOpenCandidates(pin.transactionId)
                        is MapPin.Unmatched -> selectedUnmatchedId = pin.transactionId
                    }
                },
                modifier = mapModifier,
                contentPaddingTopDp = SUMMARY_CARD_SPACE_DP,
                regionOverlay = RegionOverlay(
                    shapes = shapes,
                    zoom = zoom,
                    provinceLevels = state.regions.provinceLevels,
                    districtLevels = state.regions.districtLevels,
                    labels = state.regions.labels(zoom, selectedDistrict),
                    selectedDistrict = selectedDistrict,
                ),
                markers = tools.markers,
                onMapTap = { point ->
                    val regions = shapes ?: return@KakaoMapLayer
                    when (zoom) {
                        // 시·도를 누르면 그 시·도의 1위 구로 L2
                        MapZoom.Country -> regions.provinces.firstOrNull { it.contains(point) }?.let { province ->
                            val top = state.regions.districts.firstOrNull { RegionKeys.provinceOf(it.key) == province.key }
                            top?.let { pickedDistrict = it.key }
                            controller.moveTo(top?.let { districtCenter(it.key) } ?: province.label, MapZoomLevels.DISTRICT_VIEW)
                        }
                        // 구를 누르면 지역 카드 + 경계 강조 (쓴 돈이 있는 구만)
                        MapZoom.District -> regions.districts
                            .firstOrNull { it.contains(point) && state.regions.district(it.key) != null }
                            ?.let { pickedDistrict = it.key }
                        MapZoom.Store -> Unit
                    }
                },
            )
        },
    )

    selectedPlaceId?.let { placeId ->
        PinDetailRoute(
            placeId = placeId,
            month = state.month,
            repository = repository,
            onChangePlace = { transactionId ->
                selectedPlaceId = null
                onChangePlace(transactionId)
            },
            onDismiss = { selectedPlaceId = null },
        )
    }

    // 회색 ? 핀 시트. 매장을 정해 핀이 사라지면(다른 상태가 되면) 같이 닫힌다.
    selectedUnmatchedId?.let { id ->
        val pin = state.pins.firstOrNull { it is MapPin.Unmatched && it.transactionId == id } as? MapPin.Unmatched
        if (pin == null) {
            LaunchedEffect(id) { selectedUnmatchedId = null }
        } else {
            UnmatchedPinSheet(
                pin = pin,
                onFindPlace = {
                    selectedUnmatchedId = null
                    onChangePlace(pin.transactionId)
                },
                onDismiss = { selectedUnmatchedId = null },
            )
        }
    }
}

/**
 * S-02 지도 홈. 지도는 [map] 슬롯으로 받는다 (미리보기에서는 회색 자리).
 * 시안 프레임: 기본 66:2, 비어 있음 60:7, 자동 기록 꺼짐 7:116, 위치 사용 중에만 60:79, 리포트 도착 60:147, 오프라인 60:215.
 * 위쪽 장소 검색 칸과 ⊙ 내 위치 버튼은 시안 밖에서 추가했다 ([MapToolsUi]).
 */
@Composable
fun MapHomeScreen(
    state: MapHomeUiState,
    region: RegionUi,
    onSelectZoom: (MapZoom) -> Unit,
    onOpenPlace: (String) -> Unit,
    onShowCountry: () -> Unit,
    selectableMonths: List<YearMonth>,
    onSelectMonth: (YearMonth) -> Unit,
    onOpenOnline: () -> Unit,
    onOpenPlaceCheck: () -> Unit,
    onBannerAction: (MapBannerKind) -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    modifier: Modifier = Modifier,
    map: @Composable (Modifier) -> Unit = { MapPlaceholder(it) },
    tools: MapToolsUi = MapToolsUi(),
    onLocate: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onCloseSearch: () -> Unit = {},
    onQueryChange: (String) -> Unit = {},
    onSearch: () -> Unit = {},
    onPickPlace: (Place) -> Unit = {},
    onClearSearched: () -> Unit = {},
    /** 빈 상태 카드를 ✕로 닫았음 (지도를 가리지 않게). */
    emptyCardClosed: Boolean = false,
    onCloseEmptyCard: () -> Unit = {},
) {
    Box(modifier.fillMaxSize()) {
        map(Modifier.fillMaxSize())

        Column(
            Modifier.statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MapSearchBar(onClick = onOpenSearch, value = tools.searched?.name, onClear = onClearSearched)
            SummaryCard(state, selectableMonths, onSelectMonth, onOpenOnline)
            state.banner?.let { MapHomeBanner(it, state.arrivedReport, onBannerAction) }
            if (!state.isEmpty) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        region.caption.orEmpty(),
                        style = WherePaidTheme.typography.label13,
                        color = WherePaidTheme.colors.textTertiary,
                        modifier = Modifier.weight(1f).padding(start = 4.dp),
                    )
                    SegmentedToggle(
                        options = listOf("동네", "매장"),
                        selectedIndex = if (region.zoom == MapZoom.Store) 1 else 0,
                        onSelect = { onSelectZoom(if (it == 0) MapZoom.District else MapZoom.Store) },
                    )
                }
                ZoomControls(onZoomIn, onZoomOut, Modifier.align(Alignment.End))
            }
            LocateButton(tools.locating, onLocate, Modifier.align(Alignment.End))
        }

        if (state.isEmpty && !emptyCardClosed) {
            EmptyCard(
                state.month,
                state.autoRecordEnabled,
                onClose = onCloseEmptyCard,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
            )
        }

        if (!state.isEmpty && region.zoom != MapZoom.Store) {
            Column(
                Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    RegionLegend(Modifier.weight(1f).padding(start = 4.dp))
                    region.outside?.let { OutsideChip(it, onShowCountry) }
                }
                region.districtCard?.let { DistrictCard(it, onOpenPlace) }
                if (region.zoom == MapZoom.Country && region.provinceRows.isNotEmpty()) ProvinceCard(region.provinceRows)
            }
        } else if (state.needsPlaceCount > 0) {
            CountPill(
                count = state.needsPlaceCount,
                text = "장소 확인이 필요한 결제",
                onClick = onOpenPlaceCheck,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp),
            )
        }

        if (tools.search.open) {
            SearchOverlay(tools.search, onCloseSearch, onQueryChange, onSearch, onPickPlace)
        }
    }
}

/** 장소 검색 화면 (네이버지도처럼 지도 위를 덮는다). 결과를 누르면 닫히고 지도가 그곳으로 간다. */
@Composable
private fun SearchOverlay(
    search: MapSearchUi,
    onClose: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onPick: (Place) -> Unit,
) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(
        Modifier
            .fillMaxSize()
            // 지도는 이 화면 뒤의 별도 뷰라, 빈 곳 터치가 지도로 새지 않게 여기서 받는다.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            }
            .background(colors.background)
            .statusBarsPadding()
            .padding(top = 8.dp),
    ) {
        Row(
            Modifier.padding(start = 8.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onClose)
                    .semantics { contentDescription = "검색 닫기" },
                contentAlignment = Alignment.Center,
            ) {
                Text("‹", style = type.zoom20, color = colors.textPrimary)
            }
            SearchField(
                value = search.query,
                onValueChange = onQueryChange,
                onSearch = onSearch,
                modifier = Modifier.weight(1f),
                placeholder = "장소, 주소 검색",
                textFieldModifier = Modifier.focusRequester(focus),
            )
            Text(
                "검색",
                style = type.label14,
                color = if (search.query.isBlank()) colors.textHint else colors.primary,
                modifier = Modifier
                    .clip(WherePaidShapes.small)
                    .clickable(enabled = search.query.isNotBlank(), role = Role.Button, onClick = onSearch)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        when {
            search.status == SearchStatus.Loading -> Column(
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                repeat(4) { SkeletonRow(titleWidth = 140.dp, subtitleWidth = 210.dp) }
            }
            search.status == SearchStatus.Failed -> SearchMessage("인터넷에 연결한 뒤 다시 찾아 주세요")
            search.status == SearchStatus.Done && search.results.isEmpty() -> SearchMessage("검색 결과가 없어요")
            search.status == SearchStatus.Done -> LazyColumn(Modifier.fillMaxSize()) {
                items(search.results, key = { it.id }) { place ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onPick(place) }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(place.name, style = type.body15Medium, color = colors.textPrimary)
                        val subtitle = MapToolsRules.subtitle(place)
                        if (subtitle.isNotEmpty()) Text(subtitle, style = type.caption12, color = colors.textSecondary)
                    }
                    HairlineDivider(Modifier.padding(horizontal = 20.dp))
                }
            }
            else -> SearchMessage("가게 이름, 역, 주소를 입력하면 바로 찾아요")
        }
    }
}

@Composable
private fun SearchMessage(text: String) {
    Text(
        text,
        style = WherePaidTheme.typography.body14Medium,
        color = WherePaidTheme.colors.textSecondary,
        modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun SummaryCard(
    state: MapHomeUiState,
    selectableMonths: List<YearMonth>,
    onSelectMonth: (YearMonth) -> Unit,
    onOpenOnline: () -> Unit,
) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    var monthMenu by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .floatingShadow(WherePaidShapes.floatingCard)
            .clip(WherePaidShapes.floatingCard)
            .background(colors.background)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box {
            Row(
                Modifier.clickable(role = Role.DropdownList) { monthMenu = true },
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${state.month.monthValue}월 오프라인 소비", style = type.caption13Medium, color = colors.textSecondary)
                Text("▾", style = type.caption12Medium, color = colors.textSecondary)
            }
            DropdownMenu(expanded = monthMenu, onDismissRequest = { monthMenu = false }) {
                selectableMonths.forEach { month ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                "${month.year}년 ${month.monthValue}월",
                                style = if (month == state.month) type.body15Strong else type.body15,
                                color = if (month == state.month) colors.primary else colors.textPrimary,
                            )
                        },
                        onClick = {
                            monthMenu = false
                            onSelectMonth(month)
                        },
                    )
                }
            }
        }
        Text(state.offlineTotal.ifEmpty { "0원" }, style = type.amount28, color = colors.textPrimary)
        Row(
            Modifier.padding(top = 6.dp).clickable(role = Role.Button, onClick = onOpenOnline),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val online = state.onlineTotal
            Text(
                buildAnnotatedString {
                    if (online == null) {
                        append("이번 달 온라인 결제도 아직 없어요")
                    } else {
                        append("온라인 결제 ${online}은 ")
                        withStyle(SpanStyle(color = colors.primary)) { append("지도에 없어요") }
                    }
                },
                style = type.caption12,
                color = colors.textHint,
            )
            Text("›", style = type.body14Medium, color = colors.textSecondary)
        }
    }
}

@Composable
private fun MapHomeBanner(kind: MapBannerKind, arrivedReport: YearMonth?, onAction: (MapBannerKind) -> Unit) {
    when (kind) {
        MapBannerKind.AutoRecordOff ->
            MapBanner("자동 기록이 꺼져 있어요", BannerTone.Dark, actionText = "켜기", onAction = { onAction(kind) })
        MapBannerKind.LocationNotAlways ->
            MapBanner("결제 장소를 찾으려면 위치를 항상 허용해 주세요", BannerTone.Dark, actionText = "설정", onAction = { onAction(kind) })
        MapBannerKind.ReportArrived ->
            MapBanner("${arrivedReport?.monthValue ?: ""}월 리포트가 도착했어요", BannerTone.Accent, actionText = "보기 ›", onAction = { onAction(kind) })
        MapBannerKind.Offline ->
            MapBanner("오프라인 · 저장된 지도만 보여요", BannerTone.Muted)
    }
}

/** 시안 60:71 "Empty block". 오른쪽 위 ✕는 시안 밖 추가 (카드가 지도를 가려서 닫을 수 있게). */
@Composable
private fun EmptyCard(month: YearMonth, autoRecordEnabled: Boolean, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    Box(
        modifier
            .floatingShadow(WherePaidShapes.floatingCard)
            .clip(WherePaidShapes.floatingCard)
            .background(colors.background),
    ) {
        Column(
            Modifier.padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Canvas(Modifier.size(56.dp)) {
                drawCircle(colors.primaryContainer)
                drawCircle(colors.background, radius = 10.dp.toPx())
                drawCircle(colors.primary, radius = 8.dp.toPx())
            }
            Spacer(Modifier.height(4.dp))
            Text("${month.monthValue}월에 기록된 결제가 없어요", style = type.title18, color = colors.textPrimary)
            Text(
                "토스로 결제하면 자동으로\n지도에 찍혀요",
                style = type.paragraph15,
                color = colors.textTertiary,
                textAlign = TextAlign.Center,
            )
            if (autoRecordEnabled) {
                StatusBadge("✓ 자동 기록 켜짐", colors.successContainer, colors.success)
            }
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(36.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClose)
                .semantics { contentDescription = "닫기" },
            contentAlignment = Alignment.Center,
        ) {
            Text("✕", style = type.body15Medium, color = colors.textSecondary)
        }
    }
}

/** 미리보기와 지도 SDK가 없는 환경용 지도 자리. */
@Composable
fun MapPlaceholder(modifier: Modifier = Modifier) {
    Box(modifier.background(WherePaidTheme.colors.mapBackground))
}

/** 결제가 없을 때 [동네]의 기준: 서울시청. */
private val SEOUL_CITY_HALL = LatLng(37.5665, 126.9780)

/** L1 전국을 볼 때 카메라 중심. */
private val KOREA_CENTER = LatLng(36.35, 127.85)

/** [매장] 토글의 줌 (L3). */
private const val STORE_VIEW_ZOOM = 15

/** 검색 칸·카드·배너가 차지하는 위쪽 높이 (카메라를 맞출 때 피한다). */
private const val SUMMARY_CARD_SPACE_DP = 220

/** 하단 탭·"장소 확인" 칩이 차지하는 아래쪽 높이 ([매장] 토글 카메라를 맞출 때 피한다). */
private const val STORE_VIEW_BOTTOM_SPACE_DP = 140

// --- 시안 상태별 미리보기 ---

private val previewMonth = YearMonth.of(2026, 10)

@Composable
private fun Preview(
    signals: MapSignals = MapSignals(),
    empty: Boolean = false,
    zoom: MapZoom = MapZoom.Store,
    tools: MapToolsUi = MapToolsUi(),
) {
    val transactions = if (empty) emptyList() else SampleData.transactions(previewMonth)
    val needs = transactions.count { it.needsPlace }
    val state = toMapHomeUiState(previewMonth, transactions, needs, signals)
    WherePaidTheme {
        MapHomeScreen(
            state, regionUi(state.regions, zoom, state.regions.districts.firstOrNull()?.key), {}, {}, {}, listOf(previewMonth), {}, {}, {}, {}, {}, {},
            tools = tools,
        )
    }
}

@Preview(name = "기본 (66:2)", showBackground = true, widthDp = 360, heightDp = 728)
@Composable
private fun MapHomeDefaultPreview() = Preview()

@Preview(name = "비어 있음 (60:7)", showBackground = true, widthDp = 360, heightDp = 728)
@Composable
private fun MapHomeEmptyPreview() = Preview(empty = true)

@Preview(name = "자동 기록 꺼짐 (7:116)", showBackground = true, widthDp = 360, heightDp = 728)
@Composable
private fun MapHomeAutoRecordOffPreview() = Preview(MapSignals(autoRecordEnabled = false))

@Preview(name = "위치 사용 중에만 (60:79)", showBackground = true, widthDp = 360, heightDp = 728)
@Composable
private fun MapHomeLocationPreview() = Preview(MapSignals(locationAlwaysAllowed = false))

@Preview(name = "리포트 도착 (60:147)", showBackground = true, widthDp = 360, heightDp = 728)
@Composable
private fun MapHomeReportPreview() = Preview(MapSignals(arrivedReport = previewMonth))

@Preview(name = "오프라인 (60:215)", showBackground = true, widthDp = 360, heightDp = 728)
@Composable
private fun MapHomeOfflinePreview() = Preview(MapSignals(isOnline = false))

@Preview(name = "줌 L2 동네 (63:29)", showBackground = true, widthDp = 360, heightDp = 728)
@Composable
private fun MapHomeDistrictPreview() = Preview(zoom = MapZoom.District)

@Preview(name = "줌 L1 전국 (71:20)", showBackground = true, widthDp = 360, heightDp = 728)
@Composable
private fun MapHomeCountryPreview() = Preview(zoom = MapZoom.Country)

@Preview(name = "장소 검색 결과 (시안 밖)", showBackground = true, widthDp = 360, heightDp = 728)
@Composable
private fun MapHomeSearchPreview() = Preview(
    tools = MapToolsUi(search = MapSearchUi(open = true, query = "스타벅스", status = SearchStatus.Done, results = SampleData.places.take(4))),
)

@Preview(name = "장소 검색 결과 없음 (시안 밖)", showBackground = true, widthDp = 360, heightDp = 728)
@Composable
private fun MapHomeSearchEmptyPreview() = Preview(
    tools = MapToolsUi(search = MapSearchUi(open = true, query = "없는가게", status = SearchStatus.Done)),
)

@Preview(name = "내 위치 찾는 중 · 검색한 곳 (시안 밖)", showBackground = true, widthDp = 360, heightDp = 728)
@Composable
private fun MapHomeLocatingPreview() = Preview(tools = MapToolsUi(locating = true, searched = SampleData.places.first()))
