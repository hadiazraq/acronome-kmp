package io.github.hadiazraq.acronome

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class FakeHttp(private val responses: MutableList<() -> HttpResponse>) : HttpClient {
    class Call(val url: String, val headers: Map<String, String>, val body: JsonObject)
    val calls = mutableListOf<Call>()
    override suspend fun post(url: String, headers: Map<String, String>, body: String, timeoutMs: Int): HttpResponse {
        calls += Call(url, headers, Json.parseToJsonElement(body).jsonObject)
        return responses.removeAt(0)()
    }
}

class AiServiceTest {
    private val clock = 1_796_217_000_000.0 // 2026-12-02
    private fun entry() = Entry("VTA", "ventral tegmental area", listOf("neuro"), definition = "Dopaminergic midbrain region.", source = Source.Core)

    private class Rig(responses: List<() -> HttpResponse>, provider: Provider, key: String? = "KEY123") {
        val http = FakeHttp(responses.toMutableList())
        val settings = AiSettings(MemoryStorage()).also { it.useProvider(provider) }
        val secrets = MemorySecretStore().also { if (key != null) it.save(provider, key) }
        val notes = AiNotes(MemoryStorage())
        val ai = AiService(settings, secrets, http, notes) { 1_796_217_000_000.0 }
    }

    private fun gemini(text: String, extra: String = "") =
        HttpResponse(200, """{"candidates":[{"content":{"parts":[$extra{"text":${JsonPrimitive(text)}}]}}]}""")
    private fun claude(text: String) = HttpResponse(200, """{"content":[{"type":"text","text":${JsonPrimitive(text)}}]}""")

    // ---- Gemini

    @Test fun geminiRequestShape() = runTest {
        val r = Rig(listOf({ gemini("OK") }), Provider.Gemini)
        r.settings.useGeminiModel(GeminiModel.Fast)
        r.ai.complete("SYS", "PROMPT", 30)
        val c = r.http.calls.single()
        assertEquals("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent", c.url)
        assertEquals("KEY123", c.headers["x-goog-api-key"])
        assertEquals("SYS", c.body["systemInstruction"]!!.jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content)
        val msg = c.body["contents"]!!.jsonArray[0].jsonObject
        assertEquals("user", msg["role"]!!.jsonPrimitive.content)
        assertEquals("PROMPT", msg["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content)
        // leaves headroom for thinking tokens: max(2048, 4 * requested)
        assertEquals(2048, c.body["generationConfig"]!!.jsonObject["maxOutputTokens"]!!.jsonPrimitive.int)
    }

    @Test fun geminiTokenHeadroomScales() = runTest {
        val r = Rig(listOf({ gemini("OK") }), Provider.Gemini)
        r.ai.complete("s", "p", 900)
        assertEquals(3600, r.http.calls.single().body["generationConfig"]!!.jsonObject["maxOutputTokens"]!!.jsonPrimitive.int)
    }

    @Test fun geminiCustomModelIdOverridesPresetAndStripsPrefix() = runTest {
        val r = Rig(listOf({ gemini("OK") }), Provider.Gemini)
        r.settings.useGeminiCustom("  models/gemini-custom-1  ")
        r.ai.complete("s", "p", 30)
        assertTrue(r.http.calls.single().url.endsWith("/models/gemini-custom-1:generateContent"))
        assertEquals("gemini-custom-1", r.settings.modelLabel)
    }

    @Test fun geminiIgnoresThoughtParts() = runTest {
        val r = Rig(listOf({ gemini("answer", extra = """{"thought":true,"text":"secret reasoning"},""") }), Provider.Gemini)
        assertEquals("answer", r.ai.complete("s", "p", 30))
    }

    @Test fun geminiErrors() = runTest {
        val r = Rig(
            listOf(
                { HttpResponse(400, """{"error":{"code":400,"message":"API key not valid. Please pass a valid API key."}}""") },
                { HttpResponse(200, """{"promptFeedback":{"blockReason":"SAFETY"}}""") },
                { HttpResponse(200, """{"candidates":[{"finishReason":"MAX_TOKENS","content":{"parts":[{"thought":true,"text":"hmm"}]}}]}""") },
                { HttpResponse(200, """{"candidates":[]}""") },
                { HttpResponse(503, "<html>") },
            ),
            Provider.Gemini,
        )
        suspend fun msg(): String = try { r.ai.complete("s", "p", 30); "no error" } catch (e: AiException) { e.message!! }
        assertEquals("Google AI Studio: API key not valid. Please pass a valid API key.", msg())
        assertEquals("Google blocked this request (SAFETY).", msg())
        assertEquals("Gemini ran out of tokens while thinking. Try again or pick a faster model.", msg())
        assertEquals("Gemini returned an empty answer.", msg())
        assertEquals("Google AI Studio: HTTP 503", msg())
    }

    @Test fun missingKeyIsReportedBeforeAnyRequest() = runTest {
        val r = Rig(emptyList(), Provider.Gemini, key = null)
        r.ai.explain(entry())
        assertEquals("No Google AI Studio key saved. Add one in Settings.", r.ai.errors[entry().id])
        assertTrue(r.http.calls.isEmpty())
        assertTrue(entry().id !in r.ai.loading)
    }

    // ---- Claude

    @Test fun claudeRequestShape() = runTest {
        val r = Rig(listOf({ claude("OK") }), Provider.Api)
        r.settings.useClaudeModel(ClaudeModel.Opus)
        r.ai.complete("SYS", "PROMPT", 700)
        val c = r.http.calls.single()
        assertEquals("https://api.anthropic.com/v1/messages", c.url)
        assertEquals("KEY123", c.headers["x-api-key"])
        assertEquals("2023-06-01", c.headers["anthropic-version"])
        assertEquals("claude-opus-5-5", c.body["model"]!!.jsonPrimitive.content)
        assertEquals(700, c.body["max_tokens"]!!.jsonPrimitive.int)
        assertEquals("SYS", c.body["system"]!!.jsonPrimitive.content)
        assertEquals("PROMPT", c.body["messages"]!!.jsonArray[0].jsonObject["content"]!!.jsonPrimitive.content)
    }

    @Test fun claudeErrors() = runTest {
        val r = Rig(
            listOf(
                { HttpResponse(401, """{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}""") },
                { HttpResponse(200, """{"content":[]}""") },
            ),
            Provider.Api,
        )
        suspend fun msg(): String = try { r.ai.complete("s", "p", 30); "no error" } catch (e: AiException) { e.message!! }
        assertEquals("Anthropic API: invalid x-api-key", msg())
        assertEquals("Claude returned an empty answer.", msg())
    }

    // ---- Explain / Ask / Test

    @Test fun explainSavesANoteWithTheModelLabel() = runTest {
        val r = Rig(listOf({ gemini("  **Definition**\nThe VTA is...  ") }), Provider.Gemini)
        r.ai.explain(entry())
        val note = r.notes.notes[entry().id]!!
        assertEquals("**Definition**\nThe VTA is...", note.text)
        assertEquals("Gemini 3.8 Flash", note.model)
        assertEquals(clock.toLong(), note.date)
        val prompt = r.http.calls.single().body["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertEquals("Abbreviation: VTA\nMeaning: ventral tegmental area\nField: Neuroscience\nShort definition already on file: Dopaminergic midbrain region.", prompt)
        assertNull(r.ai.errors[entry().id])
    }

    @Test fun lookupParsesJsonEvenInsideProseOrFencesAndDropsBlankMeanings() = runTest {
        val json = """Sure! ```json
            {"meanings":[{"long":"Cell-penetrating peptide","field":"mol","definition":"A short peptide.","german":"","confidence":"high"},
                         {"long":"  ","field":"x"}, {"long":"Cyclic pyranopterin phosphate","field":"nope","extra":1}]}
            ``` hope that helps"""
        val r = Rig(listOf({ gemini(json) }), Provider.Gemini)
        r.ai.lookup("CPP")
        val list = r.ai.proposals[norm("CPP")]!!
        assertEquals(listOf("Cell-penetrating peptide", "Cyclic pyranopterin phosphate"), list.map { it.long })
        assertTrue("q:cpp" !in r.ai.loading)
    }

    @Test fun lookupWithNoJsonReportsAnUnreadableAnswer() = runTest {
        val r = Rig(listOf({ gemini("I don't know") }), Provider.Gemini)
        r.ai.lookup("QQQ")
        assertEquals("Gemini’s answer couldn’t be read. Try again.", r.ai.errors["q:qqq"])
        assertNull(r.ai.proposals[norm("QQQ")])
    }

    @Test fun emptyMeaningListIsAKnownAnswer() = runTest {
        val r = Rig(listOf({ claude("""{"meanings":[]}""") }), Provider.Api)
        r.ai.lookup("QQQ")
        assertEquals(emptyList(), r.ai.proposals[norm("QQQ")])
    }

    @Test fun connectionTestReportsReplyOrError() = runTest {
        val ok = Rig(listOf({ gemini("Long-term potentiation") }), Provider.Gemini)
        assertEquals("Connected — Gemini 3.8 Flash replied: “Long-term potentiation”", ok.ai.test())
        val bad = Rig(listOf({ HttpResponse(403, """{"error":{"message":"denied"}}""") }), Provider.Gemini)
        assertEquals("Google AI Studio: denied", bad.ai.test())
    }

    @Test fun networkFailureIsDescribedNotThrown() = runTest {
        val http = object : HttpClient {
            override suspend fun post(url: String, headers: Map<String, String>, body: String, timeoutMs: Int): HttpResponse =
                throw RuntimeException("Unable to resolve host")
        }
        val settings = AiSettings(MemoryStorage()).also { it.useProvider(Provider.Gemini) }
        val secrets = MemorySecretStore().also { it.save(Provider.Gemini, "k") }
        val ai = AiService(settings, secrets, http, AiNotes(MemoryStorage()))
        ai.explain(entry())
        assertEquals("Couldn’t reach the server: Unable to resolve host", ai.errors[entry().id])
    }

    // ---- Saving a proposal, settings and helpers

    @Test fun savingAProposalBuildsAnAiMarkedEntry() {
        val m = AiMeaning("Cell-penetrating peptide", field = "mol", definition = "A short peptide.", german = "", confidence = "high")
        val e = m.toMineEntry("CPP", "Gemini 3.8 Flash", clock)
        assertEquals("CPP", e.a); assertEquals("Cell-penetrating peptide", e.l)
        assertEquals("mol", e.f); assertEquals(true, e.ai); assertNull(e.de)
        assertEquals("Gemini 3.8 Flash, Dec 2, 2026 — not verified", e.src)
        assertEquals("gen_bio", AiMeaning("x", field = "bogus").toMineEntry("X", "m", clock).f)
    }

    @Test fun settingsPersist() {
        val storage = MemoryStorage()
        val a = AiSettings(storage)
        a.useProvider(Provider.Gemini); a.useClaudeModel(ClaudeModel.Haiku); a.useGeminiModel(GeminiModel.Thorough); a.useGeminiCustom("x-1")
        val b = AiSettings(storage)
        assertEquals(Provider.Gemini, b.provider); assertEquals(ClaudeModel.Haiku, b.claudeModel)
        assertEquals(GeminiModel.Thorough, b.geminiModel); assertEquals("x-1", b.geminiCustom)
    }

    @Test fun notesPersist() {
        val storage = MemoryStorage()
        AiNotes(storage).set("core:VTA:x", AiNote("t", "Claude Sonnet 5.5", 5))
        assertEquals("t", AiNotes(storage).notes["core:VTA:x"]!!.text)
    }

    @Test fun dateFormatting() {
        assertEquals("Jan 1, 1970", formatDate(0))
        assertEquals("Dec 2, 2026", formatDate(1_796_217_000_000))
        assertEquals("Feb 29, 2024", formatDate(1_709_164_800_000))
    }

    @Test fun modelLabels() {
        assertEquals("Claude Sonnet 5.5", modelDisplay("Sonnet 5.5"))
        assertEquals("Claude Sonnet 5.5", modelDisplay("Claude Sonnet 5.5"))
        assertEquals("Gemini 3.8 Flash", modelDisplay("Gemini 3.8 Flash"))
        assertEquals("claude-haiku-5-5", ClaudeModel.Haiku.apiId)
    }
}
