@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.thread.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.thread.app.data.AnchorWithCount
import com.thread.app.data.NamedCount
import com.thread.core.HebrewFormat
import com.thread.core.SearchQuery
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

data class FilterOptions(
    val people: List<NamedCount> = emptyList(),
    val places: List<NamedCount> = emptyList(),
    val tags: List<NamedCount> = emptyList(),
    val anchors: List<AnchorWithCount> = emptyList(),
)

fun utcMillisToDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

/** Number of active filters, for the badge on the filter button. */
fun SearchQuery.filterCount(): Int =
    personIds.size + placeIds.size + tagIds.size + anchorIds.size + (if (from != null || to != null) 1 else 0)

@Composable
fun FilterSheet(
    query: SearchQuery,
    options: FilterOptions,
    onChange: (SearchQuery) -> Unit,
    onDismiss: () -> Unit,
    showDateRange: Boolean = true,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(Modifier.fillMaxWidth()) {
                Text("סינון", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(
                    onClick = { onChange(query.copy(personIds = emptySet(), placeIds = emptySet(), tagIds = emptySet(), anchorIds = emptySet(), from = null, to = null)) },
                    enabled = query.hasFilters,
                ) { Text("ניקוי") }
            }
            if (showDateRange) DateRangeRow(query, onChange)
            FacetChips("אנשים", options.people.map { it.id to it.name }, query.personIds) { onChange(query.copy(personIds = it)) }
            FacetChips("מקומות", options.places.map { it.id to it.name }, query.placeIds) { onChange(query.copy(placeIds = it)) }
            FacetChips("קטגוריות", options.tags.map { it.id to it.name }, query.tagIds) { onChange(query.copy(tagIds = it)) }
            FacetChips("עוגני חיים", options.anchors.map { it.anchor.id to it.anchor.name }, query.anchorIds) { onChange(query.copy(anchorIds = it)) }
            if (options.people.isEmpty() && options.places.isEmpty() && options.tags.isEmpty() && options.anchors.isEmpty()) {
                Text("אנשים, מקומות, קטגוריות ועוגנים יופיעו כאן אחרי שיתווספו לאירועים.", style = MaterialTheme.typography.bodyMedium)
            }
            androidx.compose.foundation.layout.Spacer(Modifier.padding(16.dp))
        }
    }
}

@Composable
private fun FacetChips(label: String, items: List<Pair<String, String>>, selected: Set<String>, onChange: (Set<String>) -> Unit) {
    if (items.isEmpty()) return
    SectionLabel(label)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { (id, name) ->
            val on = id in selected
            FilterChip(selected = on, onClick = { onChange(if (on) selected - id else selected + id) }, label = { Text(name) })
        }
    }
}

@Composable
private fun DateRangeRow(query: SearchQuery, onChange: (SearchQuery) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SectionLabel("טווח תאריכים")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val label = when {
            query.from == null && query.to == null -> "כל התאריכים"
            else -> "${query.from?.let(HebrewFormat::date) ?: "…"} – ${query.to?.let(HebrewFormat::date) ?: "…"}"
        }
        OutlinedButton(onClick = { open = true }) { Text(label) }
        if (query.from != null || query.to != null) {
            TextButton(onClick = { onChange(query.copy(from = null, to = null)) }) { Text("הסר") }
        }
    }
    Text(
        "אירוע עם תאריך חלקי נכלל כשהתקופה שלו חופפת לטווח. אירועים בלי תאריך אינם נכללים.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (open) {
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = query.from?.toUtcMillis(),
            initialSelectedEndDateMillis = query.to?.toUtcMillis(),
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    onChange(query.copy(from = state.selectedStartDateMillis?.let(::utcMillisToDate), to = state.selectedEndDateMillis?.let(::utcMillisToDate)))
                    open = false
                }) { Text("אישור") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("ביטול") } },
        ) {
            DateRangePicker(state = state, modifier = Modifier.weight(1f))
        }
    }
}
