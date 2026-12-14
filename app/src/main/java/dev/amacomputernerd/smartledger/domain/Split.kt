package dev.amacomputernerd.smartledger.domain

enum class Direction { INCOMING, OUTGOING }
enum class SplitType { EQUAL, CUSTOM }

sealed class Split(val type: SplitType) {
    data class Equal(val personIds: List<Long>) : Split(SplitType.EQUAL)
    data class Custom(val amountsCents: Map<Long, Long>) : Split(SplitType.CUSTOM)

    fun allocate(totalCents: Long): Map<Long, Long> {
        require(totalCents > 0) { "The amount must be positive" }
        return when (this) {
            is Equal -> {
                val ids = personIds.toList()
                require(ids.isNotEmpty() && ids.distinct().size == ids.size) {
                    "Select one or more distinct people"
                }
                val base = totalCents / ids.size
                require(base > 0) { "Each person must receive at least one cent" }
                val remainder = totalCents % ids.size
                ids.mapIndexed { index, id ->
                    id to if (index < remainder) base + 1 else base
                }.toMap()
            }
            is Custom -> {
                val amounts = amountsCents.toMap()
                var remaining = totalCents
                for (amount in amounts.values) {
                    require(amount in 1..remaining) { "Invalid share or allocation exceeds total" }
                    remaining -= amount
                }
                require(remaining == 0L) { "Allocate the entire amount" }
                amounts
            }
        }
    }
}
