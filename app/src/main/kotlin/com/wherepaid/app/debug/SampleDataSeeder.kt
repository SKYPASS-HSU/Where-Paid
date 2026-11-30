package com.wherepaid.app.debug

import com.wherepaid.app.core.model.KOREA_ZONE
import com.wherepaid.app.core.model.Place
import com.wherepaid.app.core.model.PlaceStatus
import com.wherepaid.app.core.model.Region
import com.wherepaid.app.core.model.Transaction
import com.wherepaid.app.core.model.TransactionRepository
import com.wherepaid.app.core.model.fake.SampleData
import java.time.YearMonth

/**
 * 시연용 샘플 결제를 기기 저장소(Room)에 넣는다. Debug 빌드의 DEV 패널에서만 부른다.
 *
 * - 2026년 10월: 기본 샘플 ([SampleData.transactions])
 * - 2026년 11월: 기본 샘플 + 12~28일 결제를 더 넣어 리포트(지난달)가 풍성하게 보이게 한다
 * - 12월(이번 달)은 넣지 않는다. 시연 때 실결제로 새 지도가 채워진다.
 *
 * 모든 결제는 "demo-" 결제 키를 가져서 여러 번 눌러도 한 번만 들어간다 ([TransactionRepository.add]).
 * 샘플 장소·금액은 지어낸 값이다 (실제 결제 기록이 아님).
 */
object SampleDataSeeder {
    val OCTOBER: YearMonth = YearMonth.of(2026, 10)
    val NOVEMBER: YearMonth = YearMonth.of(2026, 11)

    /** 넣을 결제 목록. 테스트에서도 쓴다. */
    fun transactions(): List<Transaction> =
        base(OCTOBER) + base(NOVEMBER) + novemberExtra()

    /** 샘플을 저장하고 새로 들어간 건수를 돌려준다. 이미 있는 결제는 건너뛴다. */
    suspend fun seed(repository: TransactionRepository): Int =
        transactions().count { repository.add(it) }

    private fun base(month: YearMonth): List<Transaction> =
        SampleData.transactions(month).map { tx ->
            tx.copy(id = "demo-$month-${tx.id}", dedupeKey = "demo-$month-${tx.dedupeKey}")
        }

    /** 11월 12~28일 결제. 지도 핀과 온라인 결제를 섞는다. */
    private fun novemberExtra(): List<Transaction> {
        val month = NOVEMBER
        fun at(day: Int, hour: Int, minute: Int): Long =
            month.atDay(day).atTime(hour, minute).atZone(KOREA_ZONE).toInstant().toEpochMilli()

        var seq = 0
        fun mapped(place: Place, amount: Long, card: String, paidAt: Long) = Transaction(
            id = "demo-$month-extra-${++seq}", amount = amount, merchantRaw = place.name, cardName = card,
            payType = "일시불", paidAt = paidAt, dedupeKey = "demo-$month-extra-$seq", location = place.latLng,
            locationAccuracyM = 12.5f, region = regionOf(place), status = PlaceStatus.MAPPED, place = place,
            candidates = emptyList(), unmatchedReason = null, cancellations = emptyList(),
        )

        fun online(merchant: String, amount: Long, card: String, paidAt: Long) = Transaction(
            id = "demo-$month-extra-${++seq}", amount = amount, merchantRaw = merchant, cardName = card,
            payType = "일시불", paidAt = paidAt, dedupeKey = "demo-$month-extra-$seq", location = null,
            locationAccuracyM = null, region = null, status = PlaceStatus.ONLINE, place = null,
            candidates = emptyList(), unmatchedReason = null, cancellations = emptyList(),
        )

        return listOf(
            mapped(SampleData.starbucksSeongsu, 6_300, "KB국민체크", at(13, 9, 12)),
            mapped(SampleData.starbucksSeongsu, 5_800, "하나체크", at(18, 14, 40)),
            mapped(SampleData.starbucksSeongsu, 9_600, "KB국민체크", at(25, 16, 5)),
            mapped(SampleData.ediyaCandidates[0], 4_200, "하나체크", at(15, 11, 20)),
            mapped(SampleData.ediyaCandidates[1], 3_700, "KB국민체크", at(22, 10, 3)),
            mapped(SampleData.cuHansung, 4_800, "KB국민체크", at(12, 22, 30)),
            mapped(SampleData.gs25Candidates[0], 2_900, "하나체크", at(16, 8, 15)),
            mapped(SampleData.gs25Candidates[1], 6_100, "KB국민체크", at(20, 23, 41)),
            mapped(SampleData.cuHansung, 3_500, "하나체크", at(27, 7, 55)),
            mapped(SampleData.oliveyoungSeongsu, 32_000, "하나체크", at(14, 18, 20)),
            mapped(SampleData.oliveyoungSeongsu, 18_500, "KB국민체크", at(24, 19, 2)),
            mapped(SampleData.kyoboGwanghwamun, 16_800, "KB국민체크", at(19, 13, 30)),
            mapped(SampleData.kfcSungshin, 11_900, "KB국민체크", at(17, 12, 45)),
            mapped(SampleData.kfcOthers[0], 8_400, "하나체크", at(23, 20, 10)),
            mapped(SampleData.kfcOthers[1], 10_200, "KB국민체크", at(28, 18, 35)),
            online("쿠팡", 27_800, "하나체크", at(21, 21, 14)),
            online("배달의민족", 21_300, "KB국민체크", at(26, 19, 50)),
        )
    }

    /** 샘플 장소 주소("서울 성동구 샘플로 1")의 구로 동을 정한다. 샘플과 같은 동 이름을 쓴다. */
    private fun regionOf(place: Place): Region? {
        val district = place.address?.split(" ")?.getOrNull(1) ?: return null
        val neighborhood = when (district) {
            "성동구" -> "성수동"
            "성북구" -> "삼선동"
            "종로구" -> "종로"
            else -> null
        }
        return Region("서울특별시", district, neighborhood)
    }
}
