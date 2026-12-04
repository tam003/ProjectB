package vn.projectb.keyboard.view

import android.content.Context
import android.view.View
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.data.OneHanded
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.LayoutParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeyboardViewAccessibilityTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val qwerty = LayoutParser.parse(File("src/main/assets/layouts/qwerty.json").readText())
    private val typed = mutableListOf<KeySpec>()

    private fun view(masked: Boolean = false, oneHanded: OneHanded = OneHanded.OFF) = KeyboardView(context).apply {
        currentNavInset = { 0 }
        listener = object : KeyboardView.Listener {
            override fun onKey(key: KeySpec) {
                typed += key
            }

            override fun onKeyLongPress(key: KeySpec): Boolean = false

            override fun onPopupCharacter(key: KeySpec, text: String) = Unit

            override fun onCursorSwipe(steps: Int) = Unit

            override fun onDeleteWordSwipe() = Unit
        }
        setState(
            KeyboardView.State(
                layout = qwerty,
                uppercase = false,
                shiftMode = ShiftState.Mode.OFF,
                spaceLabel = "Tiếng Việt · Telex",
                enterLabel = "↵",
                maskCharacters = masked,
            ),
        )
        setAppearance(KeyboardView.Appearance(oneHanded = oneHanded))
        measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        layout(0, 0, 1000, measuredHeight)
    }

    private fun descriptions(keyboard: KeyboardView): List<String> {
        val provider = keyboard.accessibility.getAccessibilityNodeProvider(keyboard)!!
        return (0 until 60).mapNotNull { provider.createAccessibilityNodeInfo(it)?.contentDescription?.toString() }
            .filter { it.isNotEmpty() }
    }

    @Test
    fun everyKeyHasAName() {
        val names = descriptions(view())
        for (expected in listOf("q", "m", "Viết hoa", "Xoá", "Ký hiệu", "Đổi ngôn ngữ", "Dấu cách", "Xuống dòng")) {
            assertTrue(expected in names, "thiếu \"$expected\" trong $names")
        }
    }

    @Test
    fun passwordFieldHidesCharacters() {
        val names = descriptions(view(masked = true))
        assertFalse("q" in names)
        assertTrue("dấu chấm" in names)
        assertTrue("Xoá" in names)
    }

    @Test
    fun doubleTapTypesTheKey() {
        val keyboard = view()
        val provider = keyboard.accessibility.getAccessibilityNodeProvider(keyboard)!!
        assertTrue(provider.performAction(0, AccessibilityNodeInfoCompat.ACTION_CLICK, null))
        assertEquals(listOf("q"), typed.map { it.label })
    }

    @Test
    fun oneHandedButtonsAreReadable() {
        val names = descriptions(view(oneHanded = OneHanded.RIGHT))
        assertTrue("Chuyển bàn phím sang trái" in names)
        assertTrue("Thoát chế độ một tay" in names)
    }
}
