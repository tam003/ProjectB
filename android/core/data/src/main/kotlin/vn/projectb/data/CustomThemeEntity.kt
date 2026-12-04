package vn.projectb.data

import androidx.room.Entity
import androidx.room.PrimaryKey

object ThemeSource {
    const val USER = "USER"
    const val IMPORTED = "IMPORTED"
    const val SERVER = "SERVER"
}

@Entity(tableName = "custom_theme")
data class CustomThemeEntity(
    @PrimaryKey val id: String,
    val name: String,
    val source: String,
    val isDark: Boolean,
    val dirName: String,
    val createdAt: Long,
    val updatedAt: Long,
)
