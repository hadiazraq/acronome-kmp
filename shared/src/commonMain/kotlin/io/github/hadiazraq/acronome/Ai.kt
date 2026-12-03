package io.github.hadiazraq.acronome

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

// ---------------------------------------------------------------------------------------------
// Platform seams (implemented per platform, faked in tests)
// ---------------------------------------------------------------------------------------------

class HttpResponse(val status: Int, val body: String)

interface HttpClient {
    /** POSTs [body] and returns the status and body, also for non-2xx. Throws on network failure. */
    suspend fun post(url: String, headers: Map<String, String>, body: String, timeoutMs: Int = 120_000): HttpResponse

    /** GETs [url] and returns the body bytes; [onProgress] gets (bytes so far, total or -1). Throws on a network failure or non-2xx status. */
    suspend fun getBytes(url: String, timeoutMs: Int = 120_000, onProgress: (Long, Long) -> Unit = { _, _ -> }): ByteArray =
        throw UnsupportedOperationException("This HTTP client cannot download files.")
}

interface SecretStore {
    /** Where keys live, shown in Settings, e.g. "Android Keystore". */
    val storageDescription: String
    fun read(p: Provider): String?
    fun save(p: Provider, key: String): Boolean
    fun delete(p: Provider)
}

class MemorySecretStore : SecretStore {
    private val keys = HashMap<Provider, String>()
    override val storageDescription = "memory"
    override fun read(p: Provider) = keys[p]
    override fun save(p: Provider, key: String): Boolean { keys[p] = key; return true }
    override fun delete(p: Provider) { keys.remove(p) }
}

/** Opens named JSON files (state.json, ai-notes.json, settings.json). */
interface StorageProvider {
    fun file(name: String): StateStorage
}

class MemoryStorageProvider : StorageProvider {
    private val files = HashMap<String, MemoryStorage>()
    override fun file(name: String): StateStorage = files.getOrPut(name) { MemoryStorage() }
}

class PlatformServices(val storage: StorageProvider, val secrets: SecretStore, val http: HttpClient, val updater: UpdatePlatform = UpdatePlatform.None)

// ---------------------------------------------------------------------------------------------
// Settings
// ---------------------------------------------------------------------------------------------

enum class Provider(val key: String, val label: String, val assistant: String, val vendor: String) {
    Api("api", "Claude (Anthropic)", "Claude", "Anthropic"),
    Gemini("gemini", "Gemini (Google AI Studio)", "Gemini", "Google"),
}

enum class ClaudeModel(val key: String, val label: String) {
    Haiku("haiku", "Haiku 5.5 — fastest"),
    Sonnet("sonnet", "Sonnet 5.5 — balanced"),
    Opus("opus", "Opus 5.5 — most thorough");

    val apiId get() = "claude-$key-5-5"
    val shortName get() = key.replaceFirstChar { it.uppercase() } + " 5.5"
}

enum class GeminiModel(val key: String, val label: String, val apiId: String, val shortName: String) {
    Fast("fast", "Gemini 3.5 Flash-Lite — fastest", "gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite"),
    Balanced("balanced", "Gemini 3.8 Flash — balanced", "gemini-3.8-flash", "Gemini 3.8 Flash"),
    Thorough("thorough", "Gemini 4 Argon — most thorough", "gemini-4-argon", "Gemini 4 Argon"),
}

/** Old notes stored "Sonnet 5.5"; new ones store the full label. */
fun modelDisplay(m: String) = if (m.startsWith("Claude") || m.lowercase().startsWith("gemini")) m else "Claude $m"

@Serializable
private data class SettingsData(
    val provider: String? = null, val claudeModel: String? = null, val geminiModel: String? = null, val geminiCustom: String = "",
)

/** Which assistant and model to use. Saved as settings.json. */
class AiSettings(private val storage: StateStorage) {
    var provider by mutableStateOf(Provider.Api); private set
    var claudeModel by mutableStateOf(ClaudeModel.Sonnet); private set
    var geminiModel by mutableStateOf(GeminiModel.Balanced); private set
    var geminiCustom by mutableStateOf(""); private set

    init {
        storage.read()?.let { text ->
            runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<SettingsData>(text) }.getOrNull()?.let { d ->
                provider = Provider.entries.firstOrNull { it.key == d.provider } ?: Provider.Api
                claudeModel = ClaudeModel.entries.firstOrNull { it.key == d.claudeModel } ?: ClaudeModel.Sonnet
                geminiModel = GeminiModel.entries.firstOrNull { it.key == d.geminiModel } ?: GeminiModel.Balanced
                geminiCustom = d.geminiCustom
            }
        }
    }

    private fun save() = storage.write(
        Json.encodeToString(SettingsData(provider.key, claudeModel.key, geminiModel.key, geminiCustom)),
    )

    fun useProvider(p: Provider) { provider = p; save() }
    fun useClaudeModel(m: ClaudeModel) { claudeModel = m; save() }
    fun useGeminiModel(m: GeminiModel) { geminiModel = m; save() }
    fun useGeminiCustom(s: String) { geminiCustom = s; save() }

    /** A model ID typed in Settings overrides the preset (Google renames models often). */
    val geminiModelId: String
        get() {
            var custom = geminiCustom.trim()
            if (custom.startsWith("models/")) custom = custom.removePrefix("models/")
            return custom.ifEmpty { geminiModel.apiId }
        }

    /** Label stored with answers and shown under them, e.g. "Claude Sonnet 5.5". */
    val modelLabel: String
        get() = if (provider == Provider.Gemini) {
            if (geminiCustom.trim().isEmpty()) geminiModel.shortName else geminiModelId
        } else "Claude " + claudeModel.shortName

    val assistantName get() = provider.assistant
}

// ---------------------------------------------------------------------------------------------
// Notes and meanings
// ---------------------------------------------------------------------------------------------

@Serializable
data class AiNote(val text: String, val model: String, val date: Long) // date: ms since 1970

/** Saved explanations, keyed by entry id (ai-notes.json). */
class AiNotes(private val storage: StateStorage) {
    var notes by mutableStateOf<Map<String, AiNote>>(emptyMap()); private set

    init {
        storage.read()?.let { text ->
            runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<Map<String, AiNote>>(text) }.getOrNull()
                ?.let { notes = it }
        }
    }

    fun set(id: String, note: AiNote) {
        notes = notes + (id to note)
        storage.write(Json.encodeToString(notes))
    }
}

/** A meaning the assistant proposes for an abbreviation that isn't in the database. */
@Serializable
data class AiMeaning(
    val long: String,
    val field: String? = null,
    val definition: String? = null,
    val german: String? = null,
    val confidence: String? = null,
)

@Serializable
private data class AiMeaningList(val meanings: List<AiMeaning> = emptyList())

fun AiMeaning.toMineEntry(abbr: String, modelLabel: String, nowMs: Double): MineEntry =
    MineEntry.blank(abbr, nowMs).copy(
        l = long,
        f = if (fieldNames.any { it.first == field }) field else "gen_bio",
        d = definition,
        de = german?.takeIf { it.isNotEmpty() },
        src = "$modelLabel, ${formatDate(nowMs.toLong())} — not verified",
        ai = true,
    )

/** "Dec 2, 2026" (UTC). */
fun formatDate(ms: Long): String {
    val z = ms.floorDiv(86_400_000L) + 719_468
    val era = z.floorDiv(146_097L)
    val doe = z - era * 146_097
    val yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val day = doy - (153 * mp + 2) / 5 + 1
    val month = (if (mp < 10) mp + 3 else mp - 9).toInt()
    val year = yoe + era * 400 + (if (month <= 2) 1 else 0)
    val names = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    return "${names[month - 1]} $day, $year"
}

class AiException(message: String) : Exception(message)

// ---------------------------------------------------------------------------------------------
// Service
// ---------------------------------------------------------------------------------------------

/** Port of ClaudeService (ClaudeCore.swift): Explain, Ask, Test connection, for Claude or Gemini. */
class AiService(
    private val settings: AiSettings,
    private val secrets: SecretStore,
    private val http: HttpClient,
    private val notes: AiNotes,
    private val now: () -> Double = ::nowMs,
) {
    var loading by mutableStateOf<Set<String>>(emptySet()); private set
    var errors by mutableStateOf<Map<String, String>>(emptyMap()); private set
    var proposals by mutableStateOf<Map<String, List<AiMeaning>>>(emptyMap()); private set // keyed by norm(abbr)

    suspend fun explain(e: Entry) {
        if (e.id in loading) return
        loading = loading + e.id
        errors = errors - e.id
        var prompt = "Abbreviation: ${e.abbr}\nMeaning: ${e.long}"
        val fields = e.fields.filter { it != "gen_bio" }.map(::fieldName)
        if (fields.isNotEmpty()) prompt += "\nField: ${fields.joinToString(", ")}"
        if (e.definition.isNotEmpty()) prompt += "\nShort definition already on file: ${e.definition}"
        e.geneSummary?.let { prompt += "\nThis is a human gene symbol (HGNC): $it" }
        val label = settings.modelLabel
        try {
            val text = complete(EXPLAIN_SYSTEM, prompt, 900)
            notes.set(e.id, AiNote(text.trim(), label, now().toLong()))
        } catch (t: CancellationException) {
            loading = loading - e.id
            throw t
        } catch (t: Exception) {
            errors = errors + (e.id to describe(t))
        }
        loading = loading - e.id
    }

    suspend fun lookup(abbr: String) {
        val key = "q:" + norm(abbr)
        if (key in loading) return
        loading = loading + key
        errors = errors - key
        try {
            val raw = complete(LOOKUP_SYSTEM, "Abbreviation: $abbr", 700)
            val start = raw.indexOf('{')
            val end = raw.lastIndexOf('}')
            if (start < 0 || end < start) throw AiException("${settings.assistantName}’s answer couldn’t be read. Try again.")
            val list = try {
                Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
                    .decodeFromString<AiMeaningList>(raw.substring(start, end + 1))
            } catch (t: Exception) {
                throw AiException("${settings.assistantName}’s answer couldn’t be read. Try again.")
            }
            proposals = proposals + (norm(abbr) to list.meanings.filter { it.long.isNotBlank() })
        } catch (t: CancellationException) {
            loading = loading - key
            throw t
        } catch (t: Exception) {
            errors = errors + (key to describe(t))
        }
        loading = loading - key
    }

    suspend fun test(): String = try {
        val r = complete("Answer in at most five words.", "Expand the abbreviation LTP in neuroscience.", 30)
        "Connected — ${settings.modelLabel} replied: “${r.trim()}”"
    } catch (t: CancellationException) {
        throw t
    } catch (t: Exception) {
        describe(t)
    }

    private fun describe(t: Throwable) = if (t is AiException) t.message ?: "Request failed" else "Couldn’t reach the server: ${t.message ?: t::class.simpleName}"

    internal suspend fun complete(system: String, prompt: String, maxTokens: Int): String = when (settings.provider) {
        Provider.Api -> callApi(system, prompt, maxTokens)
        Provider.Gemini -> callGemini(system, prompt, maxTokens)
    }

    private fun errorMessage(body: String, status: Int): String =
        runCatching { Json.parseToJsonElement(body).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull }
            .getOrNull() ?: "HTTP $status"

    private fun parse(body: String): JsonObject? = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()

    private suspend fun callApi(system: String, prompt: String, maxTokens: Int): String {
        val key = secrets.read(Provider.Api)
        if (key.isNullOrEmpty()) throw AiException("No API key saved. Add one in Settings.")
        val body = buildJsonObject {
            put("model", settings.claudeModel.apiId)
            put("max_tokens", maxTokens)
            put("system", system)
            putJsonArray("messages") { add(buildJsonObject { put("role", "user"); put("content", prompt) }) }
        }.toString()
        val resp = http.post(
            "https://api.anthropic.com/v1/messages",
            mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01", "content-type" to "application/json"),
            body,
        )
        if (resp.status != 200) throw AiException("Anthropic API: ${errorMessage(resp.body, resp.status)}")
        val blocks = parse(resp.body)?.get("content") as? JsonArray ?: JsonArray(emptyList())
        val text = blocks.mapNotNull { b ->
            val o = b as? JsonObject
            if (o?.get("type")?.jsonPrimitive?.contentOrNull == "text") o["text"]?.jsonPrimitive?.contentOrNull else null
        }.joinToString("")
        if (text.isEmpty()) throw AiException("Claude returned an empty answer.")
        return text
    }

    private suspend fun callGemini(system: String, prompt: String, maxTokens: Int): String {
        val key = secrets.read(Provider.Gemini)
        if (key.isNullOrEmpty()) throw AiException("No Google AI Studio key saved. Add one in Settings.")
        val id = settings.geminiModelId
        if (id.any { it.isWhitespace() || it == '/' || it == '?' || it == '#' }) throw AiException("The Gemini model ID isn’t valid.")
        // Gemini 3.x models "think" first and that counts against the output limit, so leave generous headroom.
        val body = buildJsonObject {
            putJsonObject("systemInstruction") { putJsonArray("parts") { add(buildJsonObject { put("text", system) }) } }
            putJsonArray("contents") {
                add(buildJsonObject {
                    put("role", "user")
                    putJsonArray("parts") { add(buildJsonObject { put("text", prompt) }) }
                })
            }
            putJsonObject("generationConfig") { put("maxOutputTokens", maxOf(2048, maxTokens * 4)) }
        }.toString()
        val resp = http.post(
            "https://generativelanguage.googleapis.com/v1beta/models/$id:generateContent",
            mapOf("x-goog-api-key" to key, "content-type" to "application/json"),
            body,
        )
        if (resp.status != 200) throw AiException("Google AI Studio: ${errorMessage(resp.body, resp.status)}")
        val obj = parse(resp.body)
        val cand = (obj?.get("candidates") as? JsonArray)?.firstOrNull() as? JsonObject
        val parts = ((cand?.get("content") as? JsonObject)?.get("parts") as? JsonArray) ?: JsonArray(emptyList())
        val text = parts.mapNotNull { p ->
            val o = p as? JsonObject
            if ((o?.get("thought") as? JsonPrimitive)?.booleanOrNull == true) null else o?.get("text")?.jsonPrimitive?.contentOrNull
        }.joinToString("")
        if (text.isEmpty()) {
            val block = ((obj?.get("promptFeedback") as? JsonObject)?.get("blockReason") as? JsonPrimitive)?.contentOrNull
            if (block != null) throw AiException("Google blocked this request ($block).")
            if ((cand?.get("finishReason") as? JsonPrimitive)?.contentOrNull == "MAX_TOKENS") {
                throw AiException("Gemini ran out of tokens while thinking. Try again or pick a faster model.")
            }
            throw AiException("Gemini returned an empty answer.")
        }
        return text
    }

    companion object {
        const val EXPLAIN_SYSTEM =
            "You write glossary notes on abbreviations in biology, neuroscience and biomedical research for graduate " +
                "students and researchers in the life sciences. Be formal, precise and research-level. Use Markdown, with these bold headings " +
                "on their own lines, each followed by short text or \"- \" bullets: **Definition**, **Mechanism and context**, " +
                "**In the literature** (how papers use the term, typical measures or methods), **Related terms**, **German**, " +
                "**Key references**. Keep it under 260 words. Explain only the meaning you are given. For references, list 1–3 " +
                "real, well-known papers or reviews in APA 7 with DOI; if you are not certain a reference or DOI exists, leave it " +
                "out rather than guess. Write nothing before the first heading."

        val LOOKUP_SYSTEM: String
            get() {
                val codes = fieldNames.joinToString(", ") { it.first }
                return "You expand abbreviations used in biology, neuroscience and biomedical research. Reply with JSON only — no " +
                    "prose, no code fence — in exactly this shape: {\"meanings\":[{\"long\":\"full form\",\"field\":\"one of: $codes\"," +
                    "\"definition\":\"one sentence, at most 25 words\",\"german\":\"German term or empty string\"," +
                    "\"confidence\":\"high|medium|low\"}]}. List up to 5 meanings in these fields, most common first. If the context " +
                    "names a field, put meanings from that field first. Never invent a meaning; if you know none, return " +
                    "{\"meanings\":[]}."
            }
    }
}
