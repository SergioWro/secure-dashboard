@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)

package com.thread.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.thread.app.data.EventWithRelations
import com.thread.app.data.ThreadRepository
import com.thread.core.HebrewFormat
import com.thread.core.SearchQuery
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

class DetailViewModel(private val repo: ThreadRepository, val id: String) : ViewModel() {
    val event = repo.observe(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val linked = repo.observeLinked(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pickerText = MutableStateFlow("")
    val pickerResults = pickerText.debounce(200)
        .flatMapLatest { repo.search(SearchQuery(text = it)) }
        .map { list -> list.filter { it.event.id != id }.take(50) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun moveToTrash(done: () -> Unit) = viewModelScope.launch { repo.moveToTrash(id); done() }
    fun link(other: String) = viewModelScope.launch { repo.link(id, other) }
    fun unlink(other: String) = viewModelScope.launch { repo.unlink(id, other) }
}

@Composable
fun EventDetailScreen(id: String, onBack: () -> Unit, onEdit: (String) -> Unit, onOpen: (String) -> Unit) {
    val repo = appContainer().repository
    val vm: DetailViewModel = viewModel(key = "detail-$id") { DetailViewModel(repo, id) }
    val item by vm.event.collectAsStateWithLifecycle()
    val linked by vm.linked.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    IconButton(onClick = { onEdit(id) }) { Icon(Icons.Default.Edit, contentDescription = "עריכה") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, contentDescription = "מחיקה") }
                },
            )
        },
    ) { pad ->
        val it = item
        if (it == null) {
            EmptyState("הזיכרון לא נמצא.", Modifier.padding(pad))
            return@Scaffold
        }
        val e = it.event
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(HebrewFormat.date(e.partialDate, e.certaintyEnum), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            HebrewFormat.precisionHint(e.partialDate)?.let { hint ->
                Text("דיוק התאריך: $hint", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            e.timeMinutes?.let { Text("שעה: " + HebrewFormat.time(it, e.timeApproximate), style = MaterialTheme.typography.bodyMedium) }
            e.title?.let { Text(it, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold) }
            e.description?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }

            LabeledChips("אנשים", it.people.map { p -> p.name })
            LabeledChips("מקומות", it.places.map { p -> p.name })
            LabeledChips("קטגוריות", it.tags.map { t -> t.name })
            LabeledChips("עוגני חיים", it.anchors.map { a -> a.name })
            e.moodEnum?.let { LabeledChips("מצב רוח", listOf(HebrewFormat.mood(it))) }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionLabel("אירועים מקושרים")
            if (linked.isEmpty()) Text("אין קישורים.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            linked.forEach { l ->
                EventCard(l, onClick = { onOpen(l.event.id) }, trailing = {
                    IconButton(onClick = { vm.unlink(l.event.id) }) { Icon(Icons.Default.LinkOff, contentDescription = "ביטול קישור") }
                })
            }
            OutlinedButton(onClick = { picker = true }) {
                Icon(Icons.Default.Link, null); Spacer(Modifier.padding(4.dp)); Text("קישור לאירוע אחר")
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            val fmt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
            Meta("מקור", HebrewFormat.source(e.sourceEnum))
            Meta("רמת ודאות", HebrewFormat.certainty(e.certaintyEnum))
            Meta("נוצר", fmt.format(Date(e.createdAt)))
            Meta("עודכן", fmt.format(Date(e.updatedAt)))
            Spacer(Modifier.height(32.dp))
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "להעביר לסל המחזור?",
            text = "הזיכרון יישמר בסל המחזור 30 יום ואפשר לשחזר אותו משם. אחר כך יימחק לצמיתות.",
            confirm = "העברה לסל",
            onConfirm = { vm.moveToTrash(onBack) },
            onDismiss = { confirmDelete = false },
        )
    }
    if (picker) LinkPicker(vm, existing = linked.map { it.event.id }.toSet(), onDismiss = { picker = false })
}

@Composable
private fun Meta(label: String, value: String) {
    Text("$label: $value", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun LinkPicker(vm: DetailViewModel, existing: Set<String>, onDismiss: () -> Unit) {
    val text by vm.pickerText.collectAsStateWithLifecycle()
    val results by vm.pickerResults.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("קישור לאירוע") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = text, onValueChange = { vm.pickerText.value = it }, label = { Text("חיפוש") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(results.filter { it.event.id !in existing }, key = { r: EventWithRelations -> r.event.id }) { r ->
                        EventCard(r, onClick = { vm.link(r.event.id); onDismiss() })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("סגירה") } },
    )
}
