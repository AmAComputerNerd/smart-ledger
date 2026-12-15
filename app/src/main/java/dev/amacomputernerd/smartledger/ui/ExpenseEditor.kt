package dev.amacomputernerd.smartledger.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.amacomputernerd.smartledger.data.PersonBalance
import dev.amacomputernerd.smartledger.domain.Direction
import dev.amacomputernerd.smartledger.domain.Split
import dev.amacomputernerd.smartledger.domain.SplitType
import java.time.LocalDate

@Composable
fun ExpenseEditor(model: LedgerViewModel, people: List<PersonBalance>) {
    val expense = model.original?.expense
    val shares = model.original?.shares.orEmpty()
    val paid = shares.filter { it.paidAt != null }.associate { it.personId to it.amountCents }
    var direction by rememberSaveable { mutableStateOf(expense?.direction ?: Direction.INCOMING) }
    var amount by rememberSaveable { mutableStateOf(expense?.amountCents?.let(::editableAmount).orEmpty()) }
    var description by rememberSaveable { mutableStateOf(expense?.description.orEmpty()) }
    var date by rememberSaveable { mutableStateOf(expense?.transactionDate ?: LocalDate.now()) }
    val groups by model.groups.collectAsStateWithLifecycle(emptyList())
    var pickingGroup by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable {
        // Room does not store selection order. Give remainder cents to their original recipients.
        mutableStateOf(if (expense == null) listOfNotNull(model.preselectedPersonId)
            else shares.sortedByDescending { it.amountCents }.map { it.personId })
    }
    var custom by rememberSaveable { mutableStateOf(expense?.splitType == SplitType.CUSTOM) }
    var overrides by rememberSaveable {
        val initial = if (expense?.splitType == SplitType.CUSTOM) {
            shares.associate { it.personId to editableAmount(it.amountCents) }
        } else emptyMap()
        mutableStateOf<Map<Long, String>>(initial)
    }
    val total = amount.toCents()
    val useCustom = custom && selected.size > 1
    val defaults = remember(useCustom, total, selected, paid) {
        val unpaid = selected.filterNot { it in paid }
        val remaining = (total ?: 0L) - paid.values.sum()
        if (useCustom && unpaid.isNotEmpty() && remaining >= unpaid.size) {
            Split.Equal(unpaid).allocate(remaining).mapValues { editableAmount(it.value) }
        } else emptyMap()
    }
    val amounts = defaults + overrides
    val split = if (useCustom) {
        Split.Custom(selected.associateWith { paid[it] ?: amounts[it]?.toCents() ?: 0L })
    } else {
        Split.Equal(selected)
    }
    val allocation = total?.let {
        try {
            split.allocate(it)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
    val changesPaidShare = allocation != null && paid.any { (id, cents) -> allocation[id] != cents }
    if (pickingGroup) {
        GroupList(model, people, groups, dismiss = { pickingGroup = false }) { ids ->
            selected = (selected + ids).distinct()
            pickingGroup = false
        }
    }
    val back = { if (!model.saving) model.closeEditor() }
    BackHandler(onBack = back)
    val save: @Composable () -> Unit = {
        Button(
            onClick = { model.save(description, requireNotNull(total), direction, split, date) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            enabled = !model.saving && description.isNotBlank() && allocation != null && !changesPaidShare
        ) { Text(if (expense == null) "Save transaction" else "Save changes") }
    }
    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Text(if (expense == null) "New transaction" else "Edit transaction",
                    style = MaterialTheme.typography.titleLarge)
            }
        },
        bottomBar = {
            if (expense != null) {
                Box(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    save()
                }
            }
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).screenEntrance()
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Direction.entries.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = direction == option, onClick = { direction = option },
                        shape = SegmentedButtonDefaults.itemShape(index, Direction.entries.size),
                        enabled = paid.isEmpty()
                    ) { Text(if (option == Direction.INCOMING) "They owe me" else "I owe them") }
                }
            }
            if (paid.isNotEmpty()) Text("Undo payments in transaction details to change direction or paid shares.")
            AmountField("Amount", amount, prominent = true) { amount = it }
            OutlinedTextField(
                description, { description = it }, Modifier.fillMaxWidth(),
                label = { Text("Description") }, singleLine = true
            )
            DateButton("Transaction date", date, limitToToday = true) { date = it }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("People", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton({ model.addingPerson = true }) { Text("Add person") }
            }
            if (people.isEmpty()) Text("Add a person, then select them to assign a share.")
            if (groups.isNotEmpty()) {
                val focus = LocalFocusManager.current
                OutlinedButton({ focus.clearFocus(); pickingGroup = true }, Modifier.fillMaxWidth()) {
                    Text("Add from group")
                }
            }
            if (selected.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilterChip(!custom, { custom = false }, label = { Text("Equal") })
                    FilterChip(custom, { custom = true }, label = { Text("Custom") })
                }
            }
            people.forEach { row ->
                val person = row.person
                val id = person.id
                val checked = id in selected
                val background by animateColorAsState(
                    if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    label = "Participant selection"
                )
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(background)
                        .toggleable(checked, enabled = id !in paid, role = Role.Checkbox) {
                        selected = if (it) selected + id else selected - id
                    }.heightIn(min = 56.dp).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked, onCheckedChange = null, enabled = id !in paid)
                    Text(person.name, Modifier.weight(1f).padding(start = 12.dp))
                    if (id in paid) Text("Paid · ${money(paid.getValue(id))}")
                    else if (!useCustom) allocation?.get(id)?.let { Text(money(it)) }
                }
                if (checked && useCustom && id !in paid) {
                    AmountField("Share for ${person.name}", amounts[id].orEmpty()) {
                        overrides = overrides + (id to it)
                    }
                }
            }
            if (total != null && selected.isNotEmpty() && allocation == null) {
                Text(
                    if (useCustom) "Enter positive shares adding up to ${money(total)}."
                    else "Allow at least one cent per person.",
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (changesPaidShare) {
                Text("This split changes a paid share. Keep paid amounts unchanged or undo payment first.",
                    color = MaterialTheme.colorScheme.error)
            }
            if (expense == null) save()
        }
    }
}

@Composable
private fun AmountField(label: String, value: String, prominent: Boolean = false, change: (String) -> Unit) {
    val invalid = value.isNotEmpty() && value.toCents() == null
    OutlinedTextField(
        value, change, Modifier.fillMaxWidth(),
        label = { Text(label) }, prefix = { Text("AUD $") },
        textStyle = if (prominent) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.bodyLarge,
        shape = MaterialTheme.shapes.medium,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true, isError = invalid,
        supportingText = if (invalid) {
            { Text("Enter a positive amount up to $9,999,999,999.99 with at most two decimals.") }
        } else null
    )
}
