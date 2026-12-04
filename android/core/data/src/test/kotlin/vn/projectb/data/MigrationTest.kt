package vn.projectb.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), KeyboardDatabase::class.java)

    @Test
    fun migrate1To2KeepsData() {
        helper.createDatabase(DB, 1).use { db ->
            db.execSQL("INSERT INTO learned_unigram(word, uses) VALUES('xin', 3)")
            db.execSQL("INSERT INTO learned_bigram(prev, word, uses) VALUES('xin', 'chào', 2)")
            db.execSQL("INSERT INTO personal_word(word, blocked) VALUES('zalo', 0)")
            db.execSQL("INSERT INTO shortcut(abbreviation, expansion) VALUES('ko', 'không')")
        }
        val db = helper.runMigrationsAndValidate(DB, 2, true)
        db.query("SELECT uses FROM learned_unigram WHERE word = 'xin'").use {
            assertTrue(it.moveToFirst())
            assertEquals(3, it.getInt(0))
        }
        db.query("SELECT uses FROM learned_bigram WHERE prev = 'xin' AND word = 'chào'").use {
            assertTrue(it.moveToFirst())
            assertEquals(2, it.getInt(0))
        }
        db.query("SELECT blocked FROM personal_word WHERE word = 'zalo'").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
        db.query("SELECT expansion FROM shortcut WHERE abbreviation = 'ko'").use {
            assertTrue(it.moveToFirst())
            assertEquals("không", it.getString(0))
        }
        for (table in listOf("recent_emoji", "emoji_tone", "clipboard_item")) {
            db.query("SELECT COUNT(*) FROM $table").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0), table)
            }
        }
        db.close()
    }

    @Test
    fun migrate2To3KeepsDataAndAddsEmptyMediaTable() {
        helper.createDatabase(DB, 2).use { db ->
            db.execSQL("INSERT INTO clipboard_item(text, pinned, createdAt) VALUES('chép', 1, 5)")
            db.execSQL("INSERT INTO recent_emoji(emoji, usedAt) VALUES('😀', 7)")
        }
        val db = helper.runMigrationsAndValidate(DB, 3, true)
        db.query("SELECT pinned FROM clipboard_item WHERE text = 'chép'").use {
            assertTrue(it.moveToFirst())
            assertEquals(1, it.getInt(0))
        }
        db.query("SELECT usedAt FROM recent_emoji WHERE emoji = '😀'").use {
            assertTrue(it.moveToFirst())
            assertEquals(7L, it.getLong(0))
        }
        db.query("SELECT COUNT(*) FROM media_item").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
        db.close()
    }

    @Test
    fun migrate3To4KeepsDataAndAddsCustomThemeTable() {
        helper.createDatabase(DB, 3).use { db ->
            db.execSQL(
                "INSERT INTO media_item(kind, source, localPath, mime, width, height, sizeBytes, sha256, useCount, lastUsedAt, addedAt) " +
                    "VALUES('STICKER', 'LOCAL_IMPORT', 'a.webp', 'image/webp', 100, 100, 50, 'sha1', 1, 10, 5)",
            )
        }
        val db = helper.runMigrationsAndValidate(DB, 4, true)
        db.query("SELECT localPath FROM media_item WHERE sha256 = 'sha1'").use {
            assertTrue(it.moveToFirst())
            assertEquals("a.webp", it.getString(0))
        }
        db.query("SELECT COUNT(*) FROM custom_theme").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
        db.close()
    }

    @Test
    fun migrate4To5PreservesMediaAndThemesAndAddsPackTagTables() {
        helper.createDatabase(DB, 4).use { db ->
            db.execSQL(
                "INSERT INTO media_item(kind, source, localPath, mime, width, height, sizeBytes, sha256, useCount, lastUsedAt, addedAt) " +
                    "VALUES('STICKER', 'LOCAL_IMPORT', 'old.webp', 'image/webp', 512, 512, 1234, 'sha-old-1', 4, 200, 100)",
            )
            db.execSQL(
                "INSERT INTO custom_theme(id, name, source, isDark, dirName, createdAt, updatedAt) " +
                    "VALUES('custom:t1', 'Chủ đề cũ', 'USER', 1, 'dir-t1', 10, 20)",
            )
        }
        val db = helper.runMigrationsAndValidate(DB, 5, true, KeyboardDatabase.MIGRATION_4_5)
        db.query(
            "SELECT kind, source, localPath, mime, width, height, sizeBytes, sha256, useCount, lastUsedAt, addedAt, " +
                "name, remoteId, previewUrl, fullUrl, isFavorite FROM media_item WHERE sha256 = 'sha-old-1'",
        ).use {
            assertTrue(it.moveToFirst())
            assertEquals("STICKER", it.getString(0))
            assertEquals("LOCAL_IMPORT", it.getString(1))
            assertEquals("old.webp", it.getString(2))
            assertEquals("image/webp", it.getString(3))
            assertEquals(512, it.getInt(4))
            assertEquals(512, it.getInt(5))
            assertEquals(1234L, it.getLong(6))
            assertEquals("sha-old-1", it.getString(7))
            assertEquals(4, it.getInt(8))
            assertEquals(200L, it.getLong(9))
            assertEquals(100L, it.getLong(10))
            assertEquals("", it.getString(11))
            assertTrue(it.isNull(12))
            assertTrue(it.isNull(13))
            assertTrue(it.isNull(14))
            assertEquals(0, it.getInt(15))
        }
        db.query("SELECT name, dirName FROM custom_theme WHERE id = 'custom:t1'").use {
            assertTrue(it.moveToFirst())
            assertEquals("Chủ đề cũ", it.getString(0))
            assertEquals("dir-t1", it.getString(1))
        }
        for (table in listOf("pack", "pack_item", "tag", "item_tag")) {
            db.query("SELECT COUNT(*) FROM $table").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0), table)
            }
        }
        // Xác nhận sau nâng cấp có thể lưu mục đánh dấu online với localPath và sha256 đều NULL.
        db.execSQL(
            "INSERT INTO media_item(kind, source, localPath, mime, width, height, sizeBytes, sha256, useCount, lastUsedAt, addedAt, " +
                "name, remoteId, previewUrl, fullUrl, isFavorite) " +
                "VALUES('GIF', 'GIPHY', NULL, 'image/gif', 320, 240, 0, NULL, 0, NULL, 300, 'Mèo', 'g-1', 'https://a/p.gif', 'https://a/f.gif', 1)",
        )
        db.query("SELECT COUNT(*) FROM media_item").use {
            assertTrue(it.moveToFirst())
            assertEquals(2, it.getInt(0))
        }
        db.close()
    }

    private companion object {
        const val DB = "migration-test.db"
    }
}
