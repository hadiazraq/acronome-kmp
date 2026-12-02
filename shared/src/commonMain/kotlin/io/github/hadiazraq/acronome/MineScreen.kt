package io.github.hadiazraq.acronome

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun MineScreen(store: UserStore) {
    var editing by remember { mutableStateOf<MineEntry?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    val picker = rememberFilePicker()
    val sorted = store.mine.sortedBy { it.a.lowercase() }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("My Entries", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            Box {
                TextButton(onClick = { menu = true }) { Text("Backup") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Export backup") }, onClick = {
                        menu = false
                        picker.saveText("acronome-backup.json", store.exportData()) { ok ->
                            message = if (ok) "Backup saved." else "The backup wasn’t saved."
                        }
                    })
                    DropdownMenuItem(text = { Text("Import backup") }, onClick = {
                        menu = false
                        picker.openText { text ->
                            if (text != null) message = importMessage(store, text)
                        }
                    })
                }
            }
            FilledTonalButton(onClick = { editing = MineEntry.blank() }) { Text("+ New") }
        }
        if (sorted.isEmpty()) {
            Text(
                "Your own abbreviations appear here, and are found by Lookup.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp),
            )
        }
        LazyColumn(Modifier.padding(top = 8.dp)) {
            items(sorted, key = { it.id }) { m ->
                Column(Modifier.fillMaxWidth().clickable { editing = m }.padding(vertical = 10.dp)) {
                    Text(m.a, style = MaterialTheme.typography.titleMedium)
                    Text(m.l)
                    if (m.ai == true) Text("AI, not verified", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider()
            }
        }
    }
    message?.let { m ->
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(m) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
        )
    }
    editing?.let { m -> MineEditor(m, isNew = store.mine.none { it.id == m.id }, store = store) { editing = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MineEditor(initial: MineEntry, isNew: Boolean, store: UserStore, onClose: () -> Unit) {
    var a by remember { mutableStateOf(initial.a) }
    var l by remember { mutableStateOf(initial.l) }
    var f by remember { mutableStateOf(initial.f ?: "gen_bio") }
    var d by remember { mutableStateOf(initial.d ?: "") }
    var de by remember { mutableStateOf(initial.de ?: "") }
    var addCard by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    val valid = a.isNotBlank() && l.isNotBlank()

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (isNew) "New entry" else "Edit entry") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(a, { a = it }, label = { Text("Abbreviation") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(l, { l = it }, label = { Text("Full form") }, modifier = Modifier.fillMaxWidth())
                Box {
                    OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) { Text(fieldName(f)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        for ((key, name) in fieldNames) DropdownMenuItem(text = { Text(name) }, onClick = { f = key; menu = false })
                    }
                }
                OutlinedTextField(d, { d = it }, label = { Text("Definition (optional)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(de, { de = it }, label = { Text("German (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(addCard, { addCard = it }); Text("Add flashcard")
                }
                if (!isNew) TextButton(onClick = { store.deleteMine(setOf(initial.id)); onClose() }) {
                    Text("Delete entry", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                store.upsertMine(
                    initial.copy(a = a.trim(), l = l.trim(), f = f, d = d.ifBlank { null }, de = de.ifBlank { null }),
                    addCard = addCard,
                )
                onClose()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

/** Merges a backup into the store and describes the result for the user. */
internal fun importMessage(store: UserStore, text: String): String = try {
    val n = store.importData(text)
    "Imported $n entr${if (n == 1) "y" else "ies"}."
} catch (t: Exception) {
    "Couldn’t read that file."
}
