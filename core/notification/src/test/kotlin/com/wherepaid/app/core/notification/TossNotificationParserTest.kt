package com.wherepaid.app.core.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TossNotificationParserTest {

    @Test
    fun `예시 알림 - 하나체크 Adobe 일시불`() {
        val p = TossNotificationParser.parse(
            title = "카드 알림 받기",
            text = "26,400원 결제",
            subText = "하나체크 | Adobe(일시불)",
            bigText = null,
        )

        assertEquals(26_400L, p.amount)
        assertEquals("하나체크", p.cardName)
        assertEquals("Adobe", p.merchant)
        assertEquals("일시불", p.payType)
        assertEquals(false, p.isCancel)
        assertEquals(TossPaymentKind.PAYMENT, p.kind)
    }

    // --- 실제 토스페이 알림 ---

    @Test
    fun `토스페이 결제 - 금액은 제목, 가맹점은 가운뎃점 구분`() {
        val p = TossNotificationParser.parse(
            title = "17,000원 결제 완료",
            text = "토스페이머니 · 구글페이먼트코리아 유한회사",
            subText = null,
            bigText = "토스페이머니 · 구글페이먼트코리아 유한회사\n보너스 포인트 적립 가능",
        )

        assertEquals(TossPaymentKind.PAYMENT, p.kind)
        assertEquals(17_000L, p.amount)
        assertEquals("토스페이머니", p.cardName)
        assertEquals("구글페이먼트코리아 유한회사", p.merchant)
        assertNull(p.payType)
        assertEquals(false, p.isCancel)
    }

    @Test
    fun `토스페이 결제 - 생김새가 비슷한 가운뎃점 문자도 구분자로 인식`() {
        val dots = listOf(
            "\u00B7",
            "\u2022",
            "\u2219",
            "\u22C5",
            "\u30FB",
            "\uFF65",
            "\u2027",
            "\u318D",
            "|",
            "\uFF5C",
        )

        for (dot in dots) {
            val p = TossNotificationParser.parse(
                "17,000원 결제 완료",
                "토스페이머니 $dot 구글페이먼트코리아 유한회사\n보너스 포인트 적립 가능",
                null,
                null,
            )

            assertEquals(
                "separator U+%04X".format(dot[0].code),
                "토스페이머니",
                p.cardName,
            )

            assertEquals(
                "separator U+%04X".format(dot[0].code),
                "구글페이먼트코리아 유한회사",
                p.merchant,
            )
        }
    }

    @Test
    fun `토스페이 결제 - 부가 문구가 본문에 같이 있어도 결제로 판정`() {
        val p = TossNotificationParser.parse(
            "15,000원 결제 완료",
            "토스페이머니 · 구글페이먼트코리아 유한회사\n보너스 포인트 적립 가능",
            null,
            null,
        )

        assertEquals(TossPaymentKind.PAYMENT, p.kind)
        assertEquals(15_000L, p.amount)
        assertEquals(
            "구글페이먼트코리아 유한회사",
            p.merchant,
        )
    }

    @Test
    fun `토스뱅크 체크카드 - 잔액이 아니라 결제 금액을 읽는다`() {
        val body =
            "토스뱅크 체크카드 | 한성대학교산학협력단 케이키친한\n잔액 740,300원"

        val p = TossNotificationParser.parse(
            title = "10,000원 결제",
            text = body,
            subText = "토스뱅크",
            bigText = body,
        )

        assertEquals(TossPaymentKind.PAYMENT, p.kind)
        assertEquals(10_000L, p.amount)
        assertEquals(
            "토스뱅크 체크카드",
            p.cardName,
        )
        assertEquals(
            "한성대학교산학협력단 케이키친한",
            p.merchant,
        )
        assertEquals(false, p.isCancel)
    }

    // --- 토스 "카드 알림 받기"를 통한 타 카드사 ---

    @Test
    fun `타 카드사 결제 - 금액은 제목, 카드와 가맹점은 본문`() {
        val p = TossNotificationParser.parse(
            "20,000원 결제",
            "하나체크 | 네이버페이(일시불)",
            null,
            null,
        )

        assertEquals(TossPaymentKind.PAYMENT, p.kind)
        assertEquals(20_000L, p.amount)
        assertEquals("하나체크", p.cardName)
        assertEquals("네이버페이", p.merchant)
        assertEquals("일시불", p.payType)
        assertEquals(false, p.isCancel)
    }

    @Test
    fun `타 카드사 결제 취소`() {
        val p = TossNotificationParser.parse(
            "20,000원 결제 취소",
            "하나체크 | 네이버페이(일시불)",
            null,
            null,
        )

        assertEquals(TossPaymentKind.CANCEL, p.kind)
        assertEquals(20_000L, p.amount)
        assertEquals("하나체크", p.cardName)
        assertEquals("네이버페이", p.merchant)
        assertEquals("일시불", p.payType)
        assertEquals(true, p.isCancel)
    }

    // --- 결제 실패 ---

    @Test
    fun `결제 실패는 결제가 아님`() {
        val body =
            "우리체크 | 맘스터치(일시불)"

        val p = TossNotificationParser.parse(
            "2,500원 결제 실패",
            body,
            null,
            body,
        )

        assertEquals(TossPaymentKind.FAILED, p.kind)
        assertEquals(2_500L, p.amount)
        assertEquals("우리체크", p.cardName)
        assertEquals("맘스터치", p.merchant)
        assertNull(p.isCancel)
    }

    @Test
    fun `승인 거절과 잔액 부족 문구도 실패로 판정`() {
        for (
        (title, text) in listOf(
            "2,500원 승인 거절" to
                    "우리체크 | 맘스터치(일시불)",

            "2,500원 결제" to
                    "우리체크 | 맘스터치(일시불)\n잔액부족으로 승인되지 않았어요",

            "2,500원 결제 승인거절" to
                    "우리체크 | 맘스터치(일시불)",
        )
        ) {
            assertEquals(
                title,
                TossPaymentKind.FAILED,
                TossNotificationParser
                    .parse(
                        title,
                        text,
                        null,
                        null,
                    )
                    .kind,
            )
        }
    }

    @Test
    fun `결제 줄이 없어도 잔액은 금액으로 쓰지 않는다`() {
        val p = TossNotificationParser.parse(
            "토스뱅크",
            "입출금 알림\n잔액 740,300원",
            null,
            null,
        )

        assertNull(p.amount)
    }

    @Test
    fun `토스페이 포인트 적립은 결제가 아님`() {
        val p = TossNotificationParser.parse(
            "포인트 적립",
            "토스페이 결제 혜택으로 14원 받았어요",
            null,
            null,
        )

        assertEquals(TossPaymentKind.POINT, p.kind)
        assertEquals(14L, p.amount)
        assertNull(p.isCancel)
        assertNull(p.merchant)
    }

    @Test
    fun `만보기처럼 금액 없는 알림은 OTHER`() {
        val p = TossNotificationParser.parse(
            "만보기",
            "6 걸음",
            null,
            null,
        )

        assertEquals(TossPaymentKind.OTHER, p.kind)
        assertNull(p.amount)
    }

    @Test
    fun `토스페이 결제 취소`() {
        val p = TossNotificationParser.parse(
            "17,000원 결제 취소",
            "토스페이머니 · 구글페이먼트코리아 유한회사",
            null,
            null,
        )

        assertEquals(TossPaymentKind.CANCEL, p.kind)
        assertEquals(true, p.isCancel)
        assertEquals(
            "구글페이먼트코리아 유한회사",
            p.merchant,
        )
    }

    @Test
    fun `취소 알림`() {
        val p = TossNotificationParser.parse(
            "카드 알림 받기",
            "26,400원 결제 취소",
            "하나체크 | Adobe(일시불)",
            null,
        )

        assertEquals(26_400L, p.amount)
        assertEquals(true, p.isCancel)
        assertEquals(
            TossPaymentKind.CANCEL,
            p.kind,
        )
    }

    @Test
    fun `할부 개월 표기`() {
        val a =
            TossNotificationParser
                .parseCardMerchant(
                    "신한카드 | 하이마트(할부 3개월)"
                )!!

        assertEquals(
            "하이마트",
            a.merchant,
        )

        assertEquals(
            "할부 3개월",
            a.payType,
        )

        val b =
            TossNotificationParser
                .parseCardMerchant(
                    "신한카드 | 하이마트(3개월)"
                )!!

        assertEquals(
            "3개월",
            b.payType,
        )
    }

    @Test
    fun `가맹점명 안의 괄호는 유지하고 끝 괄호만 결제방식으로`() {
        val r =
            TossNotificationParser
                .parseCardMerchant(
                    "하나체크 | 스타벅스(강남역점)(일시불)"
                )!!

        assertEquals(
            "스타벅스(강남역점)",
            r.merchant,
        )

        assertEquals(
            "일시불",
            r.payType,
        )
    }

    @Test
    fun `결제방식 괄호가 없으면 가맹점 전체`() {
        val r =
            TossNotificationParser
                .parseCardMerchant(
                    "하나체크|GS25 역삼점"
                )!!

        assertEquals(
            "하나체크",
            r.cardName,
        )

        assertEquals(
            "GS25 역삼점",
            r.merchant,
        )

        assertNull(r.payType)
    }

    @Test
    fun `구분자가 없으면 카드-가맹점 파싱 안 함`() {
        assertNull(
            TossNotificationParser.parseCardMerchant(
                "오늘의 혜택을 확인하세요"
            )
        )

        val p = TossNotificationParser.parse(
            "토스",
            "오늘의 혜택을 확인하세요",
            "광고",
            null,
        )

        assertNull(p.amount)
        assertNull(p.cardName)
        assertNull(p.merchant)
        assertNull(p.isCancel)
    }

    @Test
    fun `큰 금액과 쉼표`() {
        assertEquals(
            1_234_567L,
            TossNotificationParser.parseAmount(
                "1,234,567원 결제"
            ),
        )

        assertEquals(
            500L,
            TossNotificationParser.parseAmount(
                "500 원"
            ),
        )

        assertNull(
            TossNotificationParser.parseAmount(
                "원 결제"
            )
        )
    }

    @Test
    fun `subText가 없으면 bigText 줄에서 찾는다`() {
        val p = TossNotificationParser.parse(
            title = "카드 알림 받기",
            text = null,
            subText = null,
            bigText =
                "12,000원 결제\n국민카드 | 김밥천국(일시불)",
        )

        assertEquals(12_000L, p.amount)
        assertEquals(
            "국민카드",
            p.cardName,
        )

        assertEquals(
            "김밥천국",
            p.merchant,
        )

        assertFalse(
            p.isCancel!!
        )
    }

    @Test
    fun `모두 null이어도 예외 없음`() {
        val p =
            TossNotificationParser.parse(
                null,
                null,
                null,
                null,
            )

        assertNull(p.amount)
        assertNull(p.merchant)
        assertNull(p.isCancel)

        assertEquals(
            TossPaymentKind.OTHER,
            p.kind,
        )

        assertTrue(
            TossNotificationParser.VERSION >= 2
        )
    }
    @Test
    fun `캐시백 결제의 금액 카드명 가맹점을 분리한다`() {
        val p = TossNotificationParser.parse(
            title = "100원 캐시백 🎉",
            text = "4,000원 결제 | 테스트매장\n" +
                    "잔액 250,000원(토스뱅크 체크카드)",
            subText = null,
            bigText = null,
        )

        assertEquals(TossPaymentKind.PAYMENT, p.kind)
        assertEquals(4000L, p.amount)
        assertEquals("토스뱅크 체크카드", p.cardName)
        assertEquals("테스트매장", p.merchant)
        assertEquals(false, p.isCancel)
        assertNull(p.payType)
    }

    @Test
    fun `캐시백 상세 내용이 bigText에 있어도 파싱한다`() {
        val p = TossNotificationParser.parse(
            title = "200원 캐시백 🎉",
            text = "5,000원 결제 | 테스트편의점",
            subText = null,
            bigText = "5,000원 결제 | 테스트편의점\n" +
                    "잔액 100,000원(토스뱅크 체크카드)",
        )

        assertEquals(TossPaymentKind.PAYMENT, p.kind)
        assertEquals(5000L, p.amount)
        assertEquals("토스뱅크 체크카드", p.cardName)
        assertEquals("테스트편의점", p.merchant)
    }

    @Test
    fun `캐시백 카드명 정보가 없어도 결제와 가맹점은 읽는다`() {
        val p = TossNotificationParser.parse(
            title = "100원 캐시백",
            text = "4,000원 결제 | 테스트매장",
            subText = null,
            bigText = null,
        )

        assertEquals(TossPaymentKind.PAYMENT, p.kind)
        assertEquals(4000L, p.amount)
        assertEquals("테스트매장", p.merchant)
        assertNull(p.cardName)
    }

    @Test
    fun `결제 정보 없는 캐시백 혜택은 결제로 처리하지 않는다`() {
        val p = TossNotificationParser.parse(
            title = "100원 캐시백",
            text = "캐시백 혜택으로 100원 받았어요",
            subText = null,
            bigText = null,
        )

        assertEquals(TossPaymentKind.POINT, p.kind)
        assertNull(p.merchant)
        assertNull(p.cardName)
    }
    @Test
    fun `송금 받음 알림은 포인트가 아닌 OTHER로 분류한다`() {
        val p = TossNotificationParser.parse(
            title = "10,000원 받았어요",
            text = null,
            subText = null,
            bigText = null,
        )

        assertEquals(TossPaymentKind.OTHER, p.kind)
        assertNull(p.isCancel)
        assertNull(p.cardName)
        assertNull(p.merchant)
    }

    @Test
    fun `송금 알림에 잔액이 포함되어도 결제로 처리하지 않는다`() {
        val p = TossNotificationParser.parse(
            title = "10,000원 받았어요",
            text = "테스트사용자\n잔액 100,000원",
            subText = null,
            bigText = null,
        )

        assertEquals(TossPaymentKind.OTHER, p.kind)
        assertEquals(10000L, p.amount)
        assertNull(p.isCancel)
        assertNull(p.merchant)
    }

    @Test
    fun `받았어요 문구가 있어도 명시적인 포인트 적립은 POINT`() {
        val p = TossNotificationParser.parse(
            title = "포인트 적립",
            text = "10원 받았어요",
            subText = null,
            bigText = null,
        )

        assertEquals(TossPaymentKind.POINT, p.kind)
        assertEquals(10L, p.amount)
        assertNull(p.isCancel)
    }
}