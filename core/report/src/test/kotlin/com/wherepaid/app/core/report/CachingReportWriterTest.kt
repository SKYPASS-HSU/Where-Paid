package com.wherepaid.app.core.report

import com.wherepaid.app.core.model.CategoryTotal
import com.wherepaid.app.core.model.MonthlyReportRequest
import com.wherepaid.app.core.model.ReportResult
import com.wherepaid.app.core.model.ReportWriter
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.YearMonth

/** 가짜 집계로 시험한다. 실제 결제 기록이 아니다. */
class CachingReportWriterTest {
    private val october = MonthlyReportRequest(
        month = YearMonth.of(2026, 10),
        offlineTotal = 129_800,
        onlineTotal = 88_900,
        paymentCount = 19,
        categories = listOf(CategoryTotal("카페", 21_000, 5)),
        previousMonthTotal = null,
    )

    /** 부를 때마다 다른 칭호를 주는 서버 흉내. */
    private class CountingWriter(var fail: Boolean = false) : ReportWriter {
        var calls = 0
        override suspend fun write(request: MonthlyReportRequest): ReportResult {
            calls++
            return if (fail) ReportResult.Failed else ReportResult.Success("칭호$calls", "요약$calls")
        }
    }

    private class MemoryCache : ReportCache {
        val map = mutableMapOf<String, CachedReport>()
        override fun get(month: String) = map[month]
        override fun put(month: String, report: CachedReport) {
            map[month] = report
        }

        override fun clear() = map.clear()
    }

    @Test
    fun `같은 달 같은 집계면 처음 받은 칭호를 그대로 쓴다`() = runTest {
        val server = CountingWriter()
        val writer = CachingReportWriter(server, MemoryCache())

        val first = writer.write(october)
        assertEquals(first, writer.write(october))
        assertEquals(first, writer.write(october.copy()))
        assertEquals(1, server.calls)
    }

    @Test
    fun `집계가 바뀌면 다시 받고, 달마다 따로 둔다`() = runTest {
        val server = CountingWriter()
        val writer = CachingReportWriter(server, MemoryCache())

        writer.write(october)
        assertEquals(ReportResult.Success("칭호2", "요약2"), writer.write(october.copy(paymentCount = 20, offlineTotal = 134_800)))
        assertEquals(ReportResult.Success("칭호3", "요약3"), writer.write(october.copy(month = YearMonth.of(2026, 11))))
        assertEquals(3, server.calls)
    }

    @Test
    fun `실패는 저장하지 않고 다음에 다시 부른다`() = runTest {
        val server = CountingWriter(fail = true)
        val writer = CachingReportWriter(server, MemoryCache())

        assertEquals(ReportResult.Failed, writer.write(october))
        server.fail = false
        assertEquals(ReportResult.Success("칭호2", "요약2"), writer.write(october))
        assertEquals(ReportResult.Success("칭호2", "요약2"), writer.write(october))
        assertEquals(2, server.calls)
    }

    @Test
    fun `데이터 초기화로 비우면 다시 받는다`() = runTest {
        val server = CountingWriter()
        val cache = MemoryCache()
        val writer = CachingReportWriter(server, cache)

        writer.write(october)
        cache.clear()
        assertEquals(ReportResult.Success("칭호2", "요약2"), writer.write(october))
    }
}
