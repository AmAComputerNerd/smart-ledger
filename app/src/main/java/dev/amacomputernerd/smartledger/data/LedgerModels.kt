package dev.amacomputernerd.smartledger.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import dev.amacomputernerd.smartledger.domain.Direction
import dev.amacomputernerd.smartledger.domain.SplitType
import java.time.LocalDate

@Entity(tableName = "people")
data class Person(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "expenses")
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val description: String,
    val amountCents: Long,
    val direction: Direction,
    val splitType: SplitType,
    val notes: String?,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
    @ColumnInfo(defaultValue = "0") val transactionDate: LocalDate = LocalDate.now()
)

@Entity(
    tableName = "shares",
    primaryKeys = ["expenseId", "personId"],
    indices = [Index("personId")],
    foreignKeys = [
        ForeignKey(Expense::class, ["id"], ["expenseId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Person::class, ["id"], ["personId"])
    ]
)
data class Share(
    val expenseId: Long,
    val personId: Long,
    val amountCents: Long,
    val paidAt: Long? = null
)

data class ExpenseDetails(
    @Embedded val expense: Expense,
    @Relation(parentColumn = "id", entityColumn = "expenseId")
    val shares: List<Share>
) {
    val outstandingCents: Long get() = shares.sumOf { if (it.paidAt == null) it.amountCents else 0L }
}

data class PersonBalance(
    @Embedded val person: Person,
    val owedToMeCents: Long,
    val iOweCents: Long,
    val outstandingCount: Int
) {
    val netCents: Long get() = owedToMeCents - iOweCents
}

data class Overview(val owedToMeCents: Long, val iOweCents: Long) {
    val netCents: Long get() = owedToMeCents - iOweCents
}
