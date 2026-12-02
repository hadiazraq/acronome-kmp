package io.github.hadiazraq.acronome.desktop

import com.sun.jna.platform.win32.Crypt32Util
import io.github.hadiazraq.acronome.Provider
import io.github.hadiazraq.acronome.SecretStore
import java.io.File
import java.util.Base64
import kotlinx.serialization.json.Json

/**
 * API keys protected with Windows DPAPI: the file holds ciphertext that only this Windows user account
 * can decrypt, on this PC (the Windows counterpart of the Android Keystore store).
 */
class WindowsDpapiSecretStore(private val file: File) : SecretStore {
    override val storageDescription = "protected with Windows (DPAPI); only your Windows account can read it"

    private fun load(): Map<String, String> =
        runCatching { Json.decodeFromString<Map<String, String>>(file.readText()) }.getOrDefault(emptyMap())

    private fun store(m: Map<String, String>): Boolean = runCatching {
        file.parentFile?.mkdirs()
        file.writeText(Json.encodeToString(m))
        true
    }.getOrDefault(false)

    override fun read(p: Provider): String? = runCatching {
        val raw = Base64.getDecoder().decode(load()[p.key] ?: return null)
        String(Crypt32Util.cryptUnprotectData(raw), Charsets.UTF_8)
    }.getOrNull()

    override fun save(p: Provider, key: String): Boolean = runCatching {
        val protectedBytes = Crypt32Util.cryptProtectData(key.toByteArray(Charsets.UTF_8))
        store(load() + (p.key to Base64.getEncoder().encodeToString(protectedBytes)))
    }.getOrDefault(false)

    override fun delete(p: Provider) { store(load() - p.key) }
}
