package io.github.hadiazraq.acronome

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.io.encoding.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

/** API keys encrypted with an AES-GCM key that lives in the Android Keystore (it never leaves the secure hardware/TEE). */
class KeystoreSecretStore(context: Context) : SecretStore {
    private val prefs = context.applicationContext.getSharedPreferences("acronome_secrets", Context.MODE_PRIVATE)
    override val storageDescription = "encrypted with the Android Keystore"

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    override fun read(p: Provider): String? = runCatching {
        val raw = Base64.decode(prefs.getString(p.key, null) ?: return null)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, raw.copyOfRange(0, 12)))
        String(cipher.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8)
    }.getOrNull()

    override fun save(p: Provider, key: String): Boolean = runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val out = cipher.iv + cipher.doFinal(key.encodeToByteArray())
        prefs.edit().putString(p.key, Base64.encode(out)).apply()
        true
    }.getOrDefault(false)

    override fun delete(p: Provider) { prefs.edit().remove(p.key).apply() }

    private companion object { const val ALIAS = "acronome_api_keys" }
}
