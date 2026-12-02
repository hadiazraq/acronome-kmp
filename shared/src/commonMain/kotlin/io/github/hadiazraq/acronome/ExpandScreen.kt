package io.github.hadiazraq.acronome

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ExpandScreen(library: Library, store: UserStore) {
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<ExpansionResult?>(null) }
    var working by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf<String?>(null) }
    val clipboard = rememberClipboard()
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Spacer(Modifier.height(4.dp)); Text("Expand", style = MaterialTheme.typography.headlineMedium) }
        item {
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                label = { Text("Paste a text") }, minLines = 6, maxLines = 12, modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { clipboard.paste()?.let { text = it } }) { Text("Paste") }
                OutlinedButton(onClick = { text = Expander.EXAMPLE }) { Text("Example") }
                Spacer(Modifier.weight(1f))
                Button(enabled = text.isNotBlank() && !working, onClick = {
                    focus.clearFocus()
                    working = true
                    scope.launch {
                        result = withContext(Dispatchers.Default) { Expander.run(text, library) }
                        working = false
                        copied = null
                    }
                }) { Text(if (working) "…" else "Expand") }
            }
        }
        val r = result
        if (r != null) {
            if (r.keys.isEmpty()) {
                item { Text("No abbreviations found.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                item {
                    Text(
                        "${r.keys.size} abbreviation${if (r.keys.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                items(r.keys, key = { it }) { k -> KeyRow(k, r, store) { result = it } }
                item {
                    Column {
                        TextButton(onClick = { clipboard.copy(r.glossaryText()); copied = "Glossary copied" }) { Text("Copy glossary") }
                        TextButton(onClick = { clipboard.copy(r.expandedText()); copied = "Text with first-use expansions copied" }) {
                            Text("Copy text with first-use expansions (APA)")
                        }
                        copied?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun KeyRow(k: String, r: ExpansionResult, store: UserStore, onResult: (ExpansionResult) -> Unit) {
    val c = r.chosen(k)
    val local = r.defs[k] != null
    val cardId = c.entry?.id ?: if (local) "mine:$k:${c.long}" else null
    var menu by remember { mutableStateOf(false) }
    val senses = r.senses[k].orEmpty()

    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(k, style = MaterialTheme.typography.titleMedium)
            if (local) Text("  defined in text", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            if (cardId != null) {
                TextButton(onClick = {
                    val e = c.entry
                    if (e != null) store.toggleCard(e) else store.addLocalCard(k, c.long)
                }) { Text(if (store.hasCard(cardId)) "Card ✓" else "+ Card") }
            }
        }
        if (!local && senses.size > 1) {
            Box {
                OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(c.long, maxLines = 2)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    for ((i, e) in senses.withIndex()) {
                        DropdownMenuItem(text = { Text(e.long) }, onClick = { onResult(r.withChoice(k, i)); menu = false })
                    }
                }
            }
        } else {
            Text(c.long)
        }
    }
}
