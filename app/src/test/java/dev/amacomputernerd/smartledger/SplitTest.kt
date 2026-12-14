package dev.amacomputernerd.smartledger

import dev.amacomputernerd.smartledger.domain.Split
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SplitTest {
    @Test
    fun extraCentsFollowSelectionOrder() {
        val people = listOf(7L, 2L, 5L)
        assertEquals(mapOf(7L to 34L, 2L to 34L, 5L to 33L), Split.Equal(people).allocate(101))
    }

    @Test
    fun rejectsEmptyDuplicateOrZeroCentShares() {
        for (ids in listOf(emptyList(), listOf(1L, 1L), listOf(1L, 2L))) {
            assertThrows(IllegalArgumentException::class.java) { Split.Equal(ids).allocate(1) }
        }
    }

    @Test
    fun customAmountsMustBePositiveAndMatchWithoutOverflow() {
        val invalid = listOf(
            listOf(3L, 6L), listOf(3L, 8L), listOf(-1L, 11L),
            listOf(Long.MAX_VALUE, Long.MAX_VALUE, 12L)
        )
        for (values in invalid) {
            val amounts = values.mapIndexed { i, value -> i.toLong() to value }.toMap()
            assertThrows(IllegalArgumentException::class.java) { Split.Custom(amounts).allocate(10) }
        }
    }
}
