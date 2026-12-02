package io.github.hadiazraq.acronome

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.random.Random
import kotlin.time.Clock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class MineEntry(
    val id: String,
    val a: String,
    val l: String,
    val f: String? = null,
    val d: String? = null,
    val de: String? = null,
    val src: String? = null,
    val t: Double? = null,
    val ai: Boolean? = null,
) {
    companion object {
        fun blank(abbr: String = "", now: Double = nowMs()): MineEntry =
            MineEntry(id = "m" + Random.nextLong().toULong().toString(16).padStart(8, '0').take(8), a = abbr, l = "", f = "gen_bio", t = now)
    }
}

@Serializable
data class Card(
    val a: String,
    val l: String,
    val d: String? = null,
    val de: String? = null,
    val f: List<String>? = null,
    val box: Int,
    val due: Double, // ms since 1970, same format as the web version's backups
)

/** File format shared with the Swift apps and the Acronome web page's backup JSON. */
@Serializable
data class Backup(
    val app: String? = null,
    val v: Int? = null,
    val mine: List<MineEntry> = emptyList(),
    val cards: Map<String, Card>? = null,
    val recent: List<String>? = null,
)

/** Where the store keeps its JSON. Implemented per platform (a file on Android and desktop). */
interface StateStorage {
    fun read(): String?
    fun write(text: String)
}

class MemoryStorage(var text: String? = null) : StateStorage {
    override fun read() = text
    override fun write(text: String) { this.text = text }
}

fun nowMs(): Double = Clock.System.now().toEpochMilliseconds().toDouble()

/** Port of UserStore.swift: My Entries, flashcards (Leitner boxes) and recent searches. */
class UserStore(private val storage: StateStorage, private val now: () -> Double = ::nowMs) {
    var mine by mutableStateOf<List<MineEntry>>(emptyList()); private set
    var cards by mutableStateOf<Map<String, Card>>(emptyMap()); private set
    var recent by mutableStateOf<List<String>>(emptyList()); private set

    init {
        storage.read()?.let { text ->
            runCatching { json.decodeFromString<Backup>(text) }.getOrNull()?.let { b ->
                mine = b.mine
                cards = b.cards ?: emptyMap()
                recent = b.recent ?: emptyList()
            }
        }
    }

    private fun save() {
        storage.write(json.encodeToString(Backup(app = "acronome", v = 1, mine = mine, cards = cards, recent = recent)))
    }

    // Flashcards

    fun hasCard(id: String) = id in cards

    private fun makeCard(e: Entry): Card {
        val d = if (e.definition.isEmpty()) (if (e.source == Source.Hgnc) e.geneSummary else null) else e.definition
        return Card(e.abbr, e.long, d, e.german.ifEmpty { null }, e.fields, box = 1, due = 0.0)
    }

    fun toggleCard(e: Entry) {
        cards = if (e.id in cards) cards - e.id else cards + (e.id to makeCard(e))
        save()
    }

    fun addCards(list: List<Entry>): Int {
        var n = 0
        val next = cards.toMutableMap()
        for (e in list) if (e.id !in next) { next[e.id] = makeCard(e); n++ }
        if (n > 0) { cards = next; save() }
        return n
    }

    /** A card for an abbreviation defined in a pasted text (not in the library). */
    fun addLocalCard(abbr: String, long: String): Boolean {
        val id = "mine:$abbr:$long"
        if (id in cards) return false
        cards = cards + (id to Card(abbr, long, "Defined in a pasted text", null, listOf("gen_bio"), 1, 0.0))
        save()
        return true
    }

    fun removeCard(id: String) { cards = cards - id; save() }

    val dueIds: List<String>
        get() {
            val t = now()
            return cards.filter { it.value.due <= t }.entries
                .sortedWith(compareBy({ it.value.box }, { it.value.due }, { it.key }))
                .map { it.key }
        }

    /** 1 again · 2 hard · 3 good · 4 easy (Leitner boxes 1–6). */
    fun grade(id: String, g: Int) {
        val c = cards[id] ?: return
        val day = 86_400_000.0
        val t = now()
        val next = when (g) {
            1 -> c.copy(box = 1, due = t + 10 * 60_000)
            2 -> c.copy(due = t + maxOf(0.5, INTERVALS[c.box] / 2) * day)
            else -> {
                val box = minOf(6, c.box + if (g == 4) 2 else 1)
                c.copy(box = box, due = t + INTERVALS[box] * day)
            }
        }
        cards = cards + (id to next)
        save()
    }

    fun makeAllDue() { cards = cards.mapValues { it.value.copy(due = 0.0) }; save() }

    // My entries

    private fun cardId(a: String, l: String) = "mine:$a:$l"

    fun upsertMine(m: MineEntry, addCard: Boolean) {
        val newId = cardId(m.a, m.l)
        val i = mine.indexOfFirst { it.id == m.id }
        if (i >= 0) {
            val old = mine[i]
            mine = mine.toMutableList().also { it[i] = m }
            val oldId = cardId(old.a, old.l)
            val c = cards[oldId]
            if (oldId != newId && c != null) {
                cards = cards - oldId + (newId to Card(m.a, m.l, m.d, m.de, listOf(m.f ?: "gen_bio"), c.box, c.due))
            }
        } else {
            mine = listOf(m) + mine
            if (addCard) cards = cards + (newId to Card(m.a, m.l, m.d, m.de, listOf(m.f ?: "gen_bio"), 1, 0.0))
        }
        save()
    }

    fun deleteMine(ids: Set<String>) { mine = mine.filter { it.id !in ids }; save() }

    fun pushRecent(q: String) {
        val t = q.trim(' ', '\t')
        if (t.isEmpty()) return
        recent = (listOf(t) + recent.filter { norm(it) != norm(t) }).take(20)
        save()
    }

    // Backup

    fun exportData(): String = prettyJson.encodeToString(Backup(app = "acronome", v = 1, mine = mine, cards = cards))

    /** Merges a backup (from this app or the web version). Returns the number of new entries. */
    fun importData(text: String): Int {
        val b = json.decodeFromString<Backup>(text)
        val known = mine.map { it.id }.toSet()
        val fresh = b.mine.filter { it.id !in known }
        mine = mine + fresh
        cards = cards + (b.cards ?: emptyMap())
        save()
        return fresh.size
    }

    companion object {
        val INTERVALS = doubleArrayOf(0.0, 0.0, 1.0, 3.0, 7.0, 16.0, 35.0) // days, indexed by box 1…6
        private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
        private val prettyJson = Json { ignoreUnknownKeys = true; explicitNulls = false; prettyPrint = true }
    }
}
