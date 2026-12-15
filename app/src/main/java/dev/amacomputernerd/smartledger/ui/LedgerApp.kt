package dev.amacomputernerd.smartledger.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.amacomputernerd.smartledger.data.ExpenseDetails
import dev.amacomputernerd.smartledger.data.Overview
import dev.amacomputernerd.smartledger.data.PersonBalance
import dev.amacomputernerd.smartledger.data.Share
import dev.amacomputernerd.smartledger.domain.Direction
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Default.Home),
    TRANSACTIONS("Transactions", Icons.AutoMirrored.Filled.List),
    PEOPLE("People", Icons.Default.Person),
    SETTINGS("Settings", Icons.Default.Settings)
}

private val light = lightColorScheme(
    primary = Color(0xFF4F46E5), background = Color(0xFFF7F8FA),
    surface = Color.White, secondary = Color(0xFF047857), error = Color(0xFFB91C1C)
)
private val dark = darkColorScheme(
    primary = Color(0xFFA5B4FC), background = Color(0xFF101216),
    surface = Color(0xFF1B1E24), secondary = Color(0xFF6EE7B7), error = Color(0xFFFCA5A5)
)

@Composable
fun LedgerApp(model: LedgerViewModel) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light) {
        val balances by model.balances.collectAsStateWithLifecycle(emptyList())
        val active = balances.filterNot { it.person.isArchived }
        val screens = rememberSaveableStateHolder()
        if (model.editing) {
            val participants = model.original?.shares.orEmpty().map { it.personId }.toSet()
            ExpenseEditor(model, balances.filter { !it.person.isArchived || it.person.id in participants })
        } else {
            screens.SaveableStateProvider("dashboard") { Dashboard(model, balances, active) }
        }
        val person = model.renaming
        if (model.addingPerson || person != null) {
            var name by rememberSaveable(person?.id) { mutableStateOf(person?.name.orEmpty()) }
            val dismiss = { if (!model.saving) model.dismissPersonDialog() }
            AlertDialog(
                onDismissRequest = dismiss,
                title = { Text(if (person == null) "Add person" else "Rename person") },
                text = {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                },
                confirmButton = {
                    TextButton({ model.savePerson(name) }, enabled = name.isNotBlank() && !model.saving) {
                        Text(if (person == null) "Add" else "Save")
                    }
                },
                dismissButton = { TextButton(dismiss) { Text("Cancel") } }
            )
        }
        model.error?.let { message ->
            AlertDialog(
                onDismissRequest = model::dismissError,
                text = { Text(message) },
                confirmButton = { TextButton(model::dismissError) { Text("OK") } }
            )
        }
    }
}

@Composable
private fun Dashboard(model: LedgerViewModel, balances: List<PersonBalance>, active: List<PersonBalance>) {
    val history by model.history.collectAsStateWithLifecycle(emptyList())
    val overview by model.overview.collectAsStateWithLifecycle(Overview(0, 0))
    val names = balances.associate { it.person.id to it.person.name }
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    var personId by rememberSaveable { mutableStateOf<Long?>(null) }
    val personList = key(personId) { rememberLazyListState() }
    val lists = Tab.entries.map { rememberLazyListState() }
    val entry = history.find { it.expense.id == selected }
    if (entry != null) {
        TransactionDetails(entry, names, model) { selected = null }
        return
    }
    val person = balances.find { it.person.id == personId }
    if (person != null) {
        PersonDetails(person, history, model, personList, onTransaction = { selected = it }) {
            personId = null
        }
        return
    }
    BackHandler(tab != Tab.HOME) { tab = Tab.HOME }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { page ->
                    if (page == Tab.PEOPLE) {
                        FloatingActionButton(
                            onClick = { model.openEditor() },
                            containerColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) { Icon(Icons.Default.Add, "New transaction") }
                    }
                    NavigationBarItem(
                        selected = tab == page, onClick = { tab = page },
                        icon = { Icon(page.icon, null) }, label = { Text(page.label) }
                    )
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            state = lists[tab.ordinal],
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (tab == Tab.HOME) "Overview" else tab.label,
                        Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (tab == Tab.PEOPLE) {
                        TextButton({ model.addingPerson = true }) { Text("Add person") }
                    }
                }
            }
            if (tab == Tab.HOME) {
                item { Summary(overview) }
                val outstanding = active.filter { it.outstandingCount > 0 }
                    .sortedByDescending { kotlin.math.abs(it.netCents) }
                if (outstanding.isNotEmpty()) {
                    item { Heading("Outstanding balances") }
                    items(outstanding.take(5)) { row ->
                        PersonRow(row, onClick = { personId = row.person.id })
                    }
                }
                item { Heading("Recent transactions") }
            }
            if (tab == Tab.SETTINGS) {
                item {
                    ListItem(
                        headlineContent = { Text("Appearance") },
                        supportingContent = { Text("Follows system theme") }
                    )
                }
                item {
                    ListItem(
                        headlineContent = { Text("Currency") },
                        supportingContent = { Text("Australian dollar (AUD)") }
                    )
                }
            } else if (tab == Tab.PEOPLE) {
                if (active.isEmpty()) item { Text("Add someone to start tracking expenses.") }
                items(active) { row ->
                    PersonRow(row, onClick = { personId = row.person.id }) {
                        if (row.outstandingCount == 0) {
                            TextButton({ model.archive(row.person.id) }, enabled = !model.saving) {
                                Text("Archive")
                            }
                        }
                    }
                }
                val archived = balances.filter { it.person.isArchived }
                if (archived.isNotEmpty()) item { Heading("Archived") }
                items(archived) { row ->
                    PersonRow(row, onClick = { personId = row.person.id }) {
                        TextButton({ model.restore(row.person.id) }, enabled = !model.saving) {
                            Text("Restore")
                        }
                    }
                }
            } else {
                if (history.isEmpty()) item { Text("Tap + to record your first transaction.") }
                val entries = if (tab == Tab.HOME) history.take(5) else history
                entries.groupBy {
                    Instant.ofEpochMilli(it.expense.createdAt).atZone(ZoneId.systemDefault()).toLocalDate()
                }.forEach { (date, expenses) ->
                    item { Text(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))) }
                    items(expenses, key = { it.expense.id }) { entry ->
                        TransactionRow(entry, entry.shares.joinToString { names[it.personId] ?: "..." }) {
                            selected = entry.expense.id
                        }
                    }
                }
            }
        }
    }
}

private val ExpenseDetails.signedAmount: Long
    get() = if (expense.direction == Direction.INCOMING) expense.amountCents else -expense.amountCents

@Composable
internal fun TransactionRow(
    entry: ExpenseDetails,
    subtitle: String,
    share: Share? = null,
    onClick: () -> Unit
) {
    val amount = share?.amountCents ?: entry.expense.amountCents
    val shares = if (share == null) entry.shares else listOf(share)
    Surface(onClick = onClick, shape = MaterialTheme.shapes.large) {
        ListItem(
            headlineContent = { Text(entry.expense.description) },
            supportingContent = { Text(subtitle) },
            trailingContent = {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Balance(if (entry.expense.direction == Direction.INCOMING) amount else -amount)
                    PaymentBadge(shares.count { it.paidAt != null }, shares.size)
                }
            }
        )
    }
}

@Composable
private fun PaymentBadge(paid: Int, total: Int) {
    val colors = MaterialTheme.colorScheme
    val (label, tint) = when (paid) {
        0 -> "Unpaid" to colors.onSurfaceVariant
        total -> "Paid" to colors.secondary
        else -> "$paid of $total paid" to colors.primary
    }
    Surface(shape = CircleShape, color = tint.copy(alpha = 0.1f), contentColor = tint) {
        Text(label, Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
internal fun Heading(title: String) {
    Text(title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun Balance(cents: Long, large: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Text(
        (if (cents > 0) "+" else "") + money(cents),
        color = when {
            cents > 0 -> colors.secondary
            cents < 0 -> colors.error
            else -> colors.onSurface
        },
        style = if (large) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold
    )
}

@Composable
internal fun Summary(totals: Overview) {
    Surface(shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text("Net balance")
            Balance(totals.netCents, large = true)
            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            Row {
                Column(Modifier.weight(1f)) {
                    Text("Owed to you")
                    Balance(totals.owedToMeCents)
                }
                Column(Modifier.weight(1f)) {
                    Text("You owe")
                    Balance(-totals.iOweCents)
                }
            }
        }
    }
}

@Composable
private fun PersonRow(row: PersonBalance, onClick: () -> Unit, action: @Composable () -> Unit = {}) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Text(row.person.name.take(1).uppercase())
                }
            }
        },
        headlineContent = { Text(row.person.name) },
        supportingContent = { Text("${row.outstandingCount} outstanding") },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Balance(row.netCents)
                action()
            }
        }
    )
}

@Composable
private fun TransactionDetails(
    entry: ExpenseDetails, names: Map<Long, String>, model: LedgerViewModel, dismiss: () -> Unit
) {
    var confirmingDelete by rememberSaveable(entry.expense.id) { mutableStateOf(false) }
    BackHandler(onBack = dismiss)
    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text("Delete transaction?") },
            text = {
                Text("Permanently delete \"${entry.expense.description}\" (${money(entry.expense.amountCents)}) " +
                    "and all its shares, including payment history? This cannot be undone.")
            },
            dismissButton = { TextButton({ confirmingDelete = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingDelete = false
                        model.delete(entry.expense.id)
                    },
                    enabled = !model.saving
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            }
        )
    }
    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(dismiss) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Text("Transaction details", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton({ model.openEditor(entry) }, enabled = !model.saving) { Text("Edit") }
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                Text(entry.expense.description, style = MaterialTheme.typography.headlineSmall)
                Balance(entry.signedAmount, large = true)
                Text(if (entry.expense.direction == Direction.INCOMING) "They owe me" else "I owe them")
                Text("Outstanding: ${money(entry.outstandingCents)}")
                Heading("Participants")
                entry.shares.forEach { share ->
                    HorizontalDivider(Modifier.padding(vertical = 12.dp))
                    Text("${names[share.personId]} · ${money(share.amountCents)}")
                    TextButton(
                        onClick = { model.setPaid(share.expenseId, share.personId, share.paidAt == null) },
                        enabled = !model.saving
                    ) { Text(if (share.paidAt == null) "Mark as paid" else "Paid · Undo") }
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                TextButton({ confirmingDelete = true }, enabled = !model.saving) {
                    Text("Delete transaction", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
