package io.github.hadiazraq.acronome

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdatesTest {
    private val sha = "a".repeat(64)
    private fun release(tag: String = "v1.1.0", digest: String? = "sha256:$sha", url: String = "https://github.com/hadiazraq/acronome-kmp/releases/download/v1.1.0/Acronome-android.apk", extra: String = "") =
        """{"tag_name":"$tag","body":"Notes","html_url":"https://github.com/hadiazraq/acronome-kmp/releases/tag/$tag","draft":false,"prerelease":false$extra,
            "assets":[{"name":"Acronome-windows.msi","size":9,"browser_download_url":"x","digest":"sha256:${"b".repeat(64)}"},
                      {"name":"Acronome-android.apk","size":12,"browser_download_url":"$url","digest":${if (digest == null) "null" else "\"$digest\""}}]}"""

    private class Http(private val answers: Map<String, ByteArray>) : HttpClient {
        override suspend fun post(url: String, headers: Map<String, String>, body: String, timeoutMs: Int) = error("unused")
        override suspend fun getBytes(url: String, timeoutMs: Int, onProgress: (Long, Long) -> Unit): ByteArray =
            answers[url] ?: throw java.io.IOException("HTTP 404")
    }

    @Test fun versionOrder() {
        assertEquals(0, Updates.compareVersions("1.0", "1.0.0"))
        assertEquals(0, Updates.compareVersions("v1.0.0", "1.0"))
        assertTrue(Updates.compareVersions("1.0.1", "1.0") > 0)
        assertTrue(Updates.compareVersions("0.6.0", "1.0.0") < 0)
        assertTrue(Updates.compareVersions("1.10", "1.9") > 0, "numeric, not alphabetical")
    }

    @Test fun newerReleaseWithMatchingAsset() {
        val u = Updates.parseLatest(release(), "1.0.0", "Acronome-android.apk")!!
        assertEquals("1.1.0", u.version)
        assertEquals("Acronome-android.apk", u.assetName)
        assertEquals(sha, u.sha256)
        assertEquals(12, u.size)
    }

    @Test fun sameOrOlderOrOtherPlatformIsNoUpdate() {
        assertNull(Updates.parseLatest(release("v1.0.0"), "1.0.0", "Acronome-android.apk"))
        assertNull(Updates.parseLatest(release("v0.9"), "1.0.0", "Acronome-android.apk"))
        assertNull(Updates.parseLatest(release(), "1.0.0", "Acronome-mac.zip"))
        assertNull(Updates.parseLatest(release(extra = "").replace("\"prerelease\":false", "\"prerelease\":true"), "1.0.0", "Acronome-android.apk"))
    }

    @Test fun refusesMissingChecksumAndForeignUrls() {
        assertFailsWith<UpdateException> { Updates.parseLatest(release(digest = null), "1.0.0", "Acronome-android.apk") }
        assertFailsWith<UpdateException> { Updates.parseLatest(release(digest = "sha256:zz"), "1.0.0", "Acronome-android.apk") }
        assertFailsWith<UpdateException> { Updates.parseLatest(release(url = "https://evil.example/Acronome-android.apk"), "1.0.0", "Acronome-android.apk") }
        assertFailsWith<UpdateException> { Updates.parseLatest("not json", "1.0.0", "Acronome-android.apk") }
    }

    @Test fun downloadChecksEverything() = runTest {
        val file = "hello update".encodeToByteArray()
        val info = UpdateInfo("1.1.0", "", "", "f.apk", "https://github.com/hadiazraq/acronome-kmp/releases/download/v1.1.0/f.apk", file.size.toLong(), sha256Hex(file))
        assertEquals(file.toList(), Updates.download(Http(mapOf(info.assetUrl to file)), info) {}.toList())
        val bad = assertFailsWith<UpdateException> { Updates.download(Http(mapOf(info.assetUrl to "tampered".encodeToByteArray())), info) {} }
        assertTrue("checksum" in bad.message!!)
        assertFailsWith<UpdateException> { Updates.download(Http(emptyMap()), info) {} }
    }

    @Test fun checkReadsTheLatestReleaseEndpoint() = runTest {
        val api = "https://api.github.com/repos/hadiazraq/acronome-kmp/releases/latest"
        assertEquals("1.1.0", Updates.check(Http(mapOf(api to release().encodeToByteArray())), "1.0.0", "Acronome-android.apk")!!.version)
        assertNull(Updates.check(Http(mapOf(api to release().encodeToByteArray())), "1.1.0", "Acronome-android.apk"))
        assertFailsWith<UpdateException> { Updates.check(Http(emptyMap()), "1.0.0", "Acronome-android.apk") }
    }
}
