package io.github.hadiazraq.acronome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Again = Color(0xFFE5534B)
private val Hard = Color(0xFFEE8F3A)
private val Good = Color(0xFF4FB26A)
private val Easy = Color(0xFF3B82F6)

@Composable
fun CardsScreen(library: Library, store: UserStore) {
    var revealed by remember { mutableStateOf(false) }
    val due = store.dueIds
    val id = due.firstOrNull()
    val card = id?.let { store.cards[it] }
    val cs = MaterialTheme.colorScheme

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        ScreenTitle("Cards")
        if (id != null && card != null) {
            Text(
                "${due.size} due · ${store.cards.size} total", style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
            CardFace(card, revealed) { revealed = true }
            if (revealed) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for ((label, g, color) in listOf(Triple("Again", 1, Again), Triple("Hard", 2, Hard), Triple("Good", 3, Good), Triple("Easy", 4, Easy))) {
                        Box(
                            Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(26.dp)).background(color)
                                .clickable { store.grade(id, g); revealed = false },
                            contentAlignment = Alignment.Center,
                        ) { Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White) }
                    }
                }
            } else {
                PillButton("Show answer", { revealed = true }, Modifier.align(Alignment.CenterHorizontally), style = PillStyle.Filled, height = 48.dp)
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(top = 36.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AppIcon(if (store.cards.isEmpty()) AppIcons.Cards else AppIcons.Check, cs.outline, 52.dp)
                Text(if (store.cards.isEmpty()) "No flashcards yet" else "All done for now", style = MaterialTheme.typography.titleLarge)
                Text(
                    if (store.cards.isEmpty()) "Add cards from an abbreviation’s star icon, or start with a set of hand-checked ones."
                    else "Come back later, or review everything again.",
                    textAlign = TextAlign.Center, color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                PillButton("Add 10 hand-checked abbreviations", { store.addCards(library.randomCore(null, store.cards.keys, 10)) }, style = PillStyle.Filled)
                if (store.cards.isNotEmpty()) PillButton("Review all again", { store.makeAllDue() })
            }
        }
    }
}

@Composable
private fun CardFace(c: Card, revealed: Boolean, onReveal: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().heightIn(min = 250.dp).clip(RoundedCornerShape(24.dp)).background(cs.card)
            .clickable(onClick = onReveal).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Text(c.a, fontSize = 46.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (revealed) {
            HairlineDivider()
            Text(c.l, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            c.d?.takeIf { it.isNotEmpty() }?.let { Text(it, textAlign = TextAlign.Center, color = cs.onSurfaceVariant) }
            c.de?.takeIf { it.isNotEmpty() }?.let { GermanRow(it) }
            val f = c.f.orEmpty().filter { it != "gen_bio" }.take(2).map(::fieldName)
            if (f.isNotEmpty()) ChipRow { f.forEach { FieldChip(it) } }
        }
    }
}
