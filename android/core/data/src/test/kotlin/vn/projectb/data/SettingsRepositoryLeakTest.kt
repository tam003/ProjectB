package vn.projectb.data

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import java.lang.ref.WeakReference
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsRepositoryLeakTest {
    @Before
    @After
    fun clearSingleton() {
        SettingsRepository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    // DataStore giữ hàm produceFile suốt đời tiến trình: nó không được giữ service hay Activity đã gọi get.
    @Test
    fun repositoryDoesNotKeepCallerContextAlive() {
        val caller = createRepositoryFrom()
        repeat(GC_ROUNDS) {
            if (caller.get() == null) return@repeat
            System.gc()
            Thread.sleep(10)
        }
        assertNull(caller.get(), "SettingsRepository còn giữ context của nơi gọi")
    }

    private fun createRepositoryFrom(): WeakReference<Context> {
        val caller = ContextWrapper(ApplicationProvider.getApplicationContext())
        SettingsRepository.get(caller)
        return WeakReference(caller)
    }

    private companion object {
        const val GC_ROUNDS = 20
    }
}
