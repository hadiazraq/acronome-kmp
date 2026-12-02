package io.github.hadiazraq.acronome

/** NFKD-decompose, lowercase and strip combining marks. Platform-specific (java.text.Normalizer). */
internal expect fun foldDiacritics(s: String): String

private val greekMap: Map<Char, String> = mapOf(
    'α' to "a", 'β' to "b", 'γ' to "g", 'δ' to "d", 'ε' to "e", 'ζ' to "z", 'η' to "h", 'θ' to "th", 'ι' to "i",
    'κ' to "k", 'λ' to "l", 'μ' to "m", 'ν' to "n", 'ξ' to "x", 'π' to "p", 'ρ' to "r", 'σ' to "s", 'ς' to "s",
    'τ' to "t", 'υ' to "u", 'φ' to "f", 'χ' to "ch", 'ψ' to "ps", 'ω' to "w",
)

private fun asciiAlnum(s: String): String =
    buildString { for (c in s) if (c in 'a'..'z' || c in '0'..'9') append(c) }

/** Case-, hyphen- and Greek-insensitive key: "TNF-α", "TNFa", "tnf alpha" → "tnfa". */
fun norm(s: String): String {
    val folded = foldDiacritics(s)
    var out = buildString { for (ch in folded) append(greekMap[ch] ?: ch.toString()) }
    for ((w, r) in listOf("alpha" to "a", "beta" to "b", "gamma" to "g", "delta" to "d", "kappa" to "k")) {
        out = out.replace(w, r)
    }
    return asciiAlnum(out)
}

fun senseKey(abbr: String, long: String): String {
    var l = long.lowercase().replace("our", "or").replace("alfa", "alpha").replace("ae", "e").replace("oe", "e")
    l = norm(l)
    if (l.endsWith("s")) l = l.dropLast(1)
    return norm(abbr) + "|" + l
}
