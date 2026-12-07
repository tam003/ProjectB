package vn.projectb.app

import android.content.ComponentName
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import vn.projectb.data.ThemeColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp")
class ProjectBControlsTest {
    // Đăng ký ComponentActivity thủ công để chạy được trên cả biến thể Release không gắn ui-test-manifest.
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
    fun lightAndDarkThemeTokensMatchSpecAndContrast() {
        var lightBg = Color.Unspecified
        var lightGroup = Color.Unspecified
        var lightPrimary = Color.Unspecified
        var darkBg = Color.Unspecified
        var darkGroup = Color.Unspecified
        var darkPrimary = Color.Unspecified
        var darkOnPrimary = Color.Unspecified

        compose.setContent {
            ProjectBTheme(darkTheme = false) {
                lightBg = MaterialTheme.colorScheme.background
                lightGroup = LocalProjectBColors.current.groupSurface
                lightPrimary = MaterialTheme.colorScheme.primary
            }
            ProjectBTheme(darkTheme = true) {
                darkBg = MaterialTheme.colorScheme.background
                darkGroup = LocalProjectBColors.current.groupSurface
                darkPrimary = MaterialTheme.colorScheme.primary
                darkOnPrimary = MaterialTheme.colorScheme.onPrimary
            }
        }
        compose.waitForIdle()

        assertEquals(Color(0xFFFFFFFF), lightBg)
        assertEquals(Color(0xFFF6F7F9), lightGroup)
        assertEquals(Color(0xFF0F62FE), lightPrimary)
        assertEquals(Color(0xFF0B0C0E), darkBg)
        assertEquals(Color(0xFF13151A), darkGroup)
        assertEquals(Color(0xFF4D94FF), darkPrimary)
        assertTrue(ThemeColor.contrastRatio(lightPrimary.toArgb(), lightBg.toArgb()) >= 4.5)
        assertTrue(ThemeColor.contrastRatio(darkPrimary.toArgb(), darkBg.toArgb()) >= 4.5)
        assertTrue(ThemeColor.contrastRatio(darkOnPrimary.toArgb(), darkPrimary.toArgb()) >= 4.5)
    }

    @Test
    fun allAppIconsRenderCleanlyInsideTheme() {
        compose.setContent {
            ProjectBTheme(darkTheme = false) {
                Column {
                    val all = listOf(
                        AppIcons.keyboard,
                        AppIcons.layout,
                        AppIcons.keys,
                        AppIcons.vibration,
                        AppIcons.inputMethod,
                        AppIcons.suggestions,
                        AppIcons.shortcuts,
                        AppIcons.clipboard,
                        AppIcons.stickers,
                        AppIcons.store,
                        AppIcons.storage,
                        AppIcons.privacy,
                        AppIcons.themes,
                        AppIcons.about,
                        AppIcons.settings,
                        AppIcons.arrowBack,
                        AppIcons.chevronRight,
                        AppIcons.add,
                        AppIcons.close,
                        AppIcons.check,
                        AppIcons.circleOutline,
                        AppIcons.moreVert,
                        AppIcons.search,
                        AppIcons.cloud,
                        AppIcons.starFilled,
                        AppIcons.starOutline,
                        AppIcons.warning,
                        AppIcons.arrowUp,
                        AppIcons.arrowDown,
                        AppIcons.arrowLeft,
                        AppIcons.arrowRight,
                        AppIcons.trash,
                        AppIcons.pin,
                        AppIcons.users,
                        AppIcons.verified,
                        AppIcons.ranking,
                        AppIcons.link,
                        AppIcons.sort,
                        AppIcons.grid,
                    )
                    all.forEachIndexed { idx, painter ->
                        Icon(painter = painter, contentDescription = "icon-$idx")
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("icon-0").assertExists()
        compose.onNodeWithContentDescription("icon-38").assertExists()
    }

    @Test
    fun fluentSwitchAndCleanTabBarAndSettingsGroupWork() {
        var checked by mutableStateOf(false)
        var selectedTab by mutableIntStateOf(0)
        var chipSelected by mutableStateOf(false)
        var sliderVal by mutableFloatStateOf(50f)
        var innerSurface = Color.Unspecified

        compose.setContent {
            ProjectBTheme(darkTheme = false) {
                Column {
                    CleanTabBar(
                        tabs = listOf("Chủ đề", "Sticker", "GIF"),
                        selectedIndex = selectedTab,
                        onSelect = { selectedTab = it },
                    )
                    SettingsGroup {
                        innerSurface = LocalSurfaceColor.current
                        SettingSwitch(label = "Âm thanh", checked = checked) { checked = it }
                        SliderRow(
                            label = "Âm lượng",
                            valueText = "${sliderVal.toInt()}%",
                            value = sliderVal,
                            range = 0f..100f,
                            steps = 19,
                            onChange = { sliderVal = it },
                            onDone = {},
                        )
                    }
                    CleanChip(label = "Sáng", selected = chipSelected, onClick = { chipSelected = !chipSelected })
                }
            }
        }

        assertEquals(Color(0xFFF6F7F9), innerSurface)

        compose.onNodeWithText("Âm thanh").assertIsOff().performClick().assertIsOn()
        assertTrue(checked)

        compose.onNodeWithText("Chủ đề").assertIsSelected()
        compose.onNodeWithText("GIF").performClick().assertIsSelected()
        assertEquals(2, selectedTab)

        compose.onNodeWithText("Sáng").performClick().assertIsSelected()
        assertTrue(chipSelected)
    }
}
