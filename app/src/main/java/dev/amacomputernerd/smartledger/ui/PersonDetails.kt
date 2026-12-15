package dev.amacomputernerd.smartledger.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.amacomputernerd.smartledger.data.ExpenseDetails
import dev.amacomputernerd.smartledger.data.Overview
import dev.amacomputernerd.smartledger.data.PersonBalance
import dev.amacomputernerd.smartledger.domain.Direction
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs

@Composable
internal fun PersonDetails(
    row: PersonBalance,
    history: List<ExpenseDetails>,
    model: LedgerViewModel,
    listState: LazyListState,
    onTransaction: (Long) -> Unit,
    onBack: () -> Unit
) {
    val person = row.person
    val (outstanding, settled) = remember(history, person.id) {
        history.mapNotNull { entry ->
            entry.shares.find { it.personId == person.id }?.let { entry to it }
        }.partition { (_, share) -> share.paidAt == null }
    }
    var menu by remember { mutableStateOf(false) }
    var confirming by rememberSaveable(person.id) { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding).screenEntrance()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Text("Person details", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Box {
                    IconButton({ menu = true }, enabled = !model.saving) {
                        Icon(Icons.Default.MoreVert, "Manage person")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Rename") }, onClick = {
                            menu = false
                            model.renaming = person
                        })
                        DropdownMenuItem(
                            text = { Text(if (person.isArchived) "Restore" else "Archive") },
                            enabled = row.outstandingCount == 0,
                            onClick = {
                                menu = false
                                if (person.isArchived) model.restore(person.id) else model.archive(person.id)
                            }
                        )
                    }
                }
            }
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Avatar(person.name)
                        Text(person.name, style = MaterialTheme.typography.headlineMedium)
                    }
                    if (person.isArchived) Text("Archived")
                }
                item { Summary(Overview(row.owedToMeCents, row.iOweCents)) }
                if (!person.isArchived) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                { model.openEditor(personId = person.id) },
                                Modifier.weight(1f), enabled = !model.saving
                            ) { Text("Add transaction") }
                            OutlinedButton(
                                { confirming = true }, Modifier.weight(1f),
                                enabled = !model.saving && outstanding.isNotEmpty() &&
                                    outstanding.size == row.outstandingCount
                            ) { Text("Settle up") }
                        }
                    }
                }
                if (outstanding.isEmpty() && settled.isEmpty()) item { Text("No transactions yet.") }
                for ((title, entries) in listOf("Outstanding" to outstanding, "Settled" to settled)) {
                    if (entries.isEmpty()) continue
                    item { Heading(title) }
                    items(entries, key = { it.first.expense.id }) { (entry, share) ->
                        val date = Instant.ofEpochMilli(entry.expense.createdAt).atZone(ZoneId.systemDefault())
                        TransactionRow(entry, date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)), share) {
                            onTransaction(entry.expense.id)
                        }
                    }
                }
            }
        }
    }
    if (confirming) {
        val net = when {
            row.netCents > 0 -> "${person.name} owes you ${money(row.netCents)}."
            row.netCents < 0 -> "You owe ${person.name} ${money(abs(row.netCents))}."
            else -> "The amounts cancel out."
        }
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Settle up with ${person.name}?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("$net Only this person's shares will be marked paid. No money will be transferred.")
                    outstanding.forEach { (entry, share) ->
                        val sign = if (entry.expense.direction == Direction.INCOMING) "+" else "-"
                        Text("${entry.expense.description} · $sign${money(share.amountCents)}")
                    }
                }
            },
            dismissButton = { TextButton({ confirming = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton({
                    confirming = false
                    model.settlePerson(person.id)
                }, enabled = !model.saving) { Text("Mark all as paid") }
            }
        )
    }
}
