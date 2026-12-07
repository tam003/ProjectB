package vn.projectb.network

import java.util.Locale
import kotlinx.serialization.Serializable

@Serializable
data class ApiErrorBody(
    val code: String = "UNKNOWN",
    val message: String = "Đã xảy ra lỗi không xác định",
)

@Serializable
data class ApiEnvelope<T>(
    val data: T? = null,
    val error: ApiErrorBody? = null,
)

@Serializable
data class RemoteTheme(
    val id: String,
    val slug: String,
    val name: String,
    val description: String = "",
    val previewUrl: String? = null,
    val packageUrl: String,
    val packageSha256: String,
    val packageSizeBytes: Long = 0L,
    val version: Int = 1,
    val minAppVersion: Int = 1,
    val downloadCount: Int = 0,
    val tags: List<String> = emptyList(),
    val updatedAt: String = "",
    val category: String = "general",
    val isFeatured: Boolean = false,
    val effect: String? = null,
    val keyShape: String? = null,
    val animatedImage: Boolean = false,
    val hasOrnament: Boolean = false,
    val font: String? = null,
    val soundPack: String? = null,
    val source: String = "system",
    val authorName: String? = null,
) {
    val isCommunity: Boolean
        get() = source.equals("community", ignoreCase = true) ||
            tags.any { tag ->
                val clean = tag.trim().lowercase(Locale.ROOT)
                clean == "community" || clean == "cong-dong" || clean == "cộng đồng"
            }

    val isSystem: Boolean get() = !isCommunity

    val isAnimated: Boolean
        get() = animatedImage || tags.any { tag ->
            val clean = tag.trim().lowercase(Locale.ROOT)
            clean == "nền động" || clean == "nen-dong" || clean == "animated"
        }

    val normalizedCategory: String
        get() = category.trim().lowercase(Locale.ROOT).ifEmpty { "general" }
}

@Serializable
data class RemoteThemePage(
    val items: List<RemoteTheme> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    val perPage: Int = 50,
)

@Serializable
data class RemotePackItem(
    val id: String,
    val url: String,
    val mime: String,
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = 0L,
    val sha256: String,
    val sortOrder: Int = 0,
)

@Serializable
data class RemotePackSummary(
    val id: String,
    val slug: String,
    val name: String,
    val description: String = "",
    val kind: String,
    val coverUrl: String? = null,
    val version: Int = 1,
    val downloadCount: Int = 0,
    val itemCount: Int = 0,
    val tags: List<String> = emptyList(),
    val previewItems: List<RemotePackItem> = emptyList(),
    val updatedAt: String = "",
)

@Serializable
data class RemotePackPage(
    val items: List<RemotePackSummary> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    val perPage: Int = 50,
)

@Serializable
data class RemotePackDetail(
    val id: String,
    val slug: String,
    val name: String,
    val description: String = "",
    val kind: String,
    val coverUrl: String? = null,
    val version: Int = 1,
    val downloadCount: Int = 0,
    val itemCount: Int = 0,
    val tags: List<String> = emptyList(),
    val items: List<RemotePackItem> = emptyList(),
    val updatedAt: String = "",
)

@Serializable
data class RemoteGifAttribution(
    val name: String,
    val text: String,
    val url: String = "",
)

@Serializable
data class RemoteGifItem(
    val remoteId: String,
    val title: String = "",
    val previewUrl: String,
    val fullUrl: String,
    val mime: String = "image/gif",
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = 0L,
)

@Serializable
data class RemoteGifResponse(
    val provider: String,
    val attribution: RemoteGifAttribution,
    val allowOfflineDownload: Boolean = false,
    val nextCursor: String? = null,
    val items: List<RemoteGifItem> = emptyList(),
)

@Serializable
data class DownloadCountResponse(
    val slug: String,
    val downloadCount: Int,
    val counted: Boolean = false,
)

@Serializable
data class ExternalStickerResolveRequest(
    val url: String,
    val offset: Int = 0,
    val limit: Int? = null,
)

@Serializable
data class RemoteExternalStickerCounts(
    val staticWebp: Int = 0,
    val videoWebm: Int = 0,
    val tgsThumb: Int = 0,
    val skippedTgs: Int = 0,
    val zaloWebp: Int = 0,
    val zaloSprite: Int = 0,
)

@Serializable
data class RemoteExternalStickerItem(
    val id: String,
    val assetUrl: String,
    val format: String = "webp",
    val kind: String = "sticker",
    val animated: Boolean = false,
    val emoji: String = "",
    val label: String = "",
    val width: Int = 0,
    val height: Int = 0,
)

@Serializable
data class RemoteExternalStickerPack(
    val provider: String,
    val sourceId: String,
    val slug: String,
    val canonicalUrl: String = "",
    val title: String,
    val totalCount: Int = 0,
    val supportedCount: Int = 0,
    val offset: Int = 0,
    val limit: Int = 0,
    val hasMore: Boolean = false,
    val nextOffset: Int? = null,
    val truncated: Boolean = false,
    val counts: RemoteExternalStickerCounts = RemoteExternalStickerCounts(),
    val warnings: List<String> = emptyList(),
    val items: List<RemoteExternalStickerItem> = emptyList(),
)

@Serializable
data class RemoteZaloCatalogPack(
    val id: String,
    val name: String,
    val author: String = "",
    val price: String = "",
    val totalLabel: String = "",
    val totalCount: Int = 0,
    val thumbUrl: String = "",
    val canonicalUrl: String = "",
)

@Serializable
data class RemoteZaloCatalogResponse(
    val section: String = "hot",
    val query: String = "",
    val total: Int = 0,
    val items: List<RemoteZaloCatalogPack> = emptyList(),
)

sealed interface CatalogResult<out T> {
    data class Fresh<T>(val data: T) : CatalogResult<T>

    data class CachedOffline<T>(val data: T, val reason: String) : CatalogResult<T>

    data class Error(val message: String, val statusCode: Int? = null, val code: String? = null) : CatalogResult<Nothing>
}

sealed interface DownloadResult {
    data class Success(val sha256: String, val sizeBytes: Long) : DownloadResult

    data class HashMismatch(val expected: String, val actual: String) : DownloadResult

    data class TooLarge(val limitBytes: Long) : DownloadResult

    data class Error(val message: String, val retryable: Boolean) : DownloadResult
}
