package com.wherepaid.app.feature.report

import com.wherepaid.app.core.designsystem.format.formatManwon
import com.wherepaid.app.core.designsystem.format.formatWon
import com.wherepaid.app.core.designsystem.map.SeoulDistrictMap
import com.wherepaid.app.core.model.MonthSummary
import com.wherepaid.app.core.model.Neighborhoods
import com.wherepaid.app.core.model.PlaceStatus
import com.wherepaid.app.core.model.ReportResult
import com.wherepaid.app.core.model.Transaction
import java.time.YearMonth
import java.util.Locale

/** S-08 월간 리포트가 그리는 것. */
data class ReportUiState(
    val month: YearMonth,
    /** "‹"를 누를 수 있는지 (최근 12개월까지). */
    val canGoPrevious: Boolean = false,
    /** "›"를 누를 수 있는지 (지난달까지. 이번 달 리포트는 다음 달 1일에 온다). */
    val canGoNext: Boolean = false,
    /** 보고 있는 달이 지난달인지. 빈 상태 문구가 "지난달"이 된다. */
    val isLastMonth: Boolean = true,
    val loading: Boolean = true,
    /** "401,300원" 취소 반영 */
    val total: String = "0원",
    val offlineTotal: String = "0원",
    val onlineTotal: String = "0원",
    /** 나눔 막대의 오프라인 몫 (0~1). */
    val offlineShare: Float = 0f,
    val summary: SummaryState = SummaryState.None,
    /** 많이 쓴 동네: 서울 구 단위 1~3위. 비면 카드를 그리지 않는다. */
    val districts: List<RankRow> = emptyList(),
    /** 서울 구별 색칠 단계 (지도 그림, 공유 카드). */
    val districtLevels: Map<String, Int> = emptyMap(),
    /** 지도 이름표: 1~3위 구 + "8.6만". */
    val districtLabels: List<SeoulDistrictMap.Label> = emptyList(),
    /** "서울 밖 결제 2건 · 18,500원". 없으면 null. */
    val outsideSeoul: String? = null,
    /** 가장 많이 쓴 장소 1~5위 (지도 핀 매장만). */
    val places: List<PlaceRankRow> = emptyList(),
    /** 기타: 온라인. 없으면 null. */
    val online: OtherRow? = null,
    /** 기타: 장소 미확정 (온라인이 아니고 지도 핀도 아닌 결제). 없으면 null. */
    val undecided: OtherRow? = null,
    /** 그 달 결제가 하나도 없음 (시안 비어 있음 62:2). */
    val isEmpty: Boolean = false,
)

/** 소비 요약 카드 상태 (시안 기본 7:2 / 로딩 104:78 / 오류 104:236). */
sealed interface SummaryState {
    /** 결제가 없어서 요청하지 않음. */
    data object None : SummaryState
    data object Loading : SummaryState
    data object Failed : SummaryState

    /**
     * [title]은 LLM 칭호("카페 순례자"), [neighborhood]는 그 달 1위 동("성수동", 모르면 null).
     * 리포트 화면은 [fullTitle]을 쓰고, 공유 카드는 사용자가 켤 때만 동네를 붙인다.
     */
    data class Ready(val neighborhood: String?, val title: String, val summary: String) : SummaryState {
        val fullTitle: String get() = listOfNotNull(neighborhood, title).joinToString(" ")
    }
}

data class RankRow(val rank: Int, val name: String, val amount: String)

data class PlaceRankRow(
    val rank: Int,
    val name: String,
    val amount: String,
    /** "19.7%" 오프라인 합계 대비 */
    val share: String,
    /** 막대 길이 (1위 = 1). */
    val fraction: Float,
    /** 1~3위는 진한 주황, 4~5위는 옅게. */
    val highlighted: Boolean,
)

/** "온라인 / 4건 · 쿠팡·배달의민족 등 / 88,900원" */
data class OtherRow(val detail: String, val amount: String)

/** 리포트 화면 규칙. 상태 계산과 테스트가 같이 쓴다. */
object ReportRules {
    const val TOP_PLACES = 5
    const val TOP_DISTRICTS = 3
    const val MONTHS_BACK = 11L

    /** 리포트를 볼 수 있는 가장 최근 달 = 지난달. */
    fun latestMonth(thisMonth: YearMonth): YearMonth = thisMonth.minusMonths(1)

    fun earliestMonth(thisMonth: YearMonth): YearMonth = latestMonth(thisMonth).minusMonths(MONTHS_BACK)

    /** [ReportResult]에 그 달 1위 동네를 붙인다. "성수동" + "카페 순례자". 동을 모르면 칭호만. */
    fun summaryOf(result: ReportResult, transactions: List<Transaction>): SummaryState = when (result) {
        ReportResult.Failed -> SummaryState.Failed
        is ReportResult.Success -> SummaryState.Ready(
            neighborhood = Neighborhoods.top(transactions),
            title = result.title,
            summary = result.summary,
        )
    }

    fun isSeoul(province: String): Boolean = province.startsWith("서울")
}

fun toReportUiState(
    month: YearMonth,
    thisMonth: YearMonth,
    transactions: List<Transaction>,
    summary: SummaryState,
): ReportUiState {
    val monthSummary = MonthSummary.of(transactions)
    val offline = monthSummary.offlineTotal
    val total = offline + monthSummary.onlineTotal
    val mapped = transactions.filter { it.status == PlaceStatus.MAPPED }

    val seoul = mapped.filter { tx -> tx.region?.let { ReportRules.isSeoul(it.province) && it.district != null } == true }
    val districtTotals = seoul
        .groupBy { it.region!!.district!! }
        .map { (name, list) -> name to list.sumOf { it.netAmount } }
        .sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first })
    val topDistricts = districtTotals.take(ReportRules.TOP_DISTRICTS)
    val districts = topDistricts.mapIndexed { i, (name, amount) -> RankRow(i + 1, name, formatWon(amount)) }
    val outside = mapped.filter { tx -> tx.region?.let { !ReportRules.isSeoul(it.province) } == true }

    val topPlaces = monthSummary.places.take(ReportRules.TOP_PLACES)
    val maxPlace = topPlaces.firstOrNull()?.total ?: 0L
    val places = topPlaces.mapIndexed { i, p ->
        PlaceRankRow(
            rank = i + 1,
            name = p.place.name,
            amount = formatWon(p.total),
            share = percent(p.total, offline),
            fraction = if (maxPlace > 0) (p.total.toFloat() / maxPlace).coerceIn(0f, 1f) else 0f,
            highlighted = i < 3,
        )
    }

    val online = transactions.filter { it.status == PlaceStatus.ONLINE }
    val undecided = transactions.filter { it.status != PlaceStatus.ONLINE && it.status != PlaceStatus.MAPPED }

    return ReportUiState(
        month = month,
        canGoPrevious = month > ReportRules.earliestMonth(thisMonth),
        canGoNext = month < ReportRules.latestMonth(thisMonth),
        isLastMonth = month == ReportRules.latestMonth(thisMonth),
        loading = false,
        total = formatWon(total),
        offlineTotal = formatWon(offline),
        onlineTotal = formatWon(monthSummary.onlineTotal),
        offlineShare = if (total > 0) offline.toFloat() / total else 0f,
        summary = summary,
        districts = districts,
        districtLevels = SeoulDistrictMap.levels(districtTotals.toMap()),
        districtLabels = topDistricts.map { (name, amount) -> SeoulDistrictMap.Label(name, formatManwon(amount)) },
        outsideSeoul = outside.takeIf { it.isNotEmpty() }
            ?.let { "서울 밖 결제 ${it.size}건 · ${formatWon(it.sumOf { tx -> tx.netAmount })}" },
        places = places,
        online = online.takeIf { it.isNotEmpty() }?.let { list ->
            val names = list.groupBy { it.merchantRaw }
                .map { (name, l) -> name to l.sumOf { it.netAmount } }
                .sortedByDescending { it.second }
                .map { it.first }
            val shown = names.take(2).joinToString("·") + if (names.size > 2) " 등" else ""
            OtherRow("${list.size}건 · $shown", formatWon(list.sumOf { it.netAmount }))
        },
        undecided = undecided.takeIf { it.isNotEmpty() }?.let { list ->
            OtherRow("${list.size}건 · 장소를 정하면 리포트에 반영돼요", formatWon(list.sumOf { it.netAmount }))
        },
        isEmpty = transactions.isEmpty(),
    )
}

private fun percent(part: Long, whole: Long): String =
    if (whole <= 0) "0%" else String.format(Locale.US, "%.1f%%", part * 100.0 / whole)
