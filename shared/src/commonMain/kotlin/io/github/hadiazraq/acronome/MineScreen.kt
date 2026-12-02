package io.github.hadiazraq.acronome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

@Composable
fun MineScreen(store: UserStore) {
    var editing by remember { mutableStateOf<MineEntry?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    val picker = rememberFilePicker()
    val cs = MaterialTheme.colorScheme
    val sorted = store.mine.sortedBy { it.a.lowercase() }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScreenTitle("My Entries", Modifier.weight(1f))
            Box {
                IconAction(AppIcons.Download, "Backup", { menu = true }, size = 44.dp)
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Export backup") }, leadingIcon = { AppIcon(AppIcons.Upload, cs.onSurfaceVariant, 20.dp) },
                        onClick = {
                            menu = false
                            picker.saveText("acronome-backup.json", store.exportData()) { ok -> message = if (ok) "Backup saved." else "The backup wasn’t saved." }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Import backup") }, leadingIcon = { AppIcon(AppIcons.Download, cs.onSurfaceVariant, 20.dp) },
                        onClick = { menu = false; picker.openText { text -> if (text != null) message = importMessage(store, text) } },
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(cs.primary).clickable { editing = MineEntry.blank() },
                contentAlignment = Alignment.Center,
            ) { AppIcon(AppIcons.Plus, cs.onPrimary, 22.dp) }
        }
        if (sorted.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            CardSurface {
                Text("Your own abbreviations appear here, and are found by Lookup.", color = cs.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                PillButton("Add an entry", { editing = MineEntry.blank() }, style = PillStyle.Filled, icon = AppIcons.Plus)
            }
        }
        LazyColumn(Modifier.padding(top = 10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(sorted, key = { _, m -> m.id }) { i, m ->
                Column(Modifier.fillMaxWidth().clip(groupShape(i, sorted.size)).background(cs.card).clickable { editing = m }) {
                    if (i > 0) HairlineDivider(Modifier.padding(start = 16.dp))
                    Row(Modifier.padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(m.a, style = MaterialTheme.typography.titleMedium)
                            Text(m.l, style = MaterialTheme.typography.bodyLarge)
                            if (m.ai == true) Text("AI · not verified", style = MaterialTheme.typography.bodySmall, color = cs.warning)
                        }
                        AppIcon(AppIcons.ChevronRight, cs.outline, 20.dp)
                    }
                }
            }
        }
    }
    message?.let { m ->
        AlertDialog(
            onDismissRequest = { message = null }, containerColor = cs.card, shape = RoundedCornerShape(20.dp),
            text = { Text(m) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
        )
    }
    editing?.let { m -> MineEditor(m, isNew = store.mine.none { it.id == m.id }, store = store) { editing = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MineEditor(initial: MineEntry, isNew: Boolean, store: UserStore, onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var a by remember { mutableStateOf(initial.a) }
    var l by remember { mutableStateOf(initial.l) }
    var f by remember { mutableStateOf(initial.f ?: "gen_bio") }
    var d by remember { mutableStateOf(initial.d ?: "") }
    var de by remember { mutableStateOf(initial.de ?: "") }
    var addCard by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    val valid = a.isNotBlank() && l.isNotBlank()
    val shape = RoundedCornerShape(12.dp)

    AlertDialog(
        onDismissRequest = onClose, containerColor = cs.card, shape = RoundedCornerShape(22.dp),
        title = { Text(if (isNew) "New entry" else "Edit entry", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(a, { a = it }, label = { Text("Abbreviation") }, singleLine = true, shape = shape, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(l, { l = it }, label = { Text("Full form") }, shape = shape, modifier = Modifier.fillMaxWidth())
                Box {
                    PillButton(fieldName(f), { menu = true }, Modifier.fillMaxWidth(), style = PillStyle.Outline)
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        for ((key, name) in fieldNames) DropdownMenuItem(text = { Text(name) }, onClick = { f = key; menu = false })
                    }
                }
                OutlinedTextField(d, { d = it }, label = { Text("Definition (optional)") }, shape = shape, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(de, { de = it }, label = { Text("German (optional)") }, singleLine = true, shape = shape, modifier = Modifier.fillMaxWidth())
                Row(Modifier.clickable { addCard = !addCard }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(addCard, { addCard = it }); Text("Add flashcard")
                }
                if (!isNew) TextButton(onClick = { store.deleteMine(setOf(initial.id)); onClose() }) {
                    AppIcon(AppIcons.Trash, cs.error, 18.dp); Spacer(Modifier.width(6.dp)); Text("Delete entry", color = cs.error)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                store.upsertMine(initial.copy(a = a.trim(), l = l.trim(), f = f, d = d.ifBlank { null }, de = de.ifBlank { null }), addCard = addCard)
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
