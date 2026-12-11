@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.thread.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thread.app.AppContainer
import com.thread.app.ThreadApp
import com.thread.app.data.EventWithRelations
import com.thread.core.EventSource
import com.thread.core.HebrewFormat

@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as ThreadApp).container

@Composable
fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "חזרה") }
}

/** One event in a list: title, date with its real precision, snippet and source (SRD 5.4). */
@Composable
fun EventCard(item: EventWithRelations, onClick: () -> Unit, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    val e = item.event
    val date = e.partialDate
    Card(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        HebrewFormat.date(date, e.certaintyEnum),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    HebrewFormat.precisionHint(date)?.let {
                        Spacer(Modifier.width(6.dp))
                        Text("· $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    e.timeMinutes?.let {
                        Spacer(Modifier.width(6.dp))
                        Text("· " + HebrewFormat.time(it, e.timeApproximate), style = MaterialTheme.typography.labelSmall)
                    }
                }
                val title = e.title ?: e.description?.lineSequence()?.firstOrNull()
                if (title != null) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (e.title != null && !e.description.isNullOrBlank()) {
                    Text(e.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val meta = buildList {
                    addAll(item.people.map { it.name })
                    addAll(item.places.map { it.name })
                    addAll(item.anchors.map { it.name })
                }
                if (meta.isNotEmpty()) {
                    Text(meta.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (e.sourceEnum != EventSource.MANUAL) {
                    Text(HebrewFormat.source(e.sourceEnum), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                }
            }
            trailing?.invoke()
        }
    }
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("ביטול") } },
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = modifier.padding(top = 8.dp, bottom = 4.dp))
}

/** Free-text list of names (people, places, tags) with suggestions from existing ones. */
@Composable
fun NameListInput(
    label: String,
    values: List<String>,
    suggestions: List<String>,
    onChange: (List<String>) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    fun add(name: String) {
        val clean = name.trim()
        if (clean.isNotEmpty() && values.none { it.equals(clean, ignoreCase = true) }) onChange(values + clean)
        text = ""
    }
    Column(Modifier.fillMaxWidth()) {
        SectionLabel(label)
        if (values.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                values.forEach { v ->
                    InputChip(
                        selected = true,
                        onClick = { onChange(values - v) },
                        label = { Text(v) },
                        trailingIcon = { Icon(Icons.Default.Close, contentDescription = "הסר $v", Modifier.size(16.dp)) },
                    )
                }
            }
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("הוספת $label") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { add(text) }),
            trailingIcon = {
                IconButton(onClick = { add(text) }, enabled = text.isNotBlank()) { Icon(Icons.Default.Add, contentDescription = "הוסף") }
            },
        )
        val matches = remember(text, suggestions, values) {
            suggestions.filter { s -> values.none { it.equals(s, true) } && (text.isBlank() || s.contains(text.trim(), ignoreCase = true)) }.take(8)
        }
        if (matches.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                matches.forEach { s -> SuggestionChip(onClick = { add(s) }, label = { Text(s) }) }
            }
        }
    }
}

@Composable
fun LabeledChips(label: String, values: List<String>) {
    if (values.isEmpty()) return
    Column {
        SectionLabel(label)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            values.forEach { AssistChip(onClick = {}, label = { Text(it) }) }
        }
    }
}
