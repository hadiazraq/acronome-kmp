package io.github.hadiazraq.acronome

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val GreenTint = Color(0xFF3FAE5A)
private val OrangeTint = Color(0xFFE8892B)

@Composable
fun ExpandScreen(library: Library, store: UserStore) {
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<ExpansionResult?>(null) }
    var working by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf<String?>(null) }
    val clipboard = rememberClipboard()
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    fun run() {
        focus.clearFocus()
        working = true
        scope.launch {
            result = withContext(Dispatchers.Default) { Expander.run(text, library) }
            working = false
            copied = null
        }
    }

    val input: @Composable () -> Unit = {
        InputCard(
            text, { text = it }, working,
            onPaste = { clipboard.paste()?.let { text = it } },
            onExample = { text = Expander.EXAMPLE },
            onExpand = ::run,
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 900.dp
        if (wide) {
            Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { ScreenTitle("Expand") }
                    item { SectionTitle("Paste an abstract, methods section or lecture notes") }
                    item { input() }
                    result?.let { r -> if (r.keys.isNotEmpty()) item { HighlightedText(r) } }
                }
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 14.dp)) {
                    glossary(result, store, library, clipboard, copied, { copied = it }, { result = it }, wide = true)
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(vertical = 14.dp)) {
                item { ScreenTitle("Expand") }
                item { SectionTitle("Text") }
                item { input() }
                glossary(result, store, library, clipboard, copied, { copied = it }, { result = it }, wide = false)
            }
        }
    }
}

@Composable
private fun InputCard(text: String, onChange: (String) -> Unit, working: Boolean, onPaste: () -> Unit, onExample: () -> Unit, onExpand: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    CardSurface(padding = 0.dp) {
        Box(Modifier.fillMaxWidth().padding(16.dp)) {
            if (text.isEmpty()) Text("Paste an abstract, methods section or lecture notes", color = cs.outline, style = MaterialTheme.typography.bodyLarge)
            BasicTextField(
                value = text, onValueChange = onChange, minLines = 6, maxLines = 8,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface),
                cursorBrush = SolidColor(cs.primary), modifier = Modifier.fillMaxWidth(),
            )
        }
        HairlineDivider(Modifier.padding(horizontal = 16.dp))
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PillButton("Paste", onPaste)
            PillButton("Example", onExample)
            Spacer(Modifier.weight(1f))
            PillButton(if (working) "…" else "Expand", onExpand, style = PillStyle.Filled, enabled = text.isNotBlank() && !working)
        }
    }
}

/** The pasted text with each abbreviation highlighted: green = defined in your text, teal = checked/yours/gene, orange = MEDLINE guess. */
@Composable
private fun HighlightedText(r: ExpansionResult) {
    val cs = MaterialTheme.colorScheme
    val teal = cs.primary.copy(alpha = 0.20f)
    val green = GreenTint.copy(alpha = 0.26f)
    val orange = OrangeTint.copy(alpha = 0.30f)
    val annotated = remember(r, teal) {
        buildAnnotatedString {
            append(r.text)
            for (t in r.tokens) {
                val src = r.chosen(t.key).entry?.source
                val color = when {
                    t.local -> green
                    src == Source.Adam -> orange
                    else -> teal
                }
                addStyle(SpanStyle(background = color), t.start, t.end)
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Legend(green, "Defined in your text")
            Legend(teal, "Checked list, your entries, genes")
            Legend(orange, "MEDLINE guess: check it")
        }
        CardSurface { Text(annotated, style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 28.sp)) }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.glossary(
    result: ExpansionResult?, store: UserStore, library: Library, clipboard: PlatformClipboard,
    copied: String?, setCopied: (String?) -> Unit, setResult: (ExpansionResult) -> Unit, wide: Boolean,
) {
    val r = result ?: return
    if (r.keys.isEmpty()) {
        item { Text("No abbreviations found.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 14.dp)) }
        return
    }
    item {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = if (wide) 0.dp else 14.dp)) {
            if (wide) Text("Glossary", style = MaterialTheme.typography.headlineSmall) else SectionTitle("${r.keys.size} abbreviations")
            if (wide) Text("  ${r.keys.size}", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.outline)
        }
        Spacer(Modifier.height(8.dp))
    }
    itemsIndexed(r.keys, key = { _, k -> k }) { i, k -> GlossaryRow(k, r, store, i, r.keys.size, setResult) }
    item {
        Column(Modifier.padding(top = 14.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ChipRow {
                PillButton("Copy glossary", { clipboard.copy(r.glossaryText()); setCopied("Glossary copied") })
                PillButton("Copy with first-use expansions", { clipboard.copy(r.expandedText()); setCopied("Text with first-use expansions copied") })
                PillButton("Add all to flashcards", {
                    store.addCards(r.keys.mapNotNull { r.chosen(it).entry })
                    r.keys.filter { r.defs[it] != null }.forEach { store.addLocalCard(it, r.chosen(it).long) }
                    setCopied("Added to flashcards")
                })
            }
            copied?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun GlossaryRow(k: String, r: ExpansionResult, store: UserStore, index: Int, count: Int, onResult: (ExpansionResult) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val c = r.chosen(k)
    val local = r.defs[k] != null
    val cardId = c.entry?.id ?: if (local) "mine:$k:${c.long}" else null
    var menu by remember { mutableStateOf(false) }
    val senses = r.senses[k].orEmpty()

    Column(Modifier.fillMaxWidth().clip(groupShape(index, count)).background(cs.card)) {
        if (index > 0) HairlineDivider(Modifier.padding(start = 16.dp))
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(k, style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = cs.primary))
                Spacer(Modifier.weight(1f))
                Text(
                    if (local) "In your text" else c.entry?.source?.label ?: "",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                )
                if (cardId != null) {
                    val has = store.hasCard(cardId)
                    IconAction(
                        if (has) AppIcons.StarFilled else AppIcons.Star, if (has) "Remove from flashcards" else "Add to flashcards",
                        { val e = c.entry; if (e != null) store.toggleCard(e) else store.addLocalCard(k, c.long) },
                        tint = if (has) cs.primary else cs.onSurfaceVariant, size = 36.dp,
                    )
                } else Spacer(Modifier.width(36.dp))
            }
            Box(Modifier.padding(end = 8.dp)) {
                if (!local && senses.size > 1) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, cs.outlineVariant, RoundedCornerShape(10.dp))
                            .clickable { menu = true }.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(c.long, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        AppIcon(AppIcons.ArrowUpDown, cs.onSurfaceVariant, 18.dp)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        for ((i, e) in senses.withIndex()) DropdownMenuItem(text = { Text(e.long) }, onClick = { onResult(r.withChoice(k, i)); menu = false })
                    }
                } else {
                    Text(c.long, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 4.dp))
                }
            }
        }
    }
}
