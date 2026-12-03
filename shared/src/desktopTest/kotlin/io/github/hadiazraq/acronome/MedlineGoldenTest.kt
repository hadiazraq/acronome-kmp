package io.github.hadiazraq.acronome

import java.io.File
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json

/**
 * Checks the Kotlin converter against the output of the Swift project's `fetch_data.py`.
 * Needs the original ADAM file (GPL, not committed): set ACRONOME_ADAM_RAW to its path.
 */
class MedlineGoldenTest {
    private val raw = System.getenv("ACRONOME_ADAM_RAW")?.let(::File)
    private val reference = File("src/commonMain/composeResources/files/adam.json")

    @BeforeTest fun needsData() {
        org.junit.Assume.assumeTrue("ACRONOME_ADAM_RAW / adam.json not present", raw?.exists() == true && reference.exists())
    }

    @Test fun pinnedHashMatchesTheFile() = assertEquals(Medline.SHA256, sha256Hex(raw!!.readBytes()))

    @Test fun outputEqualsThePythonScriptsOutput() {
        val mine = Json.parseToJsonElement(Medline.convert(raw!!.readBytes()))
        val theirs = Json.parseToJsonElement(reference.readText())
        assertEquals(theirs, mine)
    }
}
