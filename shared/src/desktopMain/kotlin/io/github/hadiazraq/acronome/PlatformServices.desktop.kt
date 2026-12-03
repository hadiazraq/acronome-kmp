package io.github.hadiazraq.acronome

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class FileStorageProvider(private val dir: File) : StorageProvider {
    override fun file(name: String): StateStorage = FileStateStorage(File(dir, name))
}

class UrlConnectionHttpClient : HttpClient {
    override suspend fun post(url: String, headers: Map<String, String>, body: String, timeoutMs: Int): HttpResponse =
        withContext(Dispatchers.IO) {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"
                c.connectTimeout = timeoutMs
                c.readTimeout = timeoutMs
                c.doOutput = true
                for ((k, v) in headers) c.setRequestProperty(k, v)
                c.outputStream.use { it.write(body.encodeToByteArray()) }
                val status = c.responseCode
                val stream = if (status in 200..299) c.inputStream else c.errorStream
                HttpResponse(status, stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: "")
            } finally {
                c.disconnect()
            }
        }

    override suspend fun getBytes(url: String, timeoutMs: Int, onProgress: (Long, Long) -> Unit): ByteArray =
        withContext(Dispatchers.IO) {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = timeoutMs
                c.readTimeout = timeoutMs
                val status = c.responseCode
                if (status !in 200..299) throw java.io.IOException("The server answered HTTP $status.")
                val total = c.contentLengthLong
                val out = java.io.ByteArrayOutputStream(if (total > 0) total.toInt() else 1 shl 20)
                c.inputStream.use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        onProgress(out.size().toLong(), total)
                    }
                }
                out.toByteArray()
            } finally {
                c.disconnect()
            }
        }
}

/**
 * Desktop keys live in a file in the user's own app folder (owner-only permissions where the OS supports them).
 * TODO: use the Windows Credential Manager / macOS Keychain instead.
 */
class FileSecretStore(private val file: File) : SecretStore {
    override val storageDescription = "a private file in your user folder (${file.parentFile?.path ?: "app data"})"

    private fun load(): Map<String, String> =
        runCatching { Json.decodeFromString<Map<String, String>>(file.readText()) }.getOrDefault(emptyMap())

    private fun store(m: Map<String, String>): Boolean = runCatching {
        file.parentFile?.mkdirs()
        if (!file.exists()) {
            file.createNewFile()
            runCatching { Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString("rw-------")) }
        }
        file.writeText(Json.encodeToString(m))
        true
    }.getOrDefault(false)

    override fun read(p: Provider) = load()[p.key]
    override fun save(p: Provider, key: String) = store(load() + (p.key to key))
    override fun delete(p: Provider) { store(load() - p.key) }
}

/**
 * Updates on the desktop app. On Windows the verified .msi is opened with Windows Installer (a per-user upgrade,
 * no administrator rights) and the app quits so its files are not in use. Other systems have no installer file.
 */
class DesktopUpdatePlatform(private val quit: () -> Unit) : UpdatePlatform {
    private val windows = "win" in System.getProperty("os.name").lowercase()
    override val currentVersion: String = System.getProperty("acronome.version") ?: "0"
    override val assetName: String? = if (windows) "Acronome-windows.msi" else null
    override val installHint = "Windows Installer opens and Acronome closes so it can be replaced. Start it again afterwards."

    override suspend fun install(file: ByteArray, fileName: String): String? = withContext(Dispatchers.IO) {
        try {
            val dir = Files.createTempDirectory("acronome-update").toFile()
            val msi = File(dir, fileName).also { it.writeBytes(file) }
            ProcessBuilder("msiexec", "/i", msi.absolutePath).start()
            kotlinx.coroutines.delay(1500)
            quit()
            null
        } catch (t: Throwable) {
            "Could not start the installer (${t.message ?: t::class.simpleName}). Download the .msi from the release page instead."
        }
    }
}
