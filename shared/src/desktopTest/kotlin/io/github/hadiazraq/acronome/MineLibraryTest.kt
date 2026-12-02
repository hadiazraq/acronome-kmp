package io.github.hadiazraq.acronome

import java.io.File
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MineLibraryTest {
    @BeforeTest fun needsData() {
        // adam.json is GPL data that is not committed; skip these tests on a fresh clone or in CI.
        org.junit.Assume.assumeTrue("adam.json not present", File("src/commonMain/composeResources/files/adam.json").exists())
    }

    private val dir = File("src/commonMain/composeResources/files")
    private fun lib() = Library.build(File(dir, "core.json").readText(), File(dir, "adam.json").readText(), File(dir, "hgnc.json").readText())

    @Test fun myEntriesAreFoundBySearchAndReverseAndRankFirst() {
        val lib = lib()
        val before = lib.search("VTA").size
        lib.setMine(listOf(MineEntry("m1", "VTA", "my own meaning of vta", f = "neuro"), MineEntry("m2", "ZZQ", "zebra quantum quokka")))
        val hits = lib.search("VTA")
        assertEquals(before + 1, hits.size)
        assertEquals(Source.Mine, hits.first { it.long == "my own meaning of vta" }.source)
        assertEquals(1, lib.search("zzq").size)
        assertEquals("ZZQ", lib.reverse("quokka").hits.single().abbr)
        assertEquals(listOf("ZZQ"), lib.exact("ZZQ").map { it.abbr })
        lib.setMine(emptyList())
        assertEquals(before, lib.search("VTA").size)
        assertTrue(lib.search("zzq").isEmpty())
    }

    @Test fun randomCoreSkipsExcludedAndOnlyReturnsCore() {
        val lib = lib()
        val pick = lib.randomCore(null, emptySet(), 10)
        assertEquals(10, pick.size)
        assertTrue(pick.all { it.source == Source.Core })
        val again = lib.randomCore(null, pick.map { it.id }.toSet(), 10)
        assertTrue(again.none { a -> pick.any { it.id == a.id } })
    }
}
