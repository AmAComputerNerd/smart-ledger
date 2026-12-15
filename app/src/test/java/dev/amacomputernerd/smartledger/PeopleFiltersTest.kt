package dev.amacomputernerd.smartledger

import dev.amacomputernerd.smartledger.data.Person
import dev.amacomputernerd.smartledger.data.PersonBalance
import dev.amacomputernerd.smartledger.ui.PeopleFilters
import dev.amacomputernerd.smartledger.ui.PeopleOrder
import dev.amacomputernerd.smartledger.ui.PeopleStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class PeopleFiltersTest {
    private val alex = PersonBalance(Person(1, "alex", createdAt = 30), 200, 50, 2)
    private val sam = PersonBalance(Person(2, "Sam", createdAt = 10), 0, 500, 1)
    private val jo = PersonBalance(Person(3, "Jo", createdAt = 20), 200, 200, 2)
    private val kim = PersonBalance(Person(4, "Kim", createdAt = 20), 0, 0, 0)
    private val people = listOf(sam, alex, jo, kim)

    @Test
    fun filtersUseNetDirectionButRequireNoOpenSharesForSettlement() {
        assertEquals(listOf(alex), PeopleFilters(" AL ", PeopleStatus.OWE_ME).results(people))
        assertEquals(listOf(sam), PeopleFilters(status = PeopleStatus.I_OWE).results(people))
        assertEquals(listOf(kim), PeopleFilters(status = PeopleStatus.SETTLED).results(people))
    }

    @Test
    fun sortsByCaseInsensitiveNameMagnitudeAndCreationTime() {
        fun sorted(order: PeopleOrder) = PeopleFilters(order = order).results(people)
        assertEquals(listOf(alex, jo, kim, sam), sorted(PeopleOrder.NAME))
        assertEquals(listOf(sam, kim, jo, alex), sorted(PeopleOrder.REVERSE_NAME))
        assertEquals(listOf(sam, alex, jo, kim), sorted(PeopleOrder.HIGHEST))
        assertEquals(listOf(jo, kim, alex, sam), sorted(PeopleOrder.LOWEST))
        assertEquals(listOf(alex, kim, jo, sam), sorted(PeopleOrder.RECENT))
    }
}
