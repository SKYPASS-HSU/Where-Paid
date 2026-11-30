package com.wherepaid.app.feature.map.region

import android.content.Context
import com.wherepaid.app.core.model.LatLng
import com.wherepaid.app.core.model.Region
import org.json.JSONArray
import org.json.JSONObject

/**
 * 시·도 / 시·군·구 경계 하나 (지도 줌 L1·L2 색칠, 개발 참고 §1~§4).
 *
 * @param key 시·도는 "서울특별시", 시·군·구는 "서울특별시|종로구" ([RegionKeys]).
 * @param label 이름표를 놓을 다각형 안쪽 점.
 * @param rings 바깥 테두리들 (섬이 있으면 여러 개). 구멍은 그리지 않는다 (시·도 2곳에 아주 작은 구멍뿐).
 */
data class RegionShape(
    val key: String,
    val name: String,
    val label: LatLng,
    val rings: List<List<LatLng>>,
) {
    fun contains(point: LatLng): Boolean = rings.any { RegionGeometry.contains(it, point) }
}

data class KoreaRegions(val provinces: List<RegionShape>, val districts: List<RegionShape>) {
    private val byKey: Map<String, RegionShape> by lazy { (provinces + districts).associateBy { it.key } }

    operator fun get(key: String): RegionShape? = byKey[key]

    companion object {
        /**
         * `assets/regions/korea-regions.json` (약 340KB). 원자료와 만드는 방법은 `tools/regions/README.md`.
         * 파싱에 100ms 정도 걸리니 메인 스레드 밖에서 한 번만 부른다.
         */
        fun load(context: Context): KoreaRegions {
            val json = context.assets.open(ASSET).bufferedReader().use { JSONObject(it.readText()) }
            fun shapes(array: JSONArray, key: (JSONObject) -> String, name: (JSONObject) -> String) =
                (0 until array.length()).map { i ->
                    val o = array.getJSONObject(i)
                    val l = o.getJSONArray("l")
                    val rings = o.getJSONArray("r")
                    RegionShape(
                        key = key(o),
                        name = name(o),
                        label = LatLng(l.getDouble(0), l.getDouble(1)),
                        rings = (0 until rings.length()).map { r ->
                            val flat = rings.getJSONArray(r)
                            (0 until flat.length() / 2).map { p -> LatLng(flat.getDouble(p * 2), flat.getDouble(p * 2 + 1)) }
                        },
                    )
                }
            return KoreaRegions(
                provinces = shapes(json.getJSONArray("provinces"), { it.getString("n") }, { it.getString("n") }),
                districts = shapes(
                    json.getJSONArray("districts"),
                    { RegionKeys.districtKey(it.getString("p"), it.getString("n")) },
                    { it.getString("n") },
                ),
            )
        }

        private const val ASSET = "regions/korea-regions.json"
    }
}

/**
 * 결제의 [Region](카카오 주소에서 뽑은 이름)을 경계 데이터의 이름에 맞춘다.
 * 경계 데이터는 2026-10 기준이라 광주광역시·전라남도가 "전남광주통합특별시" 하나다.
 */
object RegionKeys {
    const val MERGED_JEONNAM_GWANGJU = "전남광주통합특별시"
    private const val SEJONG = "세종특별자치시"

    fun provinceKey(region: Region): String = when (region.province) {
        "광주광역시", "전라남도" -> MERGED_JEONNAM_GWANGJU
        else -> region.province
    }

    /** 시·군·구를 모르면 null. 세종은 시·군·구가 없어서 "세종시" 하나. */
    fun districtKey(region: Region): String? {
        val province = provinceKey(region)
        val district = region.district?.replace(" ", "") ?: if (province == SEJONG) "세종시" else return null
        return districtKey(province, district)
    }

    fun districtKey(province: String, district: String): String = "$province|$district"

    fun provinceOf(districtKey: String): String = districtKey.substringBefore('|')

    /** 지도 이름표용 짧은 이름: "서울특별시" → "서울", "경기도" → "경기", "전남광주통합특별시" → "전남광주". */
    fun shortProvince(province: String): String = SHORT[province] ?: province

    private val SHORT = mapOf(
        "서울특별시" to "서울", "부산광역시" to "부산", "대구광역시" to "대구", "인천광역시" to "인천",
        "광주광역시" to "광주", "대전광역시" to "대전", "울산광역시" to "울산", "세종특별자치시" to "세종",
        "경기도" to "경기", "강원특별자치도" to "강원", "충청북도" to "충북", "충청남도" to "충남",
        "전북특별자치도" to "전북", "전라남도" to "전남", "경상북도" to "경북", "경상남도" to "경남",
        "제주특별자치도" to "제주", MERGED_JEONNAM_GWANGJU to "전남광주",
    )
}

object RegionGeometry {
    /** 점이 다각형 안에 있는지 (ray casting). 지도에서 구를 눌렀을 때 쓴다. */
    fun contains(ring: List<LatLng>, point: LatLng): Boolean {
        var inside = false
        var j = ring.lastIndex
        for (i in ring.indices) {
            val a = ring[i]
            val b = ring[j]
            if ((a.latitude > point.latitude) != (b.latitude > point.latitude)) {
                val x = (b.longitude - a.longitude) * (point.latitude - a.latitude) / (b.latitude - a.latitude) + a.longitude
                if (point.longitude < x) inside = !inside
            }
            j = i
        }
        return inside
    }
}

/** 경계 데이터는 앱이 떠 있는 동안 한 번만 읽는다 (탭을 오갈 때마다 다시 읽지 않게). */
object KoreaRegionsCache {
    @Volatile
    var cached: KoreaRegions? = null
        private set

    suspend fun get(context: Context): KoreaRegions = cached ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        KoreaRegions.load(context.applicationContext)
    }.also { cached = it }
}
