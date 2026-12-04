package vn.projectb.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EmojiRepositoryTest {
    private lateinit var db: KeyboardDatabase
    private var now = 1_000L

    @Before
    fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), KeyboardDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
    }

    @After
    fun close() = db.close()

    @Test
    fun recentIsNewestFirstAndCapped() = runTest {
        val repository = EmojiRepository(db.emoji()) { now }
        val total = EmojiRepository.MAX_RECENT + 3
        for (i in 0 until total) {
            repository.recordUse("e$i")
            now += 1
        }
        val recent = repository.recent.first()
        assertEquals(EmojiRepository.MAX_RECENT, recent.size)
        assertEquals("e${total - 1}", recent.first())
        repository.recordUse("e10")
        assertEquals("e10", repository.recent.first().first())
    }

    @Test
    fun remembersLastToneChosen() = runTest {
        val repository = EmojiRepository(db.emoji()) { now }
        repository.setTone("👍", "👍🏽")
        repository.setTone("👍", "👍🏿")
        repository.setTone("👋", "👋🏻")
        assertEquals(mapOf("👍" to "👍🏿", "👋" to "👋🏻"), repository.tones.first())
    }
}
