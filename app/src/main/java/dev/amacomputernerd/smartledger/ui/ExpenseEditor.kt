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
    var includeMe by rememberSaveable { mutableStateOf((expense?.myShareCents ?: 0L) > 0L) }
    var removedMe by rememberSaveable { mutableStateOf(false) }
    var myOverride by rememberSaveable {
        mutableStateOf(expense?.myShareCents?.takeIf { custom && it > 0 }?.let(::editableAmount))
    }
    var overrides by rememberSaveable {
        val initial = if (expense?.splitType == SplitType.CUSTOM) {
            shares.associate { it.personId to editableAmount(it.amountCents) }
        } else emptyMap()
        mutableStateOf<Map<Long, String>>(initial)
    }
    val total = amount.toCents()
    val canSplit = selected.size + (if (includeMe) 1 else 0) > 1
    val useCustom = custom && canSplit
    val unpaid = selected.filterNot { it in paid }
    val remaining = (total ?: 0L) - paid.values.sum()
    val defaults = remember(useCustom, remaining, unpaid, includeMe) {
        val count = unpaid.size + (if (includeMe) 1 else 0)
        if (useCustom && unpaid.isNotEmpty() && remaining >= count) {
            Split.Equal(unpaid, includeMe).allocate(remaining)
        } else null
    }
    val amounts = defaults?.shares.orEmpty().mapValues { editableAmount(it.value) } + overrides
    val myAmount = myOverride ?: when {
        defaults != null -> editableAmount(defaults.myShareCents)
        unpaid.isEmpty() && remaining > 0 -> editableAmount(remaining)
        else -> ""
    }
    val split = if (useCustom) {
        Split.Custom(
            selected.associateWith { paid[it] ?: amounts[it]?.toCents() ?: 0L },
            myShareCents = if (includeMe) myAmount.toCents() ?: 0L else null
        )
    } else {
        Split.Equal(selected, includeMe)
    }
    val allocation = total?.let {
        try {
            split.allocate(it)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
    val changesPaidShare = allocation != null && paid.any { (id, cents) -> allocation.shares[id] != cents }
    fun removeMe() {
        includeMe = false
        myOverride = null
        overrides = emptyMap()
    }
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
                        selected = direction == option, onClick = {
                            if (direction != option) {
                                removedMe = includeMe
                                if (includeMe) removeMe()
                                direction = option
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index, Direction.entries.size),
                        enabled = paid.isEmpty()
                    ) { Text(if (option == Direction.INCOMING) "They owe me" else "I owe them") }
                }
            }
            if (paid.isNotEmpty()) Text("Undo payments in transaction details to change direction or paid shares.")
            if (removedMe) Text("Me was removed. The full amount is now split between the selected people.")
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
            if (direction == Direction.INCOMING) {
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                        .background(if (includeMe) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant)
                        .toggleable(includeMe, role = Role.Checkbox) {
                            if (it) includeMe = true else removeMe()
                        }.heightIn(min = 56.dp).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(includeMe, onCheckedChange = null)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Me", style = MaterialTheme.typography.titleMedium)
                        Text("Include my share in the total", style = MaterialTheme.typography.bodySmall)
                    }
                    if (includeMe && !useCustom && allocation != null) Text(money(allocation.myShareCents))
                }
                if (includeMe && useCustom) AmountField("My share", myAmount) { myOverride = it }
                if (includeMe && selected.isEmpty()) Text("Select at least one other person.")
            }
            if (groups.isNotEmpty()) {
                val focus = LocalFocusManager.current
                OutlinedButton({ focus.clearFocus(); pickingGroup = true }, Modifier.fillMaxWidth()) {
                    Text("Add from group")
                }
            }
            if (canSplit) {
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
                    else if (!useCustom) allocation?.shares?.get(id)?.let { Text(money(it)) }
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
            if (includeMe && allocation != null && !changesPaidShare) {
                HorizontalDivider()
                Text("Your share: ${money(allocation.myShareCents)}")
                Text("Owed to you: ${money(remaining - allocation.myShareCents)}",
                    style = MaterialTheme.typography.titleMedium)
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
