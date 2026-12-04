package vn.projectb.data

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Dòng kết hợp mục và từng tên tag để lọc không phân biệt hoa thường cho cả ký tự tiếng Việt có dấu. */
data class MediaSearchRow(
    @Embedded val item: MediaItem,
    val tagName: String?,
)

@Dao
interface MediaDao {
    // "lastUsedAt IS NULL" là 0 với ảnh đã gửi: ảnh đã gửi lên trước, rồi tới ảnh mới nhập.
    @Query("SELECT * FROM media_item ORDER BY lastUsedAt IS NULL, lastUsedAt DESC, addedAt DESC, id DESC")
    fun observeAll(): Flow<List<MediaItem>>

    @Query("SELECT * FROM media_item WHERE isFavorite = 1 ORDER BY lastUsedAt IS NULL, lastUsedAt DESC, addedAt DESC, id DESC")
    fun observeFavorites(): Flow<List<MediaItem>>

    @Query("SELECT COUNT(*) FROM media_item")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM media_item ORDER BY lastUsedAt IS NULL, lastUsedAt DESC, addedAt DESC, id DESC")
    suspend fun listAll(): List<MediaItem>

    @Query("SELECT * FROM media_item WHERE id = :id")
    suspend fun findById(id: Long): MediaItem?

    @Query("SELECT * FROM media_item WHERE id IN (:ids)")
    suspend fun findByIds(ids: List<Long>): List<MediaItem>

    @Query("SELECT * FROM media_item WHERE sha256 = :sha256")
    suspend fun findBySha(sha256: String): MediaItem?

    @Query("SELECT * FROM media_item WHERE source = :source AND remoteId = :remoteId")
    suspend fun findByRemoteId(source: MediaSource, remoteId: String): MediaItem?

    /** -1 nếu đã có ảnh cùng sha256 hoặc cùng (source, remoteId). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: MediaItem): Long

    @Query("UPDATE media_item SET useCount = useCount + 1, lastUsedAt = :now WHERE id = :id")
    suspend fun markUsed(id: Long, now: Long)

    @Query("UPDATE media_item SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE media_item SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query(
        "UPDATE media_item SET localPath = :localPath, sha256 = :sha256, sizeBytes = :sizeBytes, mime = :mime WHERE id = :id",
    )
    suspend fun markDownloaded(id: Long, localPath: String, sha256: String, sizeBytes: Long, mime: String)

    @Query("UPDATE media_item SET localPath = NULL WHERE id = :id")
    suspend fun clearLocalPath(id: Long)

    @Query("DELETE FROM media_item WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM media_item WHERE id IN (:ids)")
    suspend fun deleteMany(ids: List<Long>)

    @Query(
        """
        SELECT DISTINCT m.* FROM media_item AS m
        LEFT JOIN item_tag AS it ON it.itemId = m.id
        LEFT JOIN tag AS t ON t.id = it.tagId
        WHERE LOWER(m.name) LIKE '%' || LOWER(:query) || '%' ESCAPE '\'
           OR LOWER(t.name) LIKE '%' || LOWER(:query) || '%' ESCAPE '\'
        ORDER BY m.lastUsedAt IS NULL, m.lastUsedAt DESC, m.addedAt DESC, m.id DESC
        """,
    )
    fun search(query: String): Flow<List<MediaItem>>

    // SQLite LOWER() chỉ hạ chữ ASCII nên lấy kèm tên tag để tầng repository lọc không phân biệt hoa thường đầy đủ Unicode tiếng Việt.
    @Query(
        """
        SELECT m.*, t.name AS tagName FROM media_item AS m
        LEFT JOIN item_tag AS it ON it.itemId = m.id
        LEFT JOIN tag AS t ON t.id = it.tagId
        ORDER BY m.lastUsedAt IS NULL, m.lastUsedAt DESC, m.addedAt DESC, m.id DESC
        """,
    )
    fun observeSearchRows(): Flow<List<MediaSearchRow>>
}
