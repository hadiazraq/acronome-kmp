package io.github.hadiazraq.acronome

import androidx.compose.foundation.ExperimentalFoundationApi
import kotlin.math.roundToInt
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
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

    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().background(cs.card).onPreviewKeyEvent { ev ->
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
        Row(Modifier.fillMaxWidth().height(62.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(AppIcons.Search, cs.onSurfaceVariant, 24.dp)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) Text("Abbreviation", color = cs.outline, fontSize = 24.sp)
                BasicTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    textStyle = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, color = cs.onSurface),
                    cursorBrush = SolidColor(cs.primary), modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            if (query.isNotEmpty()) IconAction(AppIcons.Close, "Clear", { query = ""; runCatching { focus.requestFocus() } }, size = 36.dp, tint = cs.outline)
        }
        HairlineDivider()

        // Middle: results and detail
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                library == null -> Text("Loading abbreviations…", Modifier.align(Alignment.Center), color = cs.onSurfaceVariant)
                trimmed.isEmpty() -> EmptyHint(store.recent) { query = it }
                results.isEmpty() -> NoMatch(library, trimmed, state, onPick = { query = it }, onTerm = { onOpenMain(LookupRequest(trimmed, term = true)) })
                else -> Row(Modifier.fillMaxSize()) {
                    LazyColumn(Modifier.width(300.dp).fillMaxHeight().padding(8.dp), state = listState, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        itemsIndexed(results, key = { _, e -> e.id }) { i, e ->
                            ResultRow(e, selected = i == sel, onClick = { selection = i }, onDoubleClick = { copyAndClose(e) })
                        }
                    }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(cs.hairline))
                    if (selected != null) Detail(selected, library, store, ai, onCopy = { copyAndClose(it) }, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
        HairlineDivider()

        // Footer
        Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (results.isNotEmpty()) {
                Text(if (results.size == 1) "1 meaning" else "${results.size} meanings", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Spacer(Modifier.weight(1f))
            if (selected != null) {
                Hint("Enter", "Copy"); Hint("Ctrl+E", "Ask ${ai.settings.assistantName}"); Hint("Ctrl+Enter", "Show in Acronome"); Hint("Esc", "Close")
            } else {
                Hint("Esc", "Close"); Hint("Ctrl+O", "Open Acronome")
            }
            PillButton("Open Acronome", { onOpenMain(null) }, style = PillStyle.Outline, height = 30.dp)
        }
    }
}

@Composable
private fun Hint(key: String, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        KeyCap(key)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ResultRow(e: Entry, selected: Boolean, onClick: () -> Unit, onDoubleClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg = if (selected) cs.primary else Color.Transparent
    val fg = if (selected) cs.onPrimary else cs.onSurface
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(bg)
            .combinedClickable(onClick = onClick, onDoubleClick = onDoubleClick).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(e.abbr, Modifier.width(84.dp), style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace, color = fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(e.long, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = fg, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Big abbreviation, bold meaning, definition, German line, one grey meta line with links, and the actions. */
@Composable
private fun Detail(e: Entry, library: Library, store: UserStore, ai: AiKit, onCopy: (Entry) -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val uri = LocalUriHandler.current
    val clipboard = rememberClipboard()
    var copiedFull by remember(e) { mutableStateOf(false) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 26.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(e.abbr, style = MaterialTheme.typography.displaySmall)
        Text(e.long, style = MaterialTheme.typography.titleLarge)
        if (e.definition.isNotEmpty()) Text(e.definition, style = MaterialTheme.typography.bodyLarge)
        e.geneSummary?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        if (e.german.isNotEmpty()) GermanRow(e.german)
        val share = library.share(e)
        val meta = buildList {
            add(e.source.label)
            val f = e.fields.filter { it != "gen_bio" }.map(::fieldName)
            if (f.isNotEmpty()) add(f.joinToString(", "))
            if (e.count > 0) add("${formatCount(e.count)}× in MEDLINE" + if (share > 0) " (${(share * 100).roundToInt()} %)" else "")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
            LinkText("MeSH") { uri.openUri(Links.mesh(e)) }
            LinkText("PubMed") { uri.openUri(Links.pubmed(e)) }
            Links.hgnc(e)?.let { u -> LinkText("HGNC") { uri.openUri(u) } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(if (copiedFull) "Copied" else "Copy full form", { clipboard.copy(e.long); copiedFull = true }, icon = if (copiedFull) AppIcons.Check else AppIcons.Copy, height = 34.dp)
            val has = store.hasCard(e.id)
            PillButton(if (has) "In flashcards" else "Add to flashcards", { store.toggleCard(e) }, icon = if (has) AppIcons.StarFilled else AppIcons.Star, height = 34.dp)
        }
        ExplanationBody(e, ai, showButton = true)
    }
}

@Composable
private fun EmptyHint(recent: List<String>, onPick: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        AppIcon(AppIcons.Search, cs.outline, 38.dp)
        Spacer(Modifier.height(10.dp))
        Text("Type or paste an abbreviation", style = MaterialTheme.typography.titleLarge)
        Text("Case, hyphens and Greek letters don’t matter.", color = cs.onSurfaceVariant)
        if (recent.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            ChipRow(Modifier.widthIn(max = 560.dp)) {
                for (r in recent.take(8)) Text(
                    r, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium),
                    modifier = Modifier.clip(CircleShape).background(cs.surfaceContainerHigh).clickable { onPick(r) }.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun NoMatch(library: Library, q: String, state: AppState, onPick: (String) -> Unit, onTerm: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val near = remember(q) { library.prefixMatches(q, 8) }
    val fuzzy = remember(q) { library.fuzzy(q, 6).filter { it !in near } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("No match for “$q”", style = MaterialTheme.typography.titleLarge)
        if (near.isNotEmpty() || fuzzy.isNotEmpty()) {
            Text(if (near.isEmpty()) "Did you mean:" else "Starting with “$q”:", color = cs.onSurfaceVariant)
            ChipRow {
                for (s in (near + fuzzy).take(10)) Text(
                    s, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium),
                    modifier = Modifier.clip(CircleShape).background(cs.surfaceContainerHigh).clickable { onPick(s) }.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        AskAssistant(q, state.ai, state.store)
        PillButton("Search as a full term", onTerm, style = PillStyle.Outline, height = 34.dp)
    }
}
