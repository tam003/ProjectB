package vn.projectb.app

import android.util.Log
import android.widget.ImageView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import vn.projectb.data.CustomThemeEntity
import vn.projectb.data.DownloadScheduler
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaSource
import vn.projectb.data.ThemeRepository
import vn.projectb.data.ThemeSlot
import vn.projectb.data.ThemeSource
import vn.projectb.data.UserData
import vn.projectb.keyboard.media.OnlinePreviewCache
import vn.projectb.network.CatalogResult
import vn.projectb.network.KeyboardApiClient
import vn.projectb.network.RemoteGifItem
import vn.projectb.network.RemoteGifResponse
import vn.projectb.network.RemotePackDetail
import vn.projectb.network.RemotePackSummary
import vn.projectb.network.RemoteTheme

private const val TAG = "StoreScreen"
private const val PROMO_AUTO_SLIDE_MS = 4_500L
private const val PROMO_MAX_SLIDES = 8
private const val PROMO_FALLBACK_SLIDES = 4
private const val CATEGORY_PREVIEW_LIMIT = 4
private const val CARD_TAG_LIMIT = 2

private val BannerShape = RoundedCornerShape(10.dp)
private val ThemeCardImageShape = RoundedCornerShape(8.dp)
private val ShortcutTileShape = RoundedCornerShape(14.dp)
private val PillShape = RoundedCornerShape(999.dp)

private val ColorInstalled = Color(0xFF059669)
private val ColorCommunityStart = Color(0xFFF43F5E)
private val ColorCommunityEnd = Color(0xFFE11D48)
private val ColorSystemStart = Color(0xFF3B82F6)
private val ColorSystemEnd = Color(0xFF0F62FE)
private val ColorFeaturedStart = Color(0xFFA855F7)
private val ColorFeaturedEnd = Color(0xFF7C3AED)
private val ColorRankingStart = Color(0xFFFBBF24)
private val ColorRankingEnd = Color(0xFFD97706)

private enum class StoreTab(val label: String) {
    THEMES("Chủ đề"),
    PACKS("Bộ sticker & GIF"),
    GIFS("Tìm GIF"),
}

private enum class ThemeQuickFilter(val label: String) {
    ALL("Khám phá"),
    COMMUNITY("Cộng đồng"),
    SYSTEM("Hệ thống"),
    FEATURED("Nổi bật"),
    RANKING("Xếp hạng"),
}

private enum class PackKindFilter(val label: String, val apiValue: String?) {
    ALL("Tất cả", null),
    STICKER("Sticker", "sticker"),
    GIF("GIF", "gif"),
}

private sealed interface StoreLoadState<out T> {
    data object Loading : StoreLoadState<Nothing>
    data class Ready<T>(val data: T, val offlineReason: String? = null) : StoreLoadState<T>
    data class Error(val message: String) : StoreLoadState<Nothing>
}

private data class ThemeCategorySection(
    val code: String,
    val label: String,
    val items: List<RemoteTheme>,
)

private val CATEGORY_ORDER = listOf(
    "space",
    "classic",
    "nature",
    "four-seasons",
    "pastel",
    "minimal",
    "neon",
    "general",
)

private val CATEGORY_LABELS = mapOf(
    "space" to "Không gian",
    "classic" to "Cổ điển",
    "nature" to "Thiên nhiên",
    "four-seasons" to "4 mùa",
    "pastel" to "Pastel",
    "minimal" to "Tối giản",
    "neon" to "Neon / Cyber",
    "general" to "Khác",
)

private val EFFECT_LABELS = mapOf(
    "NONE" to "Không",
    "RIPPLE" to "Gợn sóng",
    "STAR" to "Sao bay",
    "HEART" to "Tim bay",
    "SNOW" to "Tuyết rơi",
    "SAKURA" to "Hoa đào bay",
    "MAPLE_LEAF" to "Lá phong rơi",
    "FIREFLY" to "Đom đóm",
    "SPARKLE" to "Lấp lánh",
    "BUBBLE" to "Bong bóng",
    "RAIN" to "Mưa rơi",
    "KEY_GLOW" to "Phím sáng",
    "RGB_BORDER" to "Viền RGB",
    "GOLD_DUST" to "Bụi vàng",
    "INK_BLOOM" to "Loang mực",
    "AURORA_SILK" to "Dải cực quang",
    "METEOR" to "Sao băng",
)

private val KEY_SHAPE_LABELS = mapOf(
    "ROUNDED" to "Bo góc",
    "KEYCAP_3D" to "Phím cơ 3D",
    "PILL" to "Viên thuốc",
    "CIRCLE" to "Tròn mềm",
    "CHAMFER" to "Vát góc",
    "LEAF" to "Chiếc lá",
    "GLASS" to "Sương mờ",
    "GRADIENT_DEPTH" to "Chuyển sắc",
    "SMOKE" to "Khói mờ",
    "GLOSSY_GLASS" to "Kính chéo",
    "BEVEL_RIM" to "Viền nổi 3D",
    "OUTLINE" to "Viền rỗng",
    "UNDERLINE" to "Gạch chân",
    "GHOST" to "Không khung",
    "SQUIRCLE" to "Siêu bo",
    "CORNER_BRACKET" to "Khung góc",
    "DOUBLE_BORDER" to "Viền đôi",
    "NEON" to "Viền Neon",
    "TYPEWRITER" to "Đánh chữ",
    "ARCH" to "Vòm cửa",
    "CLOUD" to "Đám mây",
    "CAT_EAR" to "Tai mèo",
    "HEART" to "Trái tim",
)

private val FONT_LABELS = mapOf(
    "be_vietnam" to "Be Vietnam",
    "nunito" to "Nunito",
    "quicksand" to "Quicksand",
    "space_grotesk" to "Space Grotesk",
    "lora" to "Lora",
    "playfair" to "Playfair",
    "jetbrains_mono" to "Mono",
    "mali" to "Mali",
)

private val SOUND_LABELS = mapOf(
    "mechanical" to "Phím cơ",
    "typewriter" to "Đánh chữ",
    "soft_pop" to "Êm dịu",
    "water_drop" to "Giọt nước",
)

private fun categoryLabel(code: String): String {
    val clean = code.trim().lowercase(Locale.ROOT)
    return CATEGORY_LABELS[clean] ?: clean.replace('-', ' ').replaceFirstChar { ch ->
        if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
    }.ifEmpty { "Khác" }
}

private fun selectPromoThemes(themes: List<RemoteTheme>): List<RemoteTheme> {
    if (themes.isEmpty()) return emptyList()
    val featured = themes.filter { it.isFeatured }
    if (featured.isNotEmpty()) return featured.take(PROMO_MAX_SLIDES)
    if (themes.size <= 1) return emptyList()
    return themes.sortedByDescending { it.downloadCount }.take(PROMO_FALLBACK_SLIDES)
}

private fun groupThemesByCategory(themes: List<RemoteTheme>): List<ThemeCategorySection> {
    val grouped = themes.groupBy { it.normalizedCategory }
    val orderedCodes = buildList {
        CATEGORY_ORDER.forEach { code -> if (grouped.containsKey(code)) add(code) }
        grouped.keys.filterNot { it in CATEGORY_ORDER }.sorted().forEach { add(it) }
    }
    return orderedCodes.mapNotNull { code ->
        val items = grouped[code].orEmpty()
        if (items.isEmpty()) null else ThemeCategorySection(code, categoryLabel(code), items)
    }
}

private fun matchesThemeQuery(theme: RemoteTheme, rawQuery: String): Boolean {
    val q = rawQuery.trim().lowercase(Locale.ROOT)
    if (q.isEmpty()) return true
    if (theme.name.lowercase(Locale.ROOT).contains(q)) return true
    if (theme.slug.lowercase(Locale.ROOT).contains(q)) return true
    if (categoryLabel(theme.normalizedCategory).lowercase(Locale.ROOT).contains(q)) return true
    if (theme.authorName?.lowercase(Locale.ROOT)?.contains(q) == true) return true
    if (theme.tags.any { it.lowercase(Locale.ROOT).contains(q) }) return true
    val sourceLabel = if (theme.isCommunity) "cộng đồng" else "hệ thống"
    return sourceLabel.contains(q)
}

private fun findInstalledTheme(
    theme: RemoteTheme,
    installedThemes: List<CustomThemeEntity>,
): CustomThemeEntity? {
    val deterministicId = ThemeRepository.serverThemeId(theme.slug)
    if (deterministicId != null) {
        installedThemes.firstOrNull { it.id == deterministicId }?.let { return it }
    }
    val targetName = theme.name.trim()
    if (targetName.isEmpty()) return null
    // Dự phòng cho các chủ đề đã tải từ cửa hàng hoặc nhập file .kbtheme trước khi gắn ID theo slug.
    return installedThemes.firstOrNull { entity ->
        (entity.source == ThemeSource.SERVER || entity.source == ThemeSource.IMPORTED) &&
            entity.name.trim().equals(targetName, ignoreCase = true)
    }
}

private fun isInstalledThemeActive(settings: KeyboardSettings, entity: CustomThemeEntity): Boolean =
    if (!settings.themePairEnabled) {
        settings.themeId == entity.id
    } else {
        settings.lightThemeId == entity.id || settings.darkThemeId == entity.id
    }

/** Màn hình Cửa hàng: duyệt chủ đề kiểu danh mục trực quan, bộ sticker/GIF từ máy chủ và tìm GIF trực tuyến. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreScreen(
    settings: KeyboardSettings,
    editor: SettingsEditor,
    userData: UserData,
    apiClient: KeyboardApiClient,
    previewCache: OnlinePreviewCache,
    downloadScheduler: DownloadScheduler,
    onCreateTheme: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var selectedTab by rememberSaveable { mutableStateOf(StoreTab.THEMES) }
    var serverDialogOpen by rememberSaveable { mutableStateOf(false) }

    var themeSearchOpen by rememberSaveable { mutableStateOf(false) }
    var themeSearchQuery by rememberSaveable { mutableStateOf("") }
    var quickFilter by rememberSaveable { mutableStateOf(ThemeQuickFilter.ALL) }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var activeThemeDetail by remember { mutableStateOf<RemoteTheme?>(null) }

    var themeReloadTick by remember { mutableIntStateOf(0) }
    var themesState by remember { mutableStateOf<StoreLoadState<List<RemoteTheme>>>(StoreLoadState.Loading) }
    val installedThemes by userData.themes.themes.collectAsState(initial = emptyList())

    var packKind by rememberSaveable { mutableStateOf(PackKindFilter.ALL) }
    var packReloadTick by remember { mutableIntStateOf(0) }
    var packsState by remember { mutableStateOf<StoreLoadState<List<RemotePackSummary>>>(StoreLoadState.Loading) }
    var activePackSummary by remember { mutableStateOf<RemotePackSummary?>(null) }

    var gifQueryInput by rememberSaveable { mutableStateOf("") }
    var submittedGifQuery by rememberSaveable { mutableStateOf("") }
    var gifReloadTick by remember { mutableIntStateOf(0) }
    var gifsState by remember { mutableStateOf<StoreLoadState<RemoteGifResponse>>(StoreLoadState.Loading) }

    fun showStatus(message: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }

    LaunchedEffect(selectedTab, settings.serverBaseUrl, themeReloadTick) {
        if (selectedTab != StoreTab.THEMES) return@LaunchedEffect
        themesState = StoreLoadState.Loading
        themesState = try {
            when (val res = apiClient.fetchThemes(settings.serverBaseUrl)) {
                is CatalogResult.Fresh -> StoreLoadState.Ready(res.data.items)
                is CatalogResult.CachedOffline -> StoreLoadState.Ready(res.data.items, offlineReason = res.reason)
                is CatalogResult.Error -> StoreLoadState.Error(res.message)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Không tải được danh sách chủ đề", e)
            StoreLoadState.Error("Không thể tải danh sách chủ đề")
        }
    }

    LaunchedEffect(selectedTab, settings.serverBaseUrl, packKind, packReloadTick) {
        if (selectedTab != StoreTab.PACKS) return@LaunchedEffect
        packsState = StoreLoadState.Loading
        packsState = try {
            when (val res = apiClient.fetchPacks(settings.serverBaseUrl, kind = packKind.apiValue)) {
                is CatalogResult.Fresh -> StoreLoadState.Ready(res.data.items)
                is CatalogResult.CachedOffline -> StoreLoadState.Ready(res.data.items, offlineReason = res.reason)
                is CatalogResult.Error -> StoreLoadState.Error(res.message)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Không tải được danh sách bộ sticker & GIF", e)
            StoreLoadState.Error("Không thể tải danh sách bộ sticker và GIF")
        }
    }

    LaunchedEffect(selectedTab, settings.serverBaseUrl, submittedGifQuery, gifReloadTick) {
        if (selectedTab != StoreTab.GIFS) return@LaunchedEffect
        gifsState = StoreLoadState.Loading
        val query = submittedGifQuery.trim()
        gifsState = try {
            val res = if (query.isEmpty()) {
                apiClient.trendingGifs(settings.serverBaseUrl)
            } else {
                apiClient.searchGifs(settings.serverBaseUrl, query)
            }
            when (res) {
                is CatalogResult.Fresh -> StoreLoadState.Ready(res.data)
                is CatalogResult.CachedOffline -> StoreLoadState.Ready(res.data, offlineReason = res.reason)
                is CatalogResult.Error -> StoreLoadState.Error(res.message)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Không tải được danh sách GIF", e)
            StoreLoadState.Error("Không thể tải danh sách GIF")
        }
    }

    // Đọc các trạng thái tải ngoài lambda Scaffold để tránh lệ thuộc vào SubcomposeLayout khi IO hoàn tất.
    val currentThemesState = themesState
    val currentPacksState = packsState
    val currentGifsState = gifsState
    val currentInstalledThemes = installedThemes

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Cửa hàng", style = MaterialTheme.typography.headlineMedium) },
                actions = {
                    if (selectedTab == StoreTab.THEMES) {
                        IconButton(
                            onClick = {
                                if (themeSearchOpen) {
                                    themeSearchOpen = false
                                    themeSearchQuery = ""
                                } else {
                                    themeSearchOpen = true
                                }
                            },
                        ) {
                            Icon(
                                painter = if (themeSearchOpen) AppIcons.close else AppIcons.search,
                                contentDescription = if (themeSearchOpen) "Đóng tìm kiếm" else "Tìm kiếm chủ đề",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    IconButton(onClick = { serverDialogOpen = true }) {
                        Icon(AppIcons.settings, contentDescription = "Cài đặt máy chủ", modifier = Modifier.size(20.dp))
                    }
                },
                colors = cleanTopBarColors(),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButtonPosition = FabPosition.Center,
        floatingActionButton = {
            if (selectedTab == StoreTab.THEMES && onCreateTheme != null && currentThemesState is StoreLoadState.Ready) {
                Button(
                    onClick = onCreateTheme,
                    shape = PillShape,
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp, pressedElevation = 6.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                    modifier = Modifier.testTag("store_create_theme_cta"),
                ) {
                    Icon(AppIcons.add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "TỰ TẠO BÀN PHÍM",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            CleanTabBar(
                tabs = StoreTab.entries.map { it.label },
                selectedIndex = selectedTab.ordinal,
                onSelect = { idx ->
                    val nextTab = StoreTab.entries[idx]
                    selectedTab = nextTab
                    if (nextTab != StoreTab.THEMES && themeSearchOpen) {
                        themeSearchOpen = false
                        themeSearchQuery = ""
                    }
                },
            )

            AnimatedContent(
                targetState = selectedTab,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val slideSpec = tween<androidx.compose.ui.unit.IntOffset>(220, easing = FastOutSlowInEasing)
                    (slideInHorizontally(slideSpec) { if (forward) it else -it } + fadeIn(tween(160)))
                        .togetherWith(slideOutHorizontally(slideSpec) { if (forward) -it / 3 else it / 3 } + fadeOut(tween(120)))
                        .using(SizeTransform(clip = true))
                },
                label = "storeTabSlide",
            ) { tab ->
                when (tab) {
                    StoreTab.THEMES -> StoreThemesTab(
                        state = currentThemesState,
                        installedThemes = currentInstalledThemes,
                        searchOpen = themeSearchOpen,
                        searchQuery = themeSearchQuery,
                        onSearchQueryChange = { themeSearchQuery = it },
                        onCloseSearch = {
                            themeSearchOpen = false
                            themeSearchQuery = ""
                        },
                        quickFilter = quickFilter,
                        onSelectQuickFilter = { tapped ->
                            selectedCategory = null
                            quickFilter = if (quickFilter == tapped) ThemeQuickFilter.ALL else tapped
                        },
                        selectedCategory = selectedCategory,
                        onSelectCategory = { code ->
                            quickFilter = ThemeQuickFilter.ALL
                            selectedCategory = code
                        },
                        onClearFilters = {
                            quickFilter = ThemeQuickFilter.ALL
                            selectedCategory = null
                            themeSearchQuery = ""
                        },
                        baseUrl = settings.serverBaseUrl,
                        previewCache = previewCache,
                        onRetry = { themeReloadTick++ },
                        onOpenTheme = { activeThemeDetail = it },
                        hasCreateCta = onCreateTheme != null,
                    )

                    StoreTab.PACKS -> StorePacksTab(
                        selectedKind = packKind,
                        onSelectKind = { packKind = it },
                        state = currentPacksState,
                        baseUrl = settings.serverBaseUrl,
                        previewCache = previewCache,
                        onRetry = { packReloadTick++ },
                        onOpenPack = { activePackSummary = it },
                    )

                    StoreTab.GIFS -> StoreGifsTab(
                        queryInput = gifQueryInput,
                        onQueryChange = { gifQueryInput = it },
                        onSearch = {
                            submittedGifQuery = gifQueryInput.trim()
                            gifReloadTick++
                        },
                        state = currentGifsState,
                        baseUrl = settings.serverBaseUrl,
                        previewCache = previewCache,
                        onRetry = { gifReloadTick++ },
                        onBookmarkGif = { gif, provider ->
                            scope.launch {
                                try {
                                    val source = if (provider.equals("klipy", ignoreCase = true)) {
                                        MediaSource.KLIPY
                                    } else {
                                        MediaSource.GIPHY
                                    }
                                    val id = userData.media.upsertOnlineBookmark(
                                        MediaItem(
                                            kind = MediaKind.GIF,
                                            source = source,
                                            localPath = null,
                                            mime = gif.mime.ifBlank { "image/gif" },
                                            width = gif.width,
                                            height = gif.height,
                                            sizeBytes = gif.sizeBytes,
                                            sha256 = null,
                                            addedAt = System.currentTimeMillis(),
                                            name = gif.title,
                                            remoteId = gif.remoteId,
                                            previewUrl = gif.previewUrl,
                                            fullUrl = gif.fullUrl,
                                        ),
                                    )
                                    if (id > 0L) {
                                        showStatus("Đã đánh dấu GIF vào kho")
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Log.w(TAG, "Không đánh dấu được GIF vào kho", e)
                                    showStatus("Không đánh dấu được GIF vào kho")
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    activeThemeDetail?.let { theme ->
        val installedEntity = remember(theme, currentInstalledThemes) {
            findInstalledTheme(theme, currentInstalledThemes)
        }
        val isActive = installedEntity != null && isInstalledThemeActive(settings, installedEntity)
        ThemeDetailDialog(
            theme = theme,
            installedEntity = installedEntity,
            isActive = isActive,
            baseUrl = settings.serverBaseUrl,
            previewCache = previewCache,
            onDismiss = { activeThemeDetail = null },
            onDownload = {
                activeThemeDetail = null
                try {
                    downloadScheduler.enqueueTheme(
                        slug = theme.slug,
                        packageUrl = theme.packageUrl,
                        sha256 = theme.packageSha256,
                        baseUrl = settings.serverBaseUrl,
                        wifiOnly = settings.wifiOnlyDownload,
                    )
                    showStatus("Đã xếp hàng tải chủ đề «${theme.name}»")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Không xếp hàng tải được chủ đề ${theme.slug}", e)
                    showStatus("Không xếp hàng tải được chủ đề")
                }
            },
            onApplyInstalled = { entity ->
                activeThemeDetail = null
                val slot = if (entity.isDark) ThemeSlot.DARK else ThemeSlot.LIGHT
                editor.update { it.withThemeSelection(entity.id, slot) }
                showStatus("Đã áp dụng chủ đề «${theme.name}»")
            },
        )
    }

    activePackSummary?.let { packSummary ->
        PackDetailDialog(
            summary = packSummary,
            baseUrl = settings.serverBaseUrl,
            wifiOnly = settings.wifiOnlyDownload,
            apiClient = apiClient,
            previewCache = previewCache,
            userData = userData,
            downloadScheduler = downloadScheduler,
            onRecordPackDownload = { slug ->
                // Chạy trên scope của StoreScreen để việc đóng hộp thoại ngay sau đó không huỷ yêu cầu ghi nhận lượt tải.
                scope.launch {
                    try {
                        apiClient.recordPackDownload(settings.serverBaseUrl, slug)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Không ghi nhận được lượt tải bộ $slug", e)
                    }
                }
            },
            onDismiss = { activePackSummary = null },
            onMessage = ::showStatus,
        )
    }

    if (serverDialogOpen) {
        ServerSettingsDialog(
            initialBaseUrl = settings.serverBaseUrl,
            initialWifiOnly = settings.wifiOnlyDownload,
            onDismiss = { serverDialogOpen = false },
            onSave = { normalizedUrl, wifiOnly ->
                serverDialogOpen = false
                editor.update { it.copy(serverBaseUrl = normalizedUrl, wifiOnlyDownload = wifiOnly) }
                showStatus("Đã lưu cài đặt máy chủ")
            },
        )
    }
}

@Composable
private fun StoreThemesTab(
    state: StoreLoadState<List<RemoteTheme>>,
    installedThemes: List<CustomThemeEntity>,
    searchOpen: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    quickFilter: ThemeQuickFilter,
    onSelectQuickFilter: (ThemeQuickFilter) -> Unit,
    selectedCategory: String?,
    onSelectCategory: (String) -> Unit,
    onClearFilters: () -> Unit,
    baseUrl: String,
    previewCache: OnlinePreviewCache,
    onRetry: () -> Unit,
    onOpenTheme: (RemoteTheme) -> Unit,
    hasCreateCta: Boolean,
) {
    Column(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = searchOpen,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Tìm tên chủ đề, tag, tác giả…") },
                    leadingIcon = {
                        Icon(AppIcons.search, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(AppIcons.close, contentDescription = "Xoá từ khoá", modifier = Modifier.size(16.dp))
                            }
                        } else {
                            IconButton(onClick = onCloseSearch) {
                                Icon(AppIcons.close, contentDescription = "Đóng ô tìm kiếm", modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = ProjectBCornerShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("theme_search_field"),
                )
            }

            when (state) {
                StoreLoadState.Loading -> StoreLoadingBox()
                is StoreLoadState.Error -> StoreErrorBox(state.message, onRetry)
                is StoreLoadState.Ready -> {
                    val allThemes = state.data
                    val trimmedQuery = searchQuery.trim()
                    val isOverview = trimmedQuery.isEmpty() && quickFilter == ThemeQuickFilter.ALL && selectedCategory == null
                    val promoThemes = remember(allThemes) { selectPromoThemes(allThemes) }
                    val installedMap = remember(allThemes, installedThemes) {
                        allThemes.associate { theme -> theme.id to (findInstalledTheme(theme, installedThemes) != null) }
                    }
                    val filteredThemes = remember(allThemes, trimmedQuery, quickFilter, selectedCategory) {
                        val base = allThemes.filter { matchesThemeQuery(it, trimmedQuery) }
                        val byCategory = if (selectedCategory != null) {
                            base.filter { it.normalizedCategory == selectedCategory }
                        } else {
                            base
                        }
                        when (quickFilter) {
                            ThemeQuickFilter.ALL -> byCategory
                            ThemeQuickFilter.COMMUNITY -> byCategory.filter { it.isCommunity }
                            ThemeQuickFilter.SYSTEM -> byCategory.filter { it.isSystem }
                            ThemeQuickFilter.FEATURED -> byCategory.filter { it.isFeatured || it.isAnimated }
                            ThemeQuickFilter.RANKING -> byCategory.sortedByDescending { it.downloadCount }
                        }
                    }
                    val categorySections = remember(allThemes) { groupThemesByCategory(allThemes) }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 10.dp,
                            bottom = if (hasCreateCta) 84.dp else 20.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        state.offlineReason?.let { reason ->
                            item(key = "offline-banner") { OfflineBanner(reason, onRetry) }
                        }

                        if (allThemes.isEmpty()) {
                            item(key = "empty-server") {
                                Box(
                                    Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "Chưa có chủ đề nào trên máy chủ.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else {
                            if (isOverview && promoThemes.isNotEmpty()) {
                                item(key = "promo-slider") {
                                    PromoThemeSlider(
                                        themes = promoThemes,
                                        installedMap = installedMap,
                                        baseUrl = baseUrl,
                                        previewCache = previewCache,
                                        onOpenTheme = onOpenTheme,
                                    )
                                }
                            }

                            if (trimmedQuery.isEmpty() && selectedCategory == null) {
                                item(key = "shortcut-row") {
                                    ThemeShortcutRow(
                                        activeFilter = quickFilter,
                                        onSelect = onSelectQuickFilter,
                                    )
                                }
                            }

                            if (isOverview) {
                                categorySections.forEach { section ->
                                    item(key = "cat-header-${section.code}") {
                                        CategorySectionHeader(
                                            title = section.label,
                                            totalCount = section.items.size,
                                            showSeeAll = section.items.size > CATEGORY_PREVIEW_LIMIT,
                                            onClick = { onSelectCategory(section.code) },
                                        )
                                    }
                                    val previewRows = section.items.take(CATEGORY_PREVIEW_LIMIT).chunked(2)
                                    items(
                                        items = previewRows,
                                        key = { row -> "cat-${section.code}-${row.first().id}" },
                                    ) { rowThemes ->
                                        ThemeGridRow(
                                            rowThemes = rowThemes,
                                            installedMap = installedMap,
                                            baseUrl = baseUrl,
                                            previewCache = previewCache,
                                            rankStartIndex = null,
                                            onOpenTheme = onOpenTheme,
                                        )
                                    }
                                }
                            } else {
                                item(key = "active-filter-bar") {
                                    val barTitle = when {
                                        trimmedQuery.isNotEmpty() -> "Tìm kiếm «$trimmedQuery»"
                                        selectedCategory != null -> categoryLabel(selectedCategory)
                                        else -> quickFilter.label
                                    }
                                    ActiveFilterBar(
                                        title = barTitle,
                                        count = filteredThemes.size,
                                        onClear = onClearFilters,
                                    )
                                }

                                if (filteredThemes.isEmpty()) {
                                    item(key = "empty-filtered") {
                                        val emptyText = when {
                                            trimmedQuery.isNotEmpty() -> "Không tìm thấy chủ đề khớp «$trimmedQuery»."
                                            quickFilter == ThemeQuickFilter.COMMUNITY -> "Chưa có chủ đề cộng đồng chia sẻ nào."
                                            quickFilter == ThemeQuickFilter.SYSTEM -> "Chưa có chủ đề hệ thống nào."
                                            quickFilter == ThemeQuickFilter.FEATURED -> "Chưa có chủ đề nổi bật nào."
                                            else -> "Chưa có chủ đề trong danh mục này."
                                        }
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Text(
                                                emptyText,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center,
                                            )
                                            OutlinedButton(onClick = onClearFilters, shape = ProjectBCornerShape) {
                                                Text("Xem tất cả")
                                            }
                                        }
                                    }
                                } else {
                                    val isRanking = quickFilter == ThemeQuickFilter.RANKING
                                    val rows = filteredThemes.chunked(2)
                                    items(
                                        items = rows.withIndex().toList(),
                                        key = { (_, row) -> "filtered-${row.first().id}" },
                                    ) { (rowIndex, rowThemes) ->
                                        ThemeGridRow(
                                            rowThemes = rowThemes,
                                            installedMap = installedMap,
                                            baseUrl = baseUrl,
                                            previewCache = previewCache,
                                            rankStartIndex = if (isRanking) rowIndex * 2 + 1 else null,
                                            onOpenTheme = onOpenTheme,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
}

@Composable
private fun PromoThemeSlider(
    themes: List<RemoteTheme>,
    installedMap: Map<String, Boolean>,
    baseUrl: String,
    previewCache: OnlinePreviewCache,
    onOpenTheme: (RemoteTheme) -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { themes.size })
    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()

    LaunchedEffect(pagerState, themes.size, isDragged) {
        if (themes.size <= 1 || isDragged) return@LaunchedEffect
        while (true) {
            delay(PROMO_AUTO_SLIDE_MS)
            val next = (pagerState.currentPage + 1) % themes.size
            pagerState.animateScrollToPage(next)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HorizontalPager(
            state = pagerState,
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("promo_banner_pager"),
        ) { page ->
            val theme = themes[page]
            val installed = installedMap[theme.id] == true
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(164.dp)
                    .clip(BannerShape)
                    .background(LocalProjectBColors.current.groupSurface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), BannerShape)
                    .clickable(role = Role.Button) { onOpenTheme(theme) }
                    .testTag("promo_banner_card_${theme.slug}")
                    .semantics { contentDescription = "Quảng bá: ${theme.name}" },
            ) {
                RemotePreviewImage(
                    baseUrl = baseUrl,
                    rawUrl = theme.previewUrl,
                    previewCache = previewCache,
                    sizeDp = 360.dp,
                    scaleType = ImageView.ScaleType.CENTER_CROP,
                    modifier = Modifier.fillMaxSize(),
                )
                // Lớp phủ tối dịu ở đáy để tiêu đề và nhãn luôn rõ trên cả nền sáng lẫn nền tối.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color(0x33000000),
                                    0.42f to Color.Transparent,
                                    1.0f to Color(0xD90B0C0E),
                                ),
                            ),
                        ),
                )

                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OverlayPill(
                        text = if (theme.isFeatured) "NỔI BẬT" else "ĐỀ XUẤT",
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                        contentColor = Color.White,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (theme.isAnimated) {
                            OverlayPill(
                                text = "Nền động",
                                containerColor = Color(0xB30B0C0E),
                                contentColor = Color.White,
                            )
                        }
                        if (installed) {
                            InstalledOverlayPill()
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = theme.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OverlayPill(
                                text = if (theme.isCommunity) "Cộng đồng" else "Hệ thống",
                                containerColor = if (theme.isCommunity) {
                                    ColorCommunityEnd.copy(alpha = 0.88f)
                                } else {
                                    Color(0x99FFFFFF)
                                },
                                contentColor = if (theme.isCommunity) Color.White else Color(0xFF0B0C0E),
                            )
                            theme.tags.take(2).forEach { tag ->
                                Text(
                                    text = "#$tag",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.86f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        painter = AppIcons.chevronRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (themes.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(themes.size) { idx ->
                    val active = pagerState.currentPage == idx
                    val dotWidth by animateDpAsState(
                        targetValue = if (active) 18.dp else 6.dp,
                        animationSpec = tween(180),
                        label = "bannerDotWidth",
                    )
                    Box(
                        modifier = Modifier
                            .height(5.dp)
                            .width(dotWidth)
                            .clip(PillShape)
                            .background(
                                if (active) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeShortcutRow(
    activeFilter: ThemeQuickFilter,
    onSelect: (ThemeQuickFilter) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ThemeShortcutTile(
            label = ThemeQuickFilter.COMMUNITY.label,
            icon = AppIcons.users,
            gradientColors = listOf(ColorCommunityStart, ColorCommunityEnd),
            accentColor = ColorCommunityEnd,
            selected = activeFilter == ThemeQuickFilter.COMMUNITY,
            onClick = { onSelect(ThemeQuickFilter.COMMUNITY) },
            modifier = Modifier.weight(1f).testTag("shortcut_community"),
        )
        ThemeShortcutTile(
            label = ThemeQuickFilter.SYSTEM.label,
            icon = AppIcons.verified,
            gradientColors = listOf(ColorSystemStart, ColorSystemEnd),
            accentColor = ColorSystemEnd,
            selected = activeFilter == ThemeQuickFilter.SYSTEM,
            onClick = { onSelect(ThemeQuickFilter.SYSTEM) },
            modifier = Modifier.weight(1f).testTag("shortcut_system"),
        )
        ThemeShortcutTile(
            label = ThemeQuickFilter.FEATURED.label,
            icon = AppIcons.suggestions,
            gradientColors = listOf(ColorFeaturedStart, ColorFeaturedEnd),
            accentColor = ColorFeaturedEnd,
            selected = activeFilter == ThemeQuickFilter.FEATURED,
            onClick = { onSelect(ThemeQuickFilter.FEATURED) },
            modifier = Modifier.weight(1f).testTag("shortcut_featured"),
        )
        ThemeShortcutTile(
            label = ThemeQuickFilter.RANKING.label,
            icon = AppIcons.ranking,
            gradientColors = listOf(ColorRankingStart, ColorRankingEnd),
            accentColor = ColorRankingEnd,
            selected = activeFilter == ThemeQuickFilter.RANKING,
            onClick = { onSelect(ThemeQuickFilter.RANKING) },
            modifier = Modifier.weight(1f).testTag("shortcut_ranking"),
        )
    }
}

@Composable
private fun ThemeShortcutTile(
    label: String,
    icon: Painter,
    gradientColors: List<Color>,
    accentColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(ProjectBCornerShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .then(
                    if (selected) {
                        Modifier.border(2.dp, accentColor, RoundedCornerShape(16.dp)).padding(3.dp)
                    } else {
                        Modifier
                    },
                )
                .clip(ShortcutTileShape)
                .background(Brush.linearGradient(gradientColors)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(23.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CategorySectionHeader(
    title: String,
    totalCount: Int,
    showSeeAll: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .clip(ProjectBCornerShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
            )
            Icon(
                painter = AppIcons.chevronRight,
                contentDescription = "Xem danh mục $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        if (showSeeAll) {
            Text(
                text = "Xem tất cả ($totalCount)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun ActiveFilterBar(
    title: String,
    count: Int,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.weight(1f),
        ) {
            IconButton(
                onClick = onClear,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    painter = AppIcons.arrowBack,
                    contentDescription = "Quay lại tất cả chủ đề",
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = "$title ($count)",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(onClick = onClear, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
            Text("Tất cả")
        }
    }
}

@Composable
private fun ThemeGridRow(
    rowThemes: List<RemoteTheme>,
    installedMap: Map<String, Boolean>,
    baseUrl: String,
    previewCache: OnlinePreviewCache,
    rankStartIndex: Int?,
    onOpenTheme: (RemoteTheme) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        rowThemes.forEachIndexed { idx, theme ->
            ThemeGridCard(
                theme = theme,
                installed = installedMap[theme.id] == true,
                rank = rankStartIndex?.plus(idx),
                baseUrl = baseUrl,
                previewCache = previewCache,
                onClick = { onOpenTheme(theme) },
                modifier = Modifier.weight(1f),
            )
        }
        if (rowThemes.size == 1) {
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun ThemeGridCard(
    theme: RemoteTheme,
    installed: Boolean,
    rank: Int?,
    baseUrl: String,
    previewCache: OnlinePreviewCache,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(ThemeCardImageShape)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("theme_grid_card_${theme.slug}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.62f)
                .clip(ThemeCardImageShape)
                .background(LocalProjectBColors.current.groupSurface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), ThemeCardImageShape),
        ) {
            RemotePreviewImage(
                baseUrl = baseUrl,
                rawUrl = theme.previewUrl,
                previewCache = previewCache,
                sizeDp = 200.dp,
                scaleType = ImageView.ScaleType.CENTER_CROP,
                modifier = Modifier.fillMaxSize(),
            )

            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (rank != null) {
                    val rankColor = when (rank) {
                        1 -> Color(0xFFD97706)
                        2 -> Color(0xFF64748B)
                        3 -> Color(0xFFB45309)
                        else -> Color(0xB30B0C0E)
                    }
                    OverlayPill(
                        text = "#$rank",
                        containerColor = rankColor,
                        contentColor = Color.White,
                    )
                }
                OverlayPill(
                    text = if (theme.isCommunity) "Cộng đồng" else "Hệ thống",
                    containerColor = if (theme.isCommunity) {
                        ColorCommunityEnd.copy(alpha = 0.88f)
                    } else {
                        Color(0xA60B0C0E)
                    },
                    contentColor = Color.White,
                )
            }

            if (installed) {
                Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                    InstalledOverlayPill()
                }
            } else if (theme.isAnimated) {
                Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                    OverlayPill(
                        text = "Động",
                        containerColor = ColorFeaturedEnd.copy(alpha = 0.9f),
                        contentColor = Color.White,
                    )
                }
            }
        }

        // Lưới 2 cột chỉ hiển thị tên chủ đề và vài tag gọn, không hiển thị mô tả dài.
        Text(
            text = theme.name,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (theme.tags.isNotEmpty()) {
            val visibleTags = theme.tags.take(CARD_TAG_LIMIT)
            val overflow = theme.tags.size - visibleTags.size
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                visibleTags.forEach { tag ->
                    Surface(
                        color = LocalProjectBColors.current.groupSurface,
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier.weight(1f, fill = false),
                    ) {
                        Text(
                            text = "#$tag",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 13.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                }
                if (overflow > 0) {
                    Text(
                        text = "+$overflow",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun OverlayPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = contentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun InstalledOverlayPill() {
    Surface(
        color = ColorInstalled.copy(alpha = 0.94f),
        shape = RoundedCornerShape(4.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(
                painter = AppIcons.check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(10.dp),
            )
            Text(
                text = "Đã có",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeDetailDialog(
    theme: RemoteTheme,
    installedEntity: CustomThemeEntity?,
    isActive: Boolean,
    baseUrl: String,
    previewCache: OnlinePreviewCache,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onApplyInstalled: (CustomThemeEntity) -> Unit,
) {
    val authorText = theme.authorName?.trim()?.takeIf { it.isNotEmpty() }
    val sourceLabel = if (theme.isCommunity) {
        if (authorText != null && !authorText.equals("Cộng đồng", ignoreCase = true)) {
            "Cộng đồng · $authorText"
        } else {
            "Cộng đồng chia sẻ"
        }
    } else {
        "Chính thức · Hệ thống"
    }
    val effectLabel = theme.effect
        ?.trim()
        ?.uppercase(Locale.ROOT)
        ?.takeIf { it.isNotEmpty() && it != "NONE" }
        ?.let { EFFECT_LABELS[it] ?: it }
    val keyShapeLabel = theme.keyShape
        ?.trim()
        ?.uppercase(Locale.ROOT)
        ?.takeIf { it.isNotEmpty() }
        ?.let { KEY_SHAPE_LABELS[it] ?: it }
    val fontLabel = theme.font
        ?.trim()
        ?.lowercase(Locale.ROOT)
        ?.takeIf { it.isNotEmpty() && it != "system" }
        ?.let { FONT_LABELS[it] ?: it }
    val soundLabel = theme.soundPack
        ?.trim()
        ?.lowercase(Locale.ROOT)
        ?.takeIf { it.isNotEmpty() && it != "system" }
        ?.let { SOUND_LABELS[it] ?: it }
    var previewPlaying by remember(theme.id) { mutableStateOf(true) }
    val hasLiveFeature = theme.isAnimated || effectLabel != null
    val liveCaption = when {
        theme.isAnimated && effectLabel != null -> "Xem trực tiếp · Nền động & $effectLabel"
        theme.isAnimated -> "Xem trực tiếp · Nền động"
        effectLabel != null -> "Xem trực tiếp · Hiệu ứng $effectLabel"
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        // Tắt bề rộng mặc định của nền tảng để tránh lỗi đo kích thước khi mở hộp thoại rộng trên Robolectric/Compose.
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 440.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(theme.name, style = MaterialTheme.typography.titleLarge)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = if (theme.isCommunity) {
                            ColorCommunityEnd.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        },
                        shape = PillShape,
                    ) {
                        Text(
                            text = sourceLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (theme.isCommunity) ColorCommunityEnd else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    if (installedEntity != null) {
                        Surface(
                            color = ColorInstalled.copy(alpha = 0.14f),
                            shape = PillShape,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(ColorInstalled))
                                Text(
                                    text = if (isActive) "Đang dùng" else "Đã có trên máy",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = ColorInstalled,
                                )
                            }
                        }
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!theme.previewUrl.isNullOrBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.62f)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                .then(
                                    if (hasLiveFeature) {
                                        Modifier.clickable(role = Role.Button) { previewPlaying = !previewPlaying }
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            RemotePreviewImage(
                                baseUrl = baseUrl,
                                rawUrl = theme.previewUrl,
                                previewCache = previewCache,
                                sizeDp = 420.dp,
                                scaleType = ImageView.ScaleType.CENTER_CROP,
                                animate = previewPlaying,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (hasLiveFeature) {
                                Surface(
                                    color = Color(0xB80B0C0E),
                                    shape = PillShape,
                                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Box(
                                            Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(if (previewPlaying) Color(0xFF34D399) else Color(0xFF9CA3AF)),
                                        )
                                        Text(
                                            text = if (previewPlaying) "ĐANG PHÁT" else "TẠM DỪNG",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                        }
                        if (liveCaption != null) {
                            Text(
                                text = "$liveCaption · chạm ảnh để ${if (previewPlaying) "tạm dừng" else "phát tiếp"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DetailMetaChip(categoryLabel(theme.normalizedCategory))
                    if (theme.isAnimated) DetailMetaChip("Nền động")
                    if (theme.hasOrnament) DetailMetaChip("Hoạ tiết phím")
                    if (keyShapeLabel != null) DetailMetaChip("Phím: $keyShapeLabel")
                    if (effectLabel != null) DetailMetaChip("Hiệu ứng: $effectLabel")
                    if (fontLabel != null) DetailMetaChip("Font: $fontLabel")
                    if (soundLabel != null) DetailMetaChip("Âm: $soundLabel")
                }

                if (theme.description.isNotBlank()) {
                    Text(
                        text = theme.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (theme.tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        theme.tags.forEach { tag ->
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(4.dp),
                            ) {
                                Text(
                                    text = "#$tag",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "${SettingsSummaries.formatBytes(theme.packageSizeBytes)} · ${theme.downloadCount} lượt tải",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        },
        confirmButton = {
            when {
                installedEntity == null -> {
                    Button(onClick = onDownload, shape = PillShape) {
                        Text("Tải về", fontWeight = FontWeight.SemiBold)
                    }
                }
                !isActive -> {
                    Button(
                        onClick = { onApplyInstalled(installedEntity) },
                        shape = PillShape,
                    ) {
                        Text("Áp dụng", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
    )
}

@Composable
private fun DetailMetaChip(label: String) {
    Surface(
        color = LocalProjectBColors.current.groupSurface,
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun StorePacksTab(
    selectedKind: PackKindFilter,
    onSelectKind: (PackKindFilter) -> Unit,
    state: StoreLoadState<List<RemotePackSummary>>,
    baseUrl: String,
    previewCache: OnlinePreviewCache,
    onRetry: () -> Unit,
    onOpenPack: (RemotePackSummary) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PackKindFilter.entries.forEach { kind ->
                CleanChip(
                    label = kind.label,
                    selected = selectedKind == kind,
                    onClick = { onSelectKind(kind) },
                )
            }
        }
        when (state) {
            StoreLoadState.Loading -> StoreLoadingBox()
            is StoreLoadState.Error -> StoreErrorBox(state.message, onRetry)
            is StoreLoadState.Ready -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    state.offlineReason?.let { reason ->
                        item(key = "offline-banner") { OfflineBanner(reason, onRetry) }
                    }
                    if (state.data.isEmpty()) {
                        item(key = "empty") {
                            Text(
                                "Chưa có bộ sticker hoặc GIF nào.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        items(state.data, key = { it.id }) { pack ->
                            RemotePackCard(
                                pack = pack,
                                baseUrl = baseUrl,
                                previewCache = previewCache,
                                onClick = { onOpenPack(pack) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemotePackCard(
    pack: RemotePackSummary,
    baseUrl: String,
    previewCache: OnlinePreviewCache,
    onClick: () -> Unit,
) {
    val coverUrl = pack.coverUrl ?: pack.previewItems.firstOrNull()?.url
    val kindLabel = if (pack.kind.equals("gif", ignoreCase = true)) "GIF" else "Sticker"
    Surface(
        color = LocalProjectBColors.current.groupSurface,
        shape = ProjectBCornerShape,
        modifier = Modifier.fillMaxWidth().clip(ProjectBCornerShape).clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RemotePreviewImage(
                baseUrl = baseUrl,
                rawUrl = coverUrl,
                previewCache = previewCache,
                sizeDp = 72.dp,
                modifier = Modifier.size(72.dp).clip(ProjectBCornerShape),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        pack.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = ProjectBCornerShape,
                    ) {
                        Text(
                            kindLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    "${pack.itemCount} mục · ${pack.downloadCount} lượt tải",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (pack.tags.isNotEmpty()) {
                    Text(
                        pack.tags.joinToString(" · ") { "#$it" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PackDetailDialog(
    summary: RemotePackSummary,
    baseUrl: String,
    wifiOnly: Boolean,
    apiClient: KeyboardApiClient,
    previewCache: OnlinePreviewCache,
    userData: UserData,
    downloadScheduler: DownloadScheduler,
    onRecordPackDownload: (String) -> Unit,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var reloadTick by remember { mutableIntStateOf(0) }
    var state by remember(summary.slug) { mutableStateOf<StoreLoadState<RemotePackDetail>>(StoreLoadState.Loading) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(summary.slug, baseUrl, reloadTick) {
        state = StoreLoadState.Loading
        state = try {
            when (val res = apiClient.fetchPack(baseUrl, summary.slug)) {
                is CatalogResult.Fresh -> StoreLoadState.Ready(res.data)
                is CatalogResult.CachedOffline -> StoreLoadState.Ready(res.data, offlineReason = res.reason)
                is CatalogResult.Error -> StoreLoadState.Error(res.message)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Không tải được chi tiết bộ ${summary.slug}", e)
            StoreLoadState.Error("Không thể tải chi tiết bộ")
        }
    }

    // Đọc state ngay tại thân composable ngoài AlertDialog để đảm bảo subcomposition của Dialog luôn nhận recomposition mới.
    val currentState = state
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        // Tắt bề rộng mặc định của nền tảng để tránh lỗi đo kích thước khi mở hộp thoại rộng trên Robolectric/Compose.
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 440.dp),
        title = { Text(summary.name) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (currentState) {
                    StoreLoadState.Loading -> Box(
                        Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }

                    is StoreLoadState.Error -> StoreErrorBox(currentState.message) { reloadTick++ }

                    is StoreLoadState.Ready -> {
                        val detail = currentState.data
                        currentState.offlineReason?.let { OfflineBanner(it) { reloadTick++ } }
                        if (detail.description.isNotBlank()) {
                            Text(detail.description, style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            "${detail.items.size} mục · ${detail.downloadCount} lượt tải",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (detail.items.isNotEmpty()) {
                            // Xếp lưới tĩnh theo hàng 3 cột để không lồng LazyVerticalGrid vào Column cuộn được.
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                detail.items.sortedBy { it.sortOrder }.chunked(3).forEach { rowItems ->
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        rowItems.forEach { item ->
                                            RemotePreviewImage(
                                                baseUrl = baseUrl,
                                                rawUrl = item.url,
                                                previewCache = previewCache,
                                                sizeDp = 88.dp,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                                    .clip(ProjectBCornerShape),
                                            )
                                        }
                                        repeat(3 - rowItems.size) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = {
                                if (saving) return@OutlinedButton
                                saving = true
                                scope.launch {
                                    try {
                                        bookmarkServerPack(userData, detail)
                                        onDismiss()
                                        onMessage("Đã đánh dấu bộ «${detail.name}» (online)")
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        Log.w(TAG, "Không đánh dấu được bộ ${detail.slug}", e)
                                        onMessage("Không đánh dấu được bộ vào kho")
                                    } finally {
                                        saving = false
                                    }
                                }
                            },
                            enabled = !saving,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Đánh dấu (online)") }

                        Button(
                            onClick = {
                                if (saving) return@Button
                                saving = true
                                scope.launch {
                                    try {
                                        val itemIds = bookmarkServerPack(userData, detail)
                                        if (itemIds.isNotEmpty()) {
                                            downloadScheduler.enqueuePackItems(itemIds, baseUrl, wifiOnly)
                                        }
                                        onRecordPackDownload(detail.slug)
                                        onDismiss()
                                        onMessage("Đã xếp hàng tải bộ «${detail.name}»")
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        Log.w(TAG, "Không xếp hàng tải được bộ ${detail.slug}", e)
                                        onMessage("Không xếp hàng tải được bộ về máy")
                                    } finally {
                                        saving = false
                                    }
                                }
                            },
                            enabled = !saving,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Tải toàn bộ về máy") }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text("Đóng") }
        },
    )
}

@Composable
private fun StoreGifsTab(
    queryInput: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    state: StoreLoadState<RemoteGifResponse>,
    baseUrl: String,
    previewCache: OnlinePreviewCache,
    onRetry: () -> Unit,
    onBookmarkGif: (RemoteGifItem, String) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = queryInput,
                onValueChange = onQueryChange,
                placeholder = { Text("Tìm GIF…") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.weight(1f),
            )
            Button(onClick = onSearch) { Text("Tìm") }
        }

        when (state) {
            StoreLoadState.Loading -> StoreLoadingBox()
            is StoreLoadState.Error -> StoreErrorBox(state.message, onRetry)
            is StoreLoadState.Ready -> {
                val response = state.data
                state.offlineReason?.let { reason ->
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        OfflineBanner(reason, onRetry)
                    }
                }
                val attributionText = response.attribution.text.ifBlank {
                    val provider = response.provider.trim()
                    if (provider.isNotEmpty()) "Powered by ${provider.uppercase(Locale.ROOT)}" else ""
                }
                if (attributionText.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = ProjectBCornerShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(attributionText, style = MaterialTheme.typography.labelMedium)
                            if (!response.allowOfflineDownload) {
                                Text(
                                    "Chạm một GIF để đánh dấu online vào kho.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                if (response.items.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            "Không tìm thấy GIF nào phù hợp.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 104.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(response.items, key = { it.remoteId }) { gif ->
                            val label = gif.title.ifBlank { "Ảnh GIF ${gif.remoteId}" }
                            Box(
                                Modifier
                                    .aspectRatio(1f)
                                    .clip(ProjectBCornerShape)
                                    .clickable(role = Role.Button) { onBookmarkGif(gif, response.provider) }
                                    .semantics { contentDescription = label },
                            ) {
                                RemotePreviewImage(
                                    baseUrl = baseUrl,
                                    rawUrl = gif.previewUrl,
                                    previewCache = previewCache,
                                    sizeDp = 104.dp,
                                    scaleType = ImageView.ScaleType.CENTER_CROP,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (gif.title.isNotBlank()) {
                                    Text(
                                        gif.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.78f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerSettingsDialog(
    initialBaseUrl: String,
    initialWifiOnly: Boolean,
    onDismiss: () -> Unit,
    onSave: (normalizedUrl: String, wifiOnly: Boolean) -> Unit,
) {
    var urlDraft by remember(initialBaseUrl) { mutableStateOf(initialBaseUrl) }
    var wifiOnlyDraft by remember(initialWifiOnly) { mutableStateOf(initialWifiOnly) }
    val normalized = KeyboardApiClient.normalizeBaseUrl(urlDraft)
    val invalidUrl = normalized == null

    AlertDialog(
        onDismissRequest = onDismiss,
        // Tắt bề rộng mặc định của nền tảng để tránh vòng lặp đo kích thước với OutlinedTextField trong Compose/Robolectric.
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 420.dp),
        title = { Text("Cài đặt máy chủ") },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = urlDraft,
                    onValueChange = { urlDraft = it },
                    label = { Text("Địa chỉ máy chủ") },
                    supportingText = {
                        if (invalidUrl) {
                            Text("Địa chỉ phải bắt đầu bằng https:// hoặc http://")
                        }
                    },
                    isError = invalidUrl,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = { urlDraft = KeyboardApiClient.DEFAULT_BASE_URL },
                    modifier = Modifier.align(Alignment.End),
                ) { Text("Khôi phục mặc định") }
                SettingSwitch(
                    label = "Chỉ tải khi có Wi-Fi",
                    checked = wifiOnlyDraft,
                    onChange = { wifiOnlyDraft = it },
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
        confirmButton = {
            TextButton(
                enabled = !invalidUrl,
                onClick = { normalized?.let { onSave(it, wifiOnlyDraft) } },
            ) { Text("Lưu") }
        },
    )
}

@Composable
private fun OfflineBanner(reason: String, onRetry: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = LocalProjectBColors.current.groupSurface,
        shape = ProjectBCornerShape,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry) { Text("Thử lại") }
        }
    }
}

@Composable
private fun StoreLoadingBox() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun StoreErrorBox(message: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        Button(onClick = onRetry) { Text("Thử lại") }
    }
}

private suspend fun bookmarkServerPack(userData: UserData, detail: RemotePackDetail): List<Long> {
    val packKind = if (detail.kind.equals("gif", ignoreCase = true)) MediaKind.GIF else MediaKind.STICKER
    val now = System.currentTimeMillis()
    val sortedItems = detail.items.sortedBy { it.sortOrder }
    val itemIds = sortedItems.mapNotNull { remote ->
        val itemKind = if (remote.mime.equals("image/gif", ignoreCase = true)) MediaKind.GIF else packKind
        val id = userData.media.upsertOnlineBookmark(
            MediaItem(
                kind = itemKind,
                source = MediaSource.SERVER,
                localPath = null,
                mime = remote.mime.ifBlank { if (itemKind == MediaKind.GIF) "image/gif" else "image/webp" },
                width = remote.width,
                height = remote.height,
                sizeBytes = remote.sizeBytes,
                sha256 = remote.sha256,
                addedAt = now,
                name = detail.name,
                remoteId = remote.id,
                previewUrl = remote.url,
                fullUrl = remote.url,
            ),
        )
        id.takeIf { it > 0L }
    }
    val packId = userData.packs.upsertServerPack(
        slug = detail.slug,
        name = detail.name,
        version = detail.version,
        coverItemId = itemIds.firstOrNull(),
    )
    if (itemIds.isNotEmpty()) {
        userData.packs.addItemsToPack(packId, itemIds)
        if (detail.tags.isNotEmpty()) {
            userData.tags.addTagsToItems(itemIds, detail.tags)
        }
    }
    return itemIds
}
