package vn.projectb.app

import android.util.Log
import android.widget.ImageView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import vn.projectb.data.DownloadScheduler
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaSource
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

private enum class StoreTab(val label: String) {
    THEMES("Chủ đề"),
    PACKS("Bộ sticker & GIF"),
    GIFS("Tìm GIF"),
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

/** Màn hình Cửa hàng: duyệt chủ đề, bộ sticker/GIF từ máy chủ và tìm GIF trực tuyến. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreScreen(
    settings: KeyboardSettings,
    editor: SettingsEditor,
    userData: UserData,
    apiClient: KeyboardApiClient,
    previewCache: OnlinePreviewCache,
    downloadScheduler: DownloadScheduler,
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var selectedTab by rememberSaveable { mutableStateOf(StoreTab.THEMES) }
    var serverDialogOpen by rememberSaveable { mutableStateOf(false) }

    var themeReloadTick by remember { mutableIntStateOf(0) }
    var themesState by remember { mutableStateOf<StoreLoadState<List<RemoteTheme>>>(StoreLoadState.Loading) }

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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Cửa hàng", style = MaterialTheme.typography.headlineMedium) },
                actions = {
                    IconButton(onClick = { serverDialogOpen = true }) {
                        Icon(AppIcons.settings, contentDescription = "Cài đặt máy chủ", modifier = Modifier.size(20.dp))
                    }
                },
                colors = cleanTopBarColors(),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            CleanTabBar(
                tabs = StoreTab.entries.map { it.label },
                selectedIndex = selectedTab.ordinal,
                onSelect = { selectedTab = StoreTab.entries[it] },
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
                        baseUrl = settings.serverBaseUrl,
                        previewCache = previewCache,
                        onRetry = { themeReloadTick++ },
                        onDownloadTheme = { theme ->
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
    baseUrl: String,
    previewCache: OnlinePreviewCache,
    onRetry: () -> Unit,
    onDownloadTheme: (RemoteTheme) -> Unit,
) {
    when (state) {
        StoreLoadState.Loading -> StoreLoadingBox()
        is StoreLoadState.Error -> StoreErrorBox(state.message, onRetry)
        is StoreLoadState.Ready -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                state.offlineReason?.let { reason ->
                    item(key = "offline-banner") { OfflineBanner(reason, onRetry) }
                }
                if (state.data.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            "Chưa có chủ đề nào trên máy chủ.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    items(state.data, key = { it.id }) { theme ->
                        RemoteThemeCard(
                            theme = theme,
                            baseUrl = baseUrl,
                            previewCache = previewCache,
                            onDownload = { onDownloadTheme(theme) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteThemeCard(
    theme: RemoteTheme,
    baseUrl: String,
    previewCache: OnlinePreviewCache,
    onDownload: () -> Unit,
) {
    Surface(
        color = LocalProjectBColors.current.groupSurface,
        shape = ProjectBCornerShape,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!theme.previewUrl.isNullOrBlank()) {
                RemotePreviewImage(
                    baseUrl = baseUrl,
                    rawUrl = theme.previewUrl,
                    previewCache = previewCache,
                    sizeDp = 240.dp,
                    scaleType = ImageView.ScaleType.CENTER_CROP,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(ProjectBCornerShape),
                )
            }
            Text(theme.name, style = MaterialTheme.typography.titleMedium)
            if (theme.description.isNotBlank()) {
                Text(
                    theme.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (theme.tags.isNotEmpty()) {
                Text(
                    theme.tags.joinToString(" · ") { "#$it" },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "${SettingsSummaries.formatBytes(theme.packageSizeBytes)} · ${theme.downloadCount} lượt tải",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = onDownload, shape = ProjectBCornerShape) { Text("Tải về") }
            }
        }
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
