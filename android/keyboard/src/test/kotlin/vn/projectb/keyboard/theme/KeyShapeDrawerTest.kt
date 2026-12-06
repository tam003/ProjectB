package vn.projectb.keyboard.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.projectb.data.KeyShape
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeyShapeDrawerTest {
    @Test
    fun allKeyShapesDrawCleanlyAcrossStates() {
        val drawer = KeyShapeDrawer()
        val bmp = Bitmap.createBitmap(240, 100, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val normalKey = RectF(4f, 4f, 48f, 64f)
        val wideKey = RectF(4f, 4f, 220f, 64f)

        for (shape in KeyShape.entries) {
            for (rect in listOf(normalKey, wideKey)) {
                for (pressed in listOf(false, true)) {
                    for (accent in listOf(false, true)) {
                        for (dark in listOf(false, true)) {
                            val dy = drawer.drawKey(
                                canvas = canvas,
                                bounds = rect,
                                shape = shape,
                                cornerRadiusPx = 12f,
                                fillColor = if (accent) 0xFF0F62FE.toInt() else 0xFFFFFFFF.toInt(),
                                borderEnabled = true,
                                borderColor = 0x80111318.toInt(),
                                borderWidthPx = 2f,
                                shadowEnabled = true,
                                keyOpacity = if (shape == KeyShape.GLASS) 45 else 100,
                                isPressed = pressed,
                                isAccentFill = accent,
                                isDarkTheme = dark,
                                fallbackStrokeColor = 0x80000000.toInt(),
                                density = 2f,
                            )
                            assertTrue(dy.isFinite(), "dy không hữu hạn cho $shape")
                            when (shape) {
                                KeyShape.KEYCAP_3D -> Unit
                                KeyShape.CAT_EAR -> assertTrue(dy > 0f, "CAT_EAR cần hạ nhẹ tâm nhãn vào thân phím")
                                else -> assertEquals(0f, dy, "Hình $shape không nên lệch tâm nhãn")
                            }
                        }
                    }
                }
            }
        }
        bmp.recycle()
    }

    @Test
    fun keycap3dShiftsLabelUpWhenUnpressedAndSinksWhenPressed() {
        val drawer = KeyShapeDrawer()
        val bmp = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bounds = RectF(8f, 8f, 64f, 68f)

        val dyUp = drawer.drawKey(
            canvas = canvas,
            bounds = bounds,
            shape = KeyShape.KEYCAP_3D,
            cornerRadiusPx = 12f,
            fillColor = 0xFFFFFFFF.toInt(),
            borderEnabled = true,
            borderColor = 0xFFD8DCE3.toInt(),
            borderWidthPx = 1.5f,
            shadowEnabled = true,
            keyOpacity = 100,
            isPressed = false,
            isAccentFill = false,
            isDarkTheme = false,
            fallbackStrokeColor = 0x80000000.toInt(),
            density = 2f,
        )
        val dyDown = drawer.drawKey(
            canvas = canvas,
            bounds = bounds,
            shape = KeyShape.KEYCAP_3D,
            cornerRadiusPx = 12f,
            fillColor = 0xFFD3D8E0.toInt(),
            borderEnabled = true,
            borderColor = 0xFFD8DCE3.toInt(),
            borderWidthPx = 1.5f,
            shadowEnabled = true,
            keyOpacity = 100,
            isPressed = true,
            isAccentFill = false,
            isDarkTheme = false,
            fallbackStrokeColor = 0x80000000.toInt(),
            density = 2f,
        )
        assertTrue(dyUp < 0f, "Mặt phím 3D khi chưa nhấn phải nâng lên: $dyUp")
        assertTrue(dyDown > dyUp, "Mặt phím 3D khi nhấn phải lún xuống: up=$dyUp down=$dyDown")
        bmp.recycle()
    }
}
