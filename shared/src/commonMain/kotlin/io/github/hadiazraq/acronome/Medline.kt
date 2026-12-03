package io.github.hadiazraq.acronome

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/**
 * The MEDLINE layer: abbreviations mined from MEDLINE by ADAM (Zhou, Torvik & Smalheiser 2006,
 * https://doi.org/10.1093/bioinformatics/btl480), distributed under the GNU GPL.
 *
 * It is not shipped in the "Lite" builds. The app downloads the original file on the user's request,
 * checks it against a pinned SHA-256 hash and converts it on the device. This is a port of
 * `scripts/fetch_data.py` in the Acronome repository and must produce the same rows.
 */
object Medline {
    const val URL = "https://raw.githubusercontent.com/lisavirginia/clinical-abbreviations/" +
        "c2530a6519ec02246a4f577bf073e4dfe9428518/sources/2-adam/adam_database"
    const val SHA256 = "c75b7c5f7d8b886bb4acd21ee11e9e040c82016d96644751f36bce9130dc5610"
    const val SIZE_LABEL = "3.6 MB"

    private const val MIN_COUNT = 10 // keep pairs defined at least this often in MEDLINE
    private const val MIN_SCORE = 0.3 // ADAM phrase score

    /** Keyword field classifier: a heuristic, shown in the app as a guess. */
    private val FIELDS: List<Pair<String, Regex>> = listOf(
        "gen" to "\\b(gene|genes|genom|genotyp|allele|chromosom|locus|loci|mutation|mutant|polymorphism|snp|haplotyp|heritab|linkage|exon|intron|transgen|knockout|knock-out|heterozyg|homozyg|epigen|methylation|crispr|sequencing|transcriptom|copy number|quantitative trait|mendelian|syndrome x-linked|imprinting)",
        "mol" to "(protein|kinase|phosphatase|receptor|ligand|enzyme|(?<!dise)ases?\\b|synthase|transferase|reductase|oxidase|dehydrogenase|factor|peptide|amino acid|nucleotide|rna\\b|dna\\b|mrna|microrna|ribonucle|deoxyribo|transcription|translation|promoter|binding|domain|acid\\b|ubiquitin|histone|chaperone|phospho|glyco|lipoprotein|cyclic|camp|adenosine|guanosine|coenzyme|nad|atp|gtp|oxygen species|radical|oxide|hormone|binding protein)",
        "cell" to "(cell|cells|cellular|mitochond|apoptos|autophag|cytoskelet|membrane|vesicle|organelle|endoplasmic|golgi|lysosom|stem|progenitor|fibroblast|epitheli|endotheli|differentiation|proliferation|cycle|mitosis|meiosis|matrix|adhesion|junction|cilia|nucleus|nuclear)",
        "neuro" to "(neur|brain|cortex|cortical|hippocamp|synap|axon|dendrit|glia|astrocyt|microglia|oligodendro|spinal|cerebr|cerebell|thalam|striat|amygdal|dopamin|serotonin|glutamat|gaba|acetylcholin|cholinergic|potentiation|depression\\b(?!.*major)|nerve|ganglion|ganglia|nucleus accumbens|parkinson|alzheimer|huntington|multiple sclerosis|epilep|schizophren|autism|adhd|attention-deficit|dementia|seizure|nociceptor|retina|photoreceptor|rod outer|cone|olfactory|auditory|vestibul|cognit|memory|evoked potential)",
        "imm" to "(immun|antibod|antigen|t cell|b cell|t-cell|b-cell|lymph|leukocyt|macrophage|neutrophil|monocyt|dendritic|natural killer|interleukin|interferon|cytokine|chemokine|complement|tumor necrosis|tumour necrosis|histocompat|hla\\b|mhc|toll-like|inflamm|allerg|\\big[egma]\\b|autoimmun|vaccin|thymus|spleen)",
        "micro" to "(virus|viral|vir\\b|bacteri|bacillus|coccus|fung|yeast|parasit|plasmodium|microb|phage|pathogen|infect|hiv|hepatitis|influenza|herpes|cytomegalo|epstein|coli\\b|salmonella|staphylococ|streptococ|mycobact|tuberculosis|antibiotic|resistan)",
        "pharm" to "(drug|pharmac|inhibitor|agonist|antagonist|blocker|dose|dosage|toxic|metaboli[ts]e|clearance|bioavailab|pharmacokinet|pharmacodynam|therapeutic|anticonvuls|antidepress|antipsychot|analges|anesthe|anaesthe|statin|nsaid|chemotherap)",
        "phys" to "(blood|plasma|serum|pressure|heart|cardiac|vascular|arter|ven(ous|a)\\b|renal|kidney|liver|hepat|lung|pulmonar|respirat|muscle|muscul|bone|skelet|endocrin|insulin|glucose|thyroid|adrenal|pituitar|gastr|intestin|pancrea|metabolic rate|oxygen consumption|heart rate|body mass|potential difference|ventric|atri(al|um))",
        "meth" to "(assay|electrophoresis|chromatograph|spectrometr|spectroscop|blot|polymerase chain|pcr|elisa|immunohisto|immunofluor|flow cytometr|microscop|staining|stain\\b|hybridization|cloning|culture|centrifug|transfection|in situ|immunoprecip|sequenc|microarray|labeling|labelling|fluorescen|resonance energy)",
        "img" to "(imaging|tomograph|magnetic resonance|mri|fmri|ultrasound|ultrason|doppler|radiograph|x-ray|positron|emission|electroencephal|electromyograph|electrocardiograph|magnetoenceph|diffusion tensor|bold|event-related potential|evoked|spectroscopic imaging|scan\\b)",
        "stat" to "(analysis|regression|variance|statistic|correlation|coefficient|confidence interval|odds ratio|ratio\\b|probability|likelihood|bayes|model\\b|algorithm|principal component|independent component|standard deviation|standard error|mean\\b|quantification|recurrence|fractal|entropy|bioinformat|database|ontology)",
        "clin" to "(itis\\b|osis\\b|emia\\b|aemia\\b|oma\\b|pathy\\b|disease|syndrome|disorder|patient|clinical|surgery|surgical|carcinoma|cancer|tumor|tumour|leukemia|leukaemia|lymphoma|sarcoma|diabetes|hypertension|failure|infarction|stroke|therapy|treatment|trial|diagnos|score\\b|scale\\b|index\\b|questionnaire|transplant|dialysis|ectomy\\b|otomy\\b|plasty\\b|ostomy\\b|care unit|emergency)",
        "dent" to "(dental|tooth|teeth|periodont|gingiv|caries|enamel|dentin|pulp\\b|orthodont|endodont|maxill|mandib|oral\\b|occlus|probing|alveolar bone|implant|denture|molar|incisor|saliva)",
        "eco" to "(species|evolution|phylogen|ecolog|population|habitat|plant|leaf|root|seed|photosynth|chlorophyll|insect|fish|bird|marine|soil|forest|biodivers|arabidopsis|drosophila|zebrafish|elegans)",
        "chem" to "(methyl|ethyl|phenyl|benz|amine|amide|ester|chlor|fluor|bromo|nitro|hydroxy|carbox|sulf|phosph(?!at)|oxo|acetyl|propyl|butyl|-yl\\b|ol\\b|one\\b|ate\\b|ide\\b)",
    ).map { (f, rx) -> f to Regex(rx, RegexOption.IGNORE_CASE) }

    fun classify(lf: String): List<String> {
        val tags = FIELDS.filter { (_, rx) -> rx.containsMatchIn(lf) }.map { it.first }.toMutableList()
        // chem is a weak signal; drop it if anything else matched
        if (tags.size > 1) tags.remove("chem")
        return if (tags.isEmpty()) listOf("gen_bio") else tags.take(2)
    }

    private val plural = Regex("s\\b")

    private fun lfKey(sf: String, lf: String): String {
        val k = lf.lowercase().replace("ae", "e").replace("oe", "e").replace("our", "or").replace("-", " ")
        return sf + "|" + plural.replace(k, "")
    }

    /** Python's `str.rsplit(sep, maxsplit)`. */
    private fun rsplit(s: String, sep: Char, maxSplit: Int): List<String> {
        val parts = ArrayList<String>()
        var rest = s
        for (n in 0 until maxSplit) {
            val i = rest.lastIndexOf(sep)
            if (i < 0) break
            parts.add(0, rest.substring(i + 1))
            rest = rest.substring(0, i)
        }
        parts.add(0, rest)
        return parts
    }

    private class Row(val sf: String, val lf: String, val fields: List<String>, var count: Int, var alts: List<String>)

    /** Converts the original ADAM file into the app's compact JSON rows `[abbr, long, fields, count, alts]`. */
    fun convert(raw: ByteArray): String {
        val rows = ArrayList<Row>()
        for (line in raw.decodeToString().lines()) {
            if (line.startsWith("#")) continue
            val p = line.split("\t")
            if (p.size < 5) continue
            val sf = p[0]
            val score = p[3].toDoubleOrNull() ?: continue
            val count = p[4].toIntOrNull() ?: continue
            if (count < MIN_COUNT || score < MIN_SCORE) continue
            val best = p[2].split("|").map { rsplit(it, ':', 2) }
                .maxByOrNull { x -> if (x.size > 1 && x[1].isNotEmpty() && x[1].all { it in '0'..'9' }) x[1].toInt() else 0 } ?: continue
            val lf = best[0].trim()
            if (lf.length < 3 || lf.lowercase() == sf.lowercase()) continue
            val alts = p[1].split("|").map { rsplit(it, ':', 1)[0] }.toSet().minus(sf).sorted()
            rows.add(Row(sf, lf, classify(lf), count, alts.take(4)))
        }
        val merged = LinkedHashMap<String, Row>()
        for (r in rows) {
            val k = lfKey(r.sf, r.lf)
            val m = merged[k]
            if (m == null) { merged[k] = r; continue }
            val keep: Row; val other: Row
            if (r.count > m.count) { keep = r; other = m } else { keep = m; other = r }
            keep.count += other.count
            keep.alts = (keep.alts.toSet() + other.alts).sorted().take(4)
            merged[k] = keep
        }
        val out = JsonArray(merged.values.map { r ->
            JsonArray(listOf(
                JsonPrimitive(r.sf), JsonPrimitive(r.lf), JsonArray(r.fields.map { JsonPrimitive(it) }),
                JsonPrimitive(r.count), JsonArray(r.alts.map { JsonPrimitive(it) }),
            ))
        })
        return Json.encodeToString(JsonArray.serializer(), out)
    }

    /** Downloads the original file, verifies it and converts it. [onProgress] gets the download fraction (null when the size is unknown). */
    suspend fun fetch(http: HttpClient, onProgress: (Float?) -> Unit = {}, onConverting: () -> Unit = {}): String {
        val raw = try {
            http.getBytes(URL, onProgress = { n, total -> onProgress(if (total > 0) (n.toFloat() / total).coerceAtMost(1f) else null) })
        } catch (e: MedlineException) {
            throw e
        } catch (e: Exception) {
            throw MedlineException("Could not download the file (${e.message ?: e::class.simpleName}). Check your connection and try again.")
        }
        onConverting()
        return withContext(Dispatchers.Default) { verifyAndConvert(raw) }
    }

    /** Checks the downloaded file against the pinned hash, then converts it. Throws [MedlineException] on a mismatch. */
    fun verifyAndConvert(raw: ByteArray): String {
        if (sha256Hex(raw) != SHA256) throw MedlineException("The downloaded file does not match the expected checksum, so it was discarded.")
        return convert(raw)
    }
}

class MedlineException(message: String) : Exception(message)

/** Hex SHA-256 of [bytes]. */
internal expect fun sha256Hex(bytes: ByteArray): String
