package vn.projectb.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentLength
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.jvm.javaio.toInputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Client Ktor gọi API công khai `/api/keyboard/v1` của module `keyboard` trong tam003.
 * Hỗ trợ ETag (`304 Not Modified`), cache danh mục trên đĩa khi mất mạng và tải tệp kiểm tra SHA-256.
 */
class KeyboardApiClient(
    engine: HttpClientEngine? = null,
    private val cache: CatalogDiskCache? = null,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : Closeable {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val client: HttpClient = if (engine != null) {
        HttpClient(engine) { installTimeouts() }
    } else {
        HttpClient(OkHttp) { installTimeouts() }
    }

    private fun io.ktor.client.HttpClientConfig<*>.installTimeouts() {
        install(HttpTimeout) {
            connectTimeoutMillis = CONNECT_TIMEOUT_MS
            requestTimeoutMillis = REQUEST_TIMEOUT_MS
            socketTimeoutMillis = SOCKET_TIMEOUT_MS
        }
    }

    suspend fun fetchThemes(
        baseUrl: String,
        query: String? = null,
        tag: String? = null,
        page: Int = 1,
        perPage: Int = 50,
    ): CatalogResult<RemoteThemePage> {
        val url = apiUrl(baseUrl, "/api/keyboard/v1/themes")
            ?: return CatalogResult.Error("Địa chỉ máy chủ không hợp lệ")
        val params = buildMap {
            if (!query.isNullOrBlank()) put("q", query.trim())
            if (!tag.isNullOrBlank()) put("tag", tag.trim())
            put("page", page.toString())
            put("perPage", perPage.toString())
        }
        return fetchCached(url, params, ApiEnvelope.serializer(RemoteThemePage.serializer())) { it }
    }

    suspend fun fetchTheme(baseUrl: String, slug: String): CatalogResult<RemoteTheme> {
        val safeSlug = safeSlugSegment(slug)
            ?: return CatalogResult.Error("Mã định danh không hợp lệ")
        val url = apiUrl(baseUrl, "/api/keyboard/v1/themes/$safeSlug")
            ?: return CatalogResult.Error("Địa chỉ máy chủ không hợp lệ")
        return fetchCached(url, emptyMap(), ApiEnvelope.serializer(RemoteTheme.serializer())) { it }
    }

    suspend fun fetchPacks(
        baseUrl: String,
        kind: String? = null,
        query: String? = null,
        tag: String? = null,
        page: Int = 1,
        perPage: Int = 50,
    ): CatalogResult<RemotePackPage> {
        val url = apiUrl(baseUrl, "/api/keyboard/v1/packs")
            ?: return CatalogResult.Error("Địa chỉ máy chủ không hợp lệ")
        val params = buildMap {
            if (!kind.isNullOrBlank()) put("kind", kind.trim())
            if (!query.isNullOrBlank()) put("q", query.trim())
            if (!tag.isNullOrBlank()) put("tag", tag.trim())
            put("page", page.toString())
            put("perPage", perPage.toString())
        }
        return fetchCached(url, params, ApiEnvelope.serializer(RemotePackPage.serializer())) { it }
    }

    suspend fun fetchPack(baseUrl: String, slug: String): CatalogResult<RemotePackDetail> {
        val safeSlug = safeSlugSegment(slug)
            ?: return CatalogResult.Error("Mã định danh không hợp lệ")
        val url = apiUrl(baseUrl, "/api/keyboard/v1/packs/$safeSlug")
            ?: return CatalogResult.Error("Địa chỉ máy chủ không hợp lệ")
        return fetchCached(url, emptyMap(), ApiEnvelope.serializer(RemotePackDetail.serializer())) { it }
    }

    suspend fun searchGifs(
        baseUrl: String,
        query: String,
        provider: String? = null,
        limit: Int = 24,
        cursor: String? = null,
    ): CatalogResult<RemoteGifResponse> {
        val clean = query.trim()
        if (clean.isEmpty()) return CatalogResult.Error("Hãy nhập từ khoá tìm GIF")
        val url = apiUrl(baseUrl, "/api/keyboard/v1/gifs/search")
            ?: return CatalogResult.Error("Địa chỉ máy chủ không hợp lệ")
        val params = buildMap {
            put("q", clean)
            if (!provider.isNullOrBlank()) put("provider", provider.trim())
            put("limit", limit.coerceIn(1, 50).toString())
            if (!cursor.isNullOrBlank()) put("cursor", cursor.trim())
        }
        return fetchDirect(url, params, ApiEnvelope.serializer(RemoteGifResponse.serializer()))
    }

    suspend fun trendingGifs(
        baseUrl: String,
        provider: String? = null,
        limit: Int = 24,
        cursor: String? = null,
    ): CatalogResult<RemoteGifResponse> {
        val url = apiUrl(baseUrl, "/api/keyboard/v1/gifs/trending")
            ?: return CatalogResult.Error("Địa chỉ máy chủ không hợp lệ")
        val params = buildMap {
            if (!provider.isNullOrBlank()) put("provider", provider.trim())
            put("limit", limit.coerceIn(1, 50).toString())
            if (!cursor.isNullOrBlank()) put("cursor", cursor.trim())
        }
        return fetchDirect(url, params, ApiEnvelope.serializer(RemoteGifResponse.serializer()))
    }

    suspend fun recordThemeDownload(baseUrl: String, slug: String): DownloadCountResponse? {
        val safeSlug = safeSlugSegment(slug) ?: return null
        return postDownload(baseUrl, "/api/keyboard/v1/themes/$safeSlug/download")
    }

    suspend fun recordPackDownload(baseUrl: String, slug: String): DownloadCountResponse? {
        val safeSlug = safeSlugSegment(slug) ?: return null
        return postDownload(baseUrl, "/api/keyboard/v1/packs/$safeSlug/download")
    }

    /** Tìm kiếm hoặc duyệt danh mục bộ sticker Zalo Store bằng văn bản (hỗ trợ tiếng Việt không dấu). */
    suspend fun searchZaloStickerCatalog(
        baseUrl: String,
        query: String = "",
        section: String = "hot",
        limit: Int = 24,
    ): CatalogResult<RemoteZaloCatalogResponse> {
        val url = apiUrl(baseUrl, "/api/keyboard/v1/stickers/zalo/search")
            ?: return CatalogResult.Error("Địa chỉ máy chủ không hợp lệ")
        val cleanQuery = query.trim()
        val params = buildMap {
            if (cleanQuery.isNotEmpty()) put("q", cleanQuery)
            put("section", section.ifBlank { "hot" })
            put("limit", limit.coerceIn(1, 60).toString())
        }
        return fetchDirect(url, params, ApiEnvelope.serializer(RemoteZaloCatalogResponse.serializer()))
    }

    /** Phân giải link bộ sticker Telegram (`t.me/addstickers/...`) hoặc Zalo Store theo từng đợt (`offset`/`limit`). */
    suspend fun resolveExternalStickerPack(
        baseUrl: String,
        rawUrl: String,
        offset: Int = 0,
        limit: Int? = null,
    ): CatalogResult<RemoteExternalStickerPack> = withContext(io) {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) return@withContext CatalogResult.Error("Hãy nhập link bộ sticker Telegram hoặc Zalo")
        val url = apiUrl(baseUrl, "/api/keyboard/v1/stickers/resolve")
            ?: return@withContext CatalogResult.Error("Địa chỉ máy chủ không hợp lệ")
        val reqPayload = ExternalStickerResolveRequest(
            url = clean,
            offset = offset.coerceAtLeast(0),
            limit = limit?.coerceIn(1, 120),
        )
        try {
            val response = client.post(url) {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(ExternalStickerResolveRequest.serializer(), reqPayload))
            }
            val body = response.bodyAsText()
            if (!response.status.isSuccess()) {
                return@withContext parseError(body, response.status.value)
            }
            val envelope = json.decodeFromString(ApiEnvelope.serializer(RemoteExternalStickerPack.serializer()), body)
            val data = envelope.data
            if (data != null) {
                CatalogResult.Fresh(data)
            } else {
                CatalogResult.Error(
                    envelope.error?.message ?: "Phản hồi từ máy chủ trống",
                    statusCode = response.status.value,
                    code = envelope.error?.code,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: SerializationException) {
            CatalogResult.Error("Dữ liệu máy chủ trả về không hợp lệ")
        } catch (_: Exception) {
            CatalogResult.Error("Không thể kết nối tới máy chủ. Kiểm tra lại mạng.")
        }
    }

    suspend fun downloadVerifiedFile(
        baseUrl: String,
        rawUrl: String,
        target: File,
        expectedSha256: String? = null,
        maxBytes: Long = DEFAULT_MAX_DOWNLOAD_BYTES,
    ): DownloadResult = withContext(io) {
        val resolved = resolveUrl(baseUrl, rawUrl)
            ?: return@withContext DownloadResult.Error("Đường dẫn tải tệp không hợp lệ", retryable = false)
        try {
            // Dùng prepareGet().execute để đọc theo luồng thật, tránh đệm cả phản hồi khổng lồ vào RAM.
            client.prepareGet(resolved).execute { response ->
                if (!response.status.isSuccess()) {
                    val retryable = response.status.value >= 500 || response.status == HttpStatusCode.TooManyRequests
                    return@execute DownloadResult.Error(
                        "Không tải được tệp (HTTP ${response.status.value})",
                        retryable = retryable,
                    )
                }
                response.contentLength()?.let { contentLength ->
                    if (contentLength > maxBytes) {
                        return@execute DownloadResult.TooLarge(maxBytes)
                    }
                }
                response.bodyAsChannel().toInputStream().use { stream ->
                    FileVerifier.writeVerified(stream, target, expectedSha256, maxBytes)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            DownloadResult.Error("Không kết nối được máy chủ khi tải tệp", retryable = true)
        } catch (e: Exception) {
            DownloadResult.Error(e.message ?: "Lỗi không xác định khi tải tệp", retryable = true)
        }
    }

    override fun close() {
        client.close()
    }

    private suspend fun postDownload(baseUrl: String, path: String): DownloadCountResponse? = withContext(io) {
        val url = apiUrl(baseUrl, path) ?: return@withContext null
        try {
            val response = client.post(url)
            if (!response.status.isSuccess()) return@withContext null
            json.decodeFromString(ApiEnvelope.serializer(DownloadCountResponse.serializer()), response.bodyAsText()).data
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun <T> fetchDirect(
        url: String,
        params: Map<String, String>,
        serializer: DeserializationStrategy<ApiEnvelope<T>>,
    ): CatalogResult<T> = withContext(io) {
        try {
            val response = client.get(url) {
                params.forEach { (k, v) -> parameter(k, v) }
            }
            val body = response.bodyAsText()
            if (!response.status.isSuccess()) {
                return@withContext parseError(body, response.status.value)
            }
            val envelope = json.decodeFromString(serializer, body)
            val data = envelope.data
            if (data != null) {
                CatalogResult.Fresh(data)
            } else {
                CatalogResult.Error(
                    envelope.error?.message ?: "Phản hồi từ máy chủ trống",
                    statusCode = response.status.value,
                    code = envelope.error?.code,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: SerializationException) {
            CatalogResult.Error("Dữ liệu máy chủ trả về không hợp lệ")
        } catch (_: Exception) {
            CatalogResult.Error("Không thể kết nối tới máy chủ. Kiểm tra lại mạng.")
        }
    }

    private suspend fun <T> fetchCached(
        url: String,
        params: Map<String, String>,
        serializer: DeserializationStrategy<ApiEnvelope<T>>,
        transform: (T) -> T,
    ): CatalogResult<T> = withContext(io) {
        val cacheKey = buildCacheKey(url, params)
        val cached = cache?.read(cacheKey)
        try {
            val response = client.get(url) {
                params.forEach { (k, v) -> parameter(k, v) }
                if (!cached?.etag.isNullOrBlank()) {
                    header(HttpHeaders.IfNoneMatch, cached!!.etag!!)
                }
            }
            if (response.status == HttpStatusCode.NotModified && cached != null) {
                val decoded = decodeCached(cached.body, serializer)
                if (decoded != null) return@withContext CatalogResult.Fresh(transform(decoded))
            }
            val body = response.bodyAsText()
            if (!response.status.isSuccess()) {
                val err = parseError(body, response.status.value)
                // Khi máy chủ lỗi tạm (5xx/429), ưu tiên hiện dữ liệu đã cache kèm cảnh báo.
                if (cached != null && (response.status.value >= 500 || response.status == HttpStatusCode.TooManyRequests)) {
                    val decoded = decodeCached(cached.body, serializer)
                    if (decoded != null) return@withContext CatalogResult.CachedOffline(transform(decoded), err.message)
                }
                return@withContext err
            }
            val envelope = json.decodeFromString(serializer, body)
            val data = envelope.data
            if (data != null) {
                cache?.write(cacheKey, response.headers[HttpHeaders.ETag], body)
                CatalogResult.Fresh(transform(data))
            } else {
                CatalogResult.Error(
                    envelope.error?.message ?: "Phản hồi từ máy chủ trống",
                    statusCode = response.status.value,
                    code = envelope.error?.code,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: SerializationException) {
            CatalogResult.Error("Dữ liệu máy chủ trả về không hợp lệ")
        } catch (_: Exception) {
            val offlineMessage = "Đang ngoại tuyến — hiển thị danh mục đã lưu"
            if (cached != null) {
                val decoded = decodeCached(cached.body, serializer)
                if (decoded != null) return@withContext CatalogResult.CachedOffline(transform(decoded), offlineMessage)
            }
            CatalogResult.Error("Không thể kết nối tới máy chủ. Kiểm tra lại mạng.")
        }
    }

    private fun <T> decodeCached(body: String, serializer: DeserializationStrategy<ApiEnvelope<T>>): T? = try {
        json.decodeFromString(serializer, body).data
    } catch (_: Exception) {
        null
    }

    private fun parseError(body: String, statusCode: Int): CatalogResult.Error {
        val parsed = try {
            json.decodeFromString(ErrorOnlyEnvelope.serializer(), body).error
        } catch (_: Exception) {
            null
        }
        val fallback = when (statusCode) {
            404 -> "Không tìm thấy nội dung yêu cầu"
            429 -> "Bạn gửi yêu cầu quá nhanh. Hãy thử lại sau."
            502 -> "Nhà cung cấp GIF đang gặp sự cố"
            503 -> "Dịch vụ tạm thời chưa sẵn sàng"
            else -> "Máy chủ trả về lỗi ($statusCode)"
        }
        return CatalogResult.Error(
            message = parsed?.message?.takeIf { it.isNotBlank() } ?: fallback,
            statusCode = statusCode,
            code = parsed?.code,
        )
    }

    @kotlinx.serialization.Serializable
    private data class ErrorOnlyEnvelope(val error: ApiErrorBody? = null)

    companion object {
        const val DEFAULT_BASE_URL = "https://keyboard.tam003.cloud"
        const val DEFAULT_MAX_DOWNLOAD_BYTES = 16L * 1024L * 1024L
        private const val CONNECT_TIMEOUT_MS = 10_000L
        private const val REQUEST_TIMEOUT_MS = 20_000L
        private const val SOCKET_TIMEOUT_MS = 15_000L

        fun normalizeBaseUrl(raw: String): String? {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return null
            return try {
                val uri = URI(trimmed)
                val scheme = uri.scheme?.lowercase()
                if ((scheme != "https" && scheme != "http") || uri.host.isNullOrBlank()) null else trimmed
            } catch (_: Exception) {
                null
            }
        }

        fun resolveUrl(baseUrl: String, rawUrl: String): String? {
            val clean = rawUrl.trim()
            // Từ chối URL tương đối theo giao thức (//evil.com/...) để tránh chuyển hướng sang máy chủ lạ.
            if (clean.isEmpty() || clean.startsWith("//")) return null
            return try {
                val parsed = URI(clean)
                if (parsed.isAbsolute) {
                    val scheme = parsed.scheme?.lowercase()
                    if ((scheme == "https" || scheme == "http") && !parsed.host.isNullOrBlank()) clean else null
                } else {
                    val normBase = normalizeBaseUrl(baseUrl) ?: return null
                    if (clean.startsWith("/")) "$normBase$clean" else "$normBase/$clean"
                }
            } catch (_: Exception) {
                null
            }
        }

        private fun apiUrl(baseUrl: String, path: String): String? {
            val normBase = normalizeBaseUrl(baseUrl) ?: return null
            return "$normBase$path"
        }

        private fun safeSlugSegment(slug: String): String? {
            val clean = slug.trim()
            if (clean.isEmpty() || clean == "." || clean == "..") return null
            if ('/' in clean || '\\' in clean || '\u0000' in clean) return null
            return java.net.URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
        }

        private fun buildCacheKey(url: String, params: Map<String, String>): String {
            if (params.isEmpty()) return url
            val sorted = params.entries.sortedBy { it.key }.joinToString("&") { "${it.key}=${it.value}" }
            return "$url?$sorted"
        }
    }
}
