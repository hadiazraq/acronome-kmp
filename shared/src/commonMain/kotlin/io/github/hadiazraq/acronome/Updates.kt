package io.github.hadiazraq.acronome

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A newer release found on GitHub, with the one file this platform installs. */
data class UpdateInfo(
    val version: String,
    val notes: String,
    val pageUrl: String,
    val assetName: String,
    val assetUrl: String,
    val size: Long,
    /** Lower-case hex SHA-256 that GitHub computed for the asset. */
    val sha256: String,
)

/** What a platform contributes to updating itself. */
interface UpdatePlatform {
    /** The version running now, e.g. "1.0.0". */
    val currentVersion: String
    /** Name of the release file for this platform (the asset in the GitHub release), or null if there is none. */
    val assetName: String?
    /** Short text shown next to the Install button, e.g. what the system will ask. */
    val installHint: String
    /**
     * Hands the verified file to the system installer. Returns null when the hand-off worked (the app may quit
     * right after), otherwise a message to show the user.
     */
    suspend fun install(file: ByteArray, fileName: String): String?

    object None : UpdatePlatform {
        override val currentVersion = "0"
        override val assetName: String? = null
        override val installHint = ""
        override suspend fun install(file: ByteArray, fileName: String): String? = "Updates are not supported here."
    }
}

class UpdateException(message: String) : Exception(message)

object Updates {
    const val REPO = "hadiazraq/acronome-kmp"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"
    const val RELEASES_PAGE = "https://github.com/$REPO/releases/latest"

    /** Compares dotted numeric versions ("1.0" equals "1.0.0"; a leading "v" is ignored). Returns <0, 0 or >0. */
    fun compareVersions(a: String, b: String): Int {
        fun parts(v: String) = v.trim().removePrefix("v").removePrefix("V").split('.', '-', '+')
            .map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val x = parts(a); val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    @Serializable private class Asset(val name: String = "", val size: Long = 0, val browser_download_url: String = "", val digest: String? = null)
    @Serializable private class Release(
        val tag_name: String = "", val body: String? = null, val html_url: String = "",
        val draft: Boolean = false, val prerelease: Boolean = false, val assets: List<Asset> = emptyList(),
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * Reads the GitHub "latest release" answer. Returns null if it is not newer than [current] or has no usable
     * file for [assetName]. Throws [UpdateException] if the answer is unreadable or the file cannot be trusted
     * (no checksum, or not hosted on this repository's GitHub releases).
     */
    fun parseLatest(body: String, current: String, assetName: String): UpdateInfo? {
        val r = try { json.decodeFromString<Release>(body) } catch (t: Throwable) { throw UpdateException("GitHub's answer could not be read.") }
        if (r.draft || r.prerelease || r.tag_name.isBlank()) return null
        if (compareVersions(r.tag_name, current) <= 0) return null
        val a = r.assets.firstOrNull { it.name == assetName } ?: return null
        val sha = a.digest?.removePrefix("sha256:")?.lowercase()
        if (sha == null || !Regex("[0-9a-f]{64}").matches(sha)) throw UpdateException("This release has no checksum for $assetName, so it was not installed. Download it from the release page instead.")
        if (!a.browser_download_url.startsWith("https://github.com/$REPO/releases/download/")) throw UpdateException("The download address is not on this project's GitHub releases.")
        return UpdateInfo(r.tag_name.removePrefix("v").removePrefix("V"), r.body.orEmpty().trim(), r.html_url.ifBlank { RELEASES_PAGE }, a.name, a.browser_download_url, a.size, sha)
    }

    /** Asks GitHub for the latest release. Null means you are up to date. */
    suspend fun check(http: HttpClient, current: String, assetName: String): UpdateInfo? {
        val bytes = try {
            http.getBytes(API, 20_000)
        } catch (e: CancellationException) { throw e }
        catch (t: Throwable) { throw UpdateException("Could not reach GitHub (${t.message ?: "network error"}). Check your connection and try again.") }
        return parseLatest(bytes.decodeToString(), current, assetName)
    }

    /** Downloads the release file and checks its SHA-256 before anything is installed. */
    suspend fun download(http: HttpClient, info: UpdateInfo, onProgress: (Float?) -> Unit): ByteArray {
        val bytes = try {
            http.getBytes(info.assetUrl, 300_000) { got, total -> onProgress(if (total > 0) got.toFloat() / total else null) }
        } catch (e: CancellationException) { throw e }
        catch (t: Throwable) { throw UpdateException("Could not download the update (${t.message ?: "network error"}). Check your connection and try again.") }
        if (sha256Hex(bytes) != info.sha256) throw UpdateException("The downloaded file does not match its checksum, so it was discarded.")
        return bytes
    }
}

/** Where the update check stands (shown in Settings). */
sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data object UpToDate : UpdateStatus
    /** [note] carries the reason an earlier install attempt did not finish, so Install stays available to try again. */
    data class Available(val info: UpdateInfo, val note: String? = null) : UpdateStatus
    data class Downloading(val info: UpdateInfo, val fraction: Float?) : UpdateStatus
    /** The installer was started; [message] says what to expect. */
    data class Handoff(val message: String) : UpdateStatus
    data class Failed(val message: String) : UpdateStatus
}

/** The setting that turns the automatic check on launch on or off. */
@Serializable private class UpdateSettingsData(val auto: Boolean = true)

class UpdateSettings(private val storage: StateStorage) {
    var auto by mutableStateOf(runCatching { storage.read()?.let { Json.decodeFromString<UpdateSettingsData>(it).auto } }.getOrNull() ?: true)
        private set

    fun useAuto(on: Boolean) {
        auto = on
        runCatching { storage.write(Json.encodeToString(UpdateSettingsData(on))) }
    }
}
