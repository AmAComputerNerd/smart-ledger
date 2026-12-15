package dev.amacomputernerd.smartledger

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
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
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class LedgerDatabaseTest {
    @get:Rule val migrations = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(), LedgerDatabase::class.java
    )

    private val db = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, LedgerDatabase::class.java
    ).build()
    private val ledger = db.ledger()

    @After
    fun close() = db.close()

    @Test
    fun migrationKeepsLocalDayAndPaidShare() {
        val day = LocalDate.of(2024, 2, 29)
        val created = day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        migrations.createDatabase("dates-test", 1).use {
            it.execSQL("INSERT INTO people VALUES (1, 'Alex', 0, $created)")
            it.execSQL("INSERT INTO expenses VALUES (1, 'Lunch', 500, 'INCOMING', 'EQUAL', NULL, $created, $created)")
            it.execSQL("INSERT INTO shares VALUES (1, 1, 500, ${created + 1000})")
        }
        migrations.runMigrationsAndValidate("dates-test", 4, true, LedgerDatabase.MIGRATION_1_2).use {
            it.query("SELECT transactionDate, createdAt, updatedAt, paidAt, myShareCents FROM expenses JOIN shares ON id = expenseId").use { row ->
                assertTrue(row.moveToFirst())
                assertEquals(day.toEpochDay(), row.getLong(0))
                assertEquals(created, row.getLong(1))
                assertEquals(created, row.getLong(2))
                assertEquals(created + 1000, row.getLong(3))
                assertEquals(0L, row.getLong(4))
            }
        }
    }

    @Test
    fun personalPortionNeverCreatesDebtOrCountsAsRepayment() = runBlocking {
        val alex = ledger.addPerson("Alex")
        val sam = ledger.addPerson("Sam")
        val split = Split.Equal(listOf(alex, sam), includeMe = true)
        assertTrue(runCatching { ledger.saveExpense("Invalid", 12000, OUTGOING, split) }
            .exceptionOrNull() is IllegalArgumentException)
        ledger.saveExpense("Drink", 1200, INCOMING, Split.Equal(listOf(alex)))
        val id = ledger.saveExpense("Dinner", 12000, INCOMING, split)
        val dinner = ledger.details(id).first()!!
        assertEquals(4000L, dinner.expense.myShareCents)
        assertEquals(8000L, dinner.outstandingCents)
        assertEquals(0f, dinner.repaymentProgress, 0f)
        assertEquals(listOf(5200L, 4000L), ledger.balances().first().map { it.netCents })
        ledger.setPaid(id, alex, true)
        val partial = ledger.details(id).first()!!
        assertEquals(0.5f, partial.repaymentProgress, 0f)
        val custom = Split.Custom(mapOf(alex to 4000L, sam to 5000L), myShareCents = 3000)
        ledger.saveExpense("Dinner", 12000, INCOMING, custom, expenseId = id)
        val edited = ledger.details(id).first()!!
        assertEquals(3000L, edited.expense.myShareCents)
        assertEquals(partial.shares.single { it.personId == alex }, edited.shares.single { it.personId == alex })
        assertEquals(1, ledger.settleExpense(id))
        assertEquals(1f, ledger.details(id).first()!!.repaymentProgress, 0f)
        assertEquals(Overview(1200, 0), ledger.overview().first())
    }

    @Test
    fun savedGroupsPreserveSplitOrderAndNeverRewriteExpenses() = runBlocking {
        val alex = ledger.addPerson("Alex")
        val sam = ledger.addPerson("Sam")
        val ben = ledger.addPerson("Ben")
        val id = ledger.saveGroup(" Flatmates ", listOf(sam, alex))
        val group = ledger.groups().first().single()
        assertEquals("Flatmates", group.group.name)
        assertEquals(listOf(sam, alex), group.personIds)
        val expense = ledger.saveExpense("Dinner", 101, INCOMING, Split.Equal(group.personIds))
        ledger.setPaid(expense, sam, true)
        val original = ledger.details(expense).first()!!
        assertEquals(51L, original.shares.single { it.personId == sam }.amountCents)
        ledger.archivePerson(sam)
        for (ids in listOf(listOf(alex), listOf(ben, ben), listOf(alex, sam), listOf(ben, -1L))) {
            assertTrue(runCatching { ledger.saveGroup("Invalid", ids) }.exceptionOrNull() is IllegalArgumentException)
        }
        assertTrue(runCatching { ledger.saveGroup("flatmates", listOf(alex, ben)) }.isFailure)
        assertEquals(group, ledger.groups().first().single())
        ledger.saveGroup("Friends", listOf(alex, ben), id)
        assertEquals(listOf(alex, ben), ledger.groups().first().single().personIds)
        assertEquals(1, ledger.deleteGroup(id))
        assertTrue(ledger.groups().first().isEmpty())
        assertEquals(original, ledger.details(expense).first())
    }

    @Test
    fun backdatingReordersHistoryWithoutChangingCreationOrPayment() = runBlocking {
        val person = ledger.addPerson("Alex")
        val split = Split.Equal(listOf(person))
        val yesterday = LocalDate.now().minusDays(1)
        val first = ledger.saveExpense("Lunch", 500, INCOMING, split, transactionDate = yesterday)
        val second = ledger.saveExpense("Coffee", 200, INCOMING, split)
        ledger.setPaid(second, person, true)
        val before = ledger.history().first().first()
        assertEquals(second, before.expense.id)
        ledger.saveExpense("Coffee", 200, INCOMING, split, expenseId = second, transactionDate = yesterday.minusDays(1))
        val history = ledger.history().first()
        assertEquals(listOf(first, second), history.map { it.expense.id })
        assertEquals(yesterday.minusDays(1), history.last().expense.transactionDate)
        assertEquals(before.expense.createdAt, history.last().expense.createdAt)
        assertEquals(before.shares, history.last().shares)
    }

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
