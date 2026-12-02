package io.github.hadiazraq.acronome

import java.io.File
import kotlinx.serialization.json.*
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Compares Expander.kt with results dumped from the Swift Expander (expand_golden.json). */
class ExpanderGoldenTest {
    @BeforeTest fun needsData() {
        // adam.json is GPL data that is not committed; skip these tests on a fresh clone or in CI.
        org.junit.Assume.assumeTrue("adam.json not present", File("src/commonMain/composeResources/files/adam.json").exists())
    }

    private val dir = File("src/commonMain/composeResources/files")
    private val library by lazy { Library.build(File(dir, "core.json").readText(), File(dir, "adam.json").readText(), File(dir, "hgnc.json").readText()) }
    private val golden = Json.parseToJsonElement(javaClass.getResource("/expand_golden.json")!!.readText()).jsonArray.map { it.jsonObject }

    private fun JsonElement.strings() = jsonArray.map { it.jsonPrimitive.content }
    private fun JsonElement.map() = jsonObject.mapValues { it.value.jsonPrimitive.content }

    @Test fun matchesSwift() {
        for ((n, g) in golden.withIndex()) {
            val text = g["text"]!!.jsonPrimitive.content
            val r = Expander.run(text, library)
            val tag = "text #$n"
            assertEquals(g["defs"]!!.map(), r.defs, "defs $tag")
            assertEquals(g["tokens"]!!.strings(), r.tokens.map { "${it.key}@${it.start}+${it.end - it.start}${if (it.local) "L" else ""}" }, "tokens $tag")
            assertEquals(g["keys"]!!.strings(), r.keys, "keys $tag")
            assertEquals(g["senseCounts"]!!.map().mapValues { it.value.toInt() }, r.senses.mapValues { it.value.size }, "sense counts $tag")
            assertEquals(g["choice"]!!.map().mapValues { it.value.toInt() }, r.choice, "choice $tag")
            assertEquals(g["chosen"]!!.map(), r.keys.associateWith { r.chosen(it).long }, "chosen $tag")
            assertEquals(g["glossary"]!!.jsonPrimitive.content, r.glossaryText(), "glossary $tag")
            assertEquals(g["expanded"]!!.jsonPrimitive.content, r.expandedText(), "expanded $tag")
        }
    }
}
