package vn.projectb.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ShortcutDao {
    @Query("SELECT * FROM shortcut ORDER BY abbreviation")
    fun observeAll(): Flow<List<ShortcutEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(shortcut: ShortcutEntity)

    @Query("DELETE FROM shortcut WHERE abbreviation = :abbreviation")
    suspend fun delete(abbreviation: String)
}
