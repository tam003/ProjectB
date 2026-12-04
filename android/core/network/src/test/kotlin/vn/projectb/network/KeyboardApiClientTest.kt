package vn.projectb.network

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.File
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class KeyboardApiClientTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun fetchThemesSupportsEtag304AndOfflineFallback() = runTest {
        var mode = 0
        var seenIfNoneMatch: String? = null
        val jsonHeaders = headersOf(
            HttpHeaders.ContentType to listOf("application/json"),
            HttpHeaders.ETag to listOf("\"kb-abc123\""),
        )
        val themeBody = """
            {
              "data": {
                "items": [{
                  "id": "t1", "slug": "sakura", "name": "Anh đào",
                  "description": "Hồng nhạt", "previewUrl": "/storage/keyboard/themes/p.webp",
                  "packageUrl": "/storage/keyboard/themes/sakura.kbtheme",
                  "packageSha256": "${"a".repeat(64)}", "packageSizeBytes": 1234,
                  "version": 2, "minAppVersion": 1, "downloadCount": 9, "tags": ["pastel"]
                }],
                "total": 1, "page": 1, "perPage": 50
              },
              "error": null
            }
        """.trimIndent()

        val engine = MockEngine { request ->
            seenIfNoneMatch = request.headers[HttpHeaders.IfNoneMatch]
            when (mode) {
                0 -> respond(themeBody, HttpStatusCode.OK, jsonHeaders)
                1 -> respond("", HttpStatusCode.NotModified, jsonHeaders)
                else -> throw IOException("Mất mạng")
            }
        }
        val cache = CatalogDiskCache(File(temp.root, "cache"))
        val client = KeyboardApiClient(engine, cache)

        val first = assertIs<CatalogResult.Fresh<RemoteThemePage>>(client.fetchThemes("https://keyboard.tam003.com"))
        assertEquals("sakura", first.data.items.single().slug)

        mode = 1
        val revalidated = assertIs<CatalogResult.Fresh<RemoteThemePage>>(client.fetchThemes("https://keyboard.tam003.com"))
        assertEquals("\"kb-abc123\"", seenIfNoneMatch)
        assertEquals("Anh đào", revalidated.data.items.single().name)

        mode = 2
        val offline = assertIs<CatalogResult.CachedOffline<RemoteThemePage>>(client.fetchThemes("https://keyboard.tam003.com"))
        assertEquals(1, offline.data.items.size)
        assertTrue(offline.reason.contains("ngoại tuyến"))
        client.close()
    }

    @Test
    fun searchGifsParsesAttributionAndPropagates503ErrorMessage() = runTest {
        var configured = false
        val engine = MockEngine { request ->
            assertEquals("/api/keyboard/v1/gifs/search", request.url.encodedPath)
            assertEquals("meo", request.url.parameters["q"])
            if (!configured) {
                respond(
                    """{"data":null,"error":{"code":"GIF_PROVIDER_UNCONFIGURED","message":"Chưa cấu hình nhà cung cấp GIF."}}""",
                    HttpStatusCode.ServiceUnavailable,
                    headersOf(HttpHeaders.ContentType, "application/json"),
                )
            } else {
                respond(
                    """
                    {
                      "data": {
                        "provider": "giphy",
                        "attribution": { "name": "GIPHY", "text": "Powered by GIPHY", "url": "https://giphy.com" },
                        "allowOfflineDownload": false,
                        "nextCursor": "24",
                        "items": [{
                          "remoteId": "giphy:1", "title": "Mèo vui",
                          "previewUrl": "https://cdn.example/sm.gif",
                          "fullUrl": "https://cdn.example/orig.gif",
                          "mime": "image/gif", "width": 320, "height": 240, "sizeBytes": 50000
                        }]
                      },
                      "error": null
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }
        }
        val client = KeyboardApiClient(engine)

        val err = assertIs<CatalogResult.Error>(client.searchGifs("https://keyboard.tam003.com", "meo"))
        assertEquals(503, err.statusCode)
        assertEquals("Chưa cấu hình nhà cung cấp GIF.", err.message)

        configured = true
        val ok = assertIs<CatalogResult.Fresh<RemoteGifResponse>>(client.searchGifs("https://keyboard.tam003.com", "meo"))
        assertEquals("Powered by GIPHY", ok.data.attribution.text)
        assertFalse(ok.data.allowOfflineDownload)
        assertEquals("giphy:1", ok.data.items.single().remoteId)
        client.close()
    }

    @Test
    fun downloadVerifiedFileVerifiesSha256AndDeletesCorruptedFile() = runTest {
        val payload = "sticker-bytes".toByteArray()
        val goodHash = FileVerifier.sha256Hex(payload)
        val engine = MockEngine { request ->
            assertEquals("https://keyboard.tam003.com/storage/keyboard/packs/s1.webp", request.url.toString())
            respond(payload, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/webp"))
        }
        val client = KeyboardApiClient(engine)

        val goodTarget = File(temp.root, "good.webp")
        val ok = assertIs<DownloadResult.Success>(
            client.downloadVerifiedFile("https://keyboard.tam003.com", "/storage/keyboard/packs/s1.webp", goodTarget, goodHash),
        )
        assertEquals(goodHash, ok.sha256)
        assertTrue(goodTarget.isFile)

        val badTarget = File(temp.root, "bad.webp")
        assertIs<DownloadResult.HashMismatch>(
            client.downloadVerifiedFile("https://keyboard.tam003.com", "/storage/keyboard/packs/s1.webp", badTarget, "0".repeat(64)),
        )
        assertFalse(badTarget.exists())
        client.close()
    }

    @Test
    fun resolveUrlRejectsUnsafeSchemes() {
        assertEquals(
            "https://keyboard.tam003.com/storage/keyboard/themes/a.kbtheme",
            KeyboardApiClient.resolveUrl("https://keyboard.tam003.com/", "/storage/keyboard/themes/a.kbtheme"),
        )
        assertNull(KeyboardApiClient.resolveUrl("https://keyboard.tam003.com", "file:///etc/passwd"))
        assertNull(KeyboardApiClient.resolveUrl("https://keyboard.tam003.com", "javascript:alert(1)"))
        assertNull(KeyboardApiClient.normalizeBaseUrl("ftp://example.com"))
    }
}
