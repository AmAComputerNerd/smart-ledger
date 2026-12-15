package dev.amacomputernerd.smartledger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

internal fun LazyListScope.settingsItems(settings: LedgerSettings, model: LedgerViewModel) {
    item { Heading("Appearance") }
    ThemePreset.entries.groupBy { it.creative }.forEach { (creative, presets) ->
        item {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(if (creative) "Creative themes" else "Simple themes",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider(Modifier.weight(1f))
            }
        }
        item { ThemeGrid(presets, settings.theme) { preset -> model.updateSettings { copy(theme = preset) } } }
    }
    item { Heading("Default sorting") }
    item {
        SortPreference("Transaction order", settings.transactions, SortOrder.entries, SortOrder::label) {
            model.updateSettings { copy(transactions = it) }
        }
    }
    item {
        SortPreference("People order", settings.people, PeopleOrder.entries, PeopleOrder::label) {
            model.updateSettings { copy(people = it) }
        }
    }
    item { Heading("Currency") }
    item {
        ListItem(
            modifier = Modifier.clip(MaterialTheme.shapes.large),
            leadingContent = { Text("AUD", color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge) },
            headlineContent = { Text("Australian dollar (AUD)") }
        )
    }
    item { DangerZone(model) }
}

@Composable
private fun ThemeGrid(presets: List<ThemePreset>, current: ThemePreset, select: (ThemePreset) -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val shape = MaterialTheme.shapes.medium
    FlowRow(
        Modifier.fillMaxWidth().selectableGroup(),
        maxItemsInEachRow = 2,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        presets.forEach { preset ->
            val palette = preset.colors(systemDark)
            val selected = current == preset
            Column(
                Modifier.weight(1f).clip(shape)
                    .background(palette.background)
                    .border(if (selected) 2.dp else 1.dp,
                        if (selected) palette.primary else MaterialTheme.colorScheme.outlineVariant, shape)
                    .selectable(selected, role = Role.RadioButton) { select(preset) }.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(22.dp).background(palette.primary, CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(22.dp).background(palette.primaryContainer, CircleShape))
                    Spacer(Modifier.weight(1f))
                    if (selected) Icon(Icons.Default.Check, null, Modifier.size(20.dp), tint = palette.primary)
                }
                Text(preset.label, color = palette.onBackground, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private enum class ResetStep { FIRST, FINAL }

@Composable
private fun DangerZone(model: LedgerViewModel) {
    var step by remember { mutableStateOf<ResetStep?>(null) }
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Danger Zone", Modifier.padding(top = 8.dp), color = colors.error,
            style = MaterialTheme.typography.titleMedium)
        Surface(shape = MaterialTheme.shapes.large, color = colors.errorContainer) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Permanently delete all people, transactions, payment history and settings on this device. " +
                    "SmartLedger will close. Reopen it to start fresh.", style = MaterialTheme.typography.bodyMedium)
                Button(
                    onClick = { step = ResetStep.FIRST },
                    enabled = !model.saving,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.error)
                ) { Text("Reset all app data") }
            }
        }
    }
    val current = step ?: return
    val final = current == ResetStep.FINAL
    key(current) {
        AlertDialog(
            onDismissRequest = { step = null },
            title = { Text(if (final) "Are you REALLY sure? You can't get this back!"
                else "Are you sure you want to reset all app data?") },
            dismissButton = { TextButton({ step = null }) { Text("Cancel") } },
            confirmButton = {
                TextButton(
                    enabled = !model.saving,
                    onClick = {
                        if (final) {
                            step = null
                            model.resetAppData()
                        } else {
                            step = ResetStep.FINAL
                        }
                    }
                ) { Text(if (final) "Yes, delete everything" else "Yes", color = colors.error) }
            }
        )
    }
}

@Composable
private fun <T> SortPreference(title: String, selected: T, options: List<T>, label: (T) -> String, save: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        ListItem(
            modifier = Modifier.clip(MaterialTheme.shapes.large).clickable { expanded = true },
            headlineContent = { Text(title) },
            supportingContent = { Text(label(selected)) },
            trailingContent = { Icon(Icons.Default.KeyboardArrowDown, null) }
        )
        DropdownMenu(expanded, { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    trailingIcon = { if (selected == option) Icon(Icons.Default.Check, "Selected") },
                    onClick = { expanded = false; save(option) }
                )
            }
        }
    }
}
