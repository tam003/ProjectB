package vn.projectb.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** [GIF]: file GIF hoặc WebP động, gửi nguyên file. [STICKER]: ảnh tĩnh đã đổi sang WebP. */
enum class MediaKind { STICKER, GIF }

/** M6 thêm SERVER, GIPHY, KLIPY. */
enum class MediaSource { LOCAL_IMPORT }

// localPath chỉ là tên file: filesDir có thể đổi đường dẫn khi khôi phục sang máy khác.
// sha256 là duy nhất để nhập lại cùng ảnh không tạo bản trùng.
@Entity(tableName = "media_item", indices = [Index(value = ["sha256"], unique = true)])
data class MediaItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: MediaKind,
    val source: MediaSource,
    val localPath: String,
    val mime: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val sha256: String,
    val useCount: Int = 0,
    val lastUsedAt: Long? = null,
    val addedAt: Long,
)
