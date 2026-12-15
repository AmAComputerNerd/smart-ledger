package dev.amacomputernerd.smartledger.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import dev.amacomputernerd.smartledger.domain.Direction
import dev.amacomputernerd.smartledger.domain.Split
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

@Dao
abstract class LedgerDao {
    // Public functions (Direct DAO)
    @Query("""
        SELECT p.*,
            SUM(CASE WHEN e.direction = 'INCOMING' THEN s.amountCents ELSE 0 END) AS owedToMeCents,
            SUM(CASE WHEN e.direction = 'OUTGOING' THEN s.amountCents ELSE 0 END) AS iOweCents,
            COUNT(s.expenseId) AS outstandingCount
        FROM people p
        LEFT JOIN shares s ON s.personId = p.id AND s.paidAt IS NULL
        LEFT JOIN expenses e ON e.id = s.expenseId
        GROUP BY p.id ORDER BY p.name COLLATE NOCASE, p.id
    """)
    abstract fun balances(): Flow<List<PersonBalance>>

    @Transaction
    @Query("SELECT * FROM expenses ORDER BY transactionDate DESC, createdAt DESC, id DESC")
    abstract fun history(): Flow<List<ExpenseDetails>>

    @Transaction
    @Query("SELECT * FROM expenses WHERE id = :id")
    abstract fun details(id: Long): Flow<ExpenseDetails?>

    @Query("UPDATE people SET isArchived = 0 WHERE id = :id")
    abstract suspend fun restorePerson(id: Long): Int

    @Query("""
        UPDATE people SET isArchived = 1 WHERE id = :id AND NOT EXISTS
        (SELECT 1 FROM shares WHERE personId = :id AND paidAt IS NULL)
    """)
    abstract suspend fun archivePerson(id: Long): Int

    // Public functions (DAO-built models)
    fun overview(): Flow<Overview> = balances().map { people ->
        Overview(
            people.fold(0L) { sum, row -> Math.addExact(sum, row.owedToMeCents) },
            people.fold(0L) { sum, row -> Math.addExact(sum, row.iOweCents) }
        )
    }

    // Public functions (Guarded operations with validation)
    suspend fun addPerson(name: String): Long {
        require(name.isNotBlank()) { "Name is required" }
        return insertPerson(Person(name = name.trim()))
    }

    suspend fun renamePerson(id: Long, name: String): Int {
        require(name.isNotBlank()) { "Name is required" }
        return updateName(id, name.trim())
    }

    suspend fun setPaid(expenseId: Long, personId: Long, paid: Boolean): Int =
        updatePayment(expenseId, personId, if (paid) System.currentTimeMillis() else null)

    suspend fun settleExpense(expenseId: Long): Int =
        updatePayment(expenseId, null, System.currentTimeMillis())

    suspend fun settlePerson(personId: Long): Int =
        updatePayment(null, personId, System.currentTimeMillis())

    @Query("DELETE FROM expenses WHERE id = :id")
    abstract suspend fun deleteExpense(id: Long): Int

    @Transaction
    open suspend fun saveExpense(
        description: String,
        amountCents: Long,
        direction: Direction,
        split: Split,
        notes: String? = null,
        expenseId: Long? = null,
        transactionDate: LocalDate? = null
    ): Long {
        require(description.isNotBlank()) { "Description is required" }
        val amounts = split.allocate(amountCents).toMutableMap()
        val previous = expenseId?.let { requireNotNull(findExpense(it)) { "Expense not found" } }
        val date = transactionDate ?: previous?.transactionDate ?: LocalDate.now()
        require(date == previous?.transactionDate || date <= LocalDate.now()) {
            "Transaction date cannot be in the future"
        }
        val expense = Expense(
            description = description.trim(),
            amountCents = amountCents,
            direction = direction,
            splitType = split.type,
            notes = notes,
            transactionDate = date
        )
        val id = if (previous == null) {
            insertExpense(expense)
        } else {
            for (share in paidShares(previous.id)) {
                require(previous.direction == direction && amounts.remove(share.personId) == share.amountCents) {
                    "Undo payment before changing a settled share"
                }
            }
            updateExpense(expense.copy(id = previous.id, createdAt = previous.createdAt))
            removeUnpaidShares(previous.id)
            previous.id
        }
        require(activeCount(amounts.keys.toList()) == amounts.size) { "Select active people only" }
        insertShares(amounts.map { (personId, cents) -> Share(id, personId, cents) })
        return id
    }

    // Protected (SQL op) functions
    @Query("SELECT * FROM expenses WHERE id = :id")
    protected abstract suspend fun findExpense(id: Long): Expense?

    @Query("SELECT * FROM shares WHERE expenseId = :id AND paidAt IS NOT NULL")
    protected abstract suspend fun paidShares(id: Long): List<Share>

    @Query("SELECT COUNT(*) FROM people WHERE id IN (:ids) AND isArchived = 0")
    protected abstract suspend fun activeCount(ids: List<Long>): Int

    @Insert
    protected abstract suspend fun insertPerson(person: Person): Long

    @Insert
    protected abstract suspend fun insertExpense(expense: Expense): Long

    @Insert
    protected abstract suspend fun insertShares(shares: List<Share>)

    @Query("UPDATE people SET name = :name WHERE id = :id")
    protected abstract suspend fun updateName(id: Long, name: String): Int

    @Update
    protected abstract suspend fun updateExpense(expense: Expense)

    @Query("""
        UPDATE shares SET paidAt = :paidAt
        WHERE (:expenseId IS NULL OR expenseId = :expenseId)
          AND (:personId IS NULL OR personId = :personId)
          AND ((paidAt IS NULL AND :paidAt IS NOT NULL) OR
               (paidAt IS NOT NULL AND :paidAt IS NULL AND
                personId IN (SELECT id FROM people WHERE isArchived = 0)))
    """)
    protected abstract suspend fun updatePayment(expenseId: Long?, personId: Long?, paidAt: Long?): Int

    @Query("DELETE FROM shares WHERE expenseId = :id AND paidAt IS NULL")
    protected abstract suspend fun removeUnpaidShares(id: Long)
}
