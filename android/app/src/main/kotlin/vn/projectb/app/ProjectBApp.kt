package vn.projectb.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.projectb.data.DownloadScheduler
import vn.projectb.data.MediaImporter
import vn.projectb.data.SettingsRepository
import vn.projectb.data.StorageStatsRepository
import vn.projectb.data.ThemeSlot
import vn.projectb.data.UserData
import vn.projectb.keyboard.media.OnlinePreviewCache
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme
import vn.projectb.keyboard.theme.ThemeResolver
import vn.projectb.network.CatalogDiskCache
import vn.projectb.network.KeyboardApiClient

class AppActions(val openImeSettings: () -> Unit, val showImePicker: () -> Unit)

@Composable
fun ProjectBApp(
    setupStep: SetupStep,
    repository: SettingsRepository,
    userData: UserData,
    actions: AppActions,
    startRoute: String? = null,
    routeRequestId: Int = 0,
    navController: NavHostController = rememberNavController(),
    apiClient: KeyboardApiClient? = null,
) {
    val loaded by repository.settings.collectAsState(initial = null)
    val shortcuts by userData.shortcuts.shortcuts.collectAsState(initial = emptyMap())
    val mediaCount by userData.media.count.collectAsState(initial = 0)
    val customThemes by userData.themes.themes.collectAsState(initial = emptyList())
    val appContext = LocalContext.current.applicationContext
    val systemDark = isSystemInDarkTheme()
    val importer = remember(userData) { MediaImporter(appContext.contentResolver, userData.media) }
    val editor = rememberSettingsEditor(repository)
    // Chỉ tạo và tự đóng client khi không được truyền từ ngoài (vd. test truyền MockEngine).
    val ownedClient = remember(apiClient) {
        if (apiClient == null) {
            KeyboardApiClient(cache = CatalogDiskCache(File(appContext.cacheDir, StorageStatsRepository.CACHE_CATALOG)))
        } else {
            null
        }
    }
    DisposableEffect(ownedClient) {
        onDispose { ownedClient?.close() }
    }
    val client = apiClient ?: ownedClient!!
    val previewCache = remember(client, appContext) { OnlinePreviewCache(appContext, client) }
    val downloadScheduler = remember(appContext) { DownloadScheduler(appContext) }
    val back: () -> Unit = { navController.navigateUp() }
    // launchSingleTop: bấm nhanh hai lần vào một mục không mở hai màn hình chồng nhau.
    val open: (String) -> Unit = { route -> navController.navigate(route) { launchSingleTop = true } }

    // Giải theme đang chọn trên Dispatchers.IO để không đọc theme.json của chủ đề tự tạo ngay trên luồng chính.
    val activeTheme by produceState<ResolvedKeyboardTheme?>(
        initialValue = null,
        loaded,
        customThemes,
        systemDark,
        userData.themes,
    ) {
        val settings = loaded
        value = if (settings == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                ThemeResolver.resolve(appContext, settings, systemDark, userData.themes, customThemes)
            }
        }
    }

    // Ngoài cùng là Column chứ không phải Scaffold: mỗi màn hình có Scaffold riêng, lồng nhau sẽ chừa thanh hệ thống hai lần.
    Column(Modifier.fillMaxSize()) {
        NavHost(navController, startDestination = Routes.SETTINGS, modifier = Modifier.weight(1f)) {
            composable(Routes.SETTINGS) { HomeScreen(setupStep, loaded, shortcuts.size, mediaCount, actions, open) }
            composable(Routes.STORE) {
                loaded?.let { settings ->
                    StoreScreen(
                        settings = settings,
                        editor = editor,
                        userData = userData,
                        apiClient = client,
                        previewCache = previewCache,
                        downloadScheduler = downloadScheduler,
                    )
                }
            }
            composable(Routes.THEMES) {
                loaded?.let { settings ->
                    ThemesScreen(
                        settings = settings,
                        customThemes = customThemes,
                        themeRepo = userData.themes,
                        editor = editor,
                        onOpenTry = { open(Routes.TRY) },
                        onOpenEditor = { id, from, slot -> open(Routes.themeEditor(id, from, slot)) },
                    )
                }
            }
            composable(
                route = Routes.THEME_EDITOR,
                arguments = listOf(
                    navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("from") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("slot") { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { entry ->
                loaded?.let { settings ->
                    val editId = entry.arguments?.getString("id")
                    val fromId = entry.arguments?.getString("from")
                    val slot = when (entry.arguments?.getString("slot")) {
                        "light" -> ThemeSlot.LIGHT
                        "dark" -> ThemeSlot.DARK
                        else -> null
                    }
                    ThemeEditorScreen(
                        editId = editId,
                        fromId = fromId,
                        slot = slot,
                        settings = settings,
                        themeRepo = userData.themes,
                        editor = editor,
                        onDone = back,
                    )
                }
            }
            composable(Routes.TRY) { TryScreen(back) }
            composable(Routes.PRIVACY) { PrivacyScreen(userData, back) }
            composable(Routes.ABOUT) { AboutScreen(back) }
            // Cài đặt chưa đọc xong thì màn hình con trống một khung hình, không vẽ theo giá trị mặc định.
            composable(Routes.LAYOUT) { loaded?.let { LayoutScreen(it, activeTheme, editor, back) } }
            composable(Routes.KEYS) { loaded?.let { KeysScreen(it, editor, back) } }
            composable(Routes.FEEDBACK) { loaded?.let { FeedbackScreen(it, editor, back) } }
            composable(Routes.INPUT_METHOD) { loaded?.let { InputMethodScreen(it, editor, back) } }
            composable(Routes.SUGGESTIONS) { loaded?.let { SuggestionsScreen(it, editor, back) } }
            composable(Routes.SHORTCUTS) { loaded?.let { ShortcutScreen(it, editor, userData.shortcuts, back) } }
            composable(Routes.CLIPBOARD) { loaded?.let { ClipboardScreen(it, editor, back) } }
            composable(Routes.STICKERS) {
                loaded?.let { settings ->
                    StickerScreen(
                        userData = userData,
                        importer = importer,
                        settings = settings,
                        previewCache = previewCache,
                        downloadScheduler = downloadScheduler,
                        onOpenStorage = { open(Routes.STORAGE) },
                        onBack = back,
                    )
                }
            }
            composable(Routes.STORAGE) {
                loaded?.let { settings ->
                    StorageScreen(
                        settings = settings,
                        editor = editor,
                        userData = userData,
                        onBack = back,
                    )
                }
            }
        }
        val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
        val showBottomTabs = SHOW_THEME_TAB &&
            (currentRoute == Routes.SETTINGS || currentRoute == Routes.THEMES || currentRoute == Routes.STORE)
        if (showBottomTabs) BottomTabs(navController)
    }

    // Bàn phím mở app kèm route (kho trống → "Mở app để nhập" hoặc nút Quản lý chủ đề): vào thẳng màn hình đó một lần cho mỗi lần nhận Intent; xoay màn hình sau khi quay lại không nhảy lại.
    var startRouteHandled by rememberSaveable(startRoute, routeRequestId) { mutableStateOf(false) }
    LaunchedEffect(startRoute, routeRequestId) {
        if (startRoute != null && !startRouteHandled) {
            startRouteHandled = true
            navController.navigate(startRoute) {
                popUpTo(Routes.SETTINGS)
                launchSingleTop = true
            }
        }
    }
}

@Composable
private fun BottomTabs(navController: NavHostController) {
    val route = navController.currentBackStackEntryAsState().value?.destination?.route
    NavigationBar {
        NavigationBarItem(
            selected = route == Routes.STORE,
            onClick = {
                navController.navigate(Routes.STORE) {
                    popUpTo(Routes.SETTINGS)
                    launchSingleTop = true
                }
            },
            icon = { Icon(AppIcons.store, contentDescription = null) },
            label = { Text("Cửa hàng") },
        )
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
            selected = route != Routes.THEMES && route != Routes.STORE,
            onClick = { navController.popBackStack(Routes.SETTINGS, inclusive = false) },
            icon = { Icon(AppIcons.settings, contentDescription = null) },
            label = { Text("Cài đặt") },
        )
    }
}
