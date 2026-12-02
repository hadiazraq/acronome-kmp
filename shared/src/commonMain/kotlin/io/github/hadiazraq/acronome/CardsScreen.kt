package io.github.hadiazraq.acronome

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun CardsScreen(library: Library, store: UserStore) {
    var revealed by remember { mutableStateOf(false) }
    val due = store.dueIds
    val id = due.firstOrNull()
    val card = id?.let { store.cards[it] }

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Cards", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.align(Alignment.Start))
        if (id != null && card != null) {
            Text("${due.size} due · ${store.cards.size} total", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            CardFace(card, revealed) { revealed = true }
            if (revealed) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    for ((label, g, color) in listOf(
                        Triple("Again", 1, Color(0xFFB91C1C)), Triple("Hard", 2, Color(0xFFC2410C)),
                        Triple("Good", 3, Color(0xFF15803D)), Triple("Easy", 4, Color(0xFF1D4ED8)),
                    )) {
                        Button(
                            onClick = { store.grade(id, g); revealed = false },
                            colors = ButtonDefaults.buttonColors(containerColor = color),
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            modifier = Modifier.weight(1f),
                        ) { Text(label) }
                    }
                }
            } else {
                Button(onClick = { revealed = true }) { Text("Show answer") }
            }
        } else {
            Spacer(Modifier.height(24.dp))
            Text(if (store.cards.isEmpty()) "No flashcards yet" else "All done for now", style = MaterialTheme.typography.titleLarge)
            Text(
                if (store.cards.isEmpty()) "Add cards from an abbreviation’s detail page, or start with a set of hand-checked ones."
                else "Come back later, or review everything again.",
                textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = { store.addCards(library.randomCore(null, store.cards.keys, 10)) }) { Text("Add 10 hand-checked abbreviations") }
            if (store.cards.isNotEmpty()) OutlinedButton(onClick = { store.makeAllDue() }) { Text("Review all again") }
        }
    }
}

@Composable
private fun CardFace(c: Card, revealed: Boolean, onReveal: () -> Unit) {
    Card(Modifier.fillMaxWidth().heightIn(min = 240.dp).clickable(onClick = onReveal), shape = RoundedCornerShape(24.dp)) {
        Column(
            Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            Text(c.a, fontSize = 44.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            if (revealed) {
                HorizontalDivider()
                Text(c.l, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                c.d?.takeIf { it.isNotEmpty() }?.let { Text(it, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                c.de?.takeIf { it.isNotEmpty() }?.let { Text("German: $it", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                val f = c.f.orEmpty().filter { it != "gen_bio" }.take(2).map(::fieldName)
                if (f.isNotEmpty()) Text(f.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
