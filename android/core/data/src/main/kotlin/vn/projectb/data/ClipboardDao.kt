package vn.projectb.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ClipboardDao {
    @Query("SELECT * FROM clipboard_item ORDER BY pinned DESC, createdAt DESC")
    fun observeAll(): Flow<List<ClipboardItem>>

    /** Chép lại chữ đã có: đưa lên đầu. Trả về số dòng đã sửa (0 nếu chưa có). */
    @Query("UPDATE clipboard_item SET createdAt = :now WHERE text = :text")
    suspend fun touch(text: String, now: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: ClipboardItem): Long

    @Query("UPDATE clipboard_item SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("DELETE FROM clipboard_item WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM clipboard_item WHERE pinned = 0")
    suspend fun clearUnpinned()

    @Query("DELETE FROM clipboard_item WHERE pinned = 0 AND createdAt <= :before")
    suspend fun deleteOlderThan(before: Long)

    @Query(
        "DELETE FROM clipboard_item WHERE pinned = 0 AND id NOT IN " +
            "(SELECT id FROM clipboard_item WHERE pinned = 0 ORDER BY createdAt DESC LIMIT :keep)",
    )
    suspend fun trimUnpinned(keep: Int)
}
