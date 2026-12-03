package vn.projectb.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.suggest.ShortcutExpander
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SeedOnceTest {
    private fun open(file: File) = Room.databaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        KeyboardDatabase::class.java,
        file.path,
    )
        .addCallback(KeyboardDatabase.seedDefaults)
        .allowMainThreadQueries()
        .setQueryExecutor { it.run() }
        .setTransactionExecutor { it.run() }
        .build()

    @Test
    fun seedsOnlyOnceAcrossReopen() = runTest {
        val file = File.createTempFile("keyboard_seed", ".db")
        try {
            val first = open(file)
            val removed = ShortcutExpander.DEFAULTS.keys.first()
            ShortcutRepository(first.shortcuts()).apply {
                assertEquals(ShortcutExpander.DEFAULTS, shortcuts.first())
                delete(removed)
                put("zz", "tuỳ chỉnh")
            }
            first.close()

            val second = open(file)
            val shortcuts = ShortcutRepository(second.shortcuts()).shortcuts.first()
            second.close()
            assertFalse(removed in shortcuts, "mở lại không được nạp lại mặc định")
            assertEquals(ShortcutExpander.DEFAULTS.size, shortcuts.size)
            assertEquals("tuỳ chỉnh", shortcuts["zz"])
        } finally {
            file.delete()
            File(file.path + "-wal").delete()
            File(file.path + "-shm").delete()
            File(file.path + "-journal").delete()
        }
    }
}
