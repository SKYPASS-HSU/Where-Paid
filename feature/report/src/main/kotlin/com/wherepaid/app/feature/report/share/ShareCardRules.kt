package com.wherepaid.app.feature.report.share

import java.time.YearMonth

/**
 * S-09 동네 지도 카드에 무엇을 넣는지. 금액·매장 이름은 넣지 않고 지도는 구 단위 색칠만 한다.
 * (팀 회의로 피그마 보관 시안 65:241 "동네 지도 카드"를 쓰기로 했다. 분석서 FR-05의 "지도 제외"는 이 결정으로 바뀐다.)
 */
object ShareCardRules {
    /**
     * 동네(동)는 [showNeighborhood]를 켰을 때만 칭호 첫 줄에 넣는다 (기본 꺼짐). 켜도 동을 모르면 칭호만.
     * [levels]·[topDistricts]는 리포트가 계산한 서울 구 색칠 단계와 1~3위.
     */
    fun content(
        month: YearMonth,
        neighborhood: String?,
        title: String,
        showNeighborhood: Boolean,
        levels: Map<String, Int>,
        topDistricts: List<String>,
    ): ShareCardContent = ShareCardContent(
        caption = "${month.year}년 ${month.monthValue}월의 나는",
        titleLines = listOfNotNull(neighborhood?.takeIf { showNeighborhood }, title),
        levels = levels,
        topDistricts = topDistricts.take(3),
    )
}
