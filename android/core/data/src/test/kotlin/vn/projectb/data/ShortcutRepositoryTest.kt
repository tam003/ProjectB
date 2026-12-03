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
import vn.projectb.suggest.ShortcutExpander
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShortcutRepositoryTest {
    private lateinit var db: KeyboardDatabase

    @Before
    fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), KeyboardDatabase::class.java)
            .addCallback(KeyboardDatabase.seedDefaults)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
    }

    @After
    fun close() = db.close()

    @Test
    fun newDatabaseHasDefaultShortcuts() = runTest {
        assertEquals(ShortcutExpander.DEFAULTS, ShortcutRepository(db.shortcuts()).shortcuts.first())
    }

    @Test
    fun putNormalizesAndDeleteRemoves() = runTest {
        val repository = ShortcutRepository(db.shortcuts())
        repository.put(" HN ", " Hà Nội ")
        repository.delete("ko")
        val shortcuts = repository.shortcuts.first()
        assertEquals("Hà Nội", shortcuts["hn"])
        assertFalse("ko" in shortcuts)
    }
}
