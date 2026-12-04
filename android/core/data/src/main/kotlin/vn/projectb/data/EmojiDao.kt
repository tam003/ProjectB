package vn.projectb.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EmojiDao {
    @Query("SELECT emoji FROM recent_emoji ORDER BY usedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putRecent(row: RecentEmoji)

    @Query("DELETE FROM recent_emoji WHERE emoji NOT IN (SELECT emoji FROM recent_emoji ORDER BY usedAt DESC LIMIT :keep)")
    suspend fun trimRecent(keep: Int)

    @Query("SELECT * FROM emoji_tone")
    fun observeTones(): Flow<List<EmojiTone>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putTone(row: EmojiTone)
}
