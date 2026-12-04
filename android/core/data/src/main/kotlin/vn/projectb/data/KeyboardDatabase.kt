package vn.projectb.data

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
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
        PackEntity::class, PackItemCrossRef::class, TagEntity::class, ItemTagCrossRef::class,
    ],
    version = 5,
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

    abstract fun packs(): PackDao

    abstract fun tags(): TagDao

    companion object {
        // SQLite không hỗ trợ đổi cột NOT NULL sang nullable tại chỗ nên phải tạo bảng mới, chép toàn bộ bản ghi cũ rồi đổi tên.
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `media_item_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `kind` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `localPath` TEXT,
                        `mime` TEXT NOT NULL,
                        `width` INTEGER NOT NULL,
                        `height` INTEGER NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `sha256` TEXT,
                        `useCount` INTEGER NOT NULL,
                        `lastUsedAt` INTEGER,
                        `addedAt` INTEGER NOT NULL,
                        `name` TEXT NOT NULL,
                        `remoteId` TEXT,
                        `previewUrl` TEXT,
                        `fullUrl` TEXT,
                        `isFavorite` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO `media_item_new` (
                        `id`, `kind`, `source`, `localPath`, `mime`, `width`, `height`, `sizeBytes`, `sha256`,
                        `useCount`, `lastUsedAt`, `addedAt`, `name`, `remoteId`, `previewUrl`, `fullUrl`, `isFavorite`
                    )
                    SELECT
                        `id`, `kind`, `source`, `localPath`, `mime`, `width`, `height`, `sizeBytes`, `sha256`,
                        `useCount`, `lastUsedAt`, `addedAt`, '', NULL, NULL, NULL, 0
                    FROM `media_item`
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE `media_item`")
                db.execSQL("ALTER TABLE `media_item_new` RENAME TO `media_item`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_media_item_sha256` ON `media_item` (`sha256`)")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_media_item_source_remoteId` ON `media_item` (`source`, `remoteId`)",
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pack` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `coverItemId` INTEGER,
                        `source` TEXT NOT NULL,
                        `serverSlug` TEXT,
                        `serverVersion` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_pack_serverSlug` ON `pack` (`serverSlug`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pack_item` (
                        `packId` INTEGER NOT NULL,
                        `itemId` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        PRIMARY KEY(`packId`, `itemId`),
                        FOREIGN KEY(`packId`) REFERENCES `pack`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`itemId`) REFERENCES `media_item`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pack_item_itemId` ON `pack_item` (`itemId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tag` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tag_name` ON `tag` (`name`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `item_tag` (
                        `itemId` INTEGER NOT NULL,
                        `tagId` INTEGER NOT NULL,
                        PRIMARY KEY(`itemId`, `tagId`),
                        FOREIGN KEY(`itemId`) REFERENCES `media_item`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`tagId`) REFERENCES `tag`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_item_tag_tagId` ON `item_tag` (`tagId`)")
            }
        }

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
