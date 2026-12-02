package io.github.hadiazraq.acronome

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

data class ExpandToken(val start: Int, val end: Int, val key: String, val local: Boolean)

/** Port of ExpansionResult in Expander.swift. Offsets are UTF-16 units, the same as Kotlin strings. */
class ExpansionResult(
    val text: String,
    val tokens: List<ExpandToken>,
    val defs: Map<String, String>,        // defined in the text itself
    val senses: Map<String, List<Entry>>,
    val choice: Map<String, Int> = emptyMap(),
) {
    val keys: List<String> = tokens.map { it.key }.toSet().sortedWith(String.CASE_INSENSITIVE_ORDER)

    class Chosen(val long: String, val entry: Entry?)

    fun chosen(k: String): Chosen {
        defs[k]?.let { return Chosen(it, null) }
        val s = senses[k]
        if (s.isNullOrEmpty()) return Chosen(k, null)
        val e = s[min(choice[k] ?: 0, s.size - 1)]
        return Chosen(e.long, e)
    }

    fun withChoice(k: String, i: Int) = ExpansionResult(text, tokens, defs, senses, choice + (k to i))

    fun glossaryText(): String = keys.joinToString("\n") { "$it — ${chosen(it).long}" }

    /** APA style: spell each abbreviation out at its first use, e.g. "long-term potentiation (LTP)". */
    fun expandedText(): String {
        val out = StringBuilder()
        var pos = 0
        val done = defs.keys.toMutableSet()
        for (t in tokens) {
            out.append(text, pos, t.start)
            val orig = text.substring(t.start, t.end)
            if (t.key in done) out.append(orig)
            else {
                done.add(t.key)
                out.append("${chosen(t.key).long} ($orig)")
            }
            pos = t.end
        }
        out.append(text, pos, text.length)
        return out.toString()
    }
}

/** Port of Expander.swift: finds abbreviations in a text and picks the most plausible meaning of each. */
object Expander {
    const val EXAMPLE = "Long-term potentiation (LTP) at Schaffer collateral–CA1 synapses requires NMDAR activation and CaMKII autophosphorylation. In acute slices from P21 mice, BDNF–TrkB signalling enhanced LTP, whereas siRNA knockdown of CREB abolished it. Western blot (WB) and RT-qPCR showed reduced Arc mRNA. EEG recordings revealed increased theta PSD, and RQA of the LFP indicated higher DET. GFAP immunoreactivity and ROS levels were unchanged; data are mean ± SEM, analysed by two-way ANOVA with FDR correction."

    private val tokenRegex = Regex("""[A-Za-z0-9α-ωΑ-Ω][A-Za-z0-9α-ωΑ-Ω\-/′'+.]*[A-Za-z0-9α-ωΑ-Ω+]|[A-Za-zα-ω]""")
    private val defRegex = Regex("""\(([^()]{1,14})\)""")
    private val sepRegex = Regex("""[;,]\s""")
    private val stop = setOf("with", "from", "that", "this", "into", "type", "factor", "protein", "cell", "cells", "acid", "human", "test", "analysis")

    private fun Char.alnum() = isLetter() || isDigit()
    private fun String.trimSpaces() = trim(' ', '\t')

    fun run(text: String, library: Library): ExpansionResult {
        val defs = findDefs(text)
        val tokens = ArrayList<ExpandToken>()
        val senses = LinkedHashMap<String, List<Entry>>()
        for (m in tokenRegex.findAll(text)) {
            var t = m.value
            var start = m.range.first
            var end = m.range.last + 1
            if (defs[t] != null) {
                tokens.add(ExpandToken(start, end, t, local = true))
                continue
            }
            var found = senses[t] ?: lookup(t, library)
            if (found == null && '-' in t) {
                val head = t.split('-').firstOrNull { it.isNotEmpty() }
                if (head != null && head.length >= 2) {
                    val s = lookup(head, library)
                    if (s != null) {
                        found = s
                        t = head
                        end = start + head.length
                    }
                }
            }
            if (found == null) continue
            if (senses[t] == null) senses[t] = found
            tokens.add(ExpandToken(start, end, t, local = false))
        }
        return disambiguate(ExpansionResult(text, tokens, defs, senses))
    }

    /** Schwartz & Hearst (2003): "long form (SF)" definitions inside the text. */
    fun findDefs(text: String): Map<String, String> {
        val defs = LinkedHashMap<String, String>()
        for (m in defRegex.findAll(text)) {
            var sf = m.groupValues[1].trimSpaces()
            sepRegex.find(sf)?.let { sf = sf.substring(0, it.range.first) }
            if (sf.length < 2 || sf.split(' ').count { it.isNotEmpty() } > 2 || sf.none { it.isLetter() }) continue
            val first = sf.first()
            if (!(first.isLetter() || first.isDigit())) continue
            val loc = m.range.first
            val start = max(0, loc - 250)
            val before = text.substring(start, loc).trim()
            val words = before.split(Regex("\\s+")).filter { it.isNotEmpty() }
            val maxW = min(sf.length + 5, sf.length * 2)
            val cand = words.takeLast(maxW).joinToString(" ")
            val lf = bestLF(sf, cand)
            if (lf != null && lf.length > sf.length && defs[sf] == null) {
                defs[sf] = lf.dropWhile { !it.isLetter() && !it.isDigit() }
            }
        }
        return defs
    }

    fun bestLF(sf: String, lf: String): String? {
        val sArr = sf.lowercase().toList()
        val lArr = lf.lowercase().toList()
        val orig = lf.toList()
        if (lArr.size != orig.size || lArr.isEmpty()) return null
        var s = sArr.size - 1
        var l = lArr.size - 1
        while (s >= 0) {
            val c = sArr[s]
            if (!c.alnum()) { s--; continue }
            while ((l >= 0 && lArr[l] != c) || (s == 0 && l > 0 && lArr[l - 1].alnum())) l--
            if (l < 0) return null
            l--
            s--
        }
        var start = 0
        var i = l
        while (i >= 0) {
            if (lArr[i] == ' ') { start = i + 1; break }
            i--
        }
        return orig.subList(start, orig.size).joinToString("").trimSpaces()
    }

    fun looksAbbr(t: String): Boolean {
        if (t.length < 2) return false
        val ups = t.count { it.isUpperCase() }
        if (ups >= 2) return true
        if (t.first().isLowerCase() && ups > 0) return true                     // mRNA, cAMP
        if (t.any { it.isLetter() } && t.any { it.isDigit() }) return true      // CA1
        if (t.any { it.code in 0x391..0x3C9 }) return true
        return false
    }

    fun lookup(t: String, lib: Library): List<Entry>? {
        var ex = lib.exact(t)
        val curated = ex.any { it.source == Source.Core || it.source == Source.Mine }
        if (!looksAbbr(t) && !curated) return null
        if (ex.isEmpty()) ex = lib.entriesForKey(norm(t)).filter { it.source != Source.Hgnc }
        if (ex.isEmpty() && t.endsWith("s") && t.length > 2) {       // plurals: SNPs, GPCRs
            val b = t.dropLast(1)
            ex = lib.exact(b)
            if (ex.isEmpty() && looksAbbr(b)) ex = lib.entriesForKey(norm(b)).filter { it.source != Source.Hgnc }
        }
        return if (ex.isEmpty()) null else lib.sort(ex, t)
    }

    /** Picks the most plausible meaning from the document's other abbreviations and words. */
    fun disambiguate(r: ExpansionResult): ExpansionResult {
        val profile = HashMap<String, Int>()
        for ((_, s) in r.senses) {
            val cur = s.filter { it.source == Source.Core || it.source == Source.Mine }
            if (cur.size == 1) for (f in cur[0].fields) profile[f] = (profile[f] ?: 0) + 1
        }
        val low = r.text.lowercase()
        val choice = HashMap<String, Int>()
        for ((k, s) in r.senses) {
            if (s.size <= 1) continue
            var best = 0
            var bestScore = Double.NEGATIVE_INFINITY
            for ((i, x) in s.withIndex()) {
                var sc = when (x.source) {
                    Source.Core, Source.Mine -> 3.0
                    Source.Hgnc -> 1.0
                    Source.Adam -> log10(max(x.count, 1).toDouble()) / 2
                }
                sc += x.fields.sumOf { min(3, profile[it] ?: 0).toDouble() * 0.6 }
                val words = x.lowerLong.split(Regex("[^\\p{L}]+")).filter { it.length >= 4 && it !in stop }
                sc += words.count { low.contains(it) } * 1.5
                if (sc > bestScore) { bestScore = sc; best = i }
            }
            choice[k] = best
        }
        return ExpansionResult(r.text, r.tokens, r.defs, r.senses, choice)
    }
}
