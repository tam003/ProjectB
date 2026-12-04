package vn.projectb.keyboard.ime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Looper
import android.os.PersistableBundle
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClipboardWatcherTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(ClipboardManager::class.java)
    private val seen = mutableListOf<Pair<String, Boolean>>()
    private val watcher = ClipboardWatcher(context) { text, sensitive -> seen += text to sensitive }

    private fun copy(clip: ClipData) {
        manager.setPrimaryClip(clip)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun reportsCopiedTextWhileStarted() {
        watcher.start()
        copy(ClipData.newPlainText("nhãn", "xin chào"))
        watcher.stop()
        copy(ClipData.newPlainText("nhãn", "sau khi dừng"))
        assertEquals(listOf("xin chào" to false), seen)
    }

    @Test
    fun reportsSensitiveFlag() {
        watcher.start()
        val clip = ClipData.newPlainText("otp", "123456")
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipboardWatcher.EXTRA_IS_SENSITIVE, true) }
        copy(clip)
        assertEquals(listOf("123456" to true), seen)
    }

    @Test
    fun ignoresClipWithoutText() {
        watcher.start()
        copy(ClipData.newRawUri("ảnh", android.net.Uri.parse("content://anh/1")))
        assertEquals(emptyList(), seen)
    }
}
