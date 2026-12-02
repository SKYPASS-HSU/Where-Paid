package com.wherepaid.app.feature.map.home

import android.content.Context
import android.util.Log
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kakao.vectormap.KakaoMap
import com.kakao.vectormap.KakaoMapReadyCallback
import com.kakao.vectormap.KakaoMapSdk
import com.kakao.vectormap.MapAuthException
import com.kakao.vectormap.MapLifeCycleCallback
import com.kakao.vectormap.MapView
import com.kakao.vectormap.camera.CameraAnimation
import com.kakao.vectormap.camera.CameraUpdateFactory
import com.kakao.vectormap.label.CompetitionType
import com.kakao.vectormap.label.LabelLayer
import com.kakao.vectormap.label.LabelLayerOptions
import com.kakao.vectormap.label.LabelOptions
import com.kakao.vectormap.label.LabelStyle
import com.kakao.vectormap.label.LabelStyles
import com.kakao.vectormap.label.OrderingType
import com.wherepaid.app.core.designsystem.component.MapPinBitmaps
import com.wherepaid.app.core.designsystem.component.PinBitmap
import androidx.compose.ui.graphics.toArgb
import com.kakao.vectormap.shape.MapPoints
import com.kakao.vectormap.shape.PolygonOptions
import com.kakao.vectormap.shape.PolygonStyles
import com.kakao.vectormap.shape.ShapeLayer
import com.kakao.vectormap.shape.ShapeLayerOptions
import com.kakao.vectormap.shape.ShapeManager
import com.wherepaid.app.core.designsystem.theme.WherePaidColors
import com.wherepaid.app.core.designsystem.theme.WherePaidTheme
import com.wherepaid.app.feature.map.region.KoreaRegions
import com.wherepaid.app.core.model.LatLng
import com.kakao.vectormap.LatLng as KakaoLatLng

private const val TAG = "KakaoMapLayer"

/** 카카오맵 SDK 초기화. Application.onCreate에서 한 번. 키가 비어 있으면 하지 않고 false. */
fun initKakaoMap(context: Context, nativeAppKey: String): Boolean {
    if (nativeAppKey.isBlank()) return false
    KakaoMapSdk.init(context, nativeAppKey)
    return true
}

/** 화면의 줌 버튼이 지도를 움직이게 하는 손잡이. */
@Stable
class MapController {
    internal var map: KakaoMap? by mutableStateOf(null)

    /** 지금 카메라 줌 레벨. 카메라가 멈출 때마다 바뀐다 (줌 단계 [MapZoomLevels]). */
    var zoomLevel: Int by mutableStateOf(DEFAULT_ZOOM)
        internal set

    // 버튼으로 옮길 때는 줌 단계를 바로 바꾼다. 카메라가 멈췄다는 신호를 기다리면 [매장]을 눌러도
    // 핀 레이어가 한동안(손으로 한 번 더 움직일 때까지) 숨어 있었다. 멈춘 뒤 실제 줌으로 다시 맞춘다.
    fun zoomIn() {
        val map = map ?: return
        zoomLevel += 1
        map.moveCamera(CameraUpdateFactory.zoomIn(), CameraAnimation.from(200))
    }

    fun zoomOut() {
        val map = map ?: return
        zoomLevel -= 1
        map.moveCamera(CameraUpdateFactory.zoomOut(), CameraAnimation.from(200))
    }

    /** [동네|매장] 토글, 지역 누르기, "○○ 밖 n건" 칩. 손가락 줌과 같은 결과가 되게 카메라만 움직인다. */
    fun moveTo(center: LatLng, zoomLevel: Int) {
        val map = map ?: return
        this.zoomLevel = zoomLevel
        map.moveCamera(CameraUpdateFactory.newCenterPosition(center.toKakao(), zoomLevel), CameraAnimation.from(300))
    }

    /** 지금 지도 가운데. 지도가 아직 안 떴으면 null. 장소 검색을 보고 있는 곳 가까운 순으로 할 때 쓴다. */
    fun center(): LatLng? = map?.cameraPosition?.position?.let { LatLng(it.latitude, it.longitude) }
}

/**
 * 지도 엔진([MapView])과 카메라, 이미 그린 핀·색칠을 **탭을 오가도** 그대로 둔다.
 * 지도 탭을 떠날 때마다 엔진을 내리면 돌아올 때 지도가 처음부터 다시 뜨고(타일, 핀, 색칠) 카메라도 처음 자리로 가서
 * 장소 확인 ↔ 지도 이동이 끊겨 보였다. 앱 내비게이션처럼 탭보다 오래 사는 곳에서 [rememberKakaoMapHolder]로 만든다.
 */
@Stable
class KakaoMapHolder internal constructor() {
    val controller = MapController()
    internal var mapView: MapView? = null
    internal var problem: MapProblem? by mutableStateOf(null)
    internal var fittedKey: Any? = null
    /** 지도 탭이 떠 있는지. [KakaoMapSurface]가 이 값으로 지도를 보이고 멈춘다. */
    internal var showing: Boolean by mutableStateOf(false)
    internal val pinCache = mutableMapOf<String, PinBitmap>()

    /** 지금까지 만든 핀 레이어 수 ([drawPins]: 핀 하나에 레이어 하나). */
    internal var pinLayerCount = 0

    /** 핀이 보이는 줌(L3)인지. 새로 그리는 핀 레이어도 이 값을 따른다. */
    internal var pinsVisible = true

    /** 레이어마다 마지막으로 그린 값. 같으면 탭에 돌아와도 다시 그리지 않는다. */
    internal val drawn = mutableMapOf<String, Any?>()
    internal var onPinClick: (MapPin) -> Unit = {}
    internal var onMapTap: (LatLng) -> Unit = {}

    internal fun redrawIfChanged(layer: String, value: Any?, draw: () -> Unit) {
        if (drawn.containsKey(layer) && drawn[layer] == value) return
        draw()
        drawn[layer] = value
    }

    internal fun release() {
        mapView?.finish()
        mapView = null
        controller.map = null
        drawn.clear()
    }
}

/** 화면(Activity)이 살아 있는 동안 지도 엔진 하나를 유지한다. 컴포지션에서 빠지면 엔진을 내린다. */
@Composable
fun rememberKakaoMapHolder(): KakaoMapHolder {
    val holder = remember { KakaoMapHolder() }
    DisposableEffect(holder) { onDispose { holder.release() } }
    return holder
}

/** 지도를 못 그리는 이유. 지도 자리에 회색 바탕과 함께 보여 준다. */
internal sealed interface MapProblem {
    data object NoKey : MapProblem
    data class Auth(val code: Int) : MapProblem
    data class Other(val message: String?) : MapProblem
}

/**
 * 카카오맵 + 핀. 공식 Compose API가 없어 [MapView]를 감싼다.
 * - 화면 수명주기에 맞춰 resume/pause를 부른다 (공식 문서: 안 하면 알 수 없는 크래시)
 * - [cameraKey]가 바뀔 때(달을 바꿀 때) 핀이 모두 보이게 카메라를 맞춘다. 그 사이 사용자가 움직인 화면은 건드리지 않는다
 * - [contentPaddingTopDp]만큼 위쪽은 카드에 가려지므로 카메라를 맞출 때 피한다
 */
@Composable
fun KakaoMapLayer(
    pins: List<MapPin>,
    cameraKey: Any,
    /** 핀 상세(S-03)가 열린 매장. 이 핀은 테두리가 진해진다. */
    selectedPlaceId: String? = null,
    holder: KakaoMapHolder,
    onPinClick: (MapPin) -> Unit,
    modifier: Modifier = Modifier,
    contentPaddingTopDp: Int = 0,
    /** 줌 L1·L2 지역 색칠. null이면 그리지 않는다 (경계 데이터를 읽는 중). */
    regionOverlay: RegionOverlay? = null,
    /** 지도 빈 곳(핀이 아닌 곳)을 눌렀을 때. L1·L2에서 지역을 고르는 데 쓴다. */
    onMapTap: (LatLng) -> Unit = {},
    /** 내 위치 점, 검색으로 고른 곳. 결제 핀과 따로 그리고 줌 단계와 상관없이 보인다. */
    markers: List<MapMarker> = emptyList(),
) {
    if (!KakaoMapSdk.isInitialized()) {
        MapUnavailable(MapProblem.NoKey, modifier)
        return
    }
    val context = LocalContext.current
    val density = LocalDensity.current
    val controller = holder.controller
    holder.onPinClick = onPinClick
    holder.onMapTap = onMapTap
    val bitmaps = remember(context) { MapPinBitmaps(context) }

    // 지도 자체는 [KakaoMapSurface]가 이 화면 뒤에 그린다. 이 화면이 떠 있는 동안만 보이게 한다.
    DisposableEffect(holder) {
        holder.showing = true
        onDispose { holder.showing = false }
    }

    val map = controller.map
    LaunchedEffect(map, pins, selectedPlaceId) {
        if (map == null) return@LaunchedEffect
        holder.redrawIfChanged("pins", Triple(map, pins, selectedPlaceId)) { drawPins(map, pins, selectedPlaceId, holder, bitmaps) }
    }

    LaunchedEffect(map, markers) {
        val layer = map?.markerLayer() ?: return@LaunchedEffect
        holder.redrawIfChanged("markers", map to markers) { drawMarkers(layer, markers, bitmaps) }
    }

    // 지역 색칠은 줌 단계·그 달 값이 바뀔 때만 다시 그린다 (고른 구가 바뀔 때는 테두리만)
    val shapes = regionOverlay?.shapes
    val zoom = regionOverlay?.zoom ?: MapZoom.Store
    LaunchedEffect(map, zoom) {
        holder.pinsVisible = zoom == MapZoom.Store
        if (map == null) return@LaunchedEffect
        for (i in 0 until holder.pinLayerCount) map.pinLayer(i)?.setVisible(holder.pinsVisible)
    }
    LaunchedEffect(map, shapes, zoom, regionOverlay?.provinceLevels, regionOverlay?.districtLevels) {
        if (map == null) return@LaunchedEffect
        holder.redrawIfChanged("fills", listOf(map, shapes, zoom, regionOverlay?.provinceLevels, regionOverlay?.districtLevels)) {
            drawRegionFills(map, regionOverlay, density.density)
        }
    }
    LaunchedEffect(map, shapes, zoom, regionOverlay?.selectedDistrict) {
        if (map == null) return@LaunchedEffect
        holder.redrawIfChanged("outline", listOf(map, shapes, zoom, regionOverlay?.selectedDistrict)) {
            drawSelectedOutline(map, regionOverlay, density.density)
        }
    }
    LaunchedEffect(map, shapes, regionOverlay?.labels) {
        val labels = map?.regionLabelLayer() ?: return@LaunchedEffect
        holder.redrawIfChanged("labels", listOf(map, shapes, regionOverlay?.labels)) {
            drawRegionLabels(labels, regionOverlay, bitmaps)
        }
    }

    LaunchedEffect(map, cameraKey, pins.isNotEmpty()) {
        if (map == null || pins.isEmpty() || holder.fittedKey == cameraKey) return@LaunchedEffect
        val points = pins.map { it.latLng.toKakao() }.toTypedArray()
        if (points.size == 1) {
            map.moveCamera(CameraUpdateFactory.newCenterPosition(points.first(), SINGLE_PIN_ZOOM))
        } else {
            val padding = with(density) { (FIT_PADDING_DP + contentPaddingTopDp / 2).dp.roundToPx() }
            map.moveCamera(CameraUpdateFactory.fitMapPoints(points, padding))
        }
        holder.fittedKey = cameraKey
    }

    // 지도는 뒤에 있으니 여기서는 비워 두고(터치는 뒤의 지도로 간다), 지도를 못 그릴 때만 안내를 덮는다.
    Box(modifier) {
        holder.problem?.let { MapUnavailable(it, Modifier.fillMaxSize()) }
    }
}

/**
 * 카카오맵 화면. 탭보다 오래 살도록 앱 내비게이션의 화면들 **뒤에** 한 번만 놓는다.
 * 지도 탭([KakaoMapLayer])이 떠 있을 때만 보이고 움직이며, 다른 화면에서는 숨기고 멈춘다.
 *
 * MapView를 화면에서 떼었다 다시 붙이면 SDK 2.15.2는 검은 화면으로 남아서, 붙인 채로 보이기만 바꾼다.
 */
@Composable
fun KakaoMapSurface(holder: KakaoMapHolder, modifier: Modifier = Modifier) {
    if (!KakaoMapSdk.isInitialized()) return
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember(holder, context) { holder.mapView ?: createMapView(context, holder).also { holder.mapView = it } }
    val showing = holder.showing
    var resumed by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> resumed = true
                Lifecycle.Event.ON_PAUSE -> resumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // 앱이 앞에 있고 지도 탭일 때만 엔진을 돌린다 (공식 문서: resume/pause를 화면 수명에 맞춰야 한다)
    LaunchedEffect(showing, resumed) {
        if (showing && resumed) mapView.resume() else mapView.pause()
    }

    AndroidView(
        factory = { mapView },
        update = { it.visibility = if (showing) View.VISIBLE else View.INVISIBLE },
        modifier = modifier,
    )
}

/** 지도 엔진을 만든다. 클릭 콜백은 [KakaoMapHolder]의 최신 값을 부른다. */
private fun createMapView(context: Context, holder: KakaoMapHolder): MapView = MapView(context).apply {
    start(
        object : MapLifeCycleCallback() {
            override fun onMapDestroy() {
                holder.controller.map = null
            }

            override fun onMapError(error: Exception) {
                Log.w(TAG, "map error", error)
                holder.problem = if (error is MapAuthException) MapProblem.Auth(error.errorCode) else MapProblem.Other(error.message)
            }
        },
        object : KakaoMapReadyCallback() {
            override fun getPosition(): KakaoLatLng = DEFAULT_CENTER.toKakao()

            override fun getZoomLevel(): Int = DEFAULT_ZOOM

            override fun onMapReady(map: KakaoMap) {
                map.setOnLabelClickListener { _, _, label ->
                    when (val tag = label.tag) {
                        is MapPin -> holder.onPinClick(tag)
                        // 지역 이름표를 누르면 그 지역을 누른 것과 같다
                        is LatLng -> holder.onMapTap(tag)
                    }
                    true
                }
                map.setOnMapClickListener { _, latLng, _, _ -> holder.onMapTap(LatLng(latLng.latitude, latLng.longitude)) }
                map.setOnCameraMoveEndListener { _, position, _ -> holder.controller.zoomLevel = position.zoomLevel }
                holder.controller.zoomLevel = map.zoomLevel
                holder.controller.map = map
            }
        },
    )
}

/**
 * 핀을 그린다. 카카오맵은 **같은 레이어 안** 라벨끼리 겹치면 순위(rank)가 낮은 쪽을 숨긴다. 그래서 핀을 한 레이어에 두었을 때
 * 성수역처럼 핀이 모인 곳에서는 느낌표(최고 순위)만 보이고 매장 핀·회색 ? 핀은 크게 확대해야 보였다.
 * 핀마다 레이어를 따로 두고 레이어끼리는 경쟁하지 않게(None) 해서 겹쳐도 모두 보이게 한다.
 * 겹치는 순서는 레이어 zOrder로: 순위가 낮은 핀(회색 ?)부터 아래에 깔고 느낌표가 맨 위.
 */
private fun drawPins(map: KakaoMap, pins: List<MapPin>, selectedPlaceId: String?, holder: KakaoMapHolder, bitmaps: MapPinBitmaps) {
    val ordered = pins.sortedBy(::pinRank)
    // 남는 레이어(지난번보다 핀이 줄었을 때)는 비워 둔다
    for (i in ordered.size until holder.pinLayerCount) map.pinLayer(i)?.removeAll()
    holder.pinLayerCount = maxOf(holder.pinLayerCount, ordered.size)
    ordered.forEachIndexed { index, pin ->
        val layer = map.pinLayer(index) ?: return
        layer.removeAll()
        layer.setZOrder(PIN_Z_ORDER_BASE + index)
        layer.setVisible(holder.pinsVisible)
        val selected = pin is MapPin.Store && pin.placeId == selectedPlaceId
        val bitmap = holder.pinCache.getOrPut(pin.cacheKey(selected)) {
            when (pin) {
                is MapPin.Store -> bitmaps.storePin(pin.amount, pin.name, pin.diameterDp, selected)
                is MapPin.Ambiguous -> bitmaps.ambiguousPin()
                is MapPin.Unmatched -> bitmaps.unmatchedPin()
            }
        }
        val style = LabelStyle.from(bitmap.bitmap).setAnchorPoint(0.5f, bitmap.anchorY).setApplyDpScale(false)
        layer.addLabel(
            LabelOptions.from(pin.latLng.toKakao())
                .setStyles(LabelStyles.from(style))
                .setTag(pin)
                .setClickable(true)
                .setRank(pinRank(pin)),
        )
    }
}

private fun drawMarkers(layer: LabelLayer, markers: List<MapMarker>, bitmaps: MapPinBitmaps) {
    layer.removeAll()
    markers.forEach { marker ->
        val bitmap = when (marker) {
            is MapMarker.MyLocation -> bitmaps.myLocationDot()
            is MapMarker.Searched -> bitmaps.searchedPin(marker.name)
        }
        layer.addLabel(
            LabelOptions.from(marker.latLng.toKakao())
                .setStyles(LabelStyles.from(LabelStyle.from(bitmap.bitmap).setAnchorPoint(0.5f, bitmap.anchorY).setApplyDpScale(false)))
                // 검색한 곳이 내 위치 점 위에
                .setRank(if (marker is MapMarker.Searched) 2L else 1L),
        )
    }
}

private fun drawRegionLabels(layer: LabelLayer, overlay: RegionOverlay?, bitmaps: MapPinBitmaps) {
    layer.removeAll()
    overlay ?: return
    overlay.labels.forEachIndexed { i, label ->
        val shape = overlay.shapes?.get(label.key) ?: return@forEachIndexed
        val bitmap = bitmaps.regionLabel(label.name, label.amount)
        layer.addLabel(
            LabelOptions.from(shape.label.toKakao())
                .setStyles(LabelStyles.from(LabelStyle.from(bitmap.bitmap).setAnchorPoint(0.5f, 0.5f).setApplyDpScale(false)))
                // 겹치면 순위 낮은 이름표를 숨기고, 선택한 지역은 항상 보인다 (개발 참고 §4)
                .setRank(if (label.selected) Long.MAX_VALUE else (overlay.labels.size - i).toLong())
                .setTag(shape.label)
                .setClickable(true),
        )
    }
}

@Composable
private fun MapUnavailable(problem: MapProblem, modifier: Modifier = Modifier) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    val reason = when (problem) {
        MapProblem.NoKey -> "local.properties에 kakao.nativeAppKey를 넣어 주세요"
        is MapProblem.Auth -> when (problem.code) {
            401, 403 -> "카카오 콘솔에 패키지명과 키 해시가 등록됐는지 확인해 주세요 (${problem.code})"
            429 -> "지도 사용량 한도를 넘었어요 (429)"
            else -> "지도 인증에 실패했어요 (${problem.code})"
        }
        is MapProblem.Other -> "잠시 후 다시 열어 주세요"
    }
    Box(modifier.fillMaxSize().background(colors.mapBackground), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("지도를 불러오지 못했어요", style = type.body15Strong, color = colors.textSecondary)
            Text(reason, style = type.caption12, color = colors.textSecondary)
        }
    }
}

/** [index]번째 핀 레이어 (핀 하나에 하나, [drawPins]). 다른 레이어·지도 이름표와 경쟁하지 않는다. */
private fun KakaoMap.pinLayer(index: Int): LabelLayer? {
    val manager = labelManager ?: return null
    val id = "$PIN_LAYER_ID-$index"
    return manager.getLayer(id) ?: manager.addLayer(
        LabelLayerOptions.from(id)
            .setCompetitionType(CompetitionType.None)
            .setOrderingType(OrderingType.Rank),
    )
}

/** 줌 L1·L2에 칠할 것. [shapes]는 [KoreaRegions.load]로 한 번 읽어 둔다. */
data class RegionOverlay(
    val shapes: KoreaRegions?,
    val zoom: MapZoom,
    val provinceLevels: Map<String, Int>,
    val districtLevels: Map<String, Int>,
    val labels: List<RegionLabel>,
    /** L2에서 고른 구. 테두리를 진하게 (#191F28 2.4dp). */
    val selectedDistrict: String?,
)

/**
 * L1은 시·도, L2는 시·군·구를 색칠 단계대로 채운다 (개발 참고 §3: 경계선 흰색 1dp). L3에서는 지운다.
 */
private fun drawRegionFills(map: KakaoMap, overlay: RegionOverlay?, density: Float) {
    val layer = map.shapeLayer(REGION_SHAPE_LAYER_ID, zOrder = ShapeManager.DEFAULT_Z_ORDER) ?: return
    layer.removeAll()
    val shapes = overlay?.shapes ?: return
    val (regions, levels) = when (overlay.zoom) {
        MapZoom.Country -> shapes.provinces to overlay.provinceLevels
        MapZoom.District -> shapes.districts to overlay.districtLevels
        MapZoom.Store -> return
    }
    val colors = WherePaidColors()
    val border = colors.background.toArgb()
    regions.groupBy { levels[it.key] ?: 0 }.forEach { (level, group) ->
        val style = PolygonStyles.from(colors.regionScale[level].toArgb(), density, border)
        layer.addPolygons(group.flatMap { it.rings }, style)
    }
}

/** L2에서 고른 구의 테두리 (#191F28 2.4dp). 채움 레이어 위 별도 레이어. */
private fun drawSelectedOutline(map: KakaoMap, overlay: RegionOverlay?, density: Float) {
    val layer = map.shapeLayer(REGION_OUTLINE_LAYER_ID, zOrder = ShapeManager.DEFAULT_Z_ORDER + 1) ?: return
    layer.removeAll()
    if (overlay?.zoom != MapZoom.District) return
    val rings = overlay.shapes?.get(overlay.selectedDistrict ?: return)?.rings ?: return
    val style = PolygonStyles.from(android.graphics.Color.TRANSPARENT, 2.4f * density, WherePaidColors().inverseSurface.toArgb())
    layer.addPolygons(rings, style)
}

/** 비동기로 넣는다 (동기 addPolygon은 테두리마다 그리기를 기다려서 수백 개면 수 초가 걸린다). */
private fun ShapeLayer.addPolygons(rings: List<List<LatLng>>, style: PolygonStyles) {
    rings.forEach { ring ->
        addPolygon(PolygonOptions.from(MapPoints.fromLatLng(ring.map { it.toKakao() }), style)) { _, _ -> }
    }
}

private fun KakaoMap.shapeLayer(id: String, zOrder: Int): ShapeLayer? {
    val manager = shapeManager ?: return null
    return manager.getLayer(id) ?: manager.addLayer(ShapeLayerOptions.from(id, zOrder))
}

/** 내 위치·검색 표시 레이어. 결제 핀 레이어와 달리 지역 색칠 단계(L1·L2)에서도 숨기지 않는다. */
private fun KakaoMap.markerLayer(): LabelLayer? {
    val manager = labelManager ?: return null
    return manager.getLayer(MARKER_LAYER_ID) ?: manager.addLayer(
        LabelLayerOptions.from(MARKER_LAYER_ID)
            .setCompetitionType(CompetitionType.None)
            .setOrderingType(OrderingType.Rank),
    )
}

private fun KakaoMap.regionLabelLayer(): LabelLayer? {
    val manager = labelManager ?: return null
    return manager.getLayer(REGION_LABEL_LAYER_ID) ?: manager.addLayer(
        LabelLayerOptions.from(REGION_LABEL_LAYER_ID)
            // 이름표끼리만 겹침을 따져 순위 낮은 것을 숨긴다 (지도 POI와는 다투지 않음)
            .setCompetitionType(CompetitionType.Same)
            .setOrderingType(OrderingType.Rank),
    )
}

private const val REGION_SHAPE_LAYER_ID = "wherepaid-regions"
private const val REGION_OUTLINE_LAYER_ID = "wherepaid-region-outline"
private const val REGION_LABEL_LAYER_ID = "wherepaid-region-labels"

private fun MapPin.cacheKey(selected: Boolean): String = when (this) {
    is MapPin.Store -> "store|$amount|$name|$diameterDp|$selected"
    is MapPin.Ambiguous -> "ambiguous"
    is MapPin.Unmatched -> "unmatched"
}

private fun LatLng.toKakao(): KakaoLatLng = KakaoLatLng.from(latitude, longitude)

private const val PIN_LAYER_ID = "wherepaid-pins"

/** 핀 레이어 zOrder 시작값 (지역 색칠 이름표 레이어보다 위). */
private const val PIN_Z_ORDER_BASE = 10_000
private const val MARKER_LAYER_ID = "wherepaid-markers"

/** 결제가 없을 때 처음 보여 줄 곳: 서울시청. */
private val DEFAULT_CENTER = LatLng(37.5665, 126.9780)
private const val DEFAULT_ZOOM = 15
private const val SINGLE_PIN_ZOOM = 16
private const val FIT_PADDING_DP = 72
