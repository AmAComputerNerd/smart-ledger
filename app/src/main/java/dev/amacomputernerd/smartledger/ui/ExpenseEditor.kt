package dev.amacomputernerd.smartledger.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.amacomputernerd.smartledger.data.PersonBalance
import dev.amacomputernerd.smartledger.domain.Direction
import dev.amacomputernerd.smartledger.domain.Split

@Composable
fun ExpenseEditor(model: LedgerViewModel, people: List<PersonBalance>) {
    var direction by rememberSaveable { mutableStateOf(Direction.INCOMING) }
    var amount by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(listOf<Long>()) }
    var custom by rememberSaveable { mutableStateOf(false) }
    var amounts by rememberSaveable { mutableStateOf(mapOf<Long, String>()) }
    val total = amount.toCents()
    val useCustom = custom && selected.size > 1
    val split = if (useCustom) {
        Split.Custom(selected.associateWith { amounts[it]?.toCents() ?: 0L })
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
    val back = { if (!model.saving) model.editing = false }
    BackHandler(onBack = back)
    Scaffold { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Text("New transaction", style = MaterialTheme.typography.headlineSmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilterChip(direction == Direction.INCOMING, { direction = Direction.INCOMING },
                    label = { Text("They owe me") })
                FilterChip(direction == Direction.OUTGOING, { direction = Direction.OUTGOING },
                    label = { Text("I owe them") })
            }
            AmountField("Amount", amount) { amount = it }
            OutlinedTextField(
                description, { description = it }, Modifier.fillMaxWidth(),
                label = { Text("Description") }, singleLine = true
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("People", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton({ model.addingPerson = true }) { Text("Add person") }
            }
            if (people.isEmpty()) Text("Add a person, then select them to assign a share.")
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
                Row(
                    Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox) {
                        selected = if (it) selected + id else selected - id
                    }.heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked, onCheckedChange = null)
                    Text(person.name, Modifier.weight(1f).padding(start = 12.dp))
                    if (!useCustom) allocation?.get(id)?.let { Text(money(it)) }
                }
                if (checked && useCustom) {
                    AmountField("Share for ${person.name}", amounts[id].orEmpty()) {
                        amounts = amounts + (id to it)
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
            Button(
                onClick = { model.save(description, requireNotNull(total), direction, split) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                enabled = !model.saving && description.isNotBlank() && allocation != null
            ) { Text("Save transaction") }
        }
    }
}

@Composable
private fun AmountField(label: String, value: String, change: (String) -> Unit) {
    val invalid = value.isNotEmpty() && value.toCents() == null
    OutlinedTextField(
        value, change, Modifier.fillMaxWidth(),
        label = { Text(label) }, prefix = { Text("$") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true, isError = invalid,
        supportingText = if (invalid) {
            { Text("Enter a positive amount up to $9,999,999,999.99 with at most two decimals.") }
        } else null
    )
}
