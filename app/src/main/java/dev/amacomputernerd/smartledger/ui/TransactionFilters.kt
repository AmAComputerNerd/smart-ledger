package dev.amacomputernerd.smartledger.ui

import dev.amacomputernerd.smartledger.data.ExpenseDetails
import dev.amacomputernerd.smartledger.domain.Direction
import java.io.Serializable
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

internal enum class Payment(val label: String) {
    ALL("All"), OUTSTANDING("Outstanding"), PAID("Paid"), UNPAID("Unpaid"), PARTIAL("Partially paid")
}

internal enum class Period(val label: String) {
    ALL("All time"), WEEK("This week"), MONTH("This month"), CUSTOM("Custom")
}

internal enum class SortOrder(val label: String) {
    NEWEST("Newest"), OLDEST("Oldest"), HIGHEST("Highest amount"), LOWEST("Lowest amount")
}

internal fun ExpenseDetails.date(zone: ZoneId): LocalDate =
    Instant.ofEpochMilli(expense.createdAt).atZone(zone).toLocalDate()

internal data class TransactionFilters(
    val query: String = "",
    val payment: Payment = Payment.ALL,
    val direction: Direction? = null,
    val period: Period = Period.ALL,
    val start: LocalDate? = null,
    val end: LocalDate? = null,
    val minimum: String = "",
    val maximum: String = "",
    val people: Set<Long> = emptySet(),
    val order: SortOrder = SortOrder.NEWEST
) : Serializable {
    val byAmount get() = order == SortOrder.HIGHEST || order == SortOrder.LOWEST
    fun count(defaultOrder: SortOrder) = listOf(
        payment != Payment.ALL, direction != null, period != Period.ALL,
        minimum.isNotEmpty() || maximum.isNotEmpty(), people.isNotEmpty(), order != defaultOrder
    ).count { it }

    val error: String? get() {
        val min = minimum.toCents(allowZero = true)
        val max = maximum.toCents(allowZero = true)
        return when {
            period == Period.CUSTOM && (start == null || end == null) -> "Select both dates."
            period == Period.CUSTOM && start != null && end != null && start > end ->
                "Start date must not be after end date."
            minimum.isNotEmpty() && min == null || maximum.isNotEmpty() && max == null ->
                "Enter non-negative amounts with up to two decimals."
            min != null && max != null && min > max -> "Minimum must not exceed maximum."
            else -> null
        }
    }

    fun results(
        history: List<ExpenseDetails>,
        names: Map<Long, String>,
        zone: ZoneId,
        today: LocalDate
    ): List<ExpenseDetails> {
        val text = query.trim()
        val min = minimum.toCents(allowZero = true) ?: 0L
        val max = maximum.toCents(allowZero = true) ?: Long.MAX_VALUE
        val dates = when (period) {
            Period.ALL -> null
            Period.WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))..today
            Period.MONTH -> today.withDayOfMonth(1)..today
            Period.CUSTOM -> requireNotNull(start)..requireNotNull(end)
        }
        val matches = history.filter { entry ->
            val expense = entry.expense
            (direction == null || expense.direction == direction) &&
                expense.amountCents in min..max &&
                (dates == null || entry.date(zone) in dates) &&
                (people.isEmpty() || entry.shares.any { it.personId in people }) &&
                (text.isEmpty() || expense.description.contains(text, ignoreCase = true) ||
                    entry.shares.any { names[it.personId]?.contains(text, ignoreCase = true) == true }) &&
                when (payment) {
                    Payment.ALL -> true
                    Payment.OUTSTANDING -> entry.shares.any { it.paidAt == null }
                    Payment.PAID -> entry.shares.all { it.paidAt != null }
                    Payment.UNPAID -> entry.shares.none { it.paidAt != null }
                    Payment.PARTIAL -> entry.shares.any { it.paidAt != null } && entry.shares.any { it.paidAt == null }
                }
        }
        // Room supplies newest first, including a stable ID tie-breaker.
        return when (order) {
            SortOrder.NEWEST -> matches
            SortOrder.OLDEST -> matches.asReversed()
            SortOrder.HIGHEST -> matches.sortedByDescending { it.expense.amountCents }
            SortOrder.LOWEST -> matches.sortedBy { it.expense.amountCents }
        }
    }
}
