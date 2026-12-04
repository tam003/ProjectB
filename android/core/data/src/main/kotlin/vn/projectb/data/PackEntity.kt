package vn.projectb.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class PackSource { USER, SERVER }

// serverSlug là duy nhất để đồng bộ lại bộ từ máy chủ chỉ cập nhật bộ cũ thay vì tạo bản sao.
@Entity(
    tableName = "pack",
    indices = [Index(value = ["serverSlug"], unique = true)],
)
data class PackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val coverItemId: Long? = null,
    val source: PackSource = PackSource.USER,
    val serverSlug: String? = null,
    val serverVersion: Int = 1,
    val sortOrder: Int = 0,
    val createdAt: Long = 0L,
)

// Quan hệ nhiều-nhiều để một sticker/GIF có thể nằm trong nhiều bộ cùng lúc; xoá bộ hoặc xoá mục tự dọn liên kết.
@Entity(
    tableName = "pack_item",
    primaryKeys = ["packId", "itemId"],
    foreignKeys = [
        ForeignKey(
            entity = PackEntity::class,
            parentColumns = ["id"],
            childColumns = ["packId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = MediaItem::class,
            parentColumns = ["id"],
            childColumns = ["itemId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("itemId")],
)
data class PackItemCrossRef(
    val packId: Long,
    val itemId: Long,
    val sortOrder: Int = 0,
)
