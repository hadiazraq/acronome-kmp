package io.github.hadiazraq.acronome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Scope(val label: String, val hint: String) {
    Abbreviation("Abbreviation", "Abbreviation, e.g. VTA"),
    Term("Term", "Term, e.g. dopamine"),
}

/** Page width from which results become rich cards with inline actions (Mac style) instead of compact rows (iPhone style). */
private val WideBreakpoint = 640.dp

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
    LaunchedEffect(Unit) { if (autoFocus) runCatching { focusRequester.requestFocus() } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= WideBreakpoint
        PlatformBackHandler(enabled = selected != null && !wide) { selected = null }
        val detail = selected
        if (detail != null && !wide) {
            EntryDetailPage(detail, store, ai, onBack = { selected = null })
            return@BoxWithConstraints
        }

        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CapsuleSearchField(query, { query = it }, scope.hint, Modifier.weight(1f), focusRequester)
                FieldFilter(fields) { fields = it }
            }
            Spacer(Modifier.height(10.dp))
            SegmentedCapsule(Scope.entries.map { it.label }, scope.ordinal, { scope = Scope.entries[it] }, Modifier.widthIn(max = 360.dp))

            fun open(e: Entry) { store.pushRecent(trimmed); selected = e }
            when {
                trimmed.isEmpty() -> Home(library, store.recent) { query = it }
                scope == Scope.Abbreviation -> AbbreviationResults(library, store, ai, trimmed, fields, wide, ::open) { query = it }
                else -> TermResults(library, store, ai, trimmed, fields, wide, ::open)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// States
// ---------------------------------------------------------------------------------------------

@Composable
private fun Home(library: Library, recent: List<String>, onPick: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 18.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            "Search an abbreviation to see every meaning, ranked by how often each is used. Switch to “Term” to find the abbreviation for a name.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        if (recent.isNotEmpty()) {
            SectionTitle("Recent")
            ChipRow {
                for (r in recent.take(10)) {
                    Text(
                        r, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium),
                        modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.card)
                            .clickable { onPick(r) }.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
        SectionTitle("Library")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (s in listOf(Source.Core, Source.Hgnc, Source.Adam)) StatTile((library.counts[s] ?: 0).let { if (it == 0) "Optional" else formatCount(it) }, s.label, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ResultsHeader(title: String, subtitle: String) {
    Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.displaySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AbbreviationResults(
    library: Library, store: UserStore, ai: AiKit, q: String, fields: Set<String>, wide: Boolean,
    onOpen: (Entry) -> Unit, onSuggest: (String) -> Unit,
) {
    val hits = remember(q, fields, library.revision) { library.search(q, fields = fields) }
    LazyColumn(contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(if (wide) 12.dp else 0.dp)) {
        if (hits.isEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ResultsHeader(q, "Nothing found${if (fields.isEmpty()) "" else " in the selected fields"}")
                    val near = library.prefixMatches(q, 8)
                    val fuzzy = library.fuzzy(q, 6).filter { it !in near }
                    if (near.isNotEmpty() || fuzzy.isNotEmpty()) {
                        SectionTitle(if (near.isEmpty()) "Did you mean" else "Starting with “$q”")
                        ChipRow {
                            for (s in (near + fuzzy)) {
                                Text(
                                    s, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium),
                                    modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.card).clickable { onSuggest(s) }.padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                    SectionTitle("Not in the database?")
                    CardSurface { AskAssistant(q, ai, store) }
                }
            }
        } else {
            item { ResultsHeader(q, if (hits.size == 1) "1 meaning" else "${hits.size} meanings — the context decides which one") }
            itemsIndexed(hits, key = { _, e -> e.id }) { i, e ->
                if (wide) EntryCard(e, library, store, ai, showAbbr = false)
                else CompactRow(e, library.share(e), i, hits.size) { onOpen(e) }
            }
            item {
                Column(Modifier.padding(top = 14.dp)) {
                    SectionTitle("Missing a meaning?")
                    CardSurface { AskAssistant(q, ai, store) }
                }
            }
        }
    }
}

@Composable
private fun TermResults(library: Library, store: UserStore, ai: AiKit, q: String, fields: Set<String>, wide: Boolean, onOpen: (Entry) -> Unit) {
    val r = remember(q, library.revision) { library.reverse(q) }
    val hits = if (fields.isEmpty()) r.hits else r.hits.filter { e -> e.fields.any { it in fields } }
    LazyColumn(contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(if (wide) 12.dp else 0.dp)) {
        if (hits.isEmpty()) {
            item { ResultsHeader(q, "No term matches") }
        } else {
            item {
                ResultsHeader(
                    q, if (r.total > hits.size) "Top ${hits.size} of ${r.total} matches" else "${hits.size} match${if (hits.size == 1) "" else "es"}",
                )
            }
            itemsIndexed(hits, key = { _, e -> e.id }) { i, e ->
                if (wide) EntryCard(e, library, store, ai, showAbbr = true)
                else CompactRow(e, library.share(e), i, hits.size, abbrFirst = true) { onOpen(e) }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Rows and cards
// ---------------------------------------------------------------------------------------------

/** iPhone-style grouped row: abbreviation and badge, meaning, small grey fields, chevron. */
@Composable
private fun CompactRow(e: Entry, share: Double, index: Int, count: Int, abbrFirst: Boolean = true, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(groupShape(index, count)).background(cs.card).clickable(onClick = onClick)) {
        if (index > 0) HairlineDivider(Modifier.padding(start = 16.dp))
        Row(Modifier.padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(e.abbr, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    SourceBadge(e)
                }
                Text(e.long, style = MaterialTheme.typography.bodyLarge)
                val f = e.fields.filter { it != "gen_bio" }.take(2).map(::fieldName)
                val meta = buildList {
                    if (f.isNotEmpty()) add(f.joinToString(" · "))
                    if (e.source == Source.Adam && share > 0) add("${(share * 100).roundToInt()}% of uses")
                }
                if (meta.isNotEmpty()) Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            AppIcon(AppIcons.ChevronRight, cs.outline, 20.dp, Modifier.padding(start = 6.dp))
        }
    }
}

/** Mac-style result card: meaning, badges, definition, German, share bar, links and quick actions. */
@Composable
fun EntryCard(e: Entry, library: Library, store: UserStore, ai: AiKit, showAbbr: Boolean, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val uri = LocalUriHandler.current
    val clipboard = rememberClipboard()
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(1400); copied = false } }
    val note = ai.notes.notes[e.id]
    val busy = e.id in ai.service.loading
    val share = library.share(e)

    CardSurface(modifier) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                if (showAbbr) Text(e.abbr, style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace, color = cs.primary))
                Text(e.long, style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.width(10.dp))
            SourceBadge(e)
        }
        val fieldNames = e.fields.filter { it != "gen_bio" }.map(::fieldName)
        if (fieldNames.isNotEmpty()) { Spacer(Modifier.height(10.dp)); ChipRow { fieldNames.forEach { FieldChip(it) } } }
        if (e.definition.isNotEmpty()) { Spacer(Modifier.height(10.dp)); Text(e.definition, style = MaterialTheme.typography.bodyLarge) }
        e.geneSummary?.let { Spacer(Modifier.height(10.dp)); Text(it, style = MaterialTheme.typography.bodyLarge) }
        if (e.german.isNotEmpty()) { Spacer(Modifier.height(10.dp)); GermanRow(e.german) }
        if (e.count > 0 && share > 0) { Spacer(Modifier.height(12.dp)); ShareBar(share, e.count) }
        if (e.alts.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("Also written: ${e.alts.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        if (e.note.isNotEmpty()) { Spacer(Modifier.height(6.dp)); Text(e.note, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LinkText("MeSH") { uri.openUri(Links.mesh(e)) }
            LinkText("PubMed") { uri.openUri(Links.pubmed(e)) }
            Links.hgnc(e)?.let { u -> LinkText("HGNC") { uri.openUri(u) } }
            Links.ncbiGene(e)?.let { u -> LinkText("NCBI Gene") { uri.openUri(u) } }
            Spacer(Modifier.weight(1f))
            IconAction(
                AppIcons.Sparkles, "Explain with ${ai.settings.assistantName}",
                { if (note == null && !busy) scope.launch { ai.service.explain(e) } },
                tint = if (note != null || busy) cs.primary else cs.onSurfaceVariant,
            )
            IconAction(if (copied) AppIcons.Check else AppIcons.Copy, "Copy", { clipboard.copy("${e.abbr} — ${e.long}"); copied = true }, tint = if (copied) cs.primary else cs.onSurfaceVariant)
            val has = store.hasCard(e.id)
            IconAction(if (has) AppIcons.StarFilled else AppIcons.Star, if (has) "Remove from flashcards" else "Add to flashcards", { store.toggleCard(e) }, tint = if (has) cs.primary else cs.onSurfaceVariant)
        }
        if (note != null || busy || ai.service.errors[e.id] != null) {
            Spacer(Modifier.height(6.dp))
            HairlineDivider()
            Spacer(Modifier.height(12.dp))
            ExplanationBody(e, ai, showButton = false)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Phone detail page and filter
// ---------------------------------------------------------------------------------------------

@Composable
private fun EntryDetailPage(e: Entry, store: UserStore, ai: AiKit, onBack: () -> Unit) {
    val library = LocalLibrary.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconAction(AppIcons.ChevronLeft, "Back", onBack, tint = MaterialTheme.colorScheme.primary)
            Text("Lookup", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable(onClick = onBack))
        }
        Text(e.abbr, style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(horizontal = 4.dp))
        if (library != null) EntryCard(e, library, store, ai, showAbbr = false)
        if (ai.notes.notes[e.id] == null && e.id !in ai.service.loading) {
            ExplanationBody(e, ai, showButton = true)
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** The library for composables that only get an entry (set once in the main tabs). */
val LocalLibrary = compositionLocalOf<Library?> { null }

@Composable
private fun FieldFilter(fields: Set<String>, onChange: (Set<String>) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    Box {
        Box(contentAlignment = Alignment.Center) {
            IconAction(AppIcons.Filter, "Filter by field", { open = true }, tint = if (fields.isEmpty()) cs.onSurfaceVariant else cs.primary, size = 46.dp)
            if (fields.isNotEmpty()) {
                Text(
                    "${fields.size}", style = MaterialTheme.typography.labelSmall, color = cs.onPrimary,
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 2.dp).clip(CircleShape).background(cs.primary).padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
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

/** Kept for screens that still use the old name. */
@Composable
internal fun SectionLabel(text: String) = SectionTitle(text)
