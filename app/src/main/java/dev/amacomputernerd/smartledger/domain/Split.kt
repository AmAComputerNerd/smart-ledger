package dev.amacomputernerd.smartledger.domain

enum class Direction { INCOMING, OUTGOING }
enum class SplitType { EQUAL, CUSTOM }

data class Allocation(val shares: Map<Long, Long>, val myShareCents: Long)

sealed class Split(val type: SplitType) {
    data class Equal(val personIds: List<Long>, val includeMe: Boolean = false) : Split(SplitType.EQUAL)
    data class Custom(val amountsCents: Map<Long, Long>, val myShareCents: Long? = null) : Split(SplitType.CUSTOM)

    fun allocate(totalCents: Long): Allocation {
        require(totalCents > 0) { "The amount must be positive" }
        return when (this) {
            is Equal -> {
                val ids = personIds.toList()
                require(ids.isNotEmpty() && ids.distinct().size == ids.size) {
                    "Select one or more distinct people"
                }
                val offset = if (includeMe) 1 else 0
                val count = ids.size + offset
                val base = totalCents / count
                require(base > 0) { "Each person must receive at least one cent" }
                val remainder = totalCents % count
                fun portion(index: Int) = if (index < remainder) base + 1 else base
                val shares = ids.mapIndexed { index, id ->
                    id to portion(index + offset)
                }.toMap()
                Allocation(shares, if (includeMe) portion(0) else 0L)
            }
            is Custom -> {
                val amounts = amountsCents.toMap()
                require(amounts.isNotEmpty()) { "Select at least one other person" }
                require(myShareCents == null || myShareCents in 1 until totalCents) {
                    "Your share must be positive and less than the total"
                }
                val mine = myShareCents ?: 0L
                var remaining = totalCents - mine
                for (amount in amounts.values) {
                    require(amount in 1..remaining) { "Invalid share or allocation exceeds total" }
                    remaining -= amount
                }
                require(remaining == 0L) { "Allocate the entire amount" }
                Allocation(amounts, mine)
            }
        }
    }
}
