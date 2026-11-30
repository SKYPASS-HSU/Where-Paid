package com.wherepaid.app.feature.map.home

import com.wherepaid.app.core.model.LatLng
import com.wherepaid.app.core.model.MonthSummary
import com.wherepaid.app.core.model.PlaceStatus
import com.wherepaid.app.core.model.Region
import com.wherepaid.app.core.model.fake.SampleData
import com.wherepaid.app.feature.map.region.RegionGeometry
import com.wherepaid.app.feature.map.region.RegionKeys
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.YearMonth

class RegionSummaryTest {
    private val month = YearMonth.of(2026, 10)
    private val sample = SampleData.transactions(month)
    private val busan = sample.first { it.status == PlaceStatus.MAPPED }
        .copy(id = "busan", amount = 18_500, region = Region("부산광역시", "해운대구", "우동"))

    @Test
    fun `줌 단계는 카메라 줌 레벨로 정한다`() {
        assertEquals(MapZoom.Country, MapZoomLevels.of(MapZoomLevels.COUNTRY_MAX))
        assertEquals(MapZoom.District, MapZoomLevels.of(MapZoomLevels.COUNTRY_MAX + 1))
        assertEquals(MapZoom.District, MapZoomLevels.of(MapZoomLevels.DISTRICT_MAX))
        assertEquals(MapZoom.Store, MapZoomLevels.of(MapZoomLevels.DISTRICT_MAX + 1))
        assertEquals(MapZoom.District, MapZoomLevels.of(MapZoomLevels.DISTRICT_VIEW))
        assertEquals(MapZoom.Country, MapZoomLevels.of(MapZoomLevels.COUNTRY_VIEW))
    }

    @Test
    fun `색칠 단계는 최댓값 대비 1~5`() {
        assertEquals(5, regionLevel(85_500, 85_500))
        assertEquals(4, regionLevel(58_000, 85_500))
        assertEquals(3, regionLevel(46_000, 85_500))
        assertEquals(1, regionLevel(100, 85_500))
        assertEquals(0, regionLevel(0, 85_500))
    }

    @Test
    fun `지도 핀 결제만 지역별로 묶고 나머지는 장소 미확정`() {
        val summary = RegionSummary.of(sample + busan)
        val offline = MonthSummary.of(sample + busan).offlineTotal

        assertEquals(listOf("서울특별시", "부산광역시"), summary.provinces.map { it.key })
        assertEquals(5, summary.provinces.first().level)
        assertEquals("서울특별시|성동구", summary.districts.first().key)
        assertEquals(1, summary.districts.first().rank)
        assertEquals(offline, summary.offlineTotal)
        assertEquals(offline - summary.provinces.sumOf { it.total }, summary.undecidedTotal)
        assertEquals(1, summary.outsideCount("서울특별시"))
    }

    @Test
    fun `이름표는 L1 상위 2개, L2 상위 3개와 고른 구`() {
        val summary = RegionSummary.of(sample + busan)
        assertEquals(listOf("서울", "부산"), summary.labels(MapZoom.Country, null).map { it.name })
        val busanDistrict = RegionKeys.districtKey(busan.region!!)!!
        val district = summary.labels(MapZoom.District, busanDistrict)
        assertTrue(district.last().selected)
        assertEquals("해운대구", district.last().name)
        assertTrue(summary.labels(MapZoom.Store, null).isEmpty())
    }

    @Test
    fun `L2 지역 카드와 L1 목록`() {
        val summary = RegionSummary.of(sample + busan)
        val top = summary.districts.first()
        val card = summary.districtCard(top.key)!!
        assertEquals("성동구", card.name)
        assertTrue(card.detail.startsWith("${top.count}건 · 오프라인 소비의 "))
        assertTrue(card.detail.endsWith(" · 1위"))
        assertEquals(top.topPlace!!.id, card.topPlaceId)

        val rows = summary.provinceRows()
        assertEquals(listOf("서울", "부산", "장소 미확정"), rows.map { it.name })
        assertEquals(0, rows.last().level)

        val ui = regionUi(summary, MapZoom.District, top.key)
        assertEquals("서울 · 구 단위", ui.caption)
        assertEquals("서울 밖 1건 ›", ui.outside)
        assertEquals("전국 · 시·도 단위", regionUi(summary, MapZoom.Country, null).caption)
        assertNull(regionUi(summary, MapZoom.Store, top.key).caption)
    }

    @Test
    fun `주소의 시·도 이름을 경계 데이터에 맞춘다`() {
        assertEquals("전남광주통합특별시|동구", RegionKeys.districtKey(Region("광주광역시", "동구")))
        assertEquals("전남광주통합특별시|목포시", RegionKeys.districtKey(Region("전라남도", "목포시")))
        assertEquals("경기도|성남시분당구", RegionKeys.districtKey(Region("경기도", "성남시 분당구")))
        assertEquals("세종특별자치시|세종시", RegionKeys.districtKey(Region("세종특별자치시", null)))
        assertNull(RegionKeys.districtKey(Region("서울특별시", null)))
        assertEquals("전남광주", RegionKeys.shortProvince(RegionKeys.MERGED_JEONNAM_GWANGJU))
    }

    @Test
    fun `점이 다각형 안인지`() {
        val square = listOf(LatLng(0.0, 0.0), LatLng(0.0, 1.0), LatLng(1.0, 1.0), LatLng(1.0, 0.0))
        assertTrue(RegionGeometry.contains(square, LatLng(0.5, 0.5)))
        assertFalse(RegionGeometry.contains(square, LatLng(1.5, 0.5)))
    }

    @Test
    fun `경계 데이터에 주소의 시·도와 서울 25개 구가 모두 있고 출처가 있다`() {
        val json = JSONObject(File("src/main/assets/regions/korea-regions.json").readText())
        assertTrue(json.getString("source").contains("SGIS") && json.getString("source").contains("vuski/admdongkor"))
        val provinces = (0 until json.getJSONArray("provinces").length()).map { json.getJSONArray("provinces").getJSONObject(it).getString("n") }
        val districts = (0 until json.getJSONArray("districts").length()).map {
            json.getJSONArray("districts").getJSONObject(it).let { d -> RegionKeys.districtKey(d.getString("p"), d.getString("n")) }
        }
        listOf("서울특별시", "부산광역시", "경기도", "강원특별자치도", "전북특별자치도", "제주특별자치도").forEach {
            assertTrue(it, it in provinces)
        }
        assertEquals(25, districts.count { it.startsWith("서울특별시|") })
        assertTrue("대구광역시|군위군" in districts)

        // 성수역 근처 좌표는 성동구 안
        val seongdong = json.getJSONArray("districts").let { a ->
            (0 until a.length()).map { a.getJSONObject(it) }.first { it.getString("p") == "서울특별시" && it.getString("n") == "성동구" }
        }
        val rings = seongdong.getJSONArray("r")
        val inside = (0 until rings.length()).any { r ->
            val flat = rings.getJSONArray(r)
            val ring = (0 until flat.length() / 2).map { LatLng(flat.getDouble(it * 2), flat.getDouble(it * 2 + 1)) }
            RegionGeometry.contains(ring, LatLng(37.5446, 127.0557))
        }
        assertTrue(inside)
    }
}
