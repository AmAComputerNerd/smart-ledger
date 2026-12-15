package dev.amacomputernerd.smartledger.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.amacomputernerd.smartledger.data.GroupDetails
import dev.amacomputernerd.smartledger.data.PersonBalance
import dev.amacomputernerd.smartledger.data.SavedGroup

@Composable
internal fun GroupList(
    model: LedgerViewModel,
    people: List<PersonBalance>,
    groups: List<GroupDetails>,
    dismiss: () -> Unit,
    addMembers: ((List<Long>) -> Unit)? = null
) {
    val active = people.filterNot { it.person.isArchived }.associate { it.person.id to it.person.name }
    val managing = addMembers == null
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(if (managing) "Saved groups" else "Add from group") },
        text = {
            Column {
                Text(when {
                    managing && active.size < 2 -> "Add at least two active people to create a group."
                    managing && groups.isEmpty() -> "Save people you often split expenses with."
                    managing -> "Select a group to edit its name or members."
                    else -> "Add active members to your selection. People already selected won't be added twice."
                })
                LazyColumn(Modifier.padding(top = 12.dp)) {
                    items(groups, key = { it.group.id }) { details ->
                        val ids = details.personIds.filter { it in active }
                        val archived = details.members.size - ids.size
                        ListItem(
                            headlineContent = { Text(details.group.name) },
                            supportingContent = {
                                Column {
                                    if (ids.isNotEmpty()) Text(ids.joinToString { active.getValue(it) })
                                    if (archived > 0) Text("$archived archived")
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = AlertDialogDefaults.containerColor),
                            modifier = Modifier.clickable(enabled = managing || ids.isNotEmpty()) {
                                if (addMembers == null) model.editingGroup = details else addMembers(ids)
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (managing) {
                TextButton(
                    { model.editingGroup = GroupDetails(SavedGroup(name = ""), emptyList()) },
                    enabled = active.size >= 2
                ) { Text("New group") }
            }
        },
        dismissButton = { TextButton(dismiss) { Text(if (managing) "Close" else "Cancel") } }
    )
}

@Composable
internal fun GroupEditor(model: LedgerViewModel, details: GroupDetails, people: List<PersonBalance>) {
    val group = details.group
    val creating = group.id == 0L
    var name by rememberSaveable(group.id) { mutableStateOf(group.name) }
    var selected by rememberSaveable(group.id) { mutableStateOf(details.personIds) }
    var deleting by rememberSaveable(group.id) { mutableStateOf(false) }
    val dismiss = { if (!model.saving) model.editingGroup = null }
    val original = details.personIds.toSet()
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete group?") },
            text = { Text("Delete ${group.name}? People and past transactions won't change.") },
            confirmButton = {
                TextButton({ model.deleteGroup(group.id) }, enabled = !model.saving) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } }
        )
        return
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(if (creating) "New group" else "Edit group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Group name") }, singleLine = true)
                Text("Select at least two people (${selected.size} selected)")
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(people.filter { !it.person.isArchived || it.person.id in original },
                        key = { it.person.id }) { row ->
                        val person = row.person
                        val checked = person.id in selected
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .toggleable(checked, role = Role.Checkbox) {
                                    selected = if (it) selected + person.id else selected - person.id
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked, onCheckedChange = null)
                            Text(if (person.isArchived) "${person.name} (archived)" else person.name,
                                Modifier.padding(start = 12.dp))
                        }
                    }
                }
                if (!creating) {
                    TextButton({ deleting = true }, enabled = !model.saving) {
                        Text("Delete group", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ model.saveGroup(name, selected) },
                enabled = !model.saving && name.isNotBlank() && selected.size >= 2) { Text("Save group") }
        },
        dismissButton = { TextButton(dismiss) { Text("Cancel") } }
    )
}
