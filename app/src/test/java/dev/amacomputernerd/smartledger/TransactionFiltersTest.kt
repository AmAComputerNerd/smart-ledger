package dev.amacomputernerd.smartledger

import dev.amacomputernerd.smartledger.data.Expense
import dev.amacomputernerd.smartledger.data.ExpenseDetails
import dev.amacomputernerd.smartledger.data.Share
import dev.amacomputernerd.smartledger.domain.Direction
import dev.amacomputernerd.smartledger.domain.SplitType
import dev.amacomputernerd.smartledger.ui.Payment
import dev.amacomputernerd.smartledger.ui.Period
import dev.amacomputernerd.smartledger.ui.SortOrder
import dev.amacomputernerd.smartledger.ui.TransactionFilters
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TransactionFiltersTest {
    private val zone = ZoneId.of("Australia/Sydney")
    private val today = LocalDate.of(2026, 12, 15)
    private fun expense(id: Long, daysAgo: Long, amount: Long, vararg paid: Boolean): ExpenseDetails {
        val created = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val direction = if (id == 2L) Direction.OUTGOING else Direction.INCOMING
        return ExpenseDetails(
            Expense(id, "Dinner $id", amount, direction, SplitType.EQUAL, null, created,
                transactionDate = today.minusDays(daysAgo)),
            paid.mapIndexed { index, settled ->
                Share(id, index + 1L, amount / paid.size, if (settled) created else null)
            }
        )
    }

    private val history = listOf(
        expense(3, 0, 1500, true), expense(2, 1, 2002, true, false),
        expense(1, 2, 100, false), expense(0, 15, 1700, false)
    )
    private fun ids(filters: TransactionFilters) =
        filters.results(history, mapOf(1L to "Alex", 2L to "Sam"), today).map { it.expense.id }

    @Test
    fun includesMeUsesTheFullBillButOnlyCountsOtherPeoplesPayments() {
        val unpaid = history.first { it.expense.id == 1L }
        val shared = unpaid.copy(expense = unpaid.expense.copy(amountCents = 150, myShareCents = 50))
        val entries = listOf(shared, history.last())
        val filter = TransactionFilters(includesMe = true, minimum = "1.50", payment = Payment.UNPAID)
        assertEquals(listOf(shared), filter.results(entries, emptyMap(), today))
        assertTrue(filter.copy(payment = Payment.PARTIAL).results(entries, emptyMap(), today).isEmpty())
    }

    @Test
    fun mixedSharesMatchOutstandingButNotUnpaid() {
        val filters = TransactionFilters(payment = Payment.OUTSTANDING)
        assertEquals(listOf(2L, 1L, 0L), ids(filters))
        assertEquals(listOf(1L, 0L), ids(filters.copy(payment = Payment.UNPAID)))
        assertEquals(listOf(3L), ids(filters.copy(payment = Payment.PAID)))
        assertEquals(listOf(2L), ids(filters.copy(payment = Payment.PARTIAL, query = " sAM ")))
    }

    @Test
    fun combinedFiltersUseTotalAndInclusiveLocalDates() {
        val yesterday = today.minusDays(1)
        val filters = TransactionFilters(
            query = "DIN", direction = Direction.OUTGOING, people = setOf(2L, 99L),
            minimum = "20.02", maximum = "20.02", period = Period.CUSTOM, start = yesterday, end = yesterday
        )
        assertEquals(listOf(2L), ids(filters))
        assertTrue(ids(filters.copy(people = setOf(99L))).isEmpty())
        assertNotNull(filters.copy(start = today).error)
        assertNotNull(filters.copy(maximum = "20.01").error)
        assertNotNull(filters.copy(minimum = "0.001").error)
        assertNull(filters.copy(minimum = "0").error)
    }

    @Test
    fun calendarPresetsAndGlobalOrdering() {
        assertEquals(listOf(3L, 2L), ids(TransactionFilters(period = Period.WEEK)))
        assertEquals(listOf(1L, 2L, 3L), ids(TransactionFilters(period = Period.MONTH, order = SortOrder.OLDEST)))
        assertEquals(listOf(2L, 0L, 3L, 1L), ids(TransactionFilters(order = SortOrder.HIGHEST)))
        assertEquals(listOf(1L, 3L, 0L, 2L), ids(TransactionFilters(order = SortOrder.LOWEST)))
    }
}
