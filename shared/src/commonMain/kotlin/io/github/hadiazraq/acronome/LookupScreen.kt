package io.github.hadiazraq.acronome

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private enum class Scope(val label: String, val hint: String) {
    Abbreviation("Abbreviation", "Abbreviation, e.g. VTA"),
    Term("Term", "Term, e.g. dopamine"),
}

@Composable
fun LookupScreen(
    library: Library, store: UserStore, ai: AiKit,
    autoFocus: Boolean = false, request: LookupRequest? = null, onRequestHandled: () -> Unit = {},
) {
    var query by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(Scope.Abbreviation) }
    var fields by remember { mutableStateOf(setOf<String>()) }
    var selected by remember { mutableStateOf<Entry?>(null) }
    val trimmed = query.trim()
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(request) {
        request?.let {
            query = it.query
            scope = if (it.term) Scope.Term else Scope.Abbreviation
            selected = it.entry
            onRequestHandled()
        }
    }

    PlatformBackHandler(enabled = selected != null) { selected = null }
    selected?.let { EntryDetail(it, store, ai, onBack = { selected = null }); return }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Acronome", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            FieldFilter(fields) { fields = it }
        }
        LaunchedEffect(Unit) { if (autoFocus) runCatching { focusRequester.requestFocus() } }
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            label = { Text(scope.hint) }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).focusRequester(focusRequester),
            trailingIcon = { if (query.isNotEmpty()) TextButton(onClick = { query = "" }) { Text("Clear") } },
        )
        Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (s in Scope.entries) FilterChip(selected = scope == s, onClick = { scope = s }, label = { Text(s.label) })
        }
        fun open(e: Entry) { store.pushRecent(trimmed); selected = e }

        when {
            trimmed.isEmpty() -> Home(library, store.recent) { query = it }
            scope == Scope.Abbreviation -> AbbreviationResults(library, store, ai, trimmed, fields, ::open) { query = it }
            else -> TermResults(library, trimmed, fields, ::open)
        }
    }
}

@Composable
private fun FieldFilter(fields: Set<String>, onChange: (Set<String>) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text(if (fields.isEmpty()) "Filter" else "Filter (${fields.size})") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for ((key, name) in fieldNames) {
                DropdownMenuItem(
                    text = { Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(key in fields, null); Spacer(Modifier.width(8.dp)); Text(name) } },
                    onClick = { onChange(if (key in fields) fields - key else fields + key) },
                )
            }
            if (fields.isNotEmpty()) DropdownMenuItem(text = { Text("Clear filter") }, onClick = { onChange(emptySet()); open = false })
        }
    }
}

@Composable
private fun Home(library: Library, recent: List<String>, onPick: (String) -> Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (recent.isNotEmpty()) {
            item { SectionLabel("Recent") }
            items(recent.take(8)) { r -> LinkRow(r) { onPick(r) } }
        }
        item {
            Text(
                "Search an abbreviation to see every meaning, ranked by how often each is used. Switch to “Term” to find the abbreviation for a name.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                for (s in listOf(Source.Core, Source.Hgnc, Source.Adam)) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${library.counts[s] ?: 0}", style = MaterialTheme.typography.titleMedium)
                        Text(s.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun AbbreviationResults(library: Library, store: UserStore, ai: AiKit, q: String, fields: Set<String>, onOpen: (Entry) -> Unit, onSuggest: (String) -> Unit) {
    val hits = remember(q, fields, library.revision) { library.search(q, fields = fields) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hits.isEmpty()) {
            item { Text("Nothing for “$q”${if (fields.isEmpty()) "" else " in the selected fields"}.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            val near = library.prefixMatches(q, 8)
            val fuzzy = library.fuzzy(q, 6).filter { it !in near }
            if (near.isNotEmpty() || fuzzy.isNotEmpty()) {
                item { SectionLabel(if (near.isEmpty()) "Did you mean" else "Starting with “$q”") }
                items(near + fuzzy) { s -> LinkRow(s) { onSuggest(s) } }
            }
            item { SectionLabel("Not in the database?"); AskAssistant(q, ai, store) }
        } else {
            item { SectionLabel("${hits.size} meaning${if (hits.size == 1) "" else "s"}") }
            items(hits, key = { it.id }) { e -> EntryRow(e, library.share(e), onClick = { onOpen(e) }) }
            item { SectionLabel("Missing a meaning?"); AskAssistant(q, ai, store) }
        }
    }
}

@Composable
private fun TermResults(library: Library, q: String, fields: Set<String>, onOpen: (Entry) -> Unit) {
    val r = remember(q, library.revision) { library.reverse(q) }
    val hits = if (fields.isEmpty()) r.hits else r.hits.filter { e -> e.fields.any { it in fields } }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hits.isEmpty()) {
            item { Text("No term matches “$q”.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            item { SectionLabel(if (r.total > hits.size) "Top ${hits.size} of ${r.total}" else "${hits.size} match${if (hits.size == 1) "" else "es"}") }
            items(hits, key = { it.id }) { e -> EntryRow(e, library.share(e), onClick = { onOpen(e) }) }
        }
    }
}

@Composable
internal fun SectionLabel(text: String) =
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun EntryRow(e: Entry, share: Double, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(e.abbr, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(e.source.label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                }
            }
            Text(e.long, style = MaterialTheme.typography.bodyLarge)
            val f = e.fields.filter { it != "gen_bio" }.take(2).map(::fieldName)
            val extra = buildList {
                if (f.isNotEmpty()) add(f.joinToString(" · "))
                if (e.source == Source.Adam && share > 0) add("${(share * 100).roundToInt()}% of uses")
            }
            if (extra.isNotEmpty()) Text(extra.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EntryDetail(e: Entry, store: UserStore, ai: AiKit, onBack: () -> Unit) {
    val uri = LocalUriHandler.current
    val clipboard = rememberClipboard()
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = onBack) { Text("‹ Back") } }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(e.abbr, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Text(e.long, style = MaterialTheme.typography.titleLarge)
                Text(e.source.longLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        fun section(title: String, body: String) { if (body.isNotEmpty()) item { Column { SectionLabel(title); Text(body) } } }
        section("Definition", e.definition)
        section("Gene", e.geneSummary ?: "")
        section("German", e.german)
        section("Fields", e.fields.filter { it != "gen_bio" }.joinToString(", ", transform = ::fieldName))
        section("Also written", e.alts.joinToString(", "))
        section("Note", e.note)
        item { ExplanationSection(e, ai) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SectionLabel("Study")
                TextButton(onClick = { store.toggleCard(e) }) {
                    Text(if (store.hasCard(e.id)) "Remove from flashcards" else "Add to flashcards")
                }
                TextButton(onClick = { clipboard.copy("${e.abbr} — ${e.long}") }) { Text("Copy") }
                SectionLabel("Links")
                TextButton(onClick = { uri.openUri(Links.pubmed(e)) }) { Text("Search PubMed") }
                TextButton(onClick = { uri.openUri(Links.mesh(e)) }) { Text("MeSH") }
                Links.hgnc(e)?.let { u -> TextButton(onClick = { uri.openUri(u) }) { Text("HGNC") } }
                Links.ncbiGene(e)?.let { u -> TextButton(onClick = { uri.openUri(u) }) { Text("NCBI Gene") } }
            }
        }
    }
}

/** A tappable line of teal text, aligned with the surrounding content (no button padding). */
@Composable
private fun LinkRow(text: String, onClick: () -> Unit) =
    Text(
        text, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
    )
