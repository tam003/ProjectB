package vn.projectb.data

import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import vn.projectb.suggest.ShortcutExpander

@Entity(tableName = "learned_unigram")
data class LearnedUnigram(@PrimaryKey val word: String, val uses: Int)

@Entity(tableName = "learned_bigram", primaryKeys = ["prev", "word"])
data class LearnedBigram(val prev: String, val word: String, val uses: Int)

/** [blocked] = true: người dùng đã bỏ từ này, không gợi ý nữa. */
@Entity(tableName = "personal_word")
data class PersonalWord(@PrimaryKey val word: String, val blocked: Boolean)

@Entity(tableName = "shortcut")
data class ShortcutEntity(@PrimaryKey val abbreviation: String, val expansion: String)

@Database(
    entities = [LearnedUnigram::class, LearnedBigram::class, PersonalWord::class, ShortcutEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class KeyboardDatabase : RoomDatabase() {
    abstract fun learning(): LearningDao

    abstract fun shortcuts(): ShortcutDao

    companion object {
        /** Lần đầu tạo CSDL thì chép danh sách gõ tắt mặc định; từ đó người dùng sửa, xoá tuỳ ý. */
        val seedDefaults = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                ShortcutExpander.DEFAULTS.forEach { (abbreviation, expansion) ->
                    db.execSQL("INSERT INTO shortcut(abbreviation, expansion) VALUES(?, ?)", arrayOf(abbreviation, expansion))
                }
            }
        }
    }
}
