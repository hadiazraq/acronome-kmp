package io.github.hadiazraq.acronome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

@Composable
private fun Spinner() = CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)

/**
 * The assistant's explanation of one meaning: the saved note with its source line and actions,
 * a spinner while asking, or (with [showButton]) the button that asks.
 */
@Composable
fun ExplanationBody(e: Entry, ai: AiKit, showButton: Boolean) {
    val scope = rememberCoroutineScope()
    val clipboard = rememberClipboard()
    val cs = MaterialTheme.colorScheme
    val note = ai.notes.notes[e.id]
    val loading = e.id in ai.service.loading
    val err = ai.service.errors[e.id]
    val name = ai.settings.assistantName

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            note != null -> {
                Text(markdownToAnnotated(note.text), style = MaterialTheme.typography.bodyMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppIcon(AppIcons.Sparkles, cs.primary, 16.dp)
                    Text(
                        "${modelDisplay(note.model)} · ${formatDate(note.date)} · not verified",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (loading) Spinner() else {
                        PillButton("Regenerate", { scope.launch { ai.service.explain(e) } }, height = 34.dp)
                        PillButton("Copy", { clipboard.copy(note.text) }, height = 34.dp)
                    }
                }
            }
            loading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Spinner()
                Text("Asking $name…", color = cs.onSurfaceVariant)
            }
            showButton -> PillButton("Explain with $name", { scope.launch { ai.service.explain(e) } }, style = PillStyle.Outline, icon = AppIcons.Sparkles)
        }
        err?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = cs.error) }
    }
}

/** Titled version, used in the quick panel. */
@Composable
fun ExplanationSection(e: Entry, ai: AiKit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("AI explanation")
        ExplanationBody(e, ai, showButton = true)
    }
}

/** For an abbreviation that isn't in the database: ask the assistant, then save chosen meanings to My Entries. */
@Composable
fun AskAssistant(abbr: String, ai: AiKit, store: UserStore) {
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val key = norm(abbr)
    val list = ai.service.proposals[key]
    val name = ai.settings.assistantName
    val err = ai.service.errors["q:$key"]

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            list != null && list.isEmpty() ->
                Text("$name doesn’t know a meaning for “$abbr” in these fields either.", color = cs.onSurfaceVariant)
            list != null -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppIcon(AppIcons.Sparkles, cs.primary, 16.dp)
                    Text("$name suggests — not verified", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                for (m in list) ProposalRow(m, abbr, ai, store)
            }
            "q:$key" in ai.service.loading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Spinner()
                Text("Asking $name…", color = cs.onSurfaceVariant)
            }
            else -> PillButton("Ask $name", { scope.launch { ai.service.lookup(abbr) } }, style = PillStyle.Filled, icon = AppIcons.Sparkles)
        }
        err?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = cs.error) }
    }
}

@Composable
private fun ProposalRow(m: AiMeaning, abbr: String, ai: AiKit, store: UserStore) {
    val cs = MaterialTheme.colorScheme
    val key = norm(abbr)
    val saved = store.mine.any { norm(it.a) == key && it.l.lowercase() == m.long.lowercase() }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(cs.surfaceContainer).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(m.long, style = MaterialTheme.typography.titleMedium)
        m.definition?.takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        ChipRow {
            m.field?.let { FieldChip(fieldName(it)) }
            m.confidence?.let { Text("$it confidence", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp)) }
        }
        m.german?.takeIf { it.isNotEmpty() }?.let { GermanRow(it) }
        if (saved) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppIcon(AppIcons.Check, cs.primary, 16.dp)
            Text("Saved to My Entries", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        } else PillButton("Save to My Entries", { store.upsertMine(m.toMineEntry(abbr, ai.settings.modelLabel, nowMs()), addCard = false) }, height = 36.dp)
    }
}
