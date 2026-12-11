@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.thread.app.ui

import android.database.sqlite.SQLiteFullException
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.thread.app.data.EventDraft
import com.thread.app.data.ThreadRepository
import com.thread.core.Certainty
import com.thread.core.DatePrecision
import com.thread.core.EventRules
import com.thread.core.HebrewFormat
import com.thread.core.Mood
import com.thread.core.PartialDate
import com.thread.core.Season
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Raw form state. Converted to a validated [EventDraft] only on save. */
data class EditForm(
    val id: String? = null,
    val title: String = "",
    val description: String = "",
    val precision: DatePrecision = DatePrecision.DAY,
    val yearText: String = "",
    val month: Int? = null,
    val day: LocalDate? = null,
    val season: Season? = null,
    val timeText: String = "",
    val timeApproximate: Boolean = false,
    val people: List<String> = emptyList(),
    val places: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val anchorIds: Set<String> = emptySet(),
    val mood: Mood? = null,
    val certainty: Certainty = Certainty.EXACT,
    val draftSource: EventDraft = EventDraft(),
) {
    /** Returns the draft, or an error message in Hebrew. */
    fun toDraft(): Result<EventDraft> = runCatching {
        if (!EventRules.hasMeaningfulContent(title, description)) error("יש להזין לפחות כותרת או תיאור")
        val year = yearText.toIntOrNull()
        fun needYear(): Int = year?.takeIf { it in PartialDate.MIN_YEAR..PartialDate.MAX_YEAR } ?: error("יש להזין שנה תקינה")
        val date = when (precision) {
            DatePrecision.UNKNOWN -> PartialDate.Unknown
            DatePrecision.DAY -> PartialDate.of(day ?: error("יש לבחור תאריך"))
            DatePrecision.MONTH -> PartialDate.ofMonth(needYear(), month ?: error("יש לבחור חודש"))
            DatePrecision.SEASON -> PartialDate.ofSeason(needYear(), season ?: error("יש לבחור עונה"))
            DatePrecision.YEAR -> PartialDate.ofYear(needYear())
        }
        val time = if (timeText.isBlank()) null else HebrewFormat.parseTime(timeText) ?: error("שעה לא תקינה. יש להזין בפורמט 14:30")
        draftSource.copy(
            id = id, title = title, description = description, date = date,
            timeMinutes = time, timeApproximate = timeApproximate,
            people = people, places = places, tags = tags, anchorIds = anchorIds,
            mood = mood, certainty = certainty,
        )
    }

    companion object {
        fun from(d: EventDraft) = EditForm(
            id = d.id, title = d.title, description = d.description,
            precision = d.date.precision,
            yearText = d.date.year?.toString().orEmpty(),
            month = d.date.month,
            day = if (d.date.precision == DatePrecision.DAY) d.date.rangeStart() else null,
            season = d.date.season,
            timeText = d.timeMinutes?.let { HebrewFormat.time(it, false) }.orEmpty(),
            timeApproximate = d.timeApproximate,
            people = d.people, places = d.places, tags = d.tags, anchorIds = d.anchorIds,
            mood = d.mood, certainty = d.certainty, draftSource = d,
        )

        fun new(today: LocalDate) = EditForm(precision = DatePrecision.DAY, day = today, yearText = today.year.toString())
    }
}

class EditViewModel(private val repo: ThreadRepository, private val id: String?) : ViewModel() {
    val form = MutableStateFlow<EditForm?>(null)
    private var initial: EditForm? = null
    val saving = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val savedId = MutableStateFlow<String?>(null)

    val suggestions = combine(repo.observePeople(), repo.observePlaces(), repo.observeTags(), repo.observeAnchors()) { p, l, t, a ->
        FilterOptions(p, l, t, a)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FilterOptions())

    init {
        viewModelScope.launch {
            val f = if (id == null) EditForm.new(LocalDate.now()) else repo.get(id)?.let { EditForm.from(EventDraft.from(it)) }
            initial = f
            form.value = f
        }
    }

    val isDirty: Boolean get() = form.value != initial

    fun update(f: (EditForm) -> EditForm) = form.update { it?.let(f) }

    fun save() {
        val f = form.value ?: return
        val draft = f.toDraft().getOrElse { error.value = it.message; return }
        saving.value = true
        viewModelScope.launch {
            try {
                savedId.value = repo.save(draft)
            } catch (e: SQLiteFullException) {
                error.value = "השמירה נכשלה: אין מספיק מקום אחסון במכשיר. הזיכרון לא נשמר."
            } catch (e: Exception) {
                error.value = "השמירה נכשלה. הזיכרון לא נשמר. (${e.javaClass.simpleName})"
            } finally {
                saving.value = false
            }
        }
    }

    fun createAnchor(name: String) {
        viewModelScope.launch {
            runCatching { repo.saveAnchor(null, name, null) }
                .onSuccess { newId -> update { it.copy(anchorIds = it.anchorIds + newId) } }
                .onFailure { error.value = "יצירת העוגן נכשלה" }
        }
    }
}

@Composable
fun EditEventScreen(eventId: String?, onBack: () -> Unit, onSaved: (String) -> Unit) {
    val repo = appContainer().repository
    val vm: EditViewModel = viewModel(key = "edit-$eventId") { EditViewModel(repo, eventId) }
    val form by vm.form.collectAsStateWithLifecycle()
    val saving by vm.saving.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val savedId by vm.savedId.collectAsStateWithLifecycle()
    val opts by vm.suggestions.collectAsStateWithLifecycle()
    var confirmDiscard by remember { mutableStateOf(false) }

    LaunchedEffect(savedId) { savedId?.let(onSaved) }
    val tryBack = { if (vm.isDirty) confirmDiscard = true else onBack() }
    BackHandler(enabled = !saving) { tryBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (eventId == null) "זיכרון חדש" else "עריכת זיכרון") },
                navigationIcon = { BackButton(tryBack) },
                actions = {
                    if (saving) CircularProgressIndicator(Modifier.padding(12.dp))
                    else TextButton(onClick = vm::save, enabled = form != null) { Text("שמירה") }
                },
            )
        },
    ) { pad ->
        val f = form ?: return@Scaffold
        Column(
            Modifier.padding(pad).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedTextField(
                value = f.title, onValueChange = { v -> vm.update { it.copy(title = v) } },
                label = { Text("כותרת") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = f.description, onValueChange = { v -> vm.update { it.copy(description = v) } },
                label = { Text("מה קרה?") }, minLines = 4, modifier = Modifier.fillMaxWidth(),
            )
            Text("מספיק למלא כותרת או תיאור. כל השאר לא חובה.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            PartialDateInput(f, vm::update)
            TimeInput(f, vm::update)

            NameListInput("אנשים", f.people, opts.people.map { it.name }) { v -> vm.update { it.copy(people = v) } }
            NameListInput("מקומות", f.places, opts.places.map { it.name }) { v -> vm.update { it.copy(places = v) } }
            NameListInput("קטגוריות", f.tags, opts.tags.map { it.name }) { v -> vm.update { it.copy(tags = v) } }
            AnchorSelector(f, opts, vm::update, vm::createAnchor)

            SectionLabel("מצב רוח (לא חובה)")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Mood.entries.forEach { m ->
                    FilterChip(selected = f.mood == m, onClick = { vm.update { it.copy(mood = if (it.mood == m) null else m) } }, label = { Text(HebrewFormat.mood(m)) })
                }
            }

            SectionLabel("רמת ודאות")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Certainty.entries.forEach { c ->
                    FilterChip(selected = f.certainty == c, onClick = { vm.update { it.copy(certainty = c) } }, label = { Text(HebrewFormat.certainty(c)) })
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(onClick = vm::save, enabled = !saving, modifier = Modifier.fillMaxWidth()) { Text("שמירה") }
            Spacer(Modifier.height(32.dp))
        }
    }

    error?.let { msg ->
        AlertDialog(
            onDismissRequest = { vm.error.value = null },
            title = { Text("לא נשמר") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { vm.error.value = null }) { Text("הבנתי") } },
        )
    }
    if (confirmDiscard) {
        ConfirmDialog(
            title = "לצאת בלי לשמור?",
            text = "השינויים שלא נשמרו יאבדו.",
            confirm = "יציאה",
            onConfirm = onBack,
            onDismiss = { confirmDiscard = false },
        )
    }
}

@Composable
private fun PartialDateInput(f: EditForm, update: ((EditForm) -> EditForm) -> Unit) {
    SectionLabel("מתי?")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(
            DatePrecision.DAY to "תאריך מלא", DatePrecision.MONTH to "חודש", DatePrecision.SEASON to "עונה",
            DatePrecision.YEAR to "שנה", DatePrecision.UNKNOWN to "לא ידוע",
        ).forEach { (p, label) ->
            FilterChip(selected = f.precision == p, onClick = { update { it.copy(precision = p) } }, label = { Text(label) })
        }
    }
    when (f.precision) {
        DatePrecision.DAY -> {
            var open by rememberSaveable { mutableStateOf(false) }
            OutlinedButton(onClick = { open = true }) { Text(f.day?.let(HebrewFormat::date) ?: "בחירת תאריך") }
            if (open) {
                val state = rememberDatePickerState(initialSelectedDateMillis = f.day?.toUtcMillis())
                DatePickerDialog(
                    onDismissRequest = { open = false },
                    confirmButton = {
                        TextButton(onClick = {
                            state.selectedDateMillis?.let { ms ->
                                val d = utcMillisToDate(ms)
                                update { it.copy(day = d, yearText = d.year.toString(), month = d.monthValue) }
                            }
                            open = false
                        }) { Text("אישור") }
                    },
                    dismissButton = { TextButton(onClick = { open = false }) { Text("ביטול") } },
                ) { DatePicker(state = state) }
            }
        }
        DatePrecision.MONTH, DatePrecision.SEASON, DatePrecision.YEAR -> {
            OutlinedTextField(
                value = f.yearText,
                onValueChange = { v -> update { it.copy(yearText = v.filter(Char::isDigit).take(4)) } },
                label = { Text("שנה") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            if (f.precision == DatePrecision.MONTH) MonthChips(f.month) { m -> update { it.copy(month = m) } }
            if (f.precision == DatePrecision.SEASON) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Season.entries.forEach { s ->
                        FilterChip(selected = f.season == s, onClick = { update { it.copy(season = s) } }, label = { Text(HebrewFormat.seasonName(s)) })
                    }
                }
                if (f.season == Season.WINTER) {
                    Text("חורף של שנה נתונה כולל את דצמבר של השנה הקודמת עד פברואר.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        DatePrecision.UNKNOWN -> Text("התאריך יישמר כלא ידוע. הוא לא יוחלף בתאריך של היום.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun TimeInput(f: EditForm, update: ((EditForm) -> EditForm) -> Unit) {
    if (f.precision != DatePrecision.DAY) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = f.timeText, onValueChange = { v -> update { it.copy(timeText = v.filter { c -> c.isDigit() || c == ':' }.take(5)) } },
            label = { Text("שעה (לא חובה)") }, placeholder = { Text("14:30") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(160.dp),
        )
        Spacer(Modifier.width(8.dp))
        Checkbox(checked = f.timeApproximate, onCheckedChange = { v -> update { it.copy(timeApproximate = v) } }, enabled = f.timeText.isNotBlank())
        Text("שעה משוערת")
    }
}

@Composable
private fun AnchorSelector(
    f: EditForm,
    opts: FilterOptions,
    update: ((EditForm) -> EditForm) -> Unit,
    create: (String) -> Unit,
) {
    var newOpen by remember { mutableStateOf(false) }
    SectionLabel("עוגני חיים")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        opts.anchors.forEach { a ->
            val on = a.anchor.id in f.anchorIds
            FilterChip(selected = on, onClick = { update { it.copy(anchorIds = if (on) it.anchorIds - a.anchor.id else it.anchorIds + a.anchor.id) } }, label = { Text(a.anchor.name) })
        }
        AssistChip(onClick = { newOpen = true }, label = { Text("עוגן חדש") }, leadingIcon = { Icon(Icons.Default.Add, null) })
    }
    if (newOpen) AnchorDialog(initialName = "", initialDescription = "", title = "עוגן חדש", onDismiss = { newOpen = false }) { name, _ -> create(name) }
}

@Composable
fun AnchorDialog(
    initialName: String,
    initialDescription: String,
    title: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var desc by rememberSaveable { mutableStateOf(initialDescription) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("שם") }, singleLine = true, placeholder = { Text("למשל: תקופת השיקום") })
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("תיאור (לא חובה)") }, minLines = 2)
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onDismiss(); onSave(name, desc) }) { Text("שמירה") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("ביטול") } },
    )
}
