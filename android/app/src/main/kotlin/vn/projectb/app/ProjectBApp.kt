package vn.projectb.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import vn.projectb.data.MediaImporter
import vn.projectb.data.SettingsRepository
import vn.projectb.data.UserData

class AppActions(val openImeSettings: () -> Unit, val showImePicker: () -> Unit)

@Composable
fun ProjectBApp(
    setupStep: SetupStep,
    repository: SettingsRepository,
    userData: UserData,
    actions: AppActions,
    startRoute: String? = null,
    navController: NavHostController = rememberNavController(),
) {
    val loaded by repository.settings.collectAsState(initial = null)
    val shortcuts by userData.shortcuts.shortcuts.collectAsState(initial = emptyMap())
    val mediaCount by userData.media.count.collectAsState(initial = 0)
    val appContext = LocalContext.current.applicationContext
    val importer = remember(userData) { MediaImporter(appContext.contentResolver, userData.media) }
    val editor = rememberSettingsEditor(repository)
    val back: () -> Unit = { navController.navigateUp() }
    // launchSingleTop: bấm nhanh hai lần vào một mục không mở hai màn hình chồng nhau.
    val open: (String) -> Unit = { route -> navController.navigate(route) { launchSingleTop = true } }

    // Ngoài cùng là Column chứ không phải Scaffold: mỗi màn hình có Scaffold riêng, lồng nhau sẽ chừa thanh hệ thống hai lần.
    Column(Modifier.fillMaxSize()) {
        NavHost(navController, startDestination = Routes.SETTINGS, modifier = Modifier.weight(1f)) {
            composable(Routes.SETTINGS) { HomeScreen(setupStep, loaded, shortcuts.size, mediaCount, actions, open) }
            composable(Routes.THEMES) { ThemesPlaceholder() }
            composable(Routes.TRY) { TryScreen(back) }
            composable(Routes.PRIVACY) { PrivacyScreen(userData, back) }
            composable(Routes.ABOUT) { AboutScreen(back) }
            // Cài đặt chưa đọc xong thì màn hình con trống một khung hình, không vẽ theo giá trị mặc định.
            composable(Routes.LAYOUT) { loaded?.let { LayoutScreen(it, editor, back) } }
            composable(Routes.KEYS) { loaded?.let { KeysScreen(it, editor, back) } }
            composable(Routes.FEEDBACK) { loaded?.let { FeedbackScreen(it, editor, back) } }
            composable(Routes.INPUT_METHOD) { loaded?.let { InputMethodScreen(it, editor, back) } }
            composable(Routes.SUGGESTIONS) { loaded?.let { SuggestionsScreen(it, editor, back) } }
            composable(Routes.SHORTCUTS) { loaded?.let { ShortcutScreen(it, editor, userData.shortcuts, back) } }
            composable(Routes.CLIPBOARD) { loaded?.let { ClipboardScreen(it, editor, back) } }
            composable(Routes.STICKERS) { StickerScreen(userData.media, importer, back) }
        }
        if (SHOW_THEME_TAB) BottomTabs(navController)
    }

    // Bàn phím mở app kèm route (kho trống → "Mở app để nhập"): vào thẳng màn hình đó một lần, xoay màn hình sau khi quay lại không nhảy lại.
    var startRouteHandled by rememberSaveable(startRoute) { mutableStateOf(false) }
    LaunchedEffect(startRoute) {
        if (startRoute != null && !startRouteHandled) {
            startRouteHandled = true
            open(startRoute)
        }
    }
}

@Composable
private fun BottomTabs(navController: NavHostController) {
    val route = navController.currentBackStackEntryAsState().value?.destination?.route
    NavigationBar {
        NavigationBarItem(
            selected = route == Routes.THEMES,
            onClick = {
                navController.navigate(Routes.THEMES) {
                    popUpTo(Routes.SETTINGS)
                    launchSingleTop = true
                }
            },
            icon = { Icon(AppIcons.themes, contentDescription = null) },
            label = { Text("Chủ đề") },
        )
        NavigationBarItem(
            selected = route != Routes.THEMES,
            onClick = { navController.popBackStack(Routes.SETTINGS, inclusive = false) },
            icon = { Icon(AppIcons.settings, contentDescription = null) },
            label = { Text("Cài đặt") },
        )
    }
}

@Composable
private fun ThemesPlaceholder() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Chủ đề bàn phím sẽ có ở bản sau.") }
}
