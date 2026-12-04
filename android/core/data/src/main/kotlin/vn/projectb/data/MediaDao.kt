package vn.projectb.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {
    // "lastUsedAt IS NULL" là 0 với ảnh đã gửi: ảnh đã gửi lên trước, rồi tới ảnh mới nhập.
    @Query("SELECT * FROM media_item ORDER BY lastUsedAt IS NULL, lastUsedAt DESC, addedAt DESC, id DESC")
    fun observeAll(): Flow<List<MediaItem>>

    @Query("SELECT COUNT(*) FROM media_item")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM media_item WHERE sha256 = :sha256")
    suspend fun findBySha(sha256: String): MediaItem?

    /** -1 nếu đã có ảnh cùng sha256. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: MediaItem): Long

    @Query("UPDATE media_item SET useCount = useCount + 1, lastUsedAt = :now WHERE id = :id")
    suspend fun markUsed(id: Long, now: Long)

    @Query("DELETE FROM media_item WHERE id = :id")
    suspend fun delete(id: Long)
}
