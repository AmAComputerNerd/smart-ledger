package dev.amacomputernerd.smartledger.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.LocalDate

class LedgerDateConverters {
    @TypeConverter fun toEpochDay(date: LocalDate): Long = date.toEpochDay()
    @TypeConverter fun fromEpochDay(day: Long): LocalDate = LocalDate.ofEpochDay(day)
}

@Database(
    entities = [Person::class, Expense::class, Share::class, SavedGroup::class, GroupMember::class],
    version = 4,
    autoMigrations = [AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)]
)
@TypeConverters(LedgerDateConverters::class)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun ledger(): LedgerDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expenses ADD COLUMN transactionDate INTEGER NOT NULL DEFAULT 0")
                // Freeze the local calendar date previously displayed for each creation timestamp.
                db.execSQL("""
                    UPDATE expenses SET transactionDate = CAST(
                        julianday(date(createdAt / 1000, 'unixepoch', 'localtime')) - julianday('1970-01-01')
                        AS INTEGER
                    )
                """)
            }
        }

        fun open(context: Context): LedgerDatabase =
            Room.databaseBuilder(context.applicationContext, LedgerDatabase::class.java, "ledger.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
