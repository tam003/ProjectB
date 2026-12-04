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

    private companion object {
        const val DB = "migration-test.db"
    }
}
