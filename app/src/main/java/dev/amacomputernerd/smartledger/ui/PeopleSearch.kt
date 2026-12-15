package dev.amacomputernerd.smartledger.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.amacomputernerd.smartledger.R
import dev.amacomputernerd.smartledger.data.PersonBalance
import java.io.Serializable
import kotlin.math.abs

internal enum class PeopleStatus(val label: String) {
    ALL("All"), OWE_ME("Owe me"), I_OWE("I owe"), SETTLED("Settled")
}

internal enum class PeopleOrder(val label: String) {
    NAME("Name A-Z"), REVERSE_NAME("Name Z-A"), HIGHEST("Highest balance"),
    LOWEST("Lowest balance"), RECENT("Recently added")
}

internal data class PeopleFilters(
    val query: String = "",
    val status: PeopleStatus = PeopleStatus.ALL,
    val order: PeopleOrder = PeopleOrder.NAME
) : Serializable {
    fun results(balances: List<PersonBalance>): List<PersonBalance> {
        val text = query.trim()
        val matches = balances.filter { row ->
            row.person.name.contains(text, ignoreCase = true) && when (status) {
                PeopleStatus.ALL -> true
                PeopleStatus.OWE_ME -> row.netCents > 0
                PeopleStatus.I_OWE -> row.netCents < 0
                PeopleStatus.SETTLED -> row.outstandingCount == 0
            }
        }
        val alphabetical = compareBy<PersonBalance, String>(String.CASE_INSENSITIVE_ORDER) { it.person.name }
        return when (order) {
            PeopleOrder.NAME -> matches.sortedWith(alphabetical)
            PeopleOrder.REVERSE_NAME -> matches.sortedWith(alphabetical.reversed())
            PeopleOrder.HIGHEST -> matches.sortedByDescending { abs(it.netCents) }
            PeopleOrder.LOWEST -> matches.sortedBy { abs(it.netCents) }
            PeopleOrder.RECENT -> matches.sortedWith(
                compareByDescending<PersonBalance> { it.person.createdAt }.thenByDescending { it.person.id }
            )
        }
    }
}

@Composable
internal fun PeopleSearch(filters: PeopleFilters, defaultOrder: PeopleOrder, update: (PeopleFilters) -> Unit) {
    val defaults = PeopleFilters(order = defaultOrder)
    var sorting by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SearchField("Search people", filters.query) { update(filters.copy(query = it)) }
            Box {
                FilledTonalIconButton({ focus.clearFocus(); sorting = true }, Modifier.size(48.dp)) {
                    Icon(painterResource(R.drawable.ic_filters), "Sort people")
                }
                DropdownMenu(expanded = sorting, onDismissRequest = { sorting = false }) {
                    PeopleOrder.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            trailingIcon = { if (option == filters.order) Icon(Icons.Default.Check, "Selected") },
                            onClick = {
                                sorting = false
                                update(filters.copy(order = option))
                            }
                        )
                    }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PeopleStatus.entries.forEach { option ->
                FilterChip(filters.status == option, { update(filters.copy(status = option)) },
                    label = { Text(option.label) })
            }
        }
        if (filters != defaults) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(filters.order.label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton({ update(defaults) }) { Text("Clear all") }
            }
        }
    }
}
