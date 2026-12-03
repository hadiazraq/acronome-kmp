package io.github.hadiazraq.acronome

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

class MedlineTest {
    private val sample = listOf(
        "##### ADAM header",
        "# comment",
        "TNF\tTNF:90|TNFs:10\ttumor necrosis factor:90:0.9|tumor necrosis factors:10:0.5\t0.9\t100",
        "TNF\tTNF:40\ttumour necrosis factor:40:0.9\t0.9\t40",
        "RARE\tRARE:3\tsomething rare:3:0.9\t0.9\t3",
        "LOW\tLOW:50\tlow scoring thing:50:0.1\t0.1\t50",
        "SAME\tSAME:20\tsame:20:0.9\t0.9\t20",
        "short line",
    ).joinToString("\n").encodeToByteArray()

    private fun rows(json: String) = Json.parseToJsonElement(json).jsonArray.map { it.jsonArray }

    @Test fun convertsKeepsFiltersAndMergesSpellingVariants() {
        val r = rows(Medline.convert(sample))
        assertEquals(1, r.size)                                 // RARE (count), LOW (score), SAME (long == abbr) and the short line are dropped
        val tnf = r.single()
        assertEquals("TNF", tnf[0].jsonPrimitive.content)
        assertEquals("tumor necrosis factor", tnf[1].jsonPrimitive.content)
        assertEquals(140, tnf[3].jsonPrimitive.int)             // tumor + tumour counts add up
        assertEquals(listOf("TNFs"), tnf[4].jsonArray.map { it.jsonPrimitive.content })
        assertTrue(tnf[2].jsonArray.isNotEmpty())
    }

    @Test fun classifierMatchesTheSwiftScript() {
        assertEquals(listOf("gen_bio"), Medline.classify("zzzz"))
        assertEquals(listOf("neuro", "pharm"), Medline.classify("neuronal drug"))
        assertTrue("chem" !in Medline.classify("methyl transferase"))
        assertEquals(listOf("chem"), Medline.classify("methyl"))
    }

    @Test fun convertedRowsLoadIntoTheLibrary() {
        val core = """[["VTA","ventral tegmental area",["neuro"],"d","g"]]"""
        val lib = Library.build(core, Medline.convert(sample), "[]")
        assertEquals(1, lib.counts[Source.Adam])
        assertEquals("tumor necrosis factor", lib.search("TNF").single().long)
    }

    private class FakeHttp(val bytes: ByteArray? = null, val fail: Exception? = null) : HttpClient {
        override suspend fun post(url: String, headers: Map<String, String>, body: String, timeoutMs: Int) = error("unused")
        override suspend fun getBytes(url: String, timeoutMs: Int, onProgress: (Long, Long) -> Unit): ByteArray {
            fail?.let { throw it }
            onProgress(bytes!!.size.toLong(), bytes.size.toLong())
            return bytes
        }
    }

    @Test fun aFileWithTheWrongChecksumIsRefused() = runTest {
        val e = assertFailsWith<MedlineException> { Medline.fetch(FakeHttp(sample)) }
        assertTrue("checksum" in e.message!!)
    }

    @Test fun aNetworkFailureBecomesAReadableError() = runTest {
        val e = assertFailsWith<MedlineException> { Medline.fetch(FakeHttp(fail = java.io.IOException("offline"))) }
        assertTrue("offline" in e.message!!)
    }
}
