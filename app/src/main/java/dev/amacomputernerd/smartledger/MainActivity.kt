package dev.amacomputernerd.smartledger

import android.app.ActivityManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.amacomputernerd.smartledger.data.LedgerDatabase
import dev.amacomputernerd.smartledger.ui.LedgerApp
import dev.amacomputernerd.smartledger.ui.LedgerViewModel

private val Context.settingsStore by preferencesDataStore("settings")

class MainActivity : ComponentActivity() {
    private val ledger by viewModels<LedgerViewModel> {
        viewModelFactory {
            initializer {
                val context = applicationContext
                LedgerViewModel(LedgerDatabase.open(context), context.settingsStore) {
                    context.getSystemService(ActivityManager::class.java)?.clearApplicationUserData() == true
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { LedgerApp(ledger) }
    }
}
