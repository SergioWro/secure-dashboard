@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalCoroutinesApi::class, ExperimentalLayoutApi::class)

package com.thread.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Anchor
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.thread.app.data.EventWithRelations
import com.thread.app.data.ThreadRepository
import com.thread.core.HebrewFormat
import com.thread.core.SearchQuery
import com.thread.core.TimelineGrouping
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth

data class TimelineSection(val header: String, val events: List<EventWithRelations>)

class TimelineViewModel(repo: ThreadRepository) : ViewModel() {
    val query = MutableStateFlow(SearchQuery())
    val grouping = MutableStateFlow(TimelineGrouping.MONTH)

    private val events: StateFlow<List<EventWithRelations>?> = query
        .flatMapLatest { repo.search(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val sections: StateFlow<List<TimelineSection>?> = combine(events, grouping) { list, g ->
        list?.let { group(it, g) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val options: StateFlow<FilterOptions> = combine(
        repo.observePeople(), repo.observePlaces(), repo.observeTags(), repo.observeAnchors(),
    ) { p, l, t, a -> FilterOptions(p, l, t, a) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FilterOptions())

    val hasAnyEvent = repo.observeLiveCount().map { it > 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    companion object {
        /** Events arrive sorted; consecutive events with the same header form a section. */
        fun group(list: List<EventWithRelations>, g: TimelineGrouping): List<TimelineSection> {
            val out = mutableListOf<TimelineSection>()
            for (e in list) {
                val h = HebrewFormat.groupHeader(e.event.partialDate, g)
                if (out.isNotEmpty() && out.last().header == h) {
                    out[out.lastIndex] = out.last().copy(events = out.last().events + e)
                } else {
                    out += TimelineSection(h, listOf(e))
                }
            }
            return out
        }
    }
}

@Composable
fun TimelineScreen(
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onSearch: () -> Unit,
    onAnchors: () -> Unit,
    onSettings: () -> Unit,
) {
    val repo = appContainer().repository
    val vm: TimelineViewModel = viewModel { TimelineViewModel(repo) }
    val sections by vm.sections.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val grouping by vm.grouping.collectAsStateWithLifecycle()
    val options by vm.options.collectAsStateWithLifecycle()
    val hasAny by vm.hasAnyEvent.collectAsStateWithLifecycle()
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var showJump by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Thread") },
                actions = {
                    IconButton(onClick = onSearch) { Icon(Icons.Default.Search, contentDescription = "חיפוש") }
                    IconButton(onClick = { showFilters = true }) {
                        val n = query.filterCount()
                        BadgedBox(badge = { if (n > 0) Badge { Text("$n") } }) {
                            Icon(Icons.Default.FilterList, contentDescription = "סינון")
                        }
                    }
                    IconButton(onClick = { showJump = true }) { Icon(Icons.Default.CalendarMonth, contentDescription = "קפיצה לתאריך") }
                    IconButton(onClick = onAnchors) { Icon(Icons.Default.Anchor, contentDescription = "עוגני חיים") }
                    IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, contentDescription = "הגדרות") }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAdd, icon = { Icon(Icons.Default.Add, null) }, text = { Text("זיכרון חדש") })
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(TimelineGrouping.DAY to "יום", TimelineGrouping.MONTH to "חודש", TimelineGrouping.YEAR to "שנה").forEach { (g, label) ->
                    FilterChip(selected = grouping == g, onClick = { vm.grouping.value = g }, label = { Text(label) })
                }
            }
            val list = sections
            when {
                list == null -> Unit
                !hasAny -> EmptyState("עדיין אין זיכרונות.\nלחצו על \"זיכרון חדש\" כדי לתעד את הראשון.")
                list.isEmpty() -> EmptyState("אין אירועים שתואמים לסינון.")
                else -> LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    list.forEach { section ->
                        stickyHeader(key = "h:" + section.header + section.events.first().event.id) {
                            Text(
                                section.header,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(vertical = 6.dp),
                            )
                        }
                        items(section.events, key = { it.event.id }) { e -> EventCard(e, onClick = { onOpen(e.event.id) }) }
                    }
                }
            }
        }
    }

    if (showFilters) {
        FilterSheet(query, options, onChange = { vm.query.value = it }, onDismiss = { showFilters = false })
    }
    if (showJump) {
        JumpToDateDialog(
            onDismiss = { showJump = false },
            onJump = { year, month ->
                showJump = false
                val list = sections ?: return@JumpToDateDialog
                val end = if (month != null) YearMonth.of(year, month).atEndOfMonth() else YearMonth.of(year, 12).atEndOfMonth()
                // flattened index: each section contributes one header row plus its events
                // Flattened LazyColumn index: each section is one header row followed by its events.
                // Target is the first event whose date is not after the end of the chosen period.
                var index = 0
                var target: Int? = null
                loop@ for (s in list) {
                    index++ // header row
                    for (e in s.events) {
                        val key = e.event.sortKey
                        if (key != null && key <= end.toEpochDay()) { target = index; break@loop }
                        index++
                    }
                }
                scope.launch { listState.scrollToItem(target ?: (index - 1).coerceAtLeast(0)) }
            },
        )
    }
}

@Composable
private fun JumpToDateDialog(onDismiss: () -> Unit, onJump: (Int, Int?) -> Unit) {
    var yearText by remember { mutableStateOf("") }
    var month by remember { mutableStateOf<Int?>(null) }
    val year = yearText.toIntOrNull()?.takeIf { it in 1800..2200 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("קפיצה לתאריך") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = yearText, onValueChange = { yearText = it.filter(Char::isDigit).take(4) },
                    label = { Text("שנה") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Text("חודש (לא חובה)", style = MaterialTheme.typography.labelMedium)
                MonthChips(month) { month = it }
            }
        },
        confirmButton = { TextButton(enabled = year != null, onClick = { onJump(year!!, month) }) { Text("מעבר") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("ביטול") } },
    )
}

@Composable
fun MonthChips(selected: Int?, onSelect: (Int?) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        (1..12).forEach { m ->
            FilterChip(selected = selected == m, onClick = { onSelect(if (selected == m) null else m) }, label = { Text(HebrewFormat.monthName(m)) })
        }
    }
}

