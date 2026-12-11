@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalCoroutinesApi::class, FlowPreview::class)

package com.thread.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.thread.app.data.EventWithRelations
import com.thread.app.data.ThreadRepository
import com.thread.core.SearchQuery
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

class SearchViewModel(repo: ThreadRepository) : ViewModel() {
    val query = MutableStateFlow(SearchQuery())

    /** null = nothing asked yet. */
    val results: StateFlow<List<EventWithRelations>?> = query.debounce(150)
        .flatMapLatest { q -> if (q.isEmpty) flowOf(null) else repo.search(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val options = combine(repo.observePeople(), repo.observePlaces(), repo.observeTags(), repo.observeAnchors()) { p, l, t, a ->
        FilterOptions(p, l, t, a)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FilterOptions())
}

/** SRD 5.1, 5.4, 12.4. The view model lives on the back stack, so returning from an event keeps the results. */
@Composable
fun SearchScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val repo = appContainer().repository
    val vm: SearchViewModel = viewModel { SearchViewModel(repo) }
    val query by vm.query.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val options by vm.options.collectAsStateWithLifecycle()
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    var focusedOnce by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!focusedOnce) { focus.requestFocus(); focusedOnce = true } }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { BackButton(onBack) },
                title = {
                    OutlinedTextField(
                        value = query.text,
                        onValueChange = { vm.query.value = query.copy(text = it) },
                        placeholder = { Text("מילה, שם, מקום או \"ביטוי מדויק\"") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        trailingIcon = {
                            if (query.text.isNotEmpty()) IconButton(onClick = { vm.query.value = query.copy(text = "") }) { Icon(Icons.Default.Close, contentDescription = "ניקוי") }
                        },
                    )
                },
                actions = {
                    IconButton(onClick = { showFilters = true }) {
                        val n = query.filterCount()
                        BadgedBox(badge = { if (n > 0) Badge { Text("$n") } }) { Icon(Icons.Default.FilterList, contentDescription = "סינון") }
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            val r = results
            when {
                r == null -> EmptyState("חיפוש בכל הזיכרונות שבמכשיר. עובד גם בלי אינטרנט.\nאפשר לשלב מילים וסינון לפי תאריך, אנשים, מקומות, קטגוריות ועוגנים.")
                r.isEmpty() -> EmptyState("לא נמצא תיעוד מתאים.")
                else -> {
                    Text("${r.size} תוצאות", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(r, key = { it.event.id }) { e -> EventCard(e, onClick = { onOpen(e.event.id) }) }
                    }
                }
            }
        }
    }
    if (showFilters) FilterSheet(query, options, onChange = { vm.query.value = it }, onDismiss = { showFilters = false })
}
