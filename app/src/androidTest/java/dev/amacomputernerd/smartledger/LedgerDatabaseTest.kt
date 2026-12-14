package dev.amacomputernerd.smartledger

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import dev.amacomputernerd.smartledger.data.LedgerDatabase
import dev.amacomputernerd.smartledger.data.Overview
import dev.amacomputernerd.smartledger.domain.Direction.INCOMING
import dev.amacomputernerd.smartledger.domain.Direction.OUTGOING
import dev.amacomputernerd.smartledger.domain.Split
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerDatabaseTest {
    private val db = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, LedgerDatabase::class.java
    ).build()
    private val ledger = db.ledger()

    @After
    fun close() = db.close()

    @Test
    fun paymentsOnlyAffectOutstandingShares() = runBlocking {
        val a = ledger.addPerson("Alex")
        val b = ledger.addPerson("Ben")
        val dinner = ledger.saveExpense("Dinner", 101, INCOMING, Split.Equal(listOf(a, b)))
        val coffee = ledger.saveExpense("Coffee", 20, OUTGOING, Split.Equal(listOf(a)))
        assertEquals(listOf(coffee, dinner), ledger.history().first().map { it.expense.id })
        assertEquals(31L, ledger.balances().first().first().netCents)
        assertEquals(Overview(101, 20), ledger.overview().first())
        assertEquals(0, ledger.archivePerson(a))
        ledger.setPaid(dinner, a, true)
        assertEquals(Overview(50, 20), ledger.overview().first())
        ledger.setPaid(dinner, a, false)
        assertEquals(2, ledger.settlePerson(a))
        assertEquals(Overview(50, 0), ledger.overview().first())
        assertEquals(1, ledger.archivePerson(a))
        assertEquals(1, ledger.settleExpense(dinner))
        assertEquals(Overview(0, 0), ledger.overview().first())
        assertEquals(2, ledger.history().first().size)
    }

    @Test
    fun editsPreservePaymentsAndInvalidEditsRollBack() = runBlocking {
        val a = ledger.addPerson("Alex")
        val b = ledger.addPerson("Ben")
        val id = ledger.saveExpense("Dinner", 100, INCOMING, Split.Equal(listOf(a, b)))
        ledger.setPaid(id, a, true)
        val original = ledger.details(id).first()!!
        val paid = original.shares.single { it.personId == a }
        for (amounts in listOf(mapOf(a to 30L, b to 70L), mapOf(a to 50L, -1L to 50L))) {
            val result = runCatching {
                ledger.saveExpense("Invalid", 100, INCOMING, Split.Custom(amounts), expenseId = id)
            }
            assertTrue(result.exceptionOrNull() is IllegalArgumentException)
            assertEquals(original, ledger.details(id).first())
        }
        val split = Split.Custom(mapOf(a to 50L, b to 75L))
        ledger.saveExpense("Lunch", 125, INCOMING, split, expenseId = id)
        val edited = ledger.details(id).first()!!
        assertTrue(paid in edited.shares)
        assertEquals(75L, edited.outstandingCents)
        ledger.deleteExpense(id)
        assertEquals(1, ledger.archivePerson(b))
        assertTrue(ledger.history().first().isEmpty())
    }
}
