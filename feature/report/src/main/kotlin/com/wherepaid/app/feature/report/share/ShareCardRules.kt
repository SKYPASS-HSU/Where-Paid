package com.wherepaid.app.feature.report.share

import java.time.YearMonth

/**
 * S-09 칭호 카드에 무엇을 넣는지. 바뀌는 자리는 세 곳뿐이다: 년월, 동네, 칭호.
 * 금액·매장 이름·지도는 넣지 않는다 (분석서 FR-05).
 */
object ShareCardRules {
    /**
     * 동네(동)는 [showNeighborhood]를 켰을 때만 칭호 위 줄에 넣는다 (기본 꺼짐). 켜도 동을 모르면 칭호만.
     * 동네는 앱이 계산한 값(`Neighborhoods.top`)이고 LLM 중계 서버로 보내지 않는다.
     */
    fun content(
        month: YearMonth,
        neighborhood: String?,
        title: String,
        showNeighborhood: Boolean,
    ): ShareCardContent = ShareCardContent(
        year = month.year,
        month = month.monthValue,
        caption = "${month.year}년 ${month.monthValue}월의 나는",
        neighborhood = neighborhood?.takeIf { showNeighborhood && it.isNotBlank() },
        title = title,
    )
}

/** 카드에 들어가는 것. 만드는 규칙은 [ShareCardRules.content]. */
data class ShareCardContent(
    val year: Int,
    /** 1~12 */
    val month: Int,
    /** "2026년 10월의 나는" */
    val caption: String,
    /** "성수동". 표시를 껐거나 모르면 null. */
    val neighborhood: String?,
    /** "카페 순례자" */
    val title: String,
) {
    /** "2026.10" */
    val yearMonth: String get() = "$year.${month.toString().padStart(2, '0')}"

    /** 칭호 줄: ["성수동", "카페 순례자"] 또는 ["카페 순례자"]. */
    val titleLines: List<String> get() = listOfNotNull(neighborhood, title)
}
