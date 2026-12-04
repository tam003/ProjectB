package vn.projectb.keyboard.ime

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Looper
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.AudioDeviceInfoBuilder
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.OneHanded
import vn.projectb.data.SettingsRepository
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.view.KeyboardView
import vn.projectb.keyboard.view.ToolbarButton
import vn.projectb.keyboard.view.ToolbarView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProjectBImeServiceLayoutTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var service: ProjectBImeService
    private lateinit var root: View

    @Before
    fun setUp() {
        // Singleton của cả tiến trình: phải tạo lại để không dùng DataStore của test trước.
        SettingsRepository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        service = Robolectric.buildService(ProjectBImeService::class.java).create().get()
        root = service.onCreateInputView()
        keyboard().currentNavInset = { 0 }
        idle()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun waitUntil(condition: () -> Boolean) {
        repeat(100) {
            idle()
            if (condition()) return
            Thread.sleep(20)
        }
        error("hết giờ chờ")
    }

    private fun update(transform: (KeyboardSettings) -> KeyboardSettings) = runBlocking {
        SettingsRepository.get(service).update(transform)
    }

    private fun start(inputType: Int, restarting: Boolean = false) {
        service.onStartInputView(EditorInfo().apply { this.inputType = inputType }, restarting = restarting)
        idle()
    }

    private fun <T : View> find(type: Class<T>, view: View = root): T? = when {
        type.isInstance(view) -> type.cast(view)
        view is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(type, view.getChildAt(it)) }
        else -> null
    }

    private fun keyboard(): KeyboardView = find(KeyboardView::class.java)!!

    private fun rows(): List<List<String>> {
        val state = KeyboardView::class.java.getDeclaredField("state").apply { isAccessible = true }.get(keyboard()) as KeyboardView.State
        return state.layout.rows.map { row -> row.keys.map { it.label ?: it.code.name } }
    }

    private fun firstKeyDescription(): String? {
        val keyboard = keyboard()
        root.measure(View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        root.layout(0, 0, 800, root.measuredHeight)
        return keyboard.accessibility.getAccessibilityNodeProvider(keyboard)!!.createAccessibilityNodeInfo(0)?.contentDescription?.toString()
    }

    @Test
    fun numberFieldsShowOnlyAllowedSigns() {
        start(InputType.TYPE_CLASS_NUMBER)
        assertEquals(listOf("1", "2", "3", "BACKSPACE"), rows().first())
        assertEquals(listOf("0", "ENTER"), rows().last())
        start(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED)
        assertEquals(listOf("-", "0", ".", "ENTER"), rows().last())
    }

    @Test
    fun phoneAndDateFieldsHaveTheirOwnPads() {
        start(InputType.TYPE_CLASS_PHONE)
        assertEquals(listOf("*", "0", "#", "ENTER"), rows().last())
        start(InputType.TYPE_CLASS_DATETIME)
        assertEquals(listOf("4", "5", "6", "/"), rows()[1])
    }

    @Test
    fun numberRowSettingAddsARowForTelex() {
        start(InputType.TYPE_CLASS_TEXT)
        assertEquals(4, rows().size)
        update { it.copy(numberRow = true) }
        waitUntil { rows().size == 5 }
    }

    @Test
    fun hapticsSwitchReachesEveryView() {
        update { it.copy(hapticsEnabled = false) }
        waitUntil { !keyboard().haptics.enabled }
        assertFalse(find(ToolbarView::class.java)!!.haptics.enabled)
    }

    @Test
    fun toolbarButtonTogglesOneHanded() {
        service.onToolbarButton(ToolbarButton.ONE_HANDED)
        waitUntil { runBlocking { SettingsRepository.get(service).settings.first() }.oneHanded == OneHanded.RIGHT }
    }

    @Test
    fun passwordKeysAreMaskedUntilHeadphonesConnect() {
        start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        assertEquals("dấu chấm", firstKeyDescription())
        shadowOf(service.getSystemService(AudioManager::class.java)).addOutputDevice(
            AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_WIRED_HEADPHONES).build(),
            /* notifyAudioDeviceCallbacks = */ true,
        )
        waitUntil { firstKeyDescription() == "q" }
    }

    @Test
    fun switchingFieldsDuringRestartUpdatesPad() {
        start(InputType.TYPE_CLASS_NUMBER, restarting = false)
        assertEquals(listOf("0", "ENTER"), rows().last())

        // Compose chuyển giữa các ô nhập trong cùng View gửi restarting = true kèm inputType mới.
        start(InputType.TYPE_CLASS_PHONE, restarting = true)
        assertEquals(listOf("*", "0", "#", "ENTER"), rows().last())

        start(InputType.TYPE_CLASS_TEXT, restarting = true)
        assertEquals("q", rows().first().first())
    }

    @Test
    fun sameFieldRestartKeepsCurrentPage() {
        start(InputType.TYPE_CLASS_TEXT, restarting = false)
        service.onKey(KeySpec(code = KeyCode.SYMBOLS))
        assertEquals("1", rows().first().first())

        start(InputType.TYPE_CLASS_TEXT, restarting = true)
        assertEquals("1", rows().first().first())
    }
}
