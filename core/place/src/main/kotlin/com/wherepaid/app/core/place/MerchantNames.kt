package com.wherepaid.app.core.place

/**
 * 가맹점명 다루기 (분석서 FR-02, 5장 데이터). 순수 함수만 둔다.
 *
 * 토스 알림의 가맹점명은 법인명("(주)케이에프씨코리")이거나 길이 제한으로 잘려("씨유 영등포아크로타") 카카오 장소명과 다르다.
 * 그래서 [clean]으로 다듬고(혜택 문구·괄호 내용 제거) 별칭사전으로 바꾼 뒤, 공백·괄호를 뺀 이름이 장소명에 들어 있으면 같은 매장으로 본다.
 * 띄어쓰기·대소문자 차이는 [normalize]가 양쪽에서 없앤다. 길이로 자르는 규칙은 두지 않는다 (잘린 이름도 앞부분이라 포함 비교로 맞는다).
 *
 * [ALIASES]와 [PAYMENT_GATEWAYS]는 인계 문서의 예시로 시작했다. 팀원들의 토스 거래내역에서 모아 계속 채운다
 * (실제 거래내역 자체는 커밋하지 않고 이름만 옮긴다).
 */
object MerchantNames {
    /**
     * 별칭사전: 알림의 가맹점명 앞부분 → 카카오에서 쓰는 이름. 앞부분이 같으면 바꾸고 나머지(지점명)는 그대로 둔다.
     * 예: "씨유 영등포아크로타" → "CU영등포아크로타", "(주)케이에프씨코리" → "KFC".
     */
    val ALIASES: Map<String, String> = mapOf(
        "(주)케이에프씨코리아" to "KFC",
        "(주)케이에프씨코리" to "KFC",
        // 실결제 알림은 "씨유(CU)○○○"처럼 온다. 괄호 내용은 [clean]이 빼지만, 다듬기 전 이름으로 비교할 때를 위해 둔다.
        "씨유(CU)" to "CU",
        "씨유" to "CU",
        "지에스25" to "GS25",
    )

    /**
     * 결제대행사(PG) 가맹점명. 매장이 아니라 온라인 결제라서 장소를 검색하지 않는다 (판정 순서표 2단계).
     * 공백·괄호를 뺀 가맹점명에 이 중 하나가 들어 있으면 PG로 본다.
     */
    val PAYMENT_GATEWAYS: List<String> = listOf(
        "KCP",
        "토스페이먼츠",
        "구글페이먼트코리아",
        "네이버파이낸셜",
        "네이버페이",
        "KG이니시스",
        "나이스페이먼츠",
        "자동결제",
    )

    private val CORPORATE_MARKS = listOf("(주)", "㈜", "(유)", "주식회사")
    private val REMOVED = Regex("""[\s()（）\[\]{}<>·.,\-_/]""")

    /** 맨 앞의 카드 혜택 문구. 예: "*20원캐쉬백롯데마트○○점" → "롯데마트○○점". 확인된 형식만 좁게 잡는다. */
    private val PROMO_PREFIX = Regex("""^\*.*?(캐쉬백|캐시백)""")

    /** 닫힌 괄호와 그 안 내용. 예: "씨유(CU)○○○" → "씨유○○○", "공차○○점(GONGCHA)" → "공차○○점". */
    private val BRACKETED = Regex("""[(（\[][^()（）\[\]]*[)）\]]""")

    /** 이름이 잘려 닫히지 않은 괄호부터 끝까지. 예: "공차○○점(GON" → "공차○○점". */
    private val UNCLOSED = Regex("""[(（\[][^)）\]]*$""")

    /** 다듬은 이름이 이보다 짧으면(비교용 글자 수) 너무 많은 매장과 맞으므로 다듬기 전 이름을 쓴다. */
    private const val MIN_CLEANED_LENGTH = 2

    /** 비교용 이름: 법인 표시·공백·괄호·구두점을 빼고 영문은 대문자로. */
    fun normalize(name: String): String {
        var s = name
        CORPORATE_MARKS.forEach { s = s.replace(it, "") }
        return s.replace(REMOVED, "").uppercase()
    }

    /**
     * 검색·비교용으로 가맹점명을 다듬는다: 맨 앞 혜택 문구, 괄호와 그 안 내용, 잘려 닫히지 않은 괄호 뒤를 뺀다.
     * 저장하는 가맹점명(`merchantRaw`)과 PG사 판별에는 쓰지 않는다. 학습기록·사용자 지정이 원래 이름 단위이고,
     * "○○(KCP)"처럼 괄호 안에 PG 정보가 있을 수 있어서다. 다듬은 결과가 [MIN_CLEANED_LENGTH]보다 짧으면 원래 이름.
     */
    fun clean(merchant: String): String {
        val original = merchant.trim()
        var s = original.replace(PROMO_PREFIX, "")
        while (true) {
            val next = s.replace(BRACKETED, "")
            if (next == s) break
            s = next
        }
        s = s.replace(UNCLOSED, "").trim()
        return if (normalize(s).length >= MIN_CLEANED_LENGTH) s else original
    }

    /** 별칭사전을 적용한 이름 (검색어). [clean]으로 다듬은 뒤 바꾸고, 해당 없으면 다듬은 이름을 돌려준다. */
    fun aliasOf(merchant: String): String = applyAlias(clean(merchant))

    /** 결제대행사 가맹점명인지 (온라인 결제). 다듬기 전 원래 이름으로 본다. */
    fun isPaymentGateway(merchant: String): Boolean {
        val normalized = normalize(merchant)
        return PAYMENT_GATEWAYS.any { normalized.contains(normalize(it)) }
    }

    /**
     * 이름 일치 규칙: 별칭 변환한 가맹점명(공백·괄호 제외)이 장소명에 들어 있으면 같은 매장.
     * 알림의 가맹점명이 잘려도 앞부분이라 이 규칙으로 맞는다. 예: "CU영등포아크로타" ⊂ "CU영등포아크로타워점".
     * 다듬은 이름과 다듬기 전 이름(괄호 안 내용을 남긴 예전 방식) 중 하나라도 들어 있으면 맞는다.
     */
    fun matches(merchant: String, placeName: String): Boolean {
        val place = normalize(placeName)
        return matchKeys(merchant).any { place.contains(it) }
    }

    /**
     * [places] 중 이름이 맞는 매장. 더 긴(구체적인) 비교 이름으로 맞는 매장이 있으면 그것만 남긴다.
     * 예: "스타벅스(문래점)"은 "스타벅스문래점"으로 맞는 곳이 있으면 그곳만, 없으면 "스타벅스"로 맞는 곳 전부.
     */
    fun <T> pickMatches(merchant: String, places: List<T>, nameOf: (T) -> String): List<T> {
        for (key in matchKeys(merchant)) {
            val hit = places.filter { normalize(nameOf(it)).contains(key) }
            if (hit.isNotEmpty()) return hit
        }
        return emptyList()
    }

    /**
     * 카카오에 보낼 검색어 후보 (앞에서부터 시도). 전체 이름으로 못 찾으면 첫 단어(브랜드), 그다음 별칭 브랜드로 다시 찾는다.
     * 잘린 지점명("영등포아크로타")은 카카오 키워드 검색에 안 걸리기 때문이다. 결과는 어느 쪽이든 [pickMatches]로 거른다.
     */
    fun searchQueries(merchant: String): List<String> {
        val cleaned = clean(merchant)
        val alias = applyAlias(cleaned)
        val brand = cleaned.split(Regex("""\s+""")).firstOrNull()?.let(::applyAlias)
        // 띄어쓰기 없이 붙어 온 이름("씨유○○○")은 첫 단어가 곧 전체라, 별칭 브랜드("CU")로도 한 번 더 찾는다.
        return listOfNotNull(alias, brand, aliasBrand(cleaned)).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    /** 비교 이름: 다듬은 이름과 다듬기 전 이름에 각각 별칭을 적용한 것. 긴 것부터. */
    private fun matchKeys(merchant: String): List<String> =
        listOf(normalize(aliasOf(merchant)), normalize(applyAlias(merchant)))
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedByDescending { it.length }

    /** 별칭사전 적용. 별칭 키는 [normalize]만 거쳐 비교하므로 "씨유(CU)"처럼 괄호가 든 키는 다듬기 전 이름에 쓰인다. */
    private fun applyAlias(name: String): String {
        val trimmed = name.trim()
        val normalized = normalize(trimmed)
        val hit = aliasHit(normalized) ?: return trimmed
        return hit.value + normalized.removePrefix(normalize(hit.key))
    }

    /** 별칭사전에 걸린 브랜드 이름 ("CU"). 걸리지 않으면 null. */
    private fun aliasBrand(merchant: String): String? = aliasHit(normalize(merchant.trim()))?.value

    private fun aliasHit(normalized: String): Map.Entry<String, String>? =
        ALIASES.entries
            .sortedByDescending { normalize(it.key).length }
            .firstOrNull { (from, _) -> normalize(from).let { it.isNotEmpty() && normalized.startsWith(it) } }
}
