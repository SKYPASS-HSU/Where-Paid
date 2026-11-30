package com.wherepaid.app.feature.report.share

import com.wherepaid.app.core.designsystem.map.SeoulDistrictMap
import com.wherepaid.app.core.designsystem.map.SeoulDistrictShapes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class ShareCardTest {
    private val month = YearMonth.of(2026, 10)

    @Test
    fun `동네 이름은 켰을 때만 칭호 위 줄`() {
        val off = ShareCardRules.content(month, "성수동", "카페 순례자", false)
        val on = ShareCardRules.content(month, "성수동", "카페 순례자", true)
        val unknown = ShareCardRules.content(month, null, "카페 순례자", true)

        assertEquals("2026년 10월의 나는", off.caption)
        assertNull(off.neighborhood)
        assertEquals(listOf("카페 순례자"), off.titleLines)
        assertEquals(listOf("성수동", "카페 순례자"), on.titleLines)
        assertEquals(listOf("카페 순례자"), unknown.titleLines)
    }

    @Test
    fun `바뀌는 자리는 년월 동네 칭호`() {
        val content = ShareCardRules.content(YearMonth.of(2026, 3), "성수동", "카페 순례자", true)
        assertEquals(2026, content.year)
        assertEquals(3, content.month)
        assertEquals("2026.03", content.yearMonth)
    }

    @Test
    fun `칭호 카드 시안은 8종`() {
        assertEquals(8, TitleCardStyle.entries.size)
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
