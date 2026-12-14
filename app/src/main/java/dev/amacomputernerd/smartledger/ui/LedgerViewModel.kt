package dev.amacomputernerd.smartledger.ui

import android.database.sqlite.SQLiteException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.amacomputernerd.smartledger.data.LedgerDatabase
import dev.amacomputernerd.smartledger.domain.Direction
import dev.amacomputernerd.smartledger.domain.Split
import kotlinx.coroutines.launch

class LedgerViewModel(private val database: LedgerDatabase) : ViewModel() {
    private val dao = database.ledger()
    val balances = dao.balances()
    val overview = dao.overview()
    val history = dao.history()

    var editing by mutableStateOf(false)
    var addingPerson by mutableStateOf(false)
    var saving by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun dismissError() { error = null }

    fun addPerson(name: String) = write {
        dao.addPerson(name)
        addingPerson = false
    }

    fun archive(id: Long) = write {
        require(dao.archivePerson(id) == 1) { "Settle all outstanding shares before archiving." }
    }

    fun restore(id: Long) = write {
        require(dao.restorePerson(id) == 1) { "Person not found." }
    }

    fun save(description: String, amount: Long, direction: Direction, split: Split) = write {
        dao.saveExpense(description, amount, direction, split)
        editing = false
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
