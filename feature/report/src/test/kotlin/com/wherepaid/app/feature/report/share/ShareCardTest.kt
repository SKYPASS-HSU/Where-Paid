package com.wherepaid.app.feature.report.share

import com.wherepaid.app.core.designsystem.map.SeoulDistrictMap
import com.wherepaid.app.core.designsystem.map.SeoulDistrictShapes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class ShareCardTest {
    private val month = YearMonth.of(2026, 10)

    @Test
    fun `동네 이름은 켰을 때만 칭호 첫 줄`() {
        val off = ShareCardRules.content(month, "성수동", "카페 순례자", false, emptyMap(), emptyList())
        val on = ShareCardRules.content(month, "성수동", "카페 순례자", true, emptyMap(), emptyList())
        val unknown = ShareCardRules.content(month, null, "카페 순례자", true, emptyMap(), emptyList())

        assertEquals("2026년 10월의 나는", off.caption)
        assertEquals(listOf("카페 순례자"), off.titleLines)
        assertEquals(listOf("성수동", "카페 순례자"), on.titleLines)
        assertEquals(listOf("카페 순례자"), unknown.titleLines)
    }

    @Test
    fun `카드에는 1~3위 구 이름만`() {
        val content = ShareCardRules.content(month, null, "t", false, emptyMap(), listOf("성동구", "성북구", "종로구", "중구"))
        assertEquals(listOf("성동구", "성북구", "종로구"), content.topDistricts)
    }

    @Test
    fun `색칠 단계는 최댓값 대비 1~5, 모르는 구와 0원은 빠진다`() {
        val levels = SeoulDistrictMap.levels(
            mapOf("성동구" to 85_500L, "성북구" to 58_000L, "종로구" to 46_000L, "중구" to 1_000L, "해운대구" to 99_000L, "용산구" to 0L),
        )
        assertEquals(mapOf("성동구" to 5, "성북구" to 4, "종로구" to 3, "중구" to 1), levels)
    }

    @Test
    fun `서울 25개 구 경계가 모두 있다`() {
        assertEquals(25, SeoulDistrictShapes.all.map { it.name }.toSet().size)
        assertTrue(SeoulDistrictShapes.all.all { it.pathData.startsWith("M") && it.pathData.endsWith("Z") })
    }
}
