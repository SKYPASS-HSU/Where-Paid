package com.wherepaid.app.core.report

import android.content.Context
import com.wherepaid.app.core.model.MonthlyReportRequest
import com.wherepaid.app.core.model.ReportResult
import com.wherepaid.app.core.model.ReportWriter

/**
 * 같은 달·같은 집계면 처음 받은 칭호·요약을 그대로 쓴다.
 * LLM은 부를 때마다 다른 칭호를 만들어서, 리포트를 열 때마다·공유 카드에서 칭호가 바뀌어 보였다.
 *
 * - 집계(합계, 건수, 카테고리, 지난달 합계)가 하나라도 바뀌면 다시 받는다 (이번 달에 결제가 늘면 새 칭호).
 * - 실패([ReportResult.Failed])는 저장하지 않는다. 다음에 다시 시도한다.
 * - 저장하는 것은 칭호·요약과 그 집계뿐이다 (기기 안, 서버로 보내는 것은 그대로).
 */
class CachingReportWriter(
    private val delegate: ReportWriter,
    private val cache: ReportCache,
) : ReportWriter {

    override suspend fun write(request: MonthlyReportRequest): ReportResult {
        val month = request.month.toString()
        val key = RelayReportWriter.encodeRequest(request)
        cache.get(month)?.takeIf { it.request == key }?.let { return ReportResult.Success(it.title, it.summary) }
        val result = delegate.write(request)
        if (result is ReportResult.Success) cache.put(month, CachedReport(key, result.title, result.summary))
        return result
    }
}

/** 달("2026-10")마다 마지막으로 받은 칭호·요약 하나. */
interface ReportCache {
    fun get(month: String): CachedReport?
    fun put(month: String, report: CachedReport)

    /** 모두 지운다 ([데이터 초기화]). */
    fun clear()
}

/** [request]는 그 칭호를 받을 때 보낸 집계 (서버 요청 본문 그대로). 같을 때만 다시 쓴다. */
data class CachedReport(val request: String, val title: String, val summary: String)

/** 앱 전용 SharedPreferences에 둔다 (Android 자동 백업 대상, 앱 밖으로 나가지 않음). */
class SharedPreferencesReportCache(context: Context) : ReportCache {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    override fun get(month: String): CachedReport? {
        val request = prefs.getString("$month.request", null) ?: return null
        val title = prefs.getString("$month.title", null) ?: return null
        val summary = prefs.getString("$month.summary", null) ?: return null
        return CachedReport(request, title, summary)
    }

    override fun put(month: String, report: CachedReport) {
        prefs.edit()
            .putString("$month.request", report.request)
            .putString("$month.title", report.title)
            .putString("$month.summary", report.summary)
            .apply()
    }

    override fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val PREFS = "monthly-report-cache"
    }
}
