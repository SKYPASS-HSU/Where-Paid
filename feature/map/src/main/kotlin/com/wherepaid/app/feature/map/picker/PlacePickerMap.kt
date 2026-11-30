package com.wherepaid.app.feature.map.picker

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import com.wherepaid.app.core.designsystem.theme.WherePaidTheme
import com.wherepaid.app.core.model.LatLng
import com.wherepaid.app.core.model.Place
import com.kakao.vectormap.LatLng as KakaoLatLng

private const val TAG = "PlacePickerMap"

/**
 * S-06 매장 찾기의 작은 지도. 검색 결과를 목록과 같은 번호 핀으로 찍고, 핀을 누르면 그 매장을 고른다.
 *
 * 지도 탭의 지도 엔진([com.wherepaid.app.feature.map.home.KakaoMapSurface])은 지도 탭에서만 보이므로,
 * 이 화면에서는 엔진을 하나 더 띄우고 화면을 떠나면 내린다. 매장 찾기 모듈(:feature:placecheck)은 이 모듈을
 * 의존하지 않고, 앱 내비게이션이 이 함수를 매장 찾기 화면의 지도 자리(슬롯)에 넣는다.
 *
 * @param places 목록 번호와 매장 (번호는 1부터)
 */
@Composable
fun PlacePickerMap(
    places: List<Pair<Int, Place>>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!KakaoMapSdk.isInitialized()) {
        Box(modifier.background(WherePaidTheme.colors.mapBackground), contentAlignment = Alignment.Center) {
            Text("지도를 불러오지 못했어요", style = WherePaidTheme.typography.caption13Medium, color = WherePaidTheme.colors.textSecondary)
        }
        return
    }
    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val bitmaps = remember(context) { MapPinBitmaps(context) }
    val currentOnSelect by rememberUpdatedState(onSelect)
    var map by remember { mutableStateOf<KakaoMap?>(null) }
    val initialCenter = places.firstOrNull()?.second?.latLng ?: SEOUL_CITY_HALL

    val mapView = remember(context) {
        MapView(context).apply {
            start(
                object : MapLifeCycleCallback() {
                    override fun onMapDestroy() {
                        map = null
                    }

                    override fun onMapError(error: Exception) {
                        Log.w(TAG, "map error", error)
                    }
                },
                object : KakaoMapReadyCallback() {
                    override fun getPosition(): KakaoLatLng = initialCenter.toKakao()

                    override fun getZoomLevel(): Int = DEFAULT_ZOOM

                    override fun onMapReady(ready: KakaoMap) {
                        ready.setOnLabelClickListener { _, _, label ->
                            (label.tag as? String)?.let { currentOnSelect(it) }
                            true
                        }
                        map = ready
                    }
                },
            )
        }
    }

    // 화면 수명에 맞춰 resume/pause, 화면을 떠나면 엔진을 내린다 (공식 문서).
    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.resume()
                Lifecycle.Event.ON_PAUSE -> mapView.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.finish()
        }
    }

    LaunchedEffect(map, places, selectedId) {
        val layer = map?.pickerLayer() ?: return@LaunchedEffect
        drawPins(layer, places, selectedId, bitmaps)
    }

    // 검색 결과가 바뀌면 핀이 모두 보이게
    LaunchedEffect(map, places) {
        val m = map ?: return@LaunchedEffect
        val points = places.map { it.second.latLng.toKakao() }
        when {
            points.isEmpty() -> Unit
            points.size == 1 -> m.moveCamera(CameraUpdateFactory.newCenterPosition(points.first(), SINGLE_ZOOM))
            else -> m.moveCamera(CameraUpdateFactory.fitMapPoints(points.toTypedArray(), with(density) { FIT_PADDING.roundToPx() }))
        }
    }

    // 목록에서 고르면 그 핀으로
    LaunchedEffect(map, selectedId) {
        val m = map ?: return@LaunchedEffect
        val place = places.firstOrNull { it.second.id == selectedId }?.second ?: return@LaunchedEffect
        m.moveCamera(CameraUpdateFactory.newCenterPosition(place.latLng.toKakao()), CameraAnimation.from(250))
    }

    AndroidView(factory = { mapView }, modifier = modifier)
}

private fun drawPins(layer: LabelLayer, places: List<Pair<Int, Place>>, selectedId: String?, bitmaps: MapPinBitmaps) {
    layer.removeAll()
    places.forEach { (number, place) ->
        val selected = place.id == selectedId
        val pin = bitmaps.numberPin(number, selected)
        layer.addLabel(
            LabelOptions.from(place.latLng.toKakao())
                .setStyles(LabelStyles.from(LabelStyle.from(pin.bitmap).setAnchorPoint(0.5f, pin.anchorY).setApplyDpScale(false)))
                .setTag(place.id)
                .setClickable(true)
                // 고른 핀이 맨 위, 나머지는 번호가 작을수록 위
                .setRank(if (selected) Long.MAX_VALUE else (places.size - number).toLong()),
        )
    }
}

private fun KakaoMap.pickerLayer(): LabelLayer? {
    val manager = labelManager ?: return null
    return manager.getLayer(LAYER_ID) ?: manager.addLayer(
        LabelLayerOptions.from(LAYER_ID)
            .setCompetitionType(CompetitionType.None)
            .setOrderingType(OrderingType.Rank),
    )
}

private fun LatLng.toKakao(): KakaoLatLng = KakaoLatLng.from(latitude, longitude)

private const val LAYER_ID = "wherepaid-find-place"
private const val DEFAULT_ZOOM = 15
private const val SINGLE_ZOOM = 16
private val FIT_PADDING = 40.dp
private val SEOUL_CITY_HALL = LatLng(37.5665, 126.9780)
