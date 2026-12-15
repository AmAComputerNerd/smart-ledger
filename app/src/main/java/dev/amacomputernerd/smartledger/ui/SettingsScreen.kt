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
    item {
        val systemDark = isSystemInDarkTheme()
        val shape = MaterialTheme.shapes.medium
        FlowRow(
            Modifier.fillMaxWidth().selectableGroup(),
            maxItemsInEachRow = 2,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ThemePreset.entries.forEach { preset ->
                val palette = preset.colors(systemDark)
                val selected = settings.theme == preset
                Column(
                    Modifier.weight(1f).clip(shape)
                        .background(palette.background)
                        .border(if (selected) 2.dp else 1.dp,
                            if (selected) palette.primary else MaterialTheme.colorScheme.outlineVariant, shape)
                        .selectable(selected, role = Role.RadioButton) {
                            model.updateSettings { copy(theme = preset) }
                        }.padding(12.dp),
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
