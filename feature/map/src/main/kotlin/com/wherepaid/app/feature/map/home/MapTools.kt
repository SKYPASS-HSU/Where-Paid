package com.wherepaid.app.feature.map.home

import com.wherepaid.app.core.model.LatLng
import com.wherepaid.app.core.model.LocationFailure
import com.wherepaid.app.core.model.Place

/** 지도 도구: ⊙ 내 위치, 장소 검색. 결제 기록과 따로 화면에만 있다 (저장하지 않음). */
data class MapToolsUi(
    /** 위치를 재는 중 (⊙ 버튼이 주황, 다시 누를 수 없음). */
    val locating: Boolean = false,
    /** 마지막으로 잰 내 위치. 지도에 파란 점. */
    val myLocation: LatLng? = null,
    /** 검색에서 고른 곳. 지도에 진한 표시. */
    val searched: Place? = null,
    val search: MapSearchUi = MapSearchUi(),
) {
    /** 지도에 찍을 표시. */
    val markers: List<MapMarker>
        get() = listOfNotNull(
            myLocation?.let { MapMarker.MyLocation(it) },
            searched?.let { MapMarker.Searched(it.id, it.latLng, it.name) },
        )
}

data class MapSearchUi(
    /** 검색 화면이 열려 있는지. */
    val open: Boolean = false,
    val query: String = "",
    val status: SearchStatus = SearchStatus.Idle,
    val results: List<Place> = emptyList(),
)

enum class SearchStatus { Idle, Loading, Done, Failed }

/** 결제 핀과 따로 그리는 지도 표시. 줌 단계와 상관없이 항상 보인다. */
sealed interface MapMarker {
    val latLng: LatLng

    data class MyLocation(override val latLng: LatLng) : MapMarker

    data class Searched(val placeId: String, override val latLng: LatLng, val name: String) : MapMarker
}

object MapToolsRules {
    fun locateFailedMessage(reason: LocationFailure): String = when (reason) {
        LocationFailure.NO_PERMISSION -> "위치 권한을 허용하면 내 위치를 볼 수 있어요"
        LocationFailure.LOCATION_DISABLED -> "휴대폰의 위치 기능을 켜 주세요"
        LocationFailure.TIMEOUT, LocationFailure.UNKNOWN -> "지금은 위치를 못 받았어요. 잠시 후 다시 눌러 주세요"
    }

    /** 검색 결과 한 줄 아래 글자: 주소, 없으면 카테고리. */
    fun subtitle(place: Place): String =
        place.address?.takeIf { it.isNotBlank() } ?: place.category?.substringAfterLast('>')?.trim().orEmpty()
}
