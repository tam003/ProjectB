package vn.projectb.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vn.projectb.data.AppThemeMode
import vn.projectb.data.KeyboardSettings

@Composable
fun HomeScreen(
    setupStep: SetupStep,
    settings: KeyboardSettings?,
    shortcutCount: Int,
    mediaCount: Int,
    actions: AppActions,
    navigate: (String) -> Unit,
    onSelectAppThemeMode: (AppThemeMode) -> Unit = {},
) {
    var showAppThemeDialog by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            HomeHeader(
                setupDone = setupStep == SetupStep.DONE,
                settings = settings,
                onTryClick = { navigate(Routes.TRY) },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 20.dp),
        ) {
            item { SetupBanner(setupStep, actions.openImeSettings, actions.showImePicker) }
            // Cài đặt chưa đọc xong thì chưa hiện các mục có dòng mô tả, tránh một khung hình hiện giá trị mặc định.
            if (settings != null) {
                item { SectionHeader("Bàn phím") }
                item {
                    SettingsGroup {
                        SettingsRow(AppIcons.layout, "Bố cục bàn phím", SettingsSummaries.layout(settings)) { navigate(Routes.LAYOUT) }
                        SettingsRow(AppIcons.keys, "Phím", SettingsSummaries.keys(settings)) { navigate(Routes.KEYS) }
                        SettingsRow(AppIcons.vibration, "Âm thanh và rung", SettingsSummaries.feedback(settings)) { navigate(Routes.FEEDBACK) }
                    }
                }
                item { SectionHeader("Kiểu gõ") }
                item {
                    SettingsGroup {
                        SettingsRow(AppIcons.inputMethod, "Kiểu gõ", SettingsSummaries.inputMethod(settings)) { navigate(Routes.INPUT_METHOD) }
                        SettingsRow(AppIcons.suggestions, "Gợi ý và tự sửa", SettingsSummaries.suggestions(settings)) { navigate(Routes.SUGGESTIONS) }
                        SettingsRow(AppIcons.shortcuts, "Gõ tắt", SettingsSummaries.shortcuts(settings.shortcutsEnabled, shortcutCount)) {
                            navigate(Routes.SHORTCUTS)
                        }
                    }
                }
                item { SectionHeader("Tiện ích") }
                item {
                    SettingsGroup {
                        SettingsRow(AppIcons.clipboard, "Bộ nhớ tạm", SettingsSummaries.clipboard(settings)) { navigate(Routes.CLIPBOARD) }
                        SettingsRow(AppIcons.stickers, "Sticker và GIF", SettingsSummaries.media(mediaCount)) { navigate(Routes.STICKERS) }
                        SettingsRow(AppIcons.storage, "Dung lượng", "Quản lý bộ nhớ sticker, chủ đề và bộ nhớ đệm") { navigate(Routes.STORAGE) }
                    }
                }
            }
            item { SectionHeader("Quyền riêng tư") }
            item {
                SettingsGroup {
                    SettingsRow(AppIcons.privacy, "Dữ liệu và quyền riêng tư", "Xoá dữ liệu đã học, xoá bộ nhớ tạm") { navigate(Routes.PRIVACY) }
                }
            }
            item { SectionHeader("Khác") }
            item {
                SettingsGroup {
                    if (settings != null) {
                        SettingsRow(
                            icon = AppIcons.themes,
                            title = "Giao diện ứng dụng",
                            summary = SettingsSummaries.appThemeMode(settings.appThemeMode),
                        ) { showAppThemeDialog = true }
                    }
                    SettingsRow(AppIcons.about, "Giới thiệu và giấy phép", null) { navigate(Routes.ABOUT) }
                }
            }
            item { Spacer(Modifier.height(4.dp)) }
        }
    }

    if (showAppThemeDialog && settings != null) {
        AppThemeModeDialog(
            current = settings.appThemeMode,
            onSelect = { mode ->
                onSelectAppThemeMode(mode)
                showAppThemeDialog = false
            },
            onDismiss = { showAppThemeDialog = false },
        )
    }
}

@Composable
private fun AppThemeModeDialog(
    current: AppThemeMode,
    onSelect: (AppThemeMode) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ProjectBCornerShape,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Giao diện ứng dụng", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AppThemeMode.entries.forEach { mode ->
                    val selected = mode == current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ProjectBCornerShape)
                            .selectable(selected = selected, role = Role.RadioButton) { onSelect(mode) }
                            .padding(horizontal = 8.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ProjectBRadioDot(selected = selected)
                        Text(
                            text = SettingsSummaries.appThemeMode(mode),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, shape = ProjectBCornerShape) { Text("Đóng") }
        },
    )
}

@Composable
private fun HomeHeader(
    setupDone: Boolean,
    settings: KeyboardSettings?,
    onTryClick: () -> Unit,
) {
    val ext = LocalProjectBColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(start = 18.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Cài đặt", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
            if (setupDone && settings != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                    Text(
                        text = "ProjectB · ${SettingsSummaries.methodName(settings.inputMethod)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        Surface(
            color = ext.chipSurface,
            shape = ProjectBCornerShape,
            modifier = Modifier
                .clip(ProjectBCornerShape)
                .semantics(mergeDescendants = true) { contentDescription = "Gõ thử" }
                .clickable(role = Role.Button, onClick = onTryClick),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painter = AppIcons.keyboard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Gõ thử",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
