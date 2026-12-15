package dev.amacomputernerd.smartledger

import dev.amacomputernerd.smartledger.domain.Split
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SplitTest {
    @Test
    fun extraCentsFollowSelectionOrder() {
        val people = listOf(7L, 2L, 5L)
        assertEquals(mapOf(7L to 34L, 2L to 34L, 5L to 33L), Split.Equal(people).allocate(101).shares)
        val withMe = Split.Equal(listOf(7L, 2L), includeMe = true).allocate(101)
        assertEquals(34L, withMe.myShareCents)
        assertEquals(mapOf(7L to 34L, 2L to 33L), withMe.shares)
    }

    @Test
    fun personalShareRequiresAnotherPersonAndAnExactPositiveSplit() {
        val other = mapOf(1L to 60L)
        val valid = Split.Custom(other, 40).allocate(100)
        assertEquals(other, valid.shares)
        assertEquals(40L, valid.myShareCents)
        for (split in listOf(Split.Equal(emptyList(), true), Split.Custom(emptyMap(), 100),
            Split.Custom(other, 0), Split.Custom(other, 41), Split.Custom(other, -1))) {
            assertThrows(IllegalArgumentException::class.java) { split.allocate(100) }
        }
        assertThrows(IllegalArgumentException::class.java) { Split.Equal(listOf(1L), true).allocate(1) }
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
