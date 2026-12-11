@file:OptIn(ExperimentalMaterial3Api::class)

package com.thread.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.thread.app.data.ThreadRepository
import com.thread.core.SearchQuery
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AnchorsViewModel(private val repo: ThreadRepository) : ViewModel() {
    val anchors = repo.observeAnchors().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun save(id: String?, name: String, desc: String) = viewModelScope.launch { repo.saveAnchor(id, name, desc) }
    fun delete(id: String) = viewModelScope.launch { repo.deleteAnchor(id) }
}

/** SRD 4.2, 12.5. */
@Composable
fun AnchorsScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val repo = appContainer().repository
    val vm: AnchorsViewModel = viewModel { AnchorsViewModel(repo) }
    val anchors by vm.anchors.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("עוגני חיים") }, navigationIcon = { BackButton(onBack) }) },
        floatingActionButton = { FloatingActionButton(onClick = { creating = true }) { Icon(Icons.Default.Add, contentDescription = "עוגן חדש") } },
    ) { pad ->
        val list = anchors ?: return@Scaffold
        if (list.isEmpty()) {
            EmptyState("עוגן הוא תקופה או נושא שמחבר כמה אירועים, למשל טיול, תקופת טיפול או עבודה.\nלחצו על + כדי ליצור עוגן.", Modifier.padding(pad))
            return@Scaffold
        }
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.anchor.id }) { a ->
                Card(
                    Modifier.fillMaxWidth().clickable { onOpen(a.anchor.id) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(a.anchor.name, style = MaterialTheme.typography.titleMedium)
                        a.anchor.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                        Text("${a.eventCount} אירועים", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
    if (creating) AnchorDialog("", "", "עוגן חדש", onDismiss = { creating = false }) { n, d -> vm.save(null, n, d) }
}

@Composable
fun AnchorDetailScreen(id: String, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val repo = appContainer().repository
    val vm: AnchorsViewModel = viewModel { AnchorsViewModel(repo) }
    val anchor by remember(id) { repo.observeAnchor(id) }.collectAsStateWithLifecycle(null)
    val events by remember(id) { repo.search(SearchQuery(anchorIds = setOf(id))) }.collectAsStateWithLifecycle(null)
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(anchor?.name.orEmpty()) },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    IconButton(onClick = { editing = true }, enabled = anchor != null) { Icon(Icons.Default.Edit, contentDescription = "עריכה") }
                    IconButton(onClick = { deleting = true }, enabled = anchor != null) { Icon(Icons.Default.Delete, contentDescription = "מחיקת עוגן") }
                },
            )
        },
    ) { pad ->
        val list = events ?: return@Scaffold
        Column(Modifier.padding(pad).fillMaxSize()) {
            anchor?.description?.let { Text(it, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyMedium) }
            if (list.isEmpty()) EmptyState("אין עדיין אירועים בעוגן הזה. אפשר לשייך אירוע מתוך מסך העריכה שלו.")
            else LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list, key = { it.event.id }) { e -> EventCard(e, onClick = { onOpen(e.event.id) }) }
            }
        }
    }
    val a = anchor
    if (editing && a != null) {
        AnchorDialog(a.name, a.description.orEmpty(), "עריכת עוגן", onDismiss = { editing = false }) { n, d -> vm.save(a.id, n, d) }
    }
    if (deleting && a != null) {
        ConfirmDialog(
            title = "למחוק את העוגן \"${a.name}\"?",
            text = "רק העוגן יימחק. ${events?.size ?: 0} האירועים המשויכים אליו יישארו בציר הזמן.",
            confirm = "מחיקת עוגן",
            onConfirm = { vm.delete(a.id); onBack() },
            onDismiss = { deleting = false },
        )
    }
}
