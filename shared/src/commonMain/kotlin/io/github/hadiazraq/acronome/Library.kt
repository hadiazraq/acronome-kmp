package io.github.hadiazraq.acronome

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** Port of Library.swift: abbreviation index, search, suggestions and reverse lookup. */
class Library private constructor(
    val entries: List<Entry>,
    private val keyIndex: Map<String, List<Int>>,
    private val exactIndex: Map<String, List<Int>>,
    private val adamTotals: Map<String, Int>,
    private val sortedKeys: List<String>,
) {
    val counts: Map<Source, Int> = entries.groupingBy { it.source }.eachCount()

    // "My entries" layer, kept apart from the base so it can change at runtime.
    var mine: List<Entry> = emptyList()
        private set
    private var mineKey: Map<String, List<Int>> = emptyMap()
    private var mineExact: Map<String, List<Int>> = emptyMap()

    /** Bumped whenever [mine] changes, so Compose screens can recompute search results. */
    var revision by mutableStateOf(0)
        private set

    fun setMine(items: List<MineEntry>) {
        val list = items.map {
            Entry(
                it.a, it.l, listOf(it.f ?: "gen_bio"), definition = it.d ?: "", german = it.de ?: "",
                source = Source.Mine, note = it.src ?: "", aiGenerated = it.ai ?: false,
            )
        }
        val key = HashMap<String, MutableList<Int>>()
        val exact = HashMap<String, MutableList<Int>>()
        for ((i, e) in list.withIndex()) index(e, i, key, exact)
        mine = list
        mineKey = key
        mineExact = exact
        revision++
    }

    fun entriesForKey(k: String): List<Entry> =
        (keyIndex[k] ?: emptyList()).map { entries[it] } + (mineKey[k] ?: emptyList()).map { mine[it] }

    fun exact(s: String): List<Entry> =
        (exactIndex[s] ?: emptyList()).map { entries[it] } + (mineExact[s] ?: emptyList()).map { mine[it] }

    fun randomCore(field: String?, excluding: Set<String>, count: Int): List<Entry> =
        entries.filter { it.source == Source.Core && (field == null || field in it.fields) && it.id !in excluding }
            .shuffled().take(count)

    fun sort(list: List<Entry>, query: String): List<Entry> =
        list.sortedWith { x, y ->
            if (x.source.rank != y.source.rank) return@sortedWith x.source.rank.compareTo(y.source.rank)
            val xe = x.abbr == query
            val ye = y.abbr == query
            if (xe != ye) return@sortedWith if (xe) -1 else 1
            if (x.count != y.count) return@sortedWith y.count.compareTo(x.count)
            x.long.compareTo(y.long, ignoreCase = true)
        }

    fun search(raw: String, sources: Set<Source> = Source.entries.toSet(), fields: Set<String> = emptySet()): List<Entry> {
        val q = raw.trim(' ', '\t')
        val k = norm(q)
        if (k.isEmpty()) return emptyList()
        var hits = entriesForKey(k).filter { it.source in sources }
        if (fields.isNotEmpty()) hits = hits.filter { e -> e.fields.any { it in fields } }
        return sort(hits, q)
    }

    /** Share of all MEDLINE definitions of this abbreviation that use this meaning (0…1). */
    fun share(e: Entry): Double {
        val tot = adamTotals[norm(e.abbr)] ?: 0
        return if (tot > 0) minOf(1.0, e.count.toDouble() / tot) else 0.0
    }

    private fun display(key: String): String = keyIndex[key]?.firstOrNull()?.let { entries[it].abbr } ?: key

    fun prefixMatches(raw: String, limit: Int = 24): List<String> {
        val k = norm(raw)
        if (k.isEmpty()) return emptyList()
        var lo = 0
        var hi = sortedKeys.size
        while (lo < hi) {
            val m = (lo + hi) / 2
            if (sortedKeys[m] < k) lo = m + 1 else hi = m
        }
        val out = ArrayList<String>()
        var i = lo
        while (i < sortedKeys.size && out.size < limit && sortedKeys[i].startsWith(k)) {
            if (sortedKeys[i] != k) out.add(display(sortedKeys[i]))
            i++
        }
        return out
    }

    fun fuzzy(raw: String, limit: Int = 12): List<String> {
        val k = norm(raw)
        if (k.length < 2) return emptyList()
        val out = ArrayList<String>()
        for (key in sortedKeys) {
            if (key != k && kotlin.math.abs(key.length - k.length) <= 1 && oneEdit(k, key)) {
                out.add(display(key))
                if (out.size >= limit) break
            }
        }
        return out
    }

    data class Reverse(val total: Int, val hits: List<Entry>)

    /** Full term (English or German) → abbreviations. */
    fun reverse(raw: String, limit: Int = 80): Reverse {
        val q = raw.lowercase().trim(' ', '\t')
        if (q.length < 3) return Reverse(0, emptyList())
        val words = q.split(' ', ',', ';', '/').filter { it.isNotEmpty() }
        val hits = ArrayList<Pair<Int, Entry>>()
        for (e in entries + mine) {
            if (!words.all { e.lowerLong.contains(it) || e.lowerGerman.contains(it) }) continue
            val germanParts = e.lowerGerman.split('(', ')').filter { it.isNotEmpty() }.map { it.trim(' ', '\t') }
            val exact = if (e.lowerLong == q || e.lowerGerman == q || germanParts.contains(q)) 0 else 1
            hits.add(exact to e)
        }
        val sorted = hits.sortedWith { a, b ->
            if (a.first != b.first) return@sortedWith a.first.compareTo(b.first)
            if (a.second.source.rank != b.second.source.rank) return@sortedWith a.second.source.rank.compareTo(b.second.source.rank)
            b.second.count.compareTo(a.second.count)
        }
        return Reverse(sorted.size, sorted.take(limit).map { it.second })
    }

    companion object {
        private val json = Json

        private fun rows(text: String): List<JsonArray> =
            json.parseToJsonElement(text).let { it as? JsonArray }?.mapNotNull { it as? JsonArray } ?: emptyList()

        private fun str(e: JsonElement?): String? = (e as? JsonPrimitive)?.takeIf { it.isString }?.content
        private fun strList(e: JsonElement?): List<String> = (e as? JsonArray)?.mapNotNull { str(it) } ?: emptyList()
        private fun int(e: JsonElement?): Int = (e as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull ?: 0

        /** Builds the library from the three JSON data files (core, adam, hgnc). */
        fun build(coreJson: String, adamJson: String, hgncJson: String): Library {
            val entries = ArrayList<Entry>(64_000)
            for (row in rows(coreJson)) {
                if (row.size < 5) continue
                val a = str(row[0]) ?: continue
                val l = str(row[1]) ?: continue
                entries.add(
                    Entry(a, l, strList(row[2]), definition = str(row[3]) ?: "", german = str(row[4]) ?: "", source = Source.Core),
                )
            }
            // Spelling variants of one meaning (tumour/tumor, -alpha/-α/-a, plurals) are merged.
            val senseIndex = HashMap<String, Int>()
            for ((i, e) in entries.withIndex()) senseIndex[senseKey(e.abbr, e.long)] = i

            val totals = HashMap<String, Int>()
            for (row in rows(adamJson)) {
                if (row.size < 5) continue
                val a = str(row[0]) ?: continue
                val l = str(row[1]) ?: continue
                val n = int(row[3])
                val k = norm(a)
                totals[k] = (totals[k] ?: 0) + n
                val sk = senseKey(a, l)
                val existing = senseIndex[sk]
                if (existing != null) {
                    entries[existing].count += n
                    continue
                }
                senseIndex[sk] = entries.size
                entries.add(Entry(a, l, strList(row[2]), source = Source.Adam, count = n, alts = strList(row[4])))
            }
            for (row in rows(hgncJson)) {
                if (row.size < 8) continue
                val a = str(row[0]) ?: continue
                val l = str(row[1]) ?: continue
                val g = GeneInfo(
                    kind = str(row[2]) ?: "", location = str(row[3]) ?: "", hgncId = str(row[4]) ?: "",
                    entrezId = str(row[5]) ?: "", group = str(row[7]) ?: "",
                )
                entries.add(Entry(a, l, listOf("gen"), source = Source.Hgnc, alts = strList(row[6]), gene = g))
            }

            val key = HashMap<String, MutableList<Int>>()
            val exact = HashMap<String, MutableList<Int>>()
            for ((i, e) in entries.withIndex()) index(e, i, key, exact)
            return Library(entries, key, exact, totals, key.keys.sorted())
        }

        private fun index(e: Entry, i: Int, key: MutableMap<String, MutableList<Int>>, exact: MutableMap<String, MutableList<Int>>) {
            val keys = LinkedHashSet<String>()
            keys.add(norm(e.abbr))
            for (a in e.alts) keys.add(norm(a))
            for (k in keys) if (k.isNotEmpty()) key.getOrPut(k) { ArrayList() }.add(i)
            val ex = ArrayList<String>()
            ex.add(e.abbr)
            if (e.source != Source.Hgnc) ex.addAll(e.alts)
            for (x in ex) exact.getOrPut(x) { ArrayList() }.add(i)
        }

        internal fun oneEdit(a: String, b: String): Boolean {
            var i = 0
            var j = 0
            var d = 0
            while (i < a.length && j < b.length) {
                if (a[i] == b[j]) { i++; j++; continue }
                d++
                if (d > 1) return false
                if (a.length > b.length) i++ else if (b.length > a.length) j++ else { i++; j++ }
            }
            return d + (a.length - i) + (b.length - j) <= 1
        }
    }
}
