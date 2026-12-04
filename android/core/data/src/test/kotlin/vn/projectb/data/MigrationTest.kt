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

    private companion object {
        const val DB = "migration-test.db"
    }
}
