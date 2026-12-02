package com.wherepaid.app.core.place

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MerchantNamesTest {
    @Test
    fun `비교용 이름은 법인 표시와 공백 괄호를 빼고 대문자로`() {
        assertEquals("케이에프씨코리", MerchantNames.normalize("(주)케이에프씨코리"))
        assertEquals("스타벅스성수역점", MerchantNames.normalize("스타벅스 (성수역점)"))
        assertEquals("CU영등포아크로타워점", MerchantNames.normalize("cu 영등포아크로타워점"))
    }

    @Test
    fun `별칭사전은 앞부분을 바꾸고 지점명은 남긴다`() {
        assertEquals("KFC", MerchantNames.aliasOf("(주)케이에프씨코리"))
        assertEquals("CU영등포아크로타", MerchantNames.aliasOf("씨유 영등포아크로타"))
    }

    @Test
    fun `별칭이 없으면 이름을 그대로 쓴다`() {
        assertEquals("스타벅스 성수역점", MerchantNames.aliasOf("  스타벅스 성수역점 "))
    }

    @Test
    fun `잘린 가맹점명도 장소명 앞부분과 맞으면 같은 매장`() {
        assertTrue(MerchantNames.matches("씨유 영등포아크로타", "CU영등포아크로타워점"))
        assertTrue(MerchantNames.matches("(주)케이에프씨코리", "KFC 길음역점"))
        assertTrue(MerchantNames.matches("GS25", "GS25 성수역점"))
    }

    @Test
    fun `이름이 다르면 다른 매장`() {
        assertFalse(MerchantNames.matches("씨유 영등포아크로타", "GS25 영등포아크로타워점"))
        assertFalse(MerchantNames.matches("스타벅스 성수역점", "스타벅스 뚝섬역점"))
        assertFalse(MerchantNames.matches("   ", "CU 성수점"))
    }

    @Test
    fun `결제대행사 가맹점명은 PG로 본다`() {
        assertTrue(MerchantNames.isPaymentGateway("KCP"))
        assertTrue(MerchantNames.isPaymentGateway("NHN KCP"))
        assertTrue(MerchantNames.isPaymentGateway("구글페이먼트코리아"))
        assertTrue(MerchantNames.isPaymentGateway("네이버페이"))
        assertTrue(MerchantNames.isPaymentGateway("넷플릭스(자동결제)"))
        assertFalse(MerchantNames.isPaymentGateway("스타벅스 성수역점"))
    }

    @Test
    fun `검색어는 전체 이름 다음 브랜드`() {
        assertEquals(listOf("CU영등포아크로타", "CU"), MerchantNames.searchQueries("씨유 영등포아크로타"))
        assertEquals(listOf("스타벅스 성수역점", "스타벅스"), MerchantNames.searchQueries("스타벅스 성수역점"))
        assertEquals(listOf("KFC"), MerchantNames.searchQueries("(주)케이에프씨코리"))
        assertEquals(listOf("GS25"), MerchantNames.searchQueries("GS25"))
    }

    /** 실결제 알림 모양. 지점명은 바꾼 것이다. */
    @Test
    fun `씨유 뒤에 괄호로 CU가 붙어 와도 CU가 두 번 붙지 않는다`() {
        assertEquals("CU샘플대학교", MerchantNames.aliasOf("씨유(CU)샘플대학교"))
        assertTrue(MerchantNames.matches("씨유(CU)샘플대학교", "CU 샘플대학교빌리지점"))
        assertFalse(MerchantNames.matches("씨유(CU)샘플대학교", "CU 다른역점"))
        assertEquals(listOf("CU샘플대학교", "CU"), MerchantNames.searchQueries("씨유(CU)샘플대학교"))
    }

    // 아래 이름은 모두 지점명을 바꾼 샘플이다 (실제 결제 이름을 커밋하지 않는다).

    @Test
    fun `괄호와 그 안 내용은 앞에 있든 뒤에 있든 뺀다`() {
        assertEquals("씨유샘플대학교", MerchantNames.clean("씨유(CU)샘플대학교"))
        assertEquals("공차샘플점", MerchantNames.clean("공차샘플점(GONGCHA)"))
        assertEquals("케이에프씨코리", MerchantNames.clean("(주)케이에프씨코리"))
        assertEquals("공차샘플점", MerchantNames.clean("공차샘플점（GONGCHA）"))
        assertEquals("공차샘플점", MerchantNames.clean("공차샘플점[GONGCHA]"))
    }

    @Test
    fun `잘려서 닫히지 않은 괄호는 그 뒤를 모두 뺀다`() {
        assertEquals("공차샘플타워점", MerchantNames.clean("공차샘플타워점(GON"))
        assertEquals("씨유샘플", MerchantNames.clean("씨유(CU)샘플("))
    }

    @Test
    fun `맨 앞 캐쉬백 혜택 문구는 뺀다`() {
        assertEquals("롯데마트샘플점", MerchantNames.clean("*20원캐쉬백롯데마트샘플점"))
        assertEquals("이마트샘플점", MerchantNames.clean("*1%캐시백이마트샘플점"))
        // 별표로 시작하지 않으면 혜택 문구로 보지 않는다.
        assertEquals("캐쉬백샘플상회", MerchantNames.clean("캐쉬백샘플상회"))
    }

    @Test
    fun `다듬은 이름이 너무 짧으면 다듬기 전 이름을 쓴다`() {
        assertEquals("(CU)", MerchantNames.clean("(CU)"))
        assertEquals("A(샘플상회)", MerchantNames.clean("A(샘플상회)"))
    }

    @Test
    fun `지에스25도 괄호 영문이 붙어 와도 GS25로 바뀐다`() {
        assertEquals("GS25샘플점", MerchantNames.aliasOf("지에스25(GS25)샘플점"))
        assertTrue(MerchantNames.matches("지에스25(GS25)샘플점", "GS25 샘플점"))
    }

    @Test
    fun `뒤에 붙은 영문과 혜택 문구가 있어도 같은 매장으로 맞는다`() {
        assertTrue(MerchantNames.matches("공차샘플점(GONGCHA)", "공차 샘플점"))
        assertTrue(MerchantNames.matches("공차샘플타워점(GON", "공차 샘플타워점"))
        assertTrue(MerchantNames.matches("*20원캐쉬백롯데마트샘플점", "롯데마트 샘플점"))
        assertFalse(MerchantNames.matches("공차샘플점(GONGCHA)", "공차 다른점"))
    }

    @Test
    fun `괄호 안이 지점명이면 지점까지 맞는 매장을 먼저 고른다`() {
        val names = listOf("스타벅스 샘플점", "스타벅스 다른점")
        assertEquals(listOf("스타벅스 샘플점"), MerchantNames.pickMatches("스타벅스(샘플점)", names) { it })
        // 지점명으로 맞는 곳이 없으면 브랜드로 맞는 곳 전부 (느낌표 핀 후보).
        assertEquals(names, MerchantNames.pickMatches("스타벅스(없는점)", names) { it })
        assertEquals(emptyList<String>(), MerchantNames.pickMatches("공차(샘플점)", names) { it })
    }

    @Test
    fun `PG사 판별은 괄호 안 내용까지 본 원래 이름으로 한다`() {
        assertTrue(MerchantNames.isPaymentGateway("샘플게임(KCP)"))
        assertTrue(MerchantNames.isPaymentGateway("샘플구독(자동결제)"))
    }

    @Test
    fun `괄호 혜택 문구가 있는 이름의 검색어`() {
        assertEquals(listOf("공차 샘플점", "공차"), MerchantNames.searchQueries("공차 샘플점(GONGCHA)"))
        assertEquals(listOf("롯데마트샘플점"), MerchantNames.searchQueries("*20원캐쉬백롯데마트샘플점"))
        assertEquals(listOf("GS25샘플점", "GS25"), MerchantNames.searchQueries("지에스25(GS25)샘플점"))
    }
}
