package vn.projectb.network

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.File
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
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

        val first = assertIs<CatalogResult.Fresh<RemoteThemePage>>(client.fetchThemes("https://keyboard.tam003.cloud"))
        assertEquals("sakura", first.data.items.single().slug)

        mode = 1
        val revalidated = assertIs<CatalogResult.Fresh<RemoteThemePage>>(client.fetchThemes("https://keyboard.tam003.cloud"))
        assertEquals("\"kb-abc123\"", seenIfNoneMatch)
        assertEquals("Anh đào", revalidated.data.items.single().name)

        mode = 2
        val offline = assertIs<CatalogResult.CachedOffline<RemoteThemePage>>(client.fetchThemes("https://keyboard.tam003.cloud"))
        assertEquals(1, offline.data.items.size)
        assertTrue(offline.reason.contains("ngoại tuyến"))
        client.close()
    }

    @Test
    fun fetchThemesParsesStoreMetadataAndFallsBackSafelyOnLegacyPayload() = runTest {
        val jsonHeaders = headersOf(HttpHeaders.ContentType to listOf("application/json"))
        val body = """
            {
              "data": {
                "items": [
                  {
                    "id": "t1", "slug": "aurora", "name": "Cực quang",
                    "description": "Đêm Bắc Cực", "category": "space", "isFeatured": true,
                    "effect": "AURORA_SILK", "keyShape": "GLOSSY_GLASS", "animatedImage": true,
                    "source": "community", "authorName": "Minh Anh",
                    "packageUrl": "/f/a.kbtheme", "packageSha256": "${"a".repeat(64)}",
                    "packageSizeBytes": 4096, "downloadCount": 88, "tags": ["cực quang"]
                  },
                  {
                    "id": "t2", "slug": "legacy", "name": "Cũ",
                    "packageUrl": "/f/b.kbtheme", "packageSha256": "${"b".repeat(64)}",
                    "tags": ["cộng đồng", "nền động"]
                  }
                ],
                "total": 2, "page": 1, "perPage": 50
              },
              "error": null
            }
        """.trimIndent()
        val client = KeyboardApiClient(MockEngine { respond(body, HttpStatusCode.OK, jsonHeaders) })
        try {
            val res = assertIs<CatalogResult.Fresh<RemoteThemePage>>(client.fetchThemes("https://keyboard.tam003.cloud"))
            val aurora = res.data.items[0]
            assertEquals("space", aurora.normalizedCategory)
            assertTrue(aurora.isFeatured)
            assertEquals("AURORA_SILK", aurora.effect)
            assertEquals("GLOSSY_GLASS", aurora.keyShape)
            assertTrue(aurora.isAnimated)
            assertTrue(aurora.isCommunity)
            assertFalse(aurora.isSystem)
            assertEquals("Minh Anh", aurora.authorName)

            val legacy = res.data.items[1]
            assertEquals("general", legacy.normalizedCategory)
            assertFalse(legacy.isFeatured)
            assertTrue(legacy.isCommunity)
            assertTrue(legacy.isAnimated)
            assertNull(legacy.authorName)
        } finally {
            client.close()
        }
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

        val err = assertIs<CatalogResult.Error>(client.searchGifs("https://keyboard.tam003.cloud", "meo"))
        assertEquals(503, err.statusCode)
        assertEquals("Chưa cấu hình nhà cung cấp GIF.", err.message)

        configured = true
        val ok = assertIs<CatalogResult.Fresh<RemoteGifResponse>>(client.searchGifs("https://keyboard.tam003.cloud", "meo"))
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
            assertEquals("https://keyboard.tam003.cloud/storage/keyboard/packs/s1.webp", request.url.toString())
            respond(payload, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/webp"))
        }
        val client = KeyboardApiClient(engine)

        val goodTarget = File(temp.root, "good.webp")
        val ok = assertIs<DownloadResult.Success>(
            client.downloadVerifiedFile("https://keyboard.tam003.cloud", "/storage/keyboard/packs/s1.webp", goodTarget, goodHash),
        )
        assertEquals(goodHash, ok.sha256)
        assertTrue(goodTarget.isFile)

        val badTarget = File(temp.root, "bad.webp")
        assertIs<DownloadResult.HashMismatch>(
            client.downloadVerifiedFile("https://keyboard.tam003.cloud", "/storage/keyboard/packs/s1.webp", badTarget, "0".repeat(64)),
        )
        assertFalse(badTarget.exists())
        client.close()
    }

    @Test
    fun resolveUrlRejectsUnsafeSchemes() {
        assertEquals(
            "https://keyboard.tam003.cloud/storage/keyboard/themes/a.kbtheme",
            KeyboardApiClient.resolveUrl("https://keyboard.tam003.cloud/", "/storage/keyboard/themes/a.kbtheme"),
        )
        assertEquals(
            "https://cdn.example.com/assets/a.webp",
            KeyboardApiClient.resolveUrl("https://keyboard.tam003.cloud", "https://cdn.example.com/assets/a.webp"),
        )
        assertNull(KeyboardApiClient.resolveUrl("https://keyboard.tam003.cloud", "file:///etc/passwd"))
        assertNull(KeyboardApiClient.resolveUrl("https://keyboard.tam003.cloud", "javascript:alert(1)"))
        assertNull(KeyboardApiClient.resolveUrl("https://keyboard.tam003.cloud", "https:foo"))
        assertNull(KeyboardApiClient.resolveUrl("https://keyboard.tam003.cloud", "http:///etc/passwd"))
        assertNull(KeyboardApiClient.resolveUrl("https://keyboard.tam003.cloud", "//evil.com/x"))
        assertNull(KeyboardApiClient.resolveUrl("https://keyboard.tam003.cloud", "///evil.com/x"))
        assertNull(KeyboardApiClient.normalizeBaseUrl("ftp://example.com"))
    }

    @Test
    fun invalidSlugsAreRejectedWithoutNetworkCalls() = runTest {
        var called = false
        val engine = MockEngine {
            called = true
            respond("", HttpStatusCode.OK)
        }
        val client = KeyboardApiClient(engine)
        val badSlugs = listOf("", "   ", ".", "..", "a/b", "a\\b", "bad\u0000slug")

        for (slug in badSlugs) {
            val themeErr = assertIs<CatalogResult.Error>(client.fetchTheme("https://keyboard.tam003.cloud", slug))
            assertEquals("Mã định danh không hợp lệ", themeErr.message)
            val packErr = assertIs<CatalogResult.Error>(client.fetchPack("https://keyboard.tam003.cloud", slug))
            assertEquals("Mã định danh không hợp lệ", packErr.message)
            assertNull(client.recordThemeDownload("https://keyboard.tam003.cloud", slug))
            assertNull(client.recordPackDownload("https://keyboard.tam003.cloud", slug))
        }
        assertFalse(called, "Slug không hợp lệ phải bị chặn trước khi gọi mạng")
        client.close()
    }

    @Test
    fun fetchThemeFetchPacksFetchPackTrendingGifsAndRecordDownloads() = runTest {
        val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
        val sha = "b".repeat(64)
        val engine = MockEngine { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/api/keyboard/v1/themes/sakura" -> respond(
                    """
                    {
                      "data": {
                        "id": "t1", "slug": "sakura", "name": "Anh đào",
                        "packageUrl": "/storage/sakura.kbtheme", "packageSha256": "$sha",
                        "packageSizeBytes": 2048, "version": 3, "downloadCount": 15
                      },
                      "error": null
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    jsonHeaders,
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/api/keyboard/v1/packs" -> {
                    assertEquals("sticker", request.url.parameters["kind"])
                    assertEquals("meo", request.url.parameters["q"])
                    assertEquals("cute", request.url.parameters["tag"])
                    assertEquals("2", request.url.parameters["page"])
                    assertEquals("20", request.url.parameters["perPage"])
                    respond(
                        """
                        {
                          "data": {
                            "items": [{
                              "id": "p1", "slug": "meo-cute", "name": "Mèo dễ thương",
                              "kind": "sticker", "itemCount": 2, "version": 1
                            }],
                            "total": 1, "page": 2, "perPage": 20
                          },
                          "error": null
                        }
                        """.trimIndent(),
                        HttpStatusCode.OK,
                        jsonHeaders,
                    )
                }
                request.method == HttpMethod.Get && request.url.encodedPath == "/api/keyboard/v1/packs/meo-cute" -> respond(
                    """
                    {
                      "data": {
                        "id": "p1", "slug": "meo-cute", "name": "Mèo dễ thương",
                        "kind": "sticker", "itemCount": 1, "version": 1,
                        "items": [{
                          "id": "i1", "url": "/storage/i1.webp", "mime": "image/webp",
                          "width": 512, "height": 512, "sizeBytes": 4096, "sha256": "$sha", "sortOrder": 0
                        }]
                      },
                      "error": null
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    jsonHeaders,
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/api/keyboard/v1/gifs/trending" -> {
                    assertEquals("klipy", request.url.parameters["provider"])
                    assertEquals("12", request.url.parameters["limit"])
                    assertEquals("c2", request.url.parameters["cursor"])
                    respond(
                        """
                        {
                          "data": {
                            "provider": "klipy",
                            "attribution": { "name": "KLIPY", "text": "Powered by KLIPY", "url": "https://klipy.com" },
                            "allowOfflineDownload": false,
                            "nextCursor": "c3",
                            "items": [{
                              "remoteId": "klipy:9", "title": "Vỗ tay",
                              "previewUrl": "https://cdn.klipy/sm.gif",
                              "fullUrl": "https://cdn.klipy/full.gif"
                            }]
                          },
                          "error": null
                        }
                        """.trimIndent(),
                        HttpStatusCode.OK,
                        jsonHeaders,
                    )
                }
                request.method == HttpMethod.Post && request.url.encodedPath == "/api/keyboard/v1/themes/sakura/download" -> respond(
                    """{"data":{"slug":"sakura","downloadCount":16,"counted":true},"error":null}""",
                    HttpStatusCode.OK,
                    jsonHeaders,
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/api/keyboard/v1/packs/meo-cute/download" -> respond(
                    """{"data":{"slug":"meo-cute","downloadCount":42,"counted":true},"error":null}""",
                    HttpStatusCode.OK,
                    jsonHeaders,
                )
                else -> respond("", HttpStatusCode.NotFound, jsonHeaders)
            }
        }
        val client = KeyboardApiClient(engine)

        val theme = assertIs<CatalogResult.Fresh<RemoteTheme>>(client.fetchTheme("https://keyboard.tam003.cloud", "sakura"))
        assertEquals("Anh đào", theme.data.name)

        val packs = assertIs<CatalogResult.Fresh<RemotePackPage>>(
            client.fetchPacks("https://keyboard.tam003.cloud", kind = "sticker", query = "meo", tag = "cute", page = 2, perPage = 20),
        )
        assertEquals("meo-cute", packs.data.items.single().slug)

        val pack = assertIs<CatalogResult.Fresh<RemotePackDetail>>(client.fetchPack("https://keyboard.tam003.cloud", "meo-cute"))
        assertEquals("i1", pack.data.items.single().id)

        val trending = assertIs<CatalogResult.Fresh<RemoteGifResponse>>(
            client.trendingGifs("https://keyboard.tam003.cloud", provider = "klipy", limit = 12, cursor = "c2"),
        )
        assertEquals("klipy:9", trending.data.items.single().remoteId)
        assertEquals("c3", trending.data.nextCursor)

        val themeCount = assertNotNull(client.recordThemeDownload("https://keyboard.tam003.cloud", "sakura"))
        assertEquals(16, themeCount.downloadCount)
        assertTrue(themeCount.counted)

        val packCount = assertNotNull(client.recordPackDownload("https://keyboard.tam003.cloud", "meo-cute"))
        assertEquals(42, packCount.downloadCount)
        assertTrue(packCount.counted)

        client.close()
    }

    @Test
    fun http502AndHttp429ReturnLocalizedErrorsAndFallbackToCache() = runTest {
        var statusToReturn = HttpStatusCode.OK
        val themeBody = """
            {
              "data": {
                "items": [{
                  "id": "t1", "slug": "sakura", "name": "Anh đào",
                  "packageUrl": "/storage/sakura.kbtheme", "packageSha256": "${"c".repeat(64)}"
                }],
                "total": 1, "page": 1, "perPage": 50
              },
              "error": null
            }
        """.trimIndent()
        val engine = MockEngine { request ->
            if (request.url.encodedPath == "/api/keyboard/v1/gifs/trending") {
                respond("", HttpStatusCode.BadGateway)
            } else if (statusToReturn == HttpStatusCode.OK) {
                respond(themeBody, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            } else {
                respond("", statusToReturn)
            }
        }
        val cache = CatalogDiskCache(File(temp.root, "fallback-cache"))
        val client = KeyboardApiClient(engine, cache)

        // HTTP 502 trên endpoint không cache trả về lỗi 502 rõ ràng.
        val err502 = assertIs<CatalogResult.Error>(client.trendingGifs("https://keyboard.tam003.cloud"))
        assertEquals(502, err502.statusCode)
        assertTrue(err502.message.contains("GIF"))

        // Nạp cache trước, sau đó kiểm tra fallback cho cả 429 và 502.
        assertIs<CatalogResult.Fresh<RemoteThemePage>>(client.fetchThemes("https://keyboard.tam003.cloud"))

        statusToReturn = HttpStatusCode.TooManyRequests
        val cachedOn429 = assertIs<CatalogResult.CachedOffline<RemoteThemePage>>(
            client.fetchThemes("https://keyboard.tam003.cloud"),
        )
        assertEquals("sakura", cachedOn429.data.items.single().slug)
        assertTrue(cachedOn429.reason.contains("quá nhanh"))

        statusToReturn = HttpStatusCode.BadGateway
        val cachedOn502 = assertIs<CatalogResult.CachedOffline<RemoteThemePage>>(
            client.fetchThemes("https://keyboard.tam003.cloud"),
        )
        assertEquals("sakura", cachedOn502.data.items.single().slug)
        client.close()
    }

    @Test
    fun downloadVerifiedFileAbortsEarlyWhenContentLengthExceedsMaxBytes() = runTest {
        val engine = MockEngine {
            // Nội dung trả về 0 byte nhưng khai báo Content-Length vượt ngưỡng: chỉ kiểm tra sớm mới trả về TooLarge.
            respond(
                content = ByteArray(0),
                status = HttpStatusCode.OK,
                headers = headersOf(
                    HttpHeaders.ContentType to listOf("application/octet-stream"),
                    HttpHeaders.ContentLength to listOf("10000000"),
                ),
            )
        }
        val client = KeyboardApiClient(engine)
        val target = File(temp.root, "too-big.kbtheme")

        val result = client.downloadVerifiedFile(
            baseUrl = "https://keyboard.tam003.cloud",
            rawUrl = "/storage/big.kbtheme",
            target = target,
            maxBytes = 1024L,
        )
        val tooLarge = assertIs<DownloadResult.TooLarge>(result)
        assertEquals(1024L, tooLarge.limitBytes)
        assertFalse(target.exists())
        assertTrue(temp.root.listFiles().orEmpty().isEmpty())
        client.close()
    }

    @Test
    fun resolveExternalStickerPackPostsUrlAndParsesPreviewAndErrors() = runTest {
        var seenMethod: HttpMethod? = null
        var seenPath = ""
        var returnError = false
        val jsonHeaders = headersOf(HttpHeaders.ContentType to listOf("application/json"))
        val engine = MockEngine { request ->
            seenMethod = request.method
            seenPath = request.url.encodedPath
            if (returnError) {
                respond(
                    """{"data":null,"error":{"code":"ZALO_PACK_UNAVAILABLE","message":"Không đọc được bộ sticker từ Zalo Store."}}""",
                    HttpStatusCode.BadGateway,
                    jsonHeaders,
                )
            } else {
                respond(
                    """
                    {
                      "data": {
                        "provider": "telegram",
                        "sourceId": "yabo66",
                        "slug": "tg-yabo66",
                        "canonicalUrl": "https://t.me/addstickers/yabo66",
                        "title": "Yabo 66",
                        "totalCount": 90,
                        "supportedCount": 90,
                        "offset": 60,
                        "limit": 30,
                        "hasMore": false,
                        "nextOffset": null,
                        "truncated": true,
                        "counts": { "staticWebp": 1, "videoWebm": 1, "tgsThumb": 0, "skippedTgs": 0, "zaloWebp": 0, "zaloSprite": 0 },
                        "warnings": [],
                        "items": [
                          { "id": "s1", "assetUrl": "/api/keyboard/v1/stickers/asset?token=t1.sig", "format": "webp", "kind": "sticker", "animated": false, "emoji": "😺", "label": "Yabo 66 😺", "width": 512, "height": 512 },
                          { "id": "s2", "assetUrl": "/api/keyboard/v1/stickers/asset?token=t2.sig", "format": "webm", "kind": "gif", "animated": true, "emoji": "🔥", "label": "Yabo 66 🔥", "width": 512, "height": 512 }
                        ]
                      },
                      "error": null
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    jsonHeaders,
                )
            }
        }
        val client = KeyboardApiClient(engine)
        try {
            val fresh = assertIs<CatalogResult.Fresh<RemoteExternalStickerPack>>(
                client.resolveExternalStickerPack(
                    "https://keyboard.tam003.cloud",
                    "https://t.me/addstickers/yabo66",
                    offset = 60,
                    limit = 30,
                ),
            )
            assertEquals(HttpMethod.Post, seenMethod)
            assertEquals("/api/keyboard/v1/stickers/resolve", seenPath)
            assertEquals("telegram", fresh.data.provider)
            assertEquals("yabo66", fresh.data.sourceId)
            assertEquals(60, fresh.data.offset)
            assertEquals(30, fresh.data.limit)
            assertFalse(fresh.data.hasMore)
            assertTrue(fresh.data.truncated)
            assertEquals(2, fresh.data.items.size)
            assertEquals(1, fresh.data.counts.videoWebm)
            assertTrue(fresh.data.items[1].animated)

            returnError = true
            val err = assertIs<CatalogResult.Error>(
                client.resolveExternalStickerPack("https://keyboard.tam003.cloud", "https://stickers.zaloapp.com/oa/detail?cid=10523"),
            )
            assertEquals(502, err.statusCode)
            assertEquals("ZALO_PACK_UNAVAILABLE", err.code)
            assertTrue(err.message.contains("Zalo Store"))
        } finally {
            client.close()
        }
    }

    @Test
    fun searchZaloStickerCatalogQueriesEndpointAndParsesItems() = runTest {
        var seenPath = ""
        var seenQuery: String? = null
        var seenSection: String? = null
        val jsonHeaders = headersOf(HttpHeaders.ContentType to listOf("application/json"))
        val engine = MockEngine { request ->
            seenPath = request.url.encodedPath
            seenQuery = request.url.parameters["q"]
            seenSection = request.url.parameters["section"]
            respond(
                """
                {
                  "data": {
                    "section": "all",
                    "query": "gau",
                    "total": 1,
                    "items": [
                      {
                        "id": "gau_01",
                        "name": "Gấu Đụt & Cánh Cụt",
                        "author": "Artist VN",
                        "price": "Miễn phí",
                        "totalLabel": "20 sticker",
                        "totalCount": 20,
                        "thumbUrl": "/api/keyboard/v1/stickers/asset?token=th.sig&preview=1",
                        "canonicalUrl": "https://stickers.zaloapp.com/oa/detail?cid=gau_01"
                      }
                    ]
                  },
                  "error": null
                }
                """.trimIndent(),
                HttpStatusCode.OK,
                jsonHeaders,
            )
        }
        val client = KeyboardApiClient(engine)
        try {
            val res = assertIs<CatalogResult.Fresh<RemoteZaloCatalogResponse>>(
                client.searchZaloStickerCatalog("https://keyboard.tam003.cloud", query = "gau", section = "all", limit = 20),
            )
            assertEquals("/api/keyboard/v1/stickers/zalo/search", seenPath)
            assertEquals("gau", seenQuery)
            assertEquals("all", seenSection)
            assertEquals(1, res.data.total)
            assertEquals("Gấu Đụt & Cánh Cụt", res.data.items.single().name)
            assertEquals("https://stickers.zaloapp.com/oa/detail?cid=gau_01", res.data.items.single().canonicalUrl)
        } finally {
            client.close()
        }
    }
}
