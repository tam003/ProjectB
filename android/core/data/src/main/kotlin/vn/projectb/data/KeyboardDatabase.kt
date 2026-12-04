package vn.projectb.data

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import vn.projectb.suggest.ShortcutExpander

@Entity(tableName = "learned_unigram")
data class LearnedUnigram(@PrimaryKey val word: String, val uses: Int)

// Chỉ mục theo word: DELETE ... OR word = :word và cắt dữ liệu không phải quét cả bảng (khoá chính bắt đầu bằng prev).
@Entity(tableName = "learned_bigram", primaryKeys = ["prev", "word"], indices = [Index("word")])
data class LearnedBigram(val prev: String, val word: String, val uses: Int)

/** [blocked] = true: người dùng đã bỏ từ này, không gợi ý nữa. */
@Entity(tableName = "personal_word")
data class PersonalWord(@PrimaryKey val word: String, val blocked: Boolean)

@Entity(tableName = "shortcut")
data class ShortcutEntity(@PrimaryKey val abbreviation: String, val expansion: String)

/** [emoji] là đúng chuỗi đã chèn (kể cả màu da). */
@Entity(tableName = "recent_emoji")
data class RecentEmoji(@PrimaryKey val emoji: String, val usedAt: Long)

/** Màu da người dùng chọn lần gần nhất cho emoji [base]. */
@Entity(tableName = "emoji_tone")
data class EmojiTone(@PrimaryKey val base: String, val toned: String)

// text là duy nhất: chép lại cùng chữ chỉ đưa mục cũ lên đầu, không thêm bản trùng.
@Entity(tableName = "clipboard_item", indices = [Index(value = ["text"], unique = true)])
data class ClipboardItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val pinned: Boolean,
    val createdAt: Long,
)

@Database(
    entities = [
        LearnedUnigram::class, LearnedBigram::class, PersonalWord::class, ShortcutEntity::class,
        RecentEmoji::class, EmojiTone::class, ClipboardItem::class, MediaItem::class, CustomThemeEntity::class,
    ],
    version = 4,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
    ],
)
abstract class KeyboardDatabase : RoomDatabase() {
    abstract fun learning(): LearningDao

    abstract fun shortcuts(): ShortcutDao

    abstract fun emoji(): EmojiDao

    abstract fun clipboard(): ClipboardDao

    abstract fun media(): MediaDao

    abstract fun themes(): ThemeDao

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
