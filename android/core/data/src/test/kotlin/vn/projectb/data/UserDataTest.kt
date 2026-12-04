package vn.projectb.data

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UserDataTest {
    @Test
    fun learnedDataLoadsOnlyOnTheMainThread() = runTest {
        val store = UserData.get(ApplicationProvider.getApplicationContext()).userStore
        // Nạp xong ở luồng khác sẽ ghi vào bộ nhớ đệm không khoá cùng lúc với luồng chính: phải từ chối.
        assertFalse(withContext(Dispatchers.Default) { store.load() })
        assertFalse(store.isLoaded)
        // Luồng test của Robolectric là luồng chính.
        assertTrue(store.load())
    }
}
