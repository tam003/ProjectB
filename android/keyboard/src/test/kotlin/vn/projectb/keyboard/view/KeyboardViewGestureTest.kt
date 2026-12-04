package vn.projectb.keyboard.view

import android.app.Activity
import android.content.Context
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.Duration
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import vn.projectb.data.KeyEffectType
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.LayoutParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Mật độ mặc định của Robolectric là 1: một dp là một pixel. Rộng 1000 → một đơn vị phím rộng 100, hàng cao 54.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeyboardViewGestureTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val typed = mutableListOf<KeySpec>()
    private val popupChars = mutableListOf<Pair<String?, String>>()
    private val cursorSteps = mutableListOf<Int>()
    private var wordDeletes = 0
    private lateinit var view: KeyboardView
    private var downTime = 0L

    @Before
    fun setUp() {
        view = KeyboardView(context).apply {
            currentNavInset = { 0 }
            listener = object : KeyboardView.Listener {
                override fun onKey(key: KeySpec) {
                    typed += key
                }

                override fun onKeyLongPress(key: KeySpec): Boolean = false

                override fun onPopupCharacter(key: KeySpec, text: String) {
                    popupChars += key.label to text
                }

                override fun onCursorSwipe(steps: Int) {
                    cursorSteps += steps
                }

                override fun onDeleteWordSwipe() {
                    wordDeletes++
                }
            }
            setState(
                KeyboardView.State(
                    layout = LayoutParser.parse(File("src/main/assets/layouts/qwerty.json").readText()),
                    uppercase = false,
                    shiftMode = ShiftState.Mode.OFF,
                    spaceLabel = "space",
                    enterLabel = "enter",
                    showHints = true,
                ),
            )
            measure(
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            layout(0, 0, 1000, measuredHeight)
        }
    }

    private fun touch(action: Int, x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) downTime = now
        val event = MotionEvent.obtain(downTime, now, action, x, y, 0)
        view.onTouchEvent(event)
        event.recycle()
    }

    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test
    fun tapTypesKeyOnRelease() {
        touch(MotionEvent.ACTION_DOWN, 250f, 27f)
        assertEquals(emptyList(), typed)
        touch(MotionEvent.ACTION_UP, 250f, 27f)
        assertEquals(listOf<String?>("e"), typed.map { it.label })
    }

    // Phím a: hàng thứ hai (y 54..108), thụt nửa phím nên nằm ở x 50..150.
    @Test
    fun longPressThenReleaseTypesFirstPopupEntry() {
        val overlay = PopupOverlayView(context)
        view.popupOverlay = overlay
        touch(MotionEvent.ACTION_DOWN, 100f, 81f)
        idle(450)
        assertTrue(overlay.isShowing)
        touch(MotionEvent.ACTION_UP, 100f, 81f)
        assertEquals(listOf<Pair<String?, String>>("a" to "@"), popupChars)
        assertEquals(emptyList(), typed)
        assertFalse(overlay.isShowing)
    }

    @Test
    fun slidingInPopupPicksAnotherEntry() {
        view.popupOverlay = PopupOverlayView(context)
        touch(MotionEvent.ACTION_DOWN, 100f, 81f)
        idle(450)
        touch(MotionEvent.ACTION_MOVE, 250f, 81f)
        touch(MotionEvent.ACTION_UP, 250f, 81f)
        assertEquals(listOf<Pair<String?, String>>("a" to "á"), popupChars)
    }

    @Test
    fun longPressTimeFollowsSetting() {
        val overlay = PopupOverlayView(context)
        view.popupOverlay = overlay
        view.longPressMs = 700
        touch(MotionEvent.ACTION_DOWN, 100f, 81f)
        idle(450)
        assertFalse(overlay.isShowing)
        idle(300)
        assertTrue(overlay.isShowing)
    }

    // Phím cách: hàng cuối (y 162..216), x 350..750.
    @Test
    fun spaceSwipeMovesCursorInsteadOfTypingSpace() {
        touch(MotionEvent.ACTION_DOWN, 550f, 189f)
        touch(MotionEvent.ACTION_MOVE, 600f, 189f)
        touch(MotionEvent.ACTION_MOVE, 520f, 189f)
        touch(MotionEvent.ACTION_UP, 520f, 189f)
        assertTrue(cursorSteps.first() > 0)
        assertTrue(cursorSteps.sum() < 0)
        assertEquals(emptyList(), typed)
    }

    // Phím xoá: hàng thứ ba (y 108..162), x 850..1000.
    @Test
    fun swipeLeftFromBackspaceDeletesWords() {
        touch(MotionEvent.ACTION_DOWN, 925f, 135f)
        touch(MotionEvent.ACTION_MOVE, 880f, 135f)
        touch(MotionEvent.ACTION_UP, 880f, 135f)
        assertEquals(1, wordDeletes)
        assertEquals(emptyList(), typed)
    }

    @Test
    fun holdingBackspaceRepeatsUntilRelease() {
        touch(MotionEvent.ACTION_DOWN, 925f, 135f)
        idle(400)
        idle(1_000)
        touch(MotionEvent.ACTION_UP, 925f, 135f)
        val count = typed.count { it.code == KeyCode.BACKSPACE }
        assertTrue(count > 3, "chỉ xoá $count lần")
        idle(1_000)
        assertEquals(count, typed.count { it.code == KeyCode.BACKSPACE })
    }

    @Test
    fun effectOverlayShowsPreviewOnCharPressUpdatesOnSlideAndHidesOnPopupCancelAndDetach() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val effect = EffectOverlayView(context).apply {
            setEffect(KeyEffectType.RIPPLE)
            measure(
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY),
            )
            layout(0, 0, 1000, 300)
        }
        val popup = PopupOverlayView(context)
        val container = FrameLayout(activity).apply {
            addView(view)
            addView(effect)
        }
        activity.setContentView(container)
        shadowOf(Looper.getMainLooper()).idle()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        view.layout(0, 0, 1000, view.measuredHeight)
        view.effectOverlay = effect
        view.popupOverlay = popup

        // Nhấn phím chữ 'e' -> hiện bong bóng và kích hoạt hiệu ứng.
        touch(MotionEvent.ACTION_DOWN, 250f, 27f)
        assertTrue(effect.isPreviewShowing)
        assertTrue(effect.engine.hasActiveEffects)

        // Trượt sang phím chữ 'r' -> giữ bong bóng; trượt sang Shift -> ẩn bong bóng.
        touch(MotionEvent.ACTION_MOVE, 350f, 27f)
        assertTrue(effect.isPreviewShowing)
        touch(MotionEvent.ACTION_MOVE, 75f, 135f)
        assertFalse(effect.isPreviewShowing)
        touch(MotionEvent.ACTION_UP, 75f, 135f)
        assertFalse(effect.isPreviewShowing)

        // Nhấn giữ phím 'a' mở bảng ký tự phụ -> phải ẩn bong bóng để không che các ô chọn.
        touch(MotionEvent.ACTION_DOWN, 100f, 81f)
        assertTrue(effect.isPreviewShowing)
        idle(450)
        assertTrue(popup.isShowing)
        assertFalse(effect.isPreviewShowing)
        touch(MotionEvent.ACTION_CANCEL, 100f, 81f)
        assertFalse(popup.isShowing)
        assertFalse(effect.isPreviewShowing)

        // Gỡ view khỏi cửa sổ -> kích hoạt onDetachedFromWindow, dọn sạch hiệu ứng và bong bóng.
        touch(MotionEvent.ACTION_DOWN, 250f, 27f)
        assertTrue(effect.isPreviewShowing)
        container.removeView(view)
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(effect.isPreviewShowing)
        assertFalse(effect.engine.hasActiveEffects)
    }

    @Test
    fun keyPreviewSuppressedWhenDisabledOrPasswordOrMasked() {
        val effect = EffectOverlayView(context).apply {
            setEffect(KeyEffectType.KEY_GLOW)
        }
        view.effectOverlay = effect

        view.keyPreviewEnabled = false
        touch(MotionEvent.ACTION_DOWN, 250f, 27f)
        assertFalse(effect.isPreviewShowing)
        assertTrue(effect.engine.hasActiveEffects)
        touch(MotionEvent.ACTION_UP, 250f, 27f)

        view.keyPreviewEnabled = true
        view.isPasswordField = true
        touch(MotionEvent.ACTION_DOWN, 250f, 27f)
        assertFalse(effect.isPreviewShowing)
        touch(MotionEvent.ACTION_UP, 250f, 27f)

        view.isPasswordField = false
        view.setState(
            KeyboardView.State(
                layout = LayoutParser.parse(File("src/main/assets/layouts/qwerty.json").readText()),
                uppercase = false,
                shiftMode = ShiftState.Mode.OFF,
                spaceLabel = "space",
                enterLabel = "enter",
                maskCharacters = true,
            ),
        )
        touch(MotionEvent.ACTION_DOWN, 250f, 27f)
        assertFalse(effect.isPreviewShowing)
        touch(MotionEvent.ACTION_UP, 250f, 27f)
    }
}
