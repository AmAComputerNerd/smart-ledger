package dev.amacomputernerd.smartledger

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.amacomputernerd.smartledger.data.LedgerDatabase
import dev.amacomputernerd.smartledger.ui.LedgerApp
import dev.amacomputernerd.smartledger.ui.LedgerViewModel

class MainActivity : ComponentActivity() {
    private val ledger by viewModels<LedgerViewModel> {
        viewModelFactory {
            initializer { LedgerViewModel(LedgerDatabase.open(applicationContext)) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { LedgerApp(ledger) }
    }
}
