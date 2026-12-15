package dev.amacomputernerd.smartledger.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.amacomputernerd.smartledger.R
import dev.amacomputernerd.smartledger.domain.Direction
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionSearch(
    filters: TransactionFilters,
    names: Map<Long, String>,
    update: (TransactionFilters) -> Unit
) {
    val focus = LocalFocusManager.current
    var draft by rememberSaveable { mutableStateOf<TransactionFilters?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = filters.query, onValueChange = { update(filters.copy(query = it)) },
                modifier = Modifier.weight(1f), singleLine = true,
                label = { Text("Search transactions") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = if (filters.query.isEmpty()) null else {
                    { IconButton({ update(filters.copy(query = "")) }) { Icon(Icons.Default.Clear, "Clear search") } }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() })
            )
            BadgedBox(badge = { if (filters.count > 0) Badge { Text(filters.count.toString()) } }) {
                FilledTonalIconButton({ focus.clearFocus(); draft = filters }, Modifier.size(48.dp)) {
                    Icon(painterResource(R.drawable.ic_filters), "Filters")
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (status in listOf(Payment.ALL, Payment.OUTSTANDING, Payment.PAID)) {
                FilterChip(filters.payment == status, { update(filters.copy(payment = status)) },
                    label = { Text(status.label) })
            }
            if (filters.count > 0 || filters.query.isNotEmpty()) {
                TextButton({ update(TransactionFilters()) }) { Text("Clear all") }
            }
        }
    }
    draft?.let { current ->
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val scope = rememberCoroutineScope()
        ModalBottomSheet(
            onDismissRequest = { draft = null },
            sheetState = sheet
        ) {
            FilterForm(current, names, change = { draft = it }, apply = {
                focus.clearFocus()
                update(current)
                scope.launch {
                    sheet.hide()
                    if (!sheet.isVisible) draft = null
                }
            })
        }
    }
}

@Composable
private fun FilterForm(
    filters: TransactionFilters,
    names: Map<Long, String>,
    change: (TransactionFilters) -> Unit,
    apply: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).imePadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Filters", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton({ change(TransactionFilters()) }) { Text("Clear all") }
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Choices("Direction", listOf(null) + Direction.entries, filters.direction, {
                when (it) {
                    Direction.INCOMING -> "Incoming"
                    Direction.OUTGOING -> "Outgoing"
                    null -> "All"
                }
            }) { change(filters.copy(direction = it)) }
            Choices("Payment status", Payment.entries, filters.payment, Payment::label) {
                change(filters.copy(payment = it))
            }
            Choices("Sort by", SortOrder.entries, filters.order, SortOrder::label) {
                change(filters.copy(order = it))
            }
            Choices("Date added", Period.entries, filters.period, Period::label) {
                change(filters.copy(period = it))
            }
            if (filters.period == Period.CUSTOM) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateButton("From", filters.start) { change(filters.copy(start = it)) }
                    DateButton("To", filters.end) { change(filters.copy(end = it)) }
                }
            }
            Heading("Total amount (AUD)")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AmountLimit("Minimum", filters.minimum) { change(filters.copy(minimum = it)) }
                AmountLimit("Maximum", filters.maximum) { change(filters.copy(maximum = it)) }
            }
            if (names.isNotEmpty()) {
                Heading("Participants")
                Text("Match any selected person", style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    names.forEach { (id, name) ->
                        val selected = id in filters.people
                        FilterChip(selected, {
                            change(filters.copy(people = if (selected) filters.people - id else filters.people + id))
                        }, label = { Text(name) })
                    }
                }
            }
        }
        filters.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(apply, Modifier.fillMaxWidth().padding(vertical = 12.dp), enabled = filters.error == null) {
            Text("Apply filters")
        }
    }
}

@Composable
private fun <T> Choices(title: String, options: List<T>, value: T, label: (T) -> String, select: (T) -> Unit) {
    Heading(title)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(option == value, { select(option) }, label = { Text(label(option)) })
        }
    }
}

@Composable
private fun RowScope.AmountLimit(label: String, value: String, change: (String) -> Unit) {
    OutlinedTextField(
        value, change, Modifier.weight(1f), label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    )
}

@Composable
private fun DateButton(label: String, date: LocalDate?, select: (LocalDate) -> Unit) {
    val context = LocalContext.current
    OutlinedButton({
        val initial = date ?: LocalDate.now()
        DatePickerDialog(context, { _, year, month, day -> select(LocalDate.of(year, month + 1, day)) },
            initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
    }) {
        Text(if (date == null) label else "$label: ${date.format(DateTimeFormatter.ofPattern("d MMM yyyy"))}")
    }
}
