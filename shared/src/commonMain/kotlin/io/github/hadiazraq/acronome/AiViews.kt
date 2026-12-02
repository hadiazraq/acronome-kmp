package io.github.hadiazraq.acronome

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Everything the AI features need, created once in App. */
class AiKit(val settings: AiSettings, val notes: AiNotes, val secrets: SecretStore, val service: AiService)

/** Minimal Markdown for the model's notes: "# heading", "- bullet" and **bold**. */
fun markdownToAnnotated(raw: String): AnnotatedString = buildAnnotatedString {
    val bold = Regex("""\*\*(.+?)\*\*""")
    val lines = raw.split("\n")
    lines.forEachIndexed { i, line ->
        val t = line.trimStart(' ')
        val text = when {
            t.startsWith("- ") || t.startsWith("* ") -> "•  " + t.drop(2)
            t.startsWith("#") -> "**" + t.trimStart('#', ' ') + "**"
            else -> line
        }
        var last = 0
        for (m in bold.findAll(text)) {
            append(text.substring(last, m.range.first))
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.groupValues[1]) }
            last = m.range.last + 1
        }
        append(text.substring(last))
        if (i < lines.lastIndex) append("\n")
    }
}

/** The assistant's explanation of one meaning: a button until asked, then the saved note. */
@Composable
fun ExplanationSection(e: Entry, ai: AiKit) {
    val scope = rememberCoroutineScope()
    val clipboard = rememberClipboard()
    val note = ai.notes.notes[e.id]
    val loading = e.id in ai.service.loading
    val err = ai.service.errors[e.id]
    val name = ai.settings.assistantName

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("AI explanation")
        when {
            note != null -> {
                Text(markdownToAnnotated(note.text), style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${modelDisplay(note.model)} · ${formatDate(note.date)} · not verified",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else {
                        OutlinedButton(onClick = { scope.launch { ai.service.explain(e) } }) { Text("Regenerate") }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = { clipboard.copy(note.text) }) { Text("Copy") }
                    }
                }
            }
            loading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("Asking $name…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> Button(onClick = { scope.launch { ai.service.explain(e) } }) { Text("Explain with $name") }
        }
        err?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    }
}

/** For an abbreviation that isn't in the database: ask the assistant, then save chosen meanings to My Entries. */
@Composable
fun AskAssistant(abbr: String, ai: AiKit, store: UserStore) {
    val scope = rememberCoroutineScope()
    val key = norm(abbr)
    val list = ai.service.proposals[key]
    val name = ai.settings.assistantName
    val err = ai.service.errors["q:$key"]

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            list != null && list.isEmpty() ->
                Text("$name doesn’t know a meaning for “$abbr” in these fields either.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            list != null -> {
                Text("$name suggests — not verified", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                for (m in list) ProposalRow(m, abbr, ai, store)
            }
            "q:$key" in ai.service.loading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("Asking $name…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> Button(onClick = { scope.launch { ai.service.lookup(abbr) } }) { Text("Ask $name") }
        }
        err?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun ProposalRow(m: AiMeaning, abbr: String, ai: AiKit, store: UserStore) {
    val key = norm(abbr)
    val saved = store.mine.any { norm(it.a) == key && it.l.lowercase() == m.long.lowercase() }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(m.long, fontWeight = FontWeight.SemiBold)
            m.definition?.takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            val meta = buildList {
                m.field?.let { add(fieldName(it)) }
                m.confidence?.let { add("$it confidence") }
                m.german?.takeIf { it.isNotEmpty() }?.let { add("German: $it") }
            }
            if (meta.isNotEmpty()) Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (saved) Text("✓ Saved to My Entries", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else FilledTonalButton(onClick = {
                store.upsertMine(m.toMineEntry(abbr, ai.settings.modelLabel, nowMs()), addCard = false)
            }) { Text("Save to My Entries") }
        }
    }
}
