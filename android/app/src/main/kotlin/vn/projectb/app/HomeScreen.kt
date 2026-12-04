package vn.projectb.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import vn.projectb.data.KeyboardSettings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    setupStep: SetupStep,
    settings: KeyboardSettings?,
    shortcutCount: Int,
    mediaCount: Int,
    actions: AppActions,
    navigate: (String) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cài đặt") },
                actions = {
                    IconButton(onClick = { navigate(Routes.TRY) }) { Icon(AppIcons.keyboard, contentDescription = "Gõ thử") }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item { SetupBanner(setupStep, actions.openImeSettings, actions.showImePicker) }
            // Cài đặt chưa đọc xong thì chưa hiện các mục có dòng mô tả, tránh một khung hình hiện giá trị mặc định.
            if (settings != null) {
                item { SectionHeader("Bàn phím") }
                item { SettingsRow(AppIcons.keyboard, "Bố cục bàn phím", SettingsSummaries.layout(settings)) { navigate(Routes.LAYOUT) } }
                item { SettingsRow(AppIcons.keys, "Phím", SettingsSummaries.keys(settings)) { navigate(Routes.KEYS) } }
                item { SettingsRow(AppIcons.vibration, "Âm thanh và rung", SettingsSummaries.feedback(settings)) { navigate(Routes.FEEDBACK) } }
                item { SectionHeader("Kiểu gõ") }
                item { SettingsRow(AppIcons.inputMethod, "Kiểu gõ", SettingsSummaries.inputMethod(settings)) { navigate(Routes.INPUT_METHOD) } }
                item { SettingsRow(AppIcons.suggestions, "Gợi ý và tự sửa", SettingsSummaries.suggestions(settings)) { navigate(Routes.SUGGESTIONS) } }
                item {
                    SettingsRow(AppIcons.shortcuts, "Gõ tắt", SettingsSummaries.shortcuts(settings.shortcutsEnabled, shortcutCount)) {
                        navigate(Routes.SHORTCUTS)
                    }
                }
                item { SectionHeader("Tiện ích") }
                item { SettingsRow(AppIcons.clipboard, "Bộ nhớ tạm", SettingsSummaries.clipboard(settings)) { navigate(Routes.CLIPBOARD) } }
                item { SettingsRow(AppIcons.stickers, "Sticker và GIF", SettingsSummaries.media(mediaCount)) { navigate(Routes.STICKERS) } }
                item { SettingsRow(AppIcons.storage, "Dung lượng", "Quản lý bộ nhớ sticker, chủ đề và bộ nhớ đệm") { navigate(Routes.STORAGE) } }
            }
            item { SectionHeader("Quyền riêng tư") }
            item { SettingsRow(AppIcons.privacy, "Dữ liệu và quyền riêng tư", "Xoá dữ liệu đã học, xoá bộ nhớ tạm") { navigate(Routes.PRIVACY) } }
            item { SectionHeader("Khác") }
            item { SettingsRow(AppIcons.about, "Giới thiệu và giấy phép", null) { navigate(Routes.ABOUT) } }
        }
    }
}
