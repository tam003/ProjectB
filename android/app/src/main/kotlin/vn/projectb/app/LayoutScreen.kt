package vn.projectb.app

import android.annotation.SuppressLint
import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.OneHanded
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.LayoutChooser
import vn.projectb.keyboard.layout.LayoutRepository
import vn.projectb.keyboard.layout.Page
import vn.projectb.keyboard.theme.BackgroundBitmapCache
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme
import vn.projectb.keyboard.view.KeyboardView

private const val MIN_PERCENT = KeyboardSettings.MIN_SIZE_PERCENT
private const val MAX_PERCENT = KeyboardSettings.MAX_SIZE_PERCENT
private const val PERCENT_STEP = KeyboardSettings.SIZE_PERCENT_STEP

@Composable
fun LayoutScreen(
    settings: KeyboardSettings,
    theme: ResolvedKeyboardTheme?,
    editor: SettingsEditor,
    onBack: () -> Unit,
) {
    var height by remember(settings.keyboardHeightPercent) { mutableFloatStateOf(settings.keyboardHeightPercent.toFloat()) }
    var text by remember(settings.keyTextPercent) { mutableFloatStateOf(settings.keyTextPercent.toFloat()) }
    var gap by remember(settings.keyGapDp) { mutableFloatStateOf(settings.keyGapDp.toFloat()) }
    val draft = KeyboardView.Appearance(
        heightPercent = snapToStep(height, PERCENT_STEP, MIN_PERCENT, MAX_PERCENT),
        textPercent = snapToStep(text, PERCENT_STEP, MIN_PERCENT, MAX_PERCENT),
        keyGapDp = snapToStep(gap, 1, KeyboardSettings.MIN_KEY_GAP_DP, KeyboardSettings.MAX_KEY_GAP_DP),
        oneHanded = settings.oneHanded,
    )
    // 80..130 bước 5 là 10 khoảng, tức 9 nấc ở giữa.
    val percentSteps = (MAX_PERCENT - MIN_PERCENT) / PERCENT_STEP - 1
    val percentRange = MIN_PERCENT.toFloat()..MAX_PERCENT.toFloat()

    SubScreen("Bố cục bàn phím", onBack) {
        KeyboardPreview(settings, draft, theme)
        SectionHeader("Kích thước")
        SettingsGroup {
            SliderRow(
                label = "Chiều cao bàn phím",
                valueText = "${draft.heightPercent}%",
                value = height,
                range = percentRange,
                steps = percentSteps,
                onChange = { height = it },
                onDone = {
                    editor.update(onFailure = { height = settings.keyboardHeightPercent.toFloat() }) {
                        it.copy(keyboardHeightPercent = draft.heightPercent)
                    }
                },
            )
            SliderRow(
                label = "Cỡ chữ trên phím",
                valueText = "${draft.textPercent}%",
                value = text,
                range = percentRange,
                steps = percentSteps,
                onChange = { text = it },
                onDone = {
                    editor.update(onFailure = { text = settings.keyTextPercent.toFloat() }) { it.copy(keyTextPercent = draft.textPercent) }
                },
            )
            SliderRow(
                label = "Khoảng cách giữa các phím",
                valueText = "${draft.keyGapDp} dp",
                value = gap,
                range = KeyboardSettings.MIN_KEY_GAP_DP.toFloat()..KeyboardSettings.MAX_KEY_GAP_DP.toFloat(),
                steps = KeyboardSettings.MAX_KEY_GAP_DP - KeyboardSettings.MIN_KEY_GAP_DP - 1,
                onChange = { gap = it },
                onDone = {
                    editor.update(onFailure = { gap = settings.keyGapDp.toFloat() }) { it.copy(keyGapDp = draft.keyGapDp) }
                },
            )
        }
        SectionHeader("Một tay")
        val modes = listOf(OneHanded.LEFT, OneHanded.OFF, OneHanded.RIGHT)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            modes.forEach { mode ->
                CleanChip(
                    label = SettingsSummaries.oneHandedLabel(mode),
                    selected = settings.oneHanded == mode,
                    onClick = { editor.update { it.withOneHanded(mode) } },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        TextButton(
            onClick = {
                editor.update {
                    it.copy(
                        keyboardHeightPercent = KeyboardSettings.DEFAULT_HEIGHT_PERCENT,
                        keyTextPercent = KeyboardSettings.DEFAULT_TEXT_PERCENT,
                        keyGapDp = KeyboardSettings.DEFAULT_KEY_GAP_DP,
                    ).withOneHanded(OneHanded.OFF)
                }
            },
            shape = ProjectBCornerShape,
            modifier = Modifier.padding(horizontal = 12.dp),
        ) { Text("Khôi phục mặc định") }
    }
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun KeyboardPreview(
    settings: KeyboardSettings,
    appearance: KeyboardView.Appearance,
    theme: ResolvedKeyboardTheme?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bgCache = remember(scope) { BackgroundBitmapCache(scope, maxEntries = 1) }
    // Dọn cache ảnh nền khi rời màn hình Bố cục để không giữ bitmap trong bộ nhớ.
    DisposableEffect(bgCache) { onDispose { bgCache.clear() } }
    val layouts = remember(context) { LayoutRepository(context.assets) }
    val layout = remember(layouts, settings.numberRowShown) { layouts.get(LayoutChooser.layoutName(Page.ALPHABET, settings.numberRowShown)) }
    AndroidView(
        factory = { ctx ->
            KeyboardView(ctx).apply {
                // Khung nằm giữa màn hình, không sát thanh điều hướng.
                reserveNavigationInset = false
                drawOwnBackground = true
                // Chỉ để xem: chạm vào không gõ gì. TalkBack đọc cả khung như một hình thay vì từng phím.
                setOnTouchListener { _, _ -> true }
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
        },
        update = { view ->
            view.setState(
                KeyboardView.State(
                    layout = layout,
                    uppercase = false,
                    shiftMode = ShiftState.Mode.OFF,
                    spaceLabel = "Tiếng Việt · ${SettingsSummaries.methodName(settings.inputMethod)}",
                    enterLabel = "↵",
                    showHints = settings.showKeyHints,
                ),
            )
            view.setAppearance(appearance)
            theme?.let { view.setTheme(it, bgCache) }
        },
        onRelease = { view ->
            view.setTheme(ResolvedKeyboardTheme.default(view.context), previewBitmap = null)
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(ProjectBCornerShape)
            .semantics { contentDescription = "Xem trước bàn phím" },
    )
}
