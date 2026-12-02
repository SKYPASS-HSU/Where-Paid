package com.wherepaid.app.feature.map.home

import com.wherepaid.app.core.designsystem.format.formatManwon
import com.wherepaid.app.core.designsystem.format.formatWon
import com.wherepaid.app.core.model.LatLng
import com.wherepaid.app.core.model.MonthSummary
import com.wherepaid.app.core.model.Place
import com.wherepaid.app.core.model.PlaceStatus
import com.wherepaid.app.core.model.Transaction
import com.wherepaid.app.feature.map.region.RegionKeys
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.roundToInt

/** 지도 줌 단계 (개발 참고 §1). 카메라 줌 레벨로 정하고, [동네|매장] 토글·[+][−]도 카메라만 움직인다. */
enum class MapZoom { Country, District, Store }

/** 줌 기준값. 기기에서 보고 조정한다 (개발 참고 §1 "기준값 2개는 상수로"). 카카오맵 줌 레벨 1(멀리)~21(가까이). */
object MapZoomLevels {
    /** 이 값 이하면 L1 전국 시·도. */
    const val COUNTRY_MAX = 8

    /** 이 값 이하면 L2 시·군·구, 넘으면 L3 매장 핀. */
    const val DISTRICT_MAX = 12

    /** [동네] 토글·지역을 눌렀을 때 카메라 줌. */
    const val DISTRICT_VIEW = 10

    /** "○○ 밖 n건" 칩을 눌렀을 때 (전국). */
    const val COUNTRY_VIEW = 7

    fun of(zoomLevel: Int): MapZoom = when {
        zoomLevel <= COUNTRY_MAX -> MapZoom.Country
        zoomLevel <= DISTRICT_MAX -> MapZoom.District
        else -> MapZoom.Store
    }

    /** [매장] 토글로 갈 때 가장 멀리 보는 줌 (L3의 시작). */
    const val STORE_VIEW_MIN = DISTRICT_MAX + 1

    /** [매장] 토글로 갈 때 가장 가까이 보는 줌 (매장이 하나뿐일 때). */
    const val STORE_VIEW_MAX = 16

    /**
     * [매장] 토글: [points](그 구의 매장들)가 화면 [viewWidthDp]×[viewHeightDp]에 모두 들어오는 가운데와 줌.
     * 줌은 L3 안([STORE_VIEW_MIN]~[STORE_VIEW_MAX])으로 자른다. 매장이 넓게 흩어져 있으면 가운데 쪽이 보인다.
     * 웹 메르카토르 기준으로 줌 z에서 1dp ≈ 156,543 m × cos(위도) / 2^z (256dp 타일). 매장이 없으면 null.
     */
    fun storeView(points: List<LatLng>, viewWidthDp: Int, viewHeightDp: Int): Pair<LatLng, Int>? {
        if (points.isEmpty()) return null
        val minLat = points.minOf { it.latitude }
        val maxLat = points.maxOf { it.latitude }
        val minLng = points.minOf { it.longitude }
        val maxLng = points.maxOf { it.longitude }
        val center = LatLng((minLat + maxLat) / 2, (minLng + maxLng) / 2)
        val cosLat = cos(Math.toRadians(center.latitude))
        val heightM = (maxLat - minLat) * METERS_PER_DEGREE
        val widthM = (maxLng - minLng) * METERS_PER_DEGREE * cosLat
        // 핀 반지름·이름표가 잘리지 않게 화면의 70%만 쓴다
        val fit = minOf(
            if (widthM > 0) viewWidthDp * FIT_RATIO / widthM else Double.MAX_VALUE,
            if (heightM > 0) viewHeightDp * FIT_RATIO / heightM else Double.MAX_VALUE,
        )
        val zoom = if (fit == Double.MAX_VALUE) STORE_VIEW_MAX else floor(log2(fit * EQUATOR_METERS_PER_DP * cosLat)).toInt()
        return center to zoom.coerceIn(STORE_VIEW_MIN, STORE_VIEW_MAX)
    }

    private const val METERS_PER_DEGREE = 111_320.0
    private const val EQUATOR_METERS_PER_DP = 156_543.03
    private const val FIT_RATIO = 0.7
}

/** 지역 하나의 그 달 합계 (지도 핀 결제만, 취소 반영). */
data class RegionStat(
    val key: String,
    val total: Long,
    val count: Int,
    /** 색칠 단계 1~5 (개발 참고 §3). 같은 줌 단계 안 최댓값 대비. */
    val level: Int,
    /** 합계 순위 (1부터). */
    val rank: Int,
    /** 그 지역에서 가장 많이 쓴 매장. */
    val topPlace: Place?,
    val topPlaceTotal: Long,
    /** 그 지역 매장들의 위치 ([매장] 토글이 이 매장들이 다 보이게 카메라를 맞춘다). */
    val placePoints: List<LatLng> = emptyList(),
)

/**
 * 지도 줌 L1·L2가 칠하는 값. 지도 핀 결제([PlaceStatus.MAPPED])의 [Transaction.region]으로 묶는다.
 * 느낌표 핀·매칭실패함·매칭 대기는 장소가 안 정해져서 "장소 미확정"으로 따로 센다.
 */
data class RegionSummary(
    /** 큰 순. */
    val provinces: List<RegionStat> = emptyList(),
    /** 큰 순. */
    val districts: List<RegionStat> = emptyList(),
    /** 온라인을 뺀 그 달 합계 (비율의 분모). */
    val offlineTotal: Long = 0,
    /** 오프라인 중 지역을 모르는 결제 (장소 미확정 + 지역 정보 없는 지도 핀). */
    val undecidedTotal: Long = 0,
) {
    val provinceLevels: Map<String, Int> get() = provinces.associate { it.key to it.level }
    val districtLevels: Map<String, Int> get() = districts.associate { it.key to it.level }

    fun district(key: String): RegionStat? = districts.firstOrNull { it.key == key }

    companion object {
        fun of(transactions: List<Transaction>): RegionSummary {
            val mapped = transactions.filter { it.status == PlaceStatus.MAPPED && it.place != null }
            val withRegion = mapped.filter { it.region != null }
            val provinces = stats(withRegion) { RegionKeys.provinceKey(it.region!!) }
            val districts = stats(withRegion.filter { RegionKeys.districtKey(it.region!!) != null }) {
                RegionKeys.districtKey(it.region!!)!!
            }
            val offline = MonthSummary.of(transactions).offlineTotal
            return RegionSummary(
                provinces = provinces,
                districts = districts,
                offlineTotal = offline,
                undecidedTotal = (offline - provinces.sumOf { it.total }).coerceAtLeast(0),
            )
        }

        private fun stats(transactions: List<Transaction>, keyOf: (Transaction) -> String): List<RegionStat> {
            val groups = transactions.groupBy(keyOf)
                .map { (key, list) -> Triple(key, list.sumOf { it.netAmount }, list) }
                .filter { it.second > 0 }
                .sortedWith(compareByDescending<Triple<String, Long, List<Transaction>>> { it.second }.thenBy { it.first })
            val max = groups.firstOrNull()?.second ?: return emptyList()
            return groups.mapIndexed { i, (key, total, list) ->
                val top = list.groupBy { it.place!!.id }
                    .map { (_, l) -> l.first().place!! to l.sumOf { it.netAmount } }
                    .maxByOrNull { it.second }
                RegionStat(
                    key = key,
                    total = total,
                    count = list.size,
                    level = regionLevel(total, max),
                    rank = i + 1,
                    topPlace = top?.first,
                    topPlaceTotal = top?.second ?: 0,
                    placePoints = list.map { it.place!! }.distinctBy { it.id }.map { it.latLng },
                )
            }
        }
    }
}

/** 색칠 단계 = ceil(금액 / 최댓값 × 5), 1~5 (개발 참고 §3). 0원이면 0. */
fun regionLevel(total: Long, max: Long): Int =
    if (total <= 0 || max <= 0) 0 else ceil(total.toDouble() / max * 5).toInt().coerceIn(1, 5)

/** 지도 위 지역 이름표: 1~[count]위 + 선택한 지역 (개발 참고 §4). 순위가 높을수록 앞. */
data class RegionLabel(val key: String, val name: String, val amount: String, val selected: Boolean)

fun RegionSummary.labels(zoom: MapZoom, selectedDistrict: String?): List<RegionLabel> = when (zoom) {
    MapZoom.Country -> provinces.take(2).map { RegionLabel(it.key, RegionKeys.shortProvince(it.key), formatManwon(it.total), false) }
    MapZoom.District -> {
        val top = districts.take(3)
        val selected = selectedDistrict?.let(::district)?.takeIf { it !in top }
        (top + listOfNotNull(selected)).map {
            RegionLabel(it.key, it.key.substringAfter('|'), formatManwon(it.total), it.key == selectedDistrict)
        }
    }
    MapZoom.Store -> emptyList()
}

/** L2 하단 지역 카드 (시안 63:130). */
data class DistrictCardState(
    val name: String,
    val level: Int,
    /** "85,500원" */
    val amount: String,
    /** "14건 · 오프라인 소비의 27% · 1위" */
    val detail: String,
    val topPlaceId: String?,
    /** "스타벅스 성수역점 · 61,500원" */
    val topPlace: String?,
)

fun RegionSummary.districtCard(key: String): DistrictCardState? {
    val stat = district(key) ?: return null
    return DistrictCardState(
        name = key.substringAfter('|'),
        level = stat.level,
        amount = formatWon(stat.total),
        detail = "${stat.count}건 · 오프라인 소비의 ${percent(stat.total, offlineTotal)} · ${stat.rank}위",
        topPlaceId = stat.topPlace?.id,
        topPlace = stat.topPlace?.let { "${it.name} · ${formatWon(stat.topPlaceTotal)}" },
    )
}

/** L1 하단 시·도 목록 한 줄 (시안 71:20). [level]이 0이면 "장소 미확정" (회색). */
data class ProvinceRow(val name: String, val level: Int, val share: String, val amount: String)

fun RegionSummary.provinceRows(max: Int = 3): List<ProvinceRow> =
    provinces.take(max).map { ProvinceRow(RegionKeys.shortProvince(it.key), it.level, percent(it.total, offlineTotal), formatWon(it.total)) } +
        listOfNotNull(
            undecidedTotal.takeIf { it > 0 }?.let { ProvinceRow("장소 미확정", 0, percent(it, offlineTotal), formatWon(it)) },
        )

/** "서울 밖 2건 ›": [province] 밖의 지도 핀 결제 수. */
fun RegionSummary.outsideCount(province: String): Int =
    provinces.sumOf { it.count } - (provinces.firstOrNull { it.key == province }?.count ?: 0)

private fun percent(part: Long, whole: Long): String =
    if (whole <= 0) "0%" else "${(part * 100.0 / whole).roundToInt()}%"

/** 지도 위 지역 요소(위쪽 설명, 하단 카드, "○○ 밖" 칩)가 그리는 것. [regionUi]로 만든다. */
data class RegionUi(
    val zoom: MapZoom = MapZoom.Store,
    /** "서울 · 구 단위", "전국 · 시·도 단위". L3에서는 null. */
    val caption: String? = null,
    val districtCard: DistrictCardState? = null,
    val provinceRows: List<ProvinceRow> = emptyList(),
    /** "서울 밖 2건 ›". 없으면 null. */
    val outside: String? = null,
)

fun regionUi(regions: RegionSummary, zoom: MapZoom, selectedDistrict: String?): RegionUi = when (zoom) {
    MapZoom.Country -> RegionUi(zoom, caption = "전국 · 시·도 단위", provinceRows = regions.provinceRows())
    MapZoom.District -> {
        val province = selectedDistrict?.let(RegionKeys::provinceOf) ?: DEFAULT_PROVINCE
        val short = RegionKeys.shortProvince(province)
        RegionUi(
            zoom = zoom,
            caption = "$short · 구 단위",
            districtCard = selectedDistrict?.let { regions.districtCard(it) },
            outside = regions.outsideCount(province).takeIf { it > 0 }?.let { "$short 밖 ${it}건 ›" },
        )
    }
    MapZoom.Store -> RegionUi(zoom)
}

private const val DEFAULT_PROVINCE = "서울특별시"
