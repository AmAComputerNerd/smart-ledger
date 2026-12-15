package dev.amacomputernerd.smartledger.ui

import android.database.sqlite.SQLiteException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.amacomputernerd.smartledger.data.ExpenseDetails
import dev.amacomputernerd.smartledger.data.GroupDetails
import dev.amacomputernerd.smartledger.data.LedgerDatabase
import dev.amacomputernerd.smartledger.data.Person
import dev.amacomputernerd.smartledger.domain.Direction
import dev.amacomputernerd.smartledger.domain.Split
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.LocalDate

class LedgerViewModel(
    private val database: LedgerDatabase,
    private val store: DataStore<Preferences>,
    private val clearAppData: () -> Boolean
) : ViewModel() {
    private val dao = database.ledger()
    val balances = dao.balances()
    val overview = dao.overview()
    val history = dao.history()
    val groups = dao.groups()
    var editingGroup by mutableStateOf<GroupDetails?>(null)
    internal val settings = store.data.map { LedgerSettings.read(it) }.retryWhen { failure, attempt ->
        if (failure !is IOException) return@retryWhen false
        if (attempt == 0L) {
            error = "Could not load settings. Using defaults while retrying: ${failure.message}"
            emit(LedgerSettings())
        }
        delay(5000)
        true
    }

    internal fun updateSettings(change: LedgerSettings.() -> LedgerSettings) {
        viewModelScope.launch {
            try {
                store.edit { LedgerSettings.read(it).change().writeTo(it) }
            } catch (failure: IOException) {
                error = "Could not save settings: ${failure.message}"
            }
        }
    }

    var editing by mutableStateOf(false)
        private set
    var original by mutableStateOf<ExpenseDetails?>(null)
        private set
    var addingPerson by mutableStateOf(false)
    var renaming by mutableStateOf<Person?>(null)
    var preselectedPersonId by mutableStateOf<Long?>(null)
        private set
    var saving by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun dismissError() { error = null }

    fun resetAppData() {
        if (saving) return
        try {
            if (!clearAppData()) error = "Android could not reset SmartLedger. Try again from Android app settings."
        } catch (failure: SecurityException) {
            error = "Android blocked the reset: ${failure.message}"
        }
    }

    fun openEditor(entry: ExpenseDetails? = null, personId: Long? = null) {
        original = entry
        preselectedPersonId = personId
        editing = true
    }

    fun closeEditor() {
        editing = false
        original = null
        preselectedPersonId = null
    }

    fun dismissPersonDialog() {
        addingPerson = false
        renaming = null
    }

    fun savePerson(name: String) = write {
        val person = renaming
        if (person == null) dao.addPerson(name)
        else require(dao.renamePerson(person.id, name) == 1) { "Person not found." }
        dismissPersonDialog()
    }

    fun settlePerson(id: Long) = write {
        require(dao.settlePerson(id) > 0) { "No outstanding shares to settle." }
    }

    fun saveGroup(name: String, personIds: List<Long>) = write {
        val group = requireNotNull(editingGroup)
        dao.saveGroup(name, personIds, group.group.id.takeIf { it != 0L })
        editingGroup = null
    }

    fun deleteGroup(id: Long) = write {
        require(dao.deleteGroup(id) == 1) { "Group not found." }
        editingGroup = null
    }

    fun archive(id: Long) = write {
        require(dao.archivePerson(id) == 1) { "Settle all outstanding shares before archiving." }
    }

    fun restore(id: Long) = write {
        require(dao.restorePerson(id) == 1) { "Person not found." }
    }

    fun save(description: String, amount: Long, direction: Direction, split: Split, date: LocalDate) = write {
        val expense = original?.expense
        dao.saveExpense(description, amount, direction, split, notes = expense?.notes,
            expenseId = expense?.id, transactionDate = date)
        closeEditor()
    }

    fun delete(id: Long) = write {
        require(dao.deleteExpense(id) == 1) { "Transaction not found." }
    }

    fun setPaid(expenseId: Long, personId: Long, paid: Boolean) = write {
        require(dao.setPaid(expenseId, personId, paid) == 1) {
            "Could not update this share. Restore archived people before undoing payment."
        }
    }

    private fun write(action: suspend () -> Unit) {
        if (saving) return
        saving = true
        viewModelScope.launch {
            try {
                action()
            } catch (failure: IllegalArgumentException) {
                error = failure.message ?: "Invalid entry."
            } catch (failure: SQLiteException) {
                error = "Could not save changes: ${failure.message}"
            } finally {
                saving = false
            }
        }
    }

    override fun onCleared() = database.close()
}
