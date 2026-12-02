package io.github.hadiazraq.acronome

import java.io.File
import kotlinx.serialization.json.*
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Compares the Kotlin port against results dumped from the Swift app's Library (golden.json). */
class LibraryGoldenTest {
    @BeforeTest fun needsData() {
        // adam.json is GPL data that is not committed; skip these tests on a fresh clone or in CI.
        org.junit.Assume.assumeTrue("adam.json not present", File("src/commonMain/composeResources/files/adam.json").exists())
    }

    companion object {
        private val dataDir = File("src/commonMain/composeResources/files")
        val library: Library by lazy {
            Library.build(
                File(dataDir, "core.json").readText(),
                File(dataDir, "adam.json").readText(),
                File(dataDir, "hgnc.json").readText(),
            )
        }
        val golden: JsonObject by lazy {
            Json.parseToJsonElement(
                LibraryGoldenTest::class.java.getResource("/golden.json")!!.readText(),
            ).jsonObject
        }
    }

    private fun row(e: Entry) = "${e.abbr}|${e.long}|${e.source.key}|${e.count}"
    private fun JsonElement.strings() = jsonArray.map { it.jsonPrimitive.content }

    @Test fun entryCounts() {
        val c = golden["counts"]!!.jsonObject
        assertEquals(golden["total"]!!.jsonPrimitive.int, library.entries.size)
        for (s in listOf(Source.Core, Source.Adam, Source.Hgnc)) {
            assertEquals(c[s.key]!!.jsonPrimitive.int, library.counts[s], "count for ${s.key}")
        }
    }

    @Test fun search() {
        for (g in golden["search"]!!.jsonArray.map { it.jsonObject }) {
            val q = g["q"]!!.jsonPrimitive.content
            val hits = library.search(q)
            assertEquals(g["total"]!!.jsonPrimitive.int, hits.size, "total for '$q'")
            val want = g["top"]!!.strings()
            assertEquals(want.toSet(), hits.take(10).map(::row).toSet(), "top-10 set for '$q'")
            assertEquals(want, hits.take(10).map(::row), "top-10 order for '$q'")
            val shares = g["shares"]!!.strings()
            assertEquals(shares, hits.take(5).map { "%.4f".format(library.share(it)) }, "shares for '$q'")
        }
    }

    @Test fun prefixMatches() {
        for (g in golden["prefix"]!!.jsonArray.map { it.jsonObject }) {
            val q = g["q"]!!.jsonPrimitive.content
            assertEquals(g["r"]!!.strings(), library.prefixMatches(q, 8), "prefix '$q'")
        }
    }

    @Test fun fuzzy() {
        for (g in golden["fuzzy"]!!.jsonArray.map { it.jsonObject }) {
            val q = g["q"]!!.jsonPrimitive.content
            assertEquals(g["r"]!!.strings(), library.fuzzy(q, 6), "fuzzy '$q'")
        }
    }

    @Test fun reverse() {
        for (g in golden["reverse"]!!.jsonArray.map { it.jsonObject }) {
            val q = g["q"]!!.jsonPrimitive.content
            val r = library.reverse(q)
            assertEquals(g["total"]!!.jsonPrimitive.int, r.total, "reverse total '$q'")
            assertEquals(g["top"]!!.strings(), r.hits.take(10).map(::row), "reverse top '$q'")
        }
    }

    @Test fun normalisation() {
        assertEquals("tnfa", norm("TNF-α"))
        assertEquals("tnfa", norm("tnf alpha"))
        assertEquals("tnfa", norm("TNFa"))
        assertTrue(norm("---").isEmpty())
    }
}
