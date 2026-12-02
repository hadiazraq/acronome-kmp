package io.github.hadiazraq.acronome

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

/**
 * Spotlight-style lookup panel (port of QuickPanel.swift). Type to search, ↑/↓ to choose,
 * Enter copies "ABBR — meaning" and closes, Ctrl+Enter shows it in the main window, Ctrl+E asks the
 * AI assistant, Esc closes. [resetToken] changes each time the panel is shown, to clear it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickPanel(state: AppState, resetToken: Int, onClose: () -> Unit, onOpenMain: (LookupRequest?) -> Unit) {
    val library = state.library
    val store = state.store
    val ai = state.ai
    val clipboard = rememberClipboard()
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val listState = rememberLazyListState()

    var query by remember(resetToken) { mutableStateOf("") }
    var selection by remember(resetToken) { mutableStateOf(0) }
    val trimmed = query.trim()
    val results = remember(trimmed, library, library?.revision) {
        if (library == null || trimmed.isEmpty()) emptyList() else library.search(trimmed)
    }
    val sel = if (results.isEmpty()) -1 else selection.coerceIn(0, results.lastIndex)
    val selected = results.getOrNull(sel)

    LaunchedEffect(resetToken) { runCatching { focus.requestFocus() } }
    LaunchedEffect(trimmed) { selection = 0 }
    LaunchedEffect(sel) { if (sel >= 0) listState.animateScrollToItem(sel) }

    fun copyAndClose(e: Entry) {
        clipboard.copy("${e.abbr} — ${e.long}")
        store.pushRecent(trimmed)
        onClose()
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).onPreviewKeyEvent { ev ->
            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val ctrl = ev.isCtrlPressed || ev.isMetaPressed
            val enter = ev.key == Key.Enter || ev.key == Key.NumPadEnter
            when {
                ev.key == Key.Escape -> { onClose(); true }
                ev.key == Key.DirectionDown -> { if (results.isNotEmpty()) selection = min(results.lastIndex, sel + 1); true }
                ev.key == Key.DirectionUp -> { if (results.isNotEmpty()) selection = max(0, sel - 1); true }
                enter && ctrl -> { onOpenMain(LookupRequest(trimmed, term = false, entry = selected)); true }
                enter -> { selected?.let { copyAndClose(it) }; true }
                ctrl && ev.key == Key.E -> { selected?.let { e -> scope.launch { ai.service.explain(e) } }; true }
                ctrl && ev.key == Key.O -> { onOpenMain(null); true }
                else -> false
            }
        },
    ) {
        // Search bar
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("⌕", fontSize = 26.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(10.dp))
            TextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("Abbreviation", fontSize = 20.sp) },
                textStyle = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
            if (query.isNotEmpty()) TextButton(onClick = { query = ""; runCatching { focus.requestFocus() } }) { Text("Clear") }
        }
        HorizontalDivider()

        // Middle: results and detail
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                library == null -> Text("Loading abbreviations…", Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.onSurfaceVariant)
                trimmed.isEmpty() -> EmptyHint(store.recent) { query = it }
                results.isEmpty() -> NoMatch(library, trimmed, state, onPick = { query = it }, onTerm = { onOpenMain(LookupRequest(trimmed, term = true)) })
                else -> Row(Modifier.fillMaxSize()) {
                    LazyColumn(Modifier.width(300.dp).fillMaxHeight().padding(8.dp), state = listState, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        itemsIndexed(results, key = { _, e -> e.id }) { i, e ->
                            ResultRow(e, selected = i == sel, onClick = { selection = i }, onDoubleClick = { copyAndClose(e) })
                        }
                    }
                    VerticalDivider()
                    if (selected != null) Detail(selected, ai, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
        HorizontalDivider()

        // Footer
        Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (results.isNotEmpty()) {
                Text(
                    if (results.size == 1) "1 meaning" else "${results.size} meanings",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.weight(1f))
            val hints = if (selected != null) "Enter  Copy      Ctrl+E  Ask ${ai.settings.assistantName}      Ctrl+Enter  Show in Acronome      Esc  Close"
            else "Esc  Close      Ctrl+O  Open Acronome"
            Text(hints, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Spacer(Modifier.width(12.dp))
            OutlinedButton(onClick = { onOpenMain(null) }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp), modifier = Modifier.height(30.dp)) {
                Text("Open Acronome", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ResultRow(e: Entry, selected: Boolean, onClick: () -> Unit, onDoubleClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(bg)
            .combinedClickable(onClick = onClick, onDoubleClick = onDoubleClick).padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(e.abbr, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f), maxLines = 1)
            Text(e.source.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(e.long, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
    }
}

@Composable
private fun Detail(e: Entry, ai: AiKit, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(e.abbr, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(e.long, style = MaterialTheme.typography.titleLarge)
        Text(e.source.longLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        @Composable fun section(title: String, body: String) { if (body.isNotEmpty()) Column { SectionLabel(title); Text(body) } }
        section("Definition", e.definition)
        section("Gene", e.geneSummary ?: "")
        section("German", e.german)
        section("Fields", e.fields.filter { it != "gen_bio" }.joinToString(", ", transform = ::fieldName))
        section("Also written", e.alts.joinToString(", "))
        section("Note", e.note)
        ExplanationSection(e, ai)
    }
}

@Composable
private fun EmptyHint(recent: List<String>, onPick: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("Type or paste an abbreviation", style = MaterialTheme.typography.titleMedium)
        Text("Case, hyphens and Greek letters don’t matter.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (recent.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in recent.take(6)) OutlinedButton(onClick = { onPick(r) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp), modifier = Modifier.height(30.dp)) {
                    Text(r, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun NoMatch(library: Library, q: String, state: AppState, onPick: (String) -> Unit, onTerm: () -> Unit) {
    val near = remember(q) { library.prefixMatches(q, 8) }
    val fuzzy = remember(q) { library.fuzzy(q, 6).filter { it !in near } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("No match for “$q”", style = MaterialTheme.typography.titleMedium)
        if (near.isNotEmpty() || fuzzy.isNotEmpty()) {
            Text(if (near.isEmpty()) "Did you mean:" else "Starting with “$q”:", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (s in (near + fuzzy).take(8)) OutlinedButton(onClick = { onPick(s) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp), modifier = Modifier.height(30.dp)) {
                    Text(s, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        AskAssistant(q, state.ai, state.store)
        OutlinedButton(onClick = onTerm) { Text("Search as a full term") }
    }
}
