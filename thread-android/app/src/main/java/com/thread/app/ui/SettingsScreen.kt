@file:OptIn(ExperimentalMaterial3Api::class)

package com.thread.app.ui

import androidx.biometric.BiometricManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thread.app.BuildConfigInfo
import com.thread.app.MainActivity
import com.thread.app.data.EventWithRelations
import com.thread.core.EventRules
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** SRD 12.6. Sections for features of later phases say plainly that they are not available yet. */
@Composable
fun SettingsScreen(onBack: () -> Unit, onTrash: () -> Unit) {
    val c = appContainer()
    val lock by c.settings.appLock.collectAsStateWithLifecycle()
    val count by c.repository.observeLiveCount().collectAsStateWithLifecycle(0)
    val activity = LocalContext.current as MainActivity
    var lockMessage by remember { mutableStateOf<String?>(null) }

    Scaffold(topBar = { TopAppBar(title = { Text("הגדרות") }, navigationIcon = { BackButton(onBack) }) }) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SectionLabel("אבטחה")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("נעילת האפליקציה", style = MaterialTheme.typography.bodyLarge)
                    Text("ביומטריה או קוד המכשיר בכל כניסה. מסתיר גם את תוכן האפליקציה במסך האפליקציות האחרונות.", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = lock, onCheckedChange = { want ->
                    if (!want) { c.settings.setAppLock(false); return@Switch }
                    val status = BiometricManager.from(activity).canAuthenticate(MainActivity.AUTHENTICATORS)
                    if (status != BiometricManager.BIOMETRIC_SUCCESS) {
                        lockMessage = "לא הוגדרה במכשיר נעילת מסך או ביומטריה. יש להגדיר אותן בהגדרות המכשיר."
                    } else {
                        activity.authenticate(onSuccess = { c.settings.setAppLock(true) })
                    }
                })
            }
            lockMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Text("מסד הנתונים מוצפן במכשיר (SQLCipher, מפתח מוגן ב-Android Keystore).", style = MaterialTheme.typography.bodySmall)

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionLabel("פרטיות ו-AI")
            Text("בגרסה זו אין תכונות AI ואין לאפליקציה הרשאת אינטרנט. שום מידע לא יוצא מהמכשיר.", style = MaterialTheme.typography.bodyMedium)

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionLabel("גיבוי")
            Text("גיבוי מוצפן ל-Google Drive עדיין לא זמין (שלב 3). עד אז המידע קיים רק במכשיר הזה, ואובדן המכשיר פירושו אובדן המידע.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionLabel("נתונים")
            Text("$count זיכרונות שמורים", style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = onTrash) { Text("סל המחזור") }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Thread ${BuildConfigInfo.versionName(activity)}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun TrashScreen(onBack: () -> Unit) {
    val repo = appContainer().repository
    val items by repo.observeTrash().collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()
    var purge by remember { mutableStateOf<EventWithRelations?>(null) }
    var emptyAll by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("סל המחזור") },
                navigationIcon = { BackButton(onBack) },
                actions = { TextButton(onClick = { emptyAll = true }, enabled = !items.isNullOrEmpty()) { Text("ריקון") } },
            )
        },
    ) { pad ->
        val list = items ?: return@Scaffold
        Column(Modifier.padding(pad).fillMaxSize()) {
            Text(
                "זיכרונות שנמחקו נשמרים כאן ${EventRules.TRASH_RETENTION_DAYS} יום ואז נמחקים לצמיתות.",
                Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall,
            )
            if (list.isEmpty()) EmptyState("סל המחזור ריק.")
            else LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list, key = { it.event.id }) { e ->
                    Column {
                        EventCard(e, onClick = {}, trailing = {
                            Row {
                                IconButton(onClick = { scope.launch { repo.restore(e.event.id) } }) { Icon(Icons.Default.Restore, contentDescription = "שחזור") }
                                IconButton(onClick = { purge = e }) { Icon(Icons.Default.DeleteForever, contentDescription = "מחיקה לצמיתות") }
                            }
                        })
                        e.event.deletedAt?.let {
                            Text("נמחק ב-" + DateFormat.getDateInstance().format(Date(it)), style = MaterialTheme.typography.labelSmall, modifier = Modifier.fillMaxWidth().padding(4.dp))
                        }
                    }
                }
            }
        }
    }
    purge?.let { e ->
        ConfirmDialog(
            title = "למחוק לצמיתות?",
            text = "אי אפשר יהיה לשחזר את הזיכרון הזה.",
            confirm = "מחיקה לצמיתות",
            onConfirm = { scope.launch { repo.deleteForever(e.event.id) } },
            onDismiss = { purge = null },
        )
    }
    if (emptyAll) {
        ConfirmDialog(
            title = "לרוקן את סל המחזור?",
            text = "כל ${items?.size ?: 0} הזיכרונות שבסל יימחקו לצמיתות.",
            confirm = "ריקון",
            onConfirm = { scope.launch { repo.emptyTrash() } },
            onDismiss = { emptyAll = false },
        )
    }
}
