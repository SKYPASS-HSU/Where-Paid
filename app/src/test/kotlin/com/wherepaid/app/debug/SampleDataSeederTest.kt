package com.wherepaid.app.debug

import com.wherepaid.app.core.model.MonthSummary
import com.wherepaid.app.core.model.Neighborhoods
import com.wherepaid.app.core.model.fake.FakeTransactionRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class SampleDataSeederTest {
    @Test
    fun `10월과 11월에 넣고 12월은 비워 둔다`() = runTest {
        val repository = FakeTransactionRepository(emptyList())

        val added = SampleDataSeeder.seed(repository)

        val october = repository.observeMonth(SampleDataSeeder.OCTOBER).first()
        val november = repository.observeMonth(SampleDataSeeder.NOVEMBER).first()
        assertEquals(SampleDataSeeder.transactions().size, added)
        assertEquals(added, october.size + november.size)
        assertTrue(november.size > october.size)
        assertTrue(repository.observeMonth(YearMonth.of(2026, 12)).first().isEmpty())
    }

    @Test
    fun `여러 번 눌러도 한 번만 들어간다`() = runTest {
        val repository = FakeTransactionRepository(emptyList())

        SampleDataSeeder.seed(repository)
        val second = SampleDataSeeder.seed(repository)

        assertEquals(0, second)
    }

    @Test
    fun `결제 id와 결제 키가 겹치지 않는다`() {
        val transactions = SampleDataSeeder.transactions()
        assertEquals(transactions.size, transactions.map { it.id }.toSet().size)
        assertEquals(transactions.size, transactions.map { it.dedupeKey }.toSet().size)
    }

    @Test
    fun `11월 리포트에 쓸 동네와 합계가 있다`() = runTest {
        val repository = FakeTransactionRepository(emptyList())
        SampleDataSeeder.seed(repository)

        val november = repository.observeMonth(SampleDataSeeder.NOVEMBER).first()

        assertNotNull(Neighborhoods.top(november))
        assertTrue(MonthSummary.of(november).offlineTotal > 0)
    }
}
