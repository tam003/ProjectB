package vn.projectb.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ThemeDao {
    @Query("SELECT * FROM custom_theme ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<CustomThemeEntity>>

    @Query("SELECT * FROM custom_theme WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): CustomThemeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CustomThemeEntity)

    @Query("DELETE FROM custom_theme WHERE id = :id")
    suspend fun deleteById(id: String)
}
