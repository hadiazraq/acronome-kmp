package io.github.hadiazraq.acronome

enum class Source(val key: String, val label: String, val longLabel: String, val rank: Int) {
    Core("core", "Checked", "Hand-checked list", 0),
    Mine("mine", "Mine", "My entries", 0),
    Hgnc("hgnc", "Human gene", "Human genes (HGNC)", 1),
    Adam("adam", "MEDLINE", "MEDLINE (ADAM)", 2),
}

val fieldNames: List<Pair<String, String>> = listOf(
    "mol" to "Molecular Biology & Biochemistry",
    "gen" to "Genetics & Genomics",
    "cell" to "Cell Biology",
    "neuro" to "Neuroscience",
    "imm" to "Immunology",
    "micro" to "Microbiology & Virology",
    "pharm" to "Pharmacology",
    "phys" to "Physiology & Endocrinology",
    "meth" to "Lab Methods",
    "img" to "Imaging & Electrophysiology",
    "stat" to "Statistics & Bioinformatics",
    "clin" to "Clinical & Psychiatry",
    "dent" to "Dentistry & Oral Biology",
    "eco" to "Ecology, Evolution & Development",
    "chem" to "Chemistry & Reagents",
    "gen_bio" to "Biomedical (Unclassified)",
)

fun fieldName(key: String): String = fieldNames.firstOrNull { it.first == key }?.second ?: key

data class GeneInfo(
    val kind: String, val location: String, val hgncId: String, val entrezId: String, val group: String,
)

class Entry(
    val abbr: String,
    val long: String,
    val fields: List<String>,
    val definition: String = "",
    val german: String = "",
    val source: Source,
    var count: Int = 0,
    val alts: List<String> = emptyList(),
    val gene: GeneInfo? = null,
    val note: String = "",
    val aiGenerated: Boolean = false,
) {
    val id: String = "${source.key}:$abbr:$long"
    val lowerLong: String = long.lowercase()
    val lowerGerman: String = german.lowercase()

    override fun equals(other: Any?) = other is Entry && other.id == id
    override fun hashCode() = id.hashCode()

    val geneSummary: String?
        get() {
            val g = gene ?: return null
            var s = if (g.kind == "pc") "Human protein-coding gene" else "Human non-coding RNA gene"
            if (g.location.isNotEmpty()) s += " · chromosome ${g.location}"
            if (g.group.isNotEmpty()) s += " · ${g.group}"
            return s
        }
}

object Links {
    private fun enc(s: String) = buildString {
        for (b in s.encodeToByteArray()) {
            val c = b.toInt() and 0xFF
            if (c.toChar().isLetterOrDigit() && c < 128 || c.toChar() in "-._~") append(c.toChar())
            else append('%').append(c.toString(16).uppercase().padStart(2, '0'))
        }
    }
    fun pubmed(e: Entry) = "https://pubmed.ncbi.nlm.nih.gov/?term=" + enc("\"${e.abbr}\" \"${e.long}\"")
    fun mesh(e: Entry) = "https://meshb.nlm.nih.gov/search?searchInField=allTerms&q=" + enc(e.long)
    fun hgnc(e: Entry) = e.gene?.let { "https://www.genenames.org/data/gene-symbol-report/#!/hgnc_id/HGNC:${it.hgncId}" }
    fun ncbiGene(e: Entry) = e.gene?.takeIf { it.entrezId.isNotEmpty() }?.let { "https://www.ncbi.nlm.nih.gov/gene/${it.entrezId}" }
}
