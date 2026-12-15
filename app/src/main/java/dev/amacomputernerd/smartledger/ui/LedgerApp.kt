package dev.amacomputernerd.smartledger.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.amacomputernerd.smartledger.BuildConfig
import dev.amacomputernerd.smartledger.R
import dev.amacomputernerd.smartledger.data.ExpenseDetails
import dev.amacomputernerd.smartledger.data.Overview
import dev.amacomputernerd.smartledger.data.PersonBalance
import dev.amacomputernerd.smartledger.data.Share
import dev.amacomputernerd.smartledger.domain.Direction
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Default.Home),
    TRANSACTIONS("Transactions", Icons.AutoMirrored.Filled.List),
    PEOPLE("People", Icons.Default.Person),
    SETTINGS("Settings", Icons.Default.Settings)
}

@Composable
fun LedgerApp(model: LedgerViewModel) {
    val loadedSettings by model.settings.collectAsStateWithLifecycle(null)
    val settings = loadedSettings
    LedgerTheme(settings ?: LedgerSettings()) {
        val loadedBalances by model.balances.collectAsStateWithLifecycle(null)
        val loadedHistory by model.history.collectAsStateWithLifecycle(null)
        val loadedOverview by model.overview.collectAsStateWithLifecycle(null)
        val balances = loadedBalances
        val history = loadedHistory
        val overview = loadedOverview
        if (settings == null || balances == null || history == null || overview == null) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            return@LedgerTheme
        }
        val active = balances.filterNot { it.person.isArchived }
        val screens = rememberSaveableStateHolder()
        if (model.editing) {
            val participants = model.original?.shares.orEmpty().map { it.personId }.toSet()
            ExpenseEditor(model, balances.filter { !it.person.isArchived || it.person.id in participants })
        } else {
            screens.SaveableStateProvider("dashboard") { Dashboard(model, balances, active, history, overview, settings) }
        }
        val person = model.renaming
        model.editingGroup?.let { GroupEditor(model, it, balances) }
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
private fun Dashboard(
    model: LedgerViewModel,
    balances: List<PersonBalance>,
    active: List<PersonBalance>,
    history: List<ExpenseDetails>,
    overview: Overview,
    settings: LedgerSettings
) {
    val names = balances.associate { it.person.id to it.person.name }
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var filters by rememberSaveable { mutableStateOf(TransactionFilters(order = settings.transactions)) }
    var peopleFilters by rememberSaveable { mutableStateOf(PeopleFilters(order = settings.people)) }
    var transactionDefault by rememberSaveable { mutableStateOf(settings.transactions) }
    var peopleDefault by rememberSaveable { mutableStateOf(settings.people) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var showGroups by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    var personId by rememberSaveable { mutableStateOf<Long?>(null) }
    val personList = key(personId) { rememberLazyListState() }
    val lists = Tab.entries.map { rememberLazyListState() }
    LaunchedEffect(settings.transactions, settings.people) {
        if (transactionDefault != settings.transactions) {
            transactionDefault = settings.transactions
            filters = filters.copy(order = transactionDefault)
            lists[Tab.TRANSACTIONS.ordinal].requestScrollToItem(0)
        }
        if (peopleDefault != settings.people) {
            peopleDefault = settings.people
            peopleFilters = peopleFilters.copy(order = peopleDefault)
            lists[Tab.PEOPLE.ordinal].requestScrollToItem(0)
        }
    }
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
    if (showGroups) {
        val groups by model.groups.collectAsStateWithLifecycle(null)
        groups?.let {
            if (model.editingGroup == null) GroupList(model, balances, it, dismiss = { showGroups = false })
        }
    }
    val list = lists[tab.ordinal]
    val title = if (tab == Tab.HOME) "Overview" else tab.label
    val today = LocalDate.now()
    val transactions = if (tab == Tab.TRANSACTIONS) {
        remember(history, names, filters, today) { filters.results(history, names, today) }
    } else emptyList()
    val people = if (tab == Tab.PEOPLE) {
        remember(balances, peopleFilters) { peopleFilters.results(balances) }
    } else emptyList()
    val compactTitle by remember(list) {
        derivedStateOf { list.firstVisibleItemIndex > 0 && list.lastScrolledBackward }
    }

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.Start),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painterResource(R.drawable.author_profile), contentDescription = null,
                    modifier = Modifier.size(36.dp).clip(CircleShape)
                )
                Text(
                    stringResource(R.string.author_credit),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    stringResource(R.string.app_version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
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
                        icon = { Icon(page.icon, null) },
                        label = { Text(page.label, style = MaterialTheme.typography.labelSmall) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).screenEntrance(tab),
            state = list,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (tab == Tab.PEOPLE) {
                        FilledTonalButton({ model.addingPerson = true }) { Text("Add person") }
                    }
                }
            }
            if (tab == Tab.TRANSACTIONS) {
                item(key = "search") {
                    TransactionSearch(filters, names, settings.transactions) {
                        filters = it
                        list.requestScrollToItem(0)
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
                settingsItems(settings, model)
            } else if (tab == Tab.PEOPLE) {
                item(key = "saved-groups") {
                    OutlinedButton({ showGroups = true }, Modifier.fillMaxWidth()) { Text("Saved groups") }
                }
                item(key = "people-search") {
                    PeopleSearch(peopleFilters, settings.people) {
                        if (it.query != peopleFilters.query) showArchived = it.query.isNotBlank()
                        peopleFilters = it
                        list.requestScrollToItem(0)
                    }
                }
                val (archived, current) = people.partition { it.person.isArchived }
                if (people.isEmpty()) item {
                    EmptyLedger(Icons.Default.Person, if (balances.isEmpty()) "Add someone to start tracking expenses."
                        else "No matching people.")
                }
                items(current, key = { it.person.id }) { row ->
                    PersonRow(row, onClick = { personId = row.person.id }) {
                        if (row.outstandingCount == 0) {
                            TextButton({ model.archive(row.person.id) }, enabled = !model.saving) {
                                Text("Archive")
                            }
                        }
                    }
                }
                if (archived.isNotEmpty()) item {
                    TextButton({ showArchived = !showArchived }, Modifier.fillMaxWidth()) {
                        Text("Archived (${archived.size})", Modifier.weight(1f))
                        Icon(if (showArchived) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            if (showArchived) "Collapse archived people" else "Expand archived people")
                    }
                }
                if (showArchived) items(archived, key = { it.person.id }) { row ->
                    PersonRow(row, onClick = { personId = row.person.id }) {
                        TextButton({ model.restore(row.person.id) }, enabled = !model.saving) {
                            Text("Restore")
                        }
                    }
                }
            } else {
                if (history.isEmpty()) item {
                    EmptyLedger(Icons.AutoMirrored.Filled.List, "Tap + to record your first transaction.")
                }
                val entries = if (tab == Tab.HOME) history.take(5) else transactions
                if (history.isNotEmpty() && entries.isEmpty()) item {
                    EmptyLedger(Icons.AutoMirrored.Filled.List, "No matching transactions.")
                }
                val byAmount = tab == Tab.TRANSACTIONS && filters.byAmount
                val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                entries.groupBy { if (byAmount) null else it.expense.transactionDate }.forEach { (date, expenses) ->
                    if (date != null) item {
                        Text(date.format(formatter),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge)
                    }
                    items(expenses, key = { it.expense.id }) { entry ->
                        val participants = entry.shares.joinToString(
                            prefix = if (entry.expense.myShareCents > 0) "Me, " else ""
                        ) { names[it.personId] ?: "..." }
                        val subtitle = if (byAmount) "${entry.expense.transactionDate.format(formatter)} · $participants" else participants
                        TransactionRow(entry, subtitle) {
                            selected = entry.expense.id
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = compactTitle, modifier = Modifier.padding(padding),
            enter = fadeIn() + slideInVertically(), exit = fadeOut() + slideOutVertically()
        ) {
            Surface(Modifier.fillMaxWidth(), shadowElevation = 2.dp) {
                Text(title, Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun EmptyLedger(icon: ImageVector, message: String) {
    Surface(shape = MaterialTheme.shapes.large) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
            Text(message, style = MaterialTheme.typography.bodyMedium)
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
    val showBill = share == null && entry.expense.myShareCents > 0
    Surface(onClick = onClick, shape = MaterialTheme.shapes.large) {
        ListItem(
            headlineContent = { Text(entry.expense.description) },
            supportingContent = {
                Column {
                    Text(subtitle)
                    if (showBill && entry.outstandingCents > 0) {
                        Text("${money(entry.outstandingCents)} outstanding",
                            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                    }
                }
            },
            trailingContent = {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (showBill) Text(money(amount), style = MaterialTheme.typography.titleMedium)
                    else Balance(if (entry.expense.direction == Direction.INCOMING) amount else -amount)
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
private fun PersonRow(row: PersonBalance, onClick: () -> Unit, action: @Composable () -> Unit = {}) {
    ListItem(
        modifier = Modifier.clip(MaterialTheme.shapes.large).clickable(onClick = onClick),
        leadingContent = { Avatar(row.person.name) },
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
        Column(Modifier.fillMaxSize().padding(padding).screenEntrance()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(dismiss) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Text("Transaction details", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton({ model.openEditor(entry) }, enabled = !model.saving) { Text("Edit") }
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                BalancePanel {
                    Text(entry.expense.description, style = MaterialTheme.typography.headlineSmall)
                    Text(entry.expense.transactionDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                        style = MaterialTheme.typography.bodyMedium)
                    if (entry.expense.myShareCents > 0) {
                        Text(money(entry.expense.amountCents), style = MaterialTheme.typography.headlineLarge)
                        Text("Your share: ${money(entry.expense.myShareCents)}")
                    } else Balance(entry.signedAmount, large = true, inverted = true)
                    Text(if (entry.expense.direction == Direction.INCOMING) "They owe me" else "I owe them")
                    Text("Outstanding: ${money(entry.outstandingCents)}")
                    LinearProgressIndicator(
                        progress = { entry.repaymentProgress },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        color = LocalContentColor.current, trackColor = LocalContentColor.current.copy(alpha = 0.24f)
                    )
                }
                Heading("Participants")
                if (entry.expense.myShareCents > 0) {
                    HorizontalDivider(Modifier.padding(vertical = 12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Me · ${money(entry.expense.myShareCents)}", Modifier.weight(1f))
                        Checkbox(checked = true, onCheckedChange = null, enabled = false)
                        Text("Paid", Modifier.padding(horizontal = 8.dp))
                        Icon(Icons.Default.Lock, "Your share is always paid", Modifier.size(18.dp))
                    }
                }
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
