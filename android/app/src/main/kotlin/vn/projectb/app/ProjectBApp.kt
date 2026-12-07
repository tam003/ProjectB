package vn.projectb.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        NavHost(
            navController = navController,
            startDestination = Routes.SETTINGS,
            modifier = Modifier.weight(1f),
            enterTransition = {
                val fromTab = bottomTabIndex(initialState.destination.route)
                val toTab = bottomTabIndex(targetState.destination.route)
                val forward = if (fromTab != null && toTab != null) toTab >= fromTab else true
                val spec = tween<androidx.compose.ui.unit.IntOffset>(NAV_SLIDE_MS, easing = FastOutSlowInEasing)
                slideInHorizontally(spec) { if (forward) it else -it } + fadeIn(tween(NAV_FADE_IN_MS))
            },
            exitTransition = {
                val fromTab = bottomTabIndex(initialState.destination.route)
                val toTab = bottomTabIndex(targetState.destination.route)
                val forward = if (fromTab != null && toTab != null) toTab >= fromTab else true
                val spec = tween<androidx.compose.ui.unit.IntOffset>(NAV_SLIDE_MS, easing = FastOutSlowInEasing)
                slideOutHorizontally(spec) { if (forward) -it / 3 else it / 3 } + fadeOut(tween(NAV_FADE_OUT_MS))
            },
            popEnterTransition = {
                val fromTab = bottomTabIndex(initialState.destination.route)
                val toTab = bottomTabIndex(targetState.destination.route)
                // Chuyển về tab Cài đặt dùng popBackStack nên vẫn xét thứ tự tab để trượt đúng chiều vật lý.
                val forward = if (fromTab != null && toTab != null) toTab >= fromTab else false
                val spec = tween<androidx.compose.ui.unit.IntOffset>(NAV_SLIDE_MS, easing = FastOutSlowInEasing)
                val offset: (Int) -> Int = if (fromTab != null && toTab != null) {
                    { if (forward) it else -it }
                } else {
                    { -it / 4 }
                }
                slideInHorizontally(spec, offset) + fadeIn(tween(NAV_FADE_IN_MS))
            },
            popExitTransition = {
                val fromTab = bottomTabIndex(initialState.destination.route)
                val toTab = bottomTabIndex(targetState.destination.route)
                val forward = if (fromTab != null && toTab != null) toTab >= fromTab else false
                val spec = tween<androidx.compose.ui.unit.IntOffset>(NAV_SLIDE_MS, easing = FastOutSlowInEasing)
                val offset: (Int) -> Int = if (fromTab != null && toTab != null) {
                    { if (forward) -it / 3 else it / 3 }
                } else {
                    { it }
                }
                slideOutHorizontally(spec, offset) + fadeOut(tween(NAV_FADE_OUT_MS))
            },
        ) {
            composable(Routes.SETTINGS) {
                HomeScreen(
                    setupStep = setupStep,
                    settings = loaded,
                    shortcutCount = shortcuts.size,
                    mediaCount = mediaCount,
                    actions = actions,
                    navigate = open,
                    onSelectAppThemeMode = { mode -> editor.update { it.copy(appThemeMode = mode) } },
                )
            }
            composable(Routes.STORE) {
                loaded?.let { settings ->
                    StoreScreen(
                        settings = settings,
                        editor = editor,
                        userData = userData,
                        apiClient = client,
                        previewCache = previewCache,
                        downloadScheduler = downloadScheduler,
                        onCreateTheme = { open(Routes.themeEditor(null, null, null)) },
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
                        apiClient = client,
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

private const val NAV_SLIDE_MS = 220
private const val NAV_FADE_IN_MS = 160
private const val NAV_FADE_OUT_MS = 120

private fun bottomTabIndex(route: String?): Int? = when (route) {
    Routes.STORE -> 0
    Routes.THEMES -> 1
    Routes.SETTINGS -> 2
    else -> null
}

/** Thanh điều hướng đáy tối giản: không đường kẻ, không hộp pill — tab đang chọn chỉ đổi sang màu `primary`. */
@Composable
private fun BottomTabs(navController: NavHostController) {
    val route = navController.currentBackStackEntryAsState().value?.destination?.route
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(60.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BottomTabItem(
                label = "Cửa hàng",
                icon = AppIcons.store,
                selected = route == Routes.STORE,
                modifier = Modifier.weight(1f),
                onClick = {
                    navController.navigate(Routes.STORE) {
                        popUpTo(Routes.SETTINGS)
                        launchSingleTop = true
                    }
                },
            )
            BottomTabItem(
                label = "Chủ đề",
                icon = AppIcons.themes,
                selected = route == Routes.THEMES,
                modifier = Modifier.weight(1f),
                onClick = {
                    navController.navigate(Routes.THEMES) {
                        popUpTo(Routes.SETTINGS)
                        launchSingleTop = true
                    }
                },
            )
            BottomTabItem(
                label = "Cài đặt",
                icon = AppIcons.settings,
                selected = route != Routes.THEMES && route != Routes.STORE,
                modifier = Modifier.weight(1f),
                onClick = { navController.popBackStack(Routes.SETTINGS, inclusive = false) },
            )
        }
    }
}

@Composable
private fun BottomTabItem(
    label: String,
    icon: Painter,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val color by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 120),
        label = "bottomTabColor",
    )
    Column(
        modifier = modifier
            .height(56.dp)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Icon(painter = icon, contentDescription = null, tint = color, modifier = Modifier.size(21.dp))
        Text(
            text = label,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}
