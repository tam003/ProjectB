package vn.projectb.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** [GIF]: file GIF hoặc WebP động, gửi nguyên file. [STICKER]: ảnh tĩnh đã đổi sang WebP. */
enum class MediaKind { STICKER, GIF }

/** Nguồn gốc của sticker/GIF: nhập từ máy, kho máy chủ hoặc đánh dấu từ GIPHY/KLIPY. */
enum class MediaSource { LOCAL_IMPORT, SERVER, GIPHY, KLIPY }

// localPath chỉ là tên file (null nghĩa là chỉ đánh dấu online, chưa tải về máy) vì filesDir có thể đổi khi khôi phục máy.
// sha256 và (source, remoteId) là duy nhất để tránh lưu trùng cùng tệp hoặc cùng mục từ máy chủ/GIPHY/KLIPY.
@Entity(
    tableName = "media_item",
    indices = [
        Index(value = ["sha256"], unique = true),
        Index(value = ["source", "remoteId"], unique = true),
    ],
)
data class MediaItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: MediaKind,
    val source: MediaSource,
    val localPath: String? = null,
    val mime: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val sha256: String? = null,
    val useCount: Int = 0,
    val lastUsedAt: Long? = null,
    val addedAt: Long,
    val name: String = "",
    val remoteId: String? = null,
    val previewUrl: String? = null,
    val fullUrl: String? = null,
    val isFavorite: Boolean = false,
) {
    val isDownloaded: Boolean get() = !localPath.isNullOrEmpty()
    val canDownloadOffline: Boolean get() = source == MediaSource.SERVER && !fullUrl.isNullOrEmpty()
}
