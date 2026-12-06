package vn.projectb.app

import android.content.ComponentName
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import vn.projectb.data.ThemeColor
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp")
class ColorPickerDialogTest {
    // Đăng ký ComponentActivity thủ công để chạy được cả trên các biến thể không gắn ui-test-manifest.
    @get:Rule(order = 0)
    val registerActivity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Context>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    @Test
    fun hexInputUpdatesAndConfirmsColorAndShowsLowContrastWarning() {
        var confirmed: String? = null
        compose.setContent {
            MaterialTheme {
                ColorPickerDialog(
                    title = "Màu chữ phím",
                    initialHex = "#FF202124",
                    allowAlpha = false,
                    contrastAgainstHex = "#FFFFFFFF",
                    onDismiss = {},
                    onConfirm = { confirmed = it },
                )
            }
        }
        compose.onNodeWithText("Độ tương phản chữ và phím hơi thấp").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("#EEEEEE")
        compose.onNodeWithText("Độ tương phản chữ và phím hơi thấp").assertExists()
        compose.onNodeWithText("Chọn").performClick()
        assertEquals("#FFEEEEEE", confirmed)
    }

    @Test
    fun allowAlphaConfirmsArgbHex() {
        var confirmed: String? = null
        compose.setContent {
            MaterialTheme {
                ColorPickerDialog(
                    title = "Màu nền phím",
                    initialHex = "#801A73E8",
                    allowAlpha = true,
                    onDismiss = {},
                    onConfirm = { confirmed = it },
                )
            }
        }
        compose.onNodeWithText("Độ mờ đục").assertExists()
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("#40FF0000")
        compose.onNodeWithText("Chọn").performClick()
        assertEquals("#40FF0000", confirmed)
    }

    @Test
    fun cancelButtonInvokesOnDismiss() {
        var dismissed = false
        compose.setContent {
            MaterialTheme {
                ColorPickerDialog(
                    title = "Màu chữ phím",
                    initialHex = "#FF202124",
                    onDismiss = { dismissed = true },
                    onConfirm = {},
                )
            }
        }
        compose.onNodeWithText("Huỷ").performClick()
        assertEquals(true, dismissed)
    }

    @Test
    fun invalidHexShowsErrorAndDisablesConfirm() {
        compose.setContent {
            MaterialTheme {
                ColorPickerDialog(
                    title = "Màu chữ phím",
                    initialHex = "#FF202124",
                    allowAlpha = false,
                    onDismiss = {},
                    onConfirm = {},
                )
            }
        }
        compose.onNodeWithText("Chọn").assertIsEnabled()
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("#ZZZ")
        compose.onNodeWithText("Mã màu không hợp lệ").assertExists()
        compose.onNodeWithText("Chọn").assertIsNotEnabled()
    }

    @Test
    fun eightDigitHexWhenAlphaDisallowedShowsErrorAndDisablesConfirm() {
        compose.setContent {
            MaterialTheme {
                ColorPickerDialog(
                    title = "Màu chữ phím",
                    initialHex = "#FF202124",
                    allowAlpha = false,
                    onDismiss = {},
                    onConfirm = {},
                )
            }
        }
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("#801A73E8")
        compose.onNodeWithText("Mã màu không hợp lệ").assertExists()
        compose.onNodeWithText("Chọn").assertIsNotEnabled()
    }

    @Test
    fun swatchesTabAppearsBeforeVisualPickerAndQuickSwatchesSitAboveSvBox() {
        compose.setContent {
            MaterialTheme {
                ColorPickerDialog(
                    title = "Màu nhấn",
                    initialHex = "#FFFFFFFF",
                    allowAlpha = false,
                    onDismiss = {},
                    onConfirm = {},
                )
            }
        }
        // Mặc định mở thẳng tab Màu mẫu và đặt chip Màu mẫu trước Bảng chọn.
        val swatchTab = compose.onNodeWithText("Màu mẫu").assertIsSelected()
        val pickerTab = compose.onNodeWithText("Bảng chọn")
        assertTrue(swatchTab.getUnclippedBoundsInRoot().left < pickerTab.getUnclippedBoundsInRoot().left)
        compose.onNodeWithContentDescription("Màu gợi ý #0F62FE").assertExists()

        // Trong tab Bảng chọn, hàng màu gợi ý nhanh cũng nằm phía trên bảng chọn 2D.
        pickerTab.performClick().assertIsSelected()
        val quickSwatchBounds = compose.onNodeWithContentDescription("Màu gợi ý #0F62FE").getUnclippedBoundsInRoot()
        val svBoxBounds = compose.onNodeWithContentDescription("Bảng chọn màu").getUnclippedBoundsInRoot()
        assertTrue(quickSwatchBounds.bottom <= svBoxBounds.top)
    }

    @Test
    fun visualSvPickerAndHueBarUpdateConfirmedColor() {
        var confirmed: String? = null
        compose.setContent {
            MaterialTheme {
                ColorPickerDialog(
                    title = "Màu nhấn",
                    initialHex = "#FFFFFFFF",
                    allowAlpha = false,
                    onDismiss = {},
                    onConfirm = { confirmed = it },
                )
            }
        }
        compose.onNodeWithText("Bảng chọn").performClick()
        // Chạm giữa thanh sắc độ (~180°, xanh lam ngọc) rồi góc trên-phải bảng SV (S cao, V cao).
        compose.onNodeWithContentDescription("Thanh chọn sắc độ").performTouchInput {
            click(Offset(width * 0.5f, height * 0.5f))
        }
        compose.onNodeWithContentDescription("Bảng chọn màu").performTouchInput {
            click(Offset(width * 0.95f, height * 0.05f))
        }
        compose.onNodeWithText("Chọn").performClick()
        assertNotEquals("#FFFFFFFF", confirmed)
        val parsed = ThemeColor.parse(confirmed!!)!!
        val hsv = ThemeColor.rgbToHsv(parsed)
        assertTrue(hsv[1] > 0.8f, "Độ bão hoà phải cao sau khi chạm góc phải: ${hsv[1]}")
        assertTrue(hsv[2] > 0.8f, "Độ sáng phải cao sau khi chạm mép trên: ${hsv[2]}")
        assertTrue(hsv[0] in 150f..210f, "Sắc độ phải gần 180°: ${hsv[0]}")
    }

    @Test
    fun applyAllSwitchRoutesConfirmationToOnConfirmAll() {
        var single: String? = null
        var all: String? = null
        compose.setContent {
            MaterialTheme {
                ColorPickerDialog(
                    title = "Chữ phím chính",
                    initialHex = "#FF111318",
                    allowAlpha = false,
                    applyAllLabel = "Áp dụng toàn bộ màu chữ",
                    applyAllNote = "Chữ chính, phím chức năng, ký tự góc, thanh trên và popup",
                    onDismiss = {},
                    onConfirm = { single = it },
                    onConfirmAll = { all = it },
                )
            }
        }
        compose.onNodeWithContentDescription("Màu gợi ý #0F62FE").performClick()
        compose.onNodeWithText("Chọn").assertExists()
        compose.onNodeWithText("Áp dụng toàn bộ màu chữ").performClick()
        compose.onNodeWithText("Áp dụng tất cả").performClick()
        assertEquals(null, single)
        assertEquals("#FF0F62FE", all)
    }

    @Test
    fun swatchTabAndAlphaBarUpdateColor() {
        var confirmed: String? = null
        compose.setContent {
            MaterialTheme {
                ColorPickerDialog(
                    title = "Màu viền phím",
                    initialHex = "#FF000000",
                    allowAlpha = true,
                    onDismiss = {},
                    onConfirm = { confirmed = it },
                )
            }
        }
        compose.onNodeWithText("Màu mẫu").performClick()
        compose.onNodeWithContentDescription("Màu gợi ý #0F62FE").performClick()
        compose.onNodeWithContentDescription("Thanh chọn độ mờ đục").performTouchInput {
            click(Offset(width * 0.5f, height * 0.5f))
        }
        compose.onNodeWithText("Chọn").performClick()
        val parsed = ThemeColor.parse(confirmed!!)!!
        assertEquals(0x0F62FE, parsed and 0x00FFFFFF)
        val alpha = ThemeColor.alpha(parsed)
        assertTrue(alpha in 105..150, "Alpha phải gần 50% (~128): $alpha")
    }
}
