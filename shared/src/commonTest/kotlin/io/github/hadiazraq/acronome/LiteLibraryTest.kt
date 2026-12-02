package io.github.hadiazraq.acronome

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** "Lite" builds ship without the GPL MEDLINE layer (adam.json); the library must work with it empty. */
class LiteLibraryTest {
    private val core = """[["VTA","ventral tegmental area",["neuro"],"Midbrain dopaminergic nucleus.","ventrales tegmentales Areal"],
        ["LTP","long-term potentiation",["neuro","cell"],"Lasting synaptic strengthening.","Langzeitpotenzierung"]]"""
    private val hgnc = """[["BDNF","brain derived neurotrophic factor","pc","11p14.1","1033","627",["BNDF"],"Neurotrophins"]]"""

    private fun lib() = Library.build(core, "[]", hgnc)

    @Test fun buildsWithAnEmptyMedlineLayer() {
        val l = lib()
        assertEquals(2, l.counts[Source.Core]); assertEquals(1, l.counts[Source.Hgnc]); assertEquals(null, l.counts[Source.Adam])
    }

    @Test fun searchTermLookupAndSuggestionsStillWork() {
        val l = lib()
        assertEquals("ventral tegmental area", l.search("vta").single().long)
        assertEquals("LTP", l.reverse("Langzeitpotenzierung").hits.single().abbr)
        assertTrue("BDNF" in l.prefixMatches("bd"))
        assertEquals(0.0, l.share(l.search("vta").single()))   // no usage data, so no share bar
    }

    @Test fun expanderStillFindsAbbreviations() {
        val r = Expander.run("The VTA and BDNF were studied; long-term potentiation (LTP) followed.", lib())
        assertEquals(listOf("BDNF", "LTP", "VTA"), r.keys)
    }
}
