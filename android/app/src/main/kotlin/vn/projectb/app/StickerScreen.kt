package vn.projectb.app

import android.content.ActivityNotFoundException
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import vn.projectb.data.DownloadScheduler
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.MediaImporter
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaSource
import vn.projectb.data.PackEntity
import vn.projectb.data.UserData
import vn.projectb.keyboard.media.OnlinePreviewCache
import vn.projectb.network.KeyboardApiClient

private const val TAG = "StickerScreen"
private const val MAX_PICK = 30
private val CELL = 96.dp

private const val VAULT_TAB_ITEMS = 0
private const val VAULT_TAB_PACKS = 1

private const val FILTER_ALL = "all"
private const val FILTER_FAVORITES = "favorites"
private const val FILTER_DOWNLOADED = "downloaded"
private const val FILTER_ONLINE = "online"
private const val FILTER_PACK_PREFIX = "pack:"

private const val KIND_ALL = "all"
private const val KIND_STICKER = "sticker"
private const val KIND_GIF = "gif"

private const val SORT_RECENT = "recent"
private const val SORT_MOST_USED = "most_used"
private const val SORT_NEWEST = "newest"
private const val SORT_NAME = "name"
private const val SORT_SIZE = "size"

private fun sortLabel(key: String): String = when (key) {
    SORT_MOST_USED -> "Dùng nhiều"
    SORT_NEWEST -> "Mới thêm"
    SORT_NAME -> "Tên A–Z"
    SORT_SIZE -> "Nặng nhất"
    else -> "Gần đây"
}

private fun packFilterKey(packId: Long): String = "$FILTER_PACK_PREFIX$packId"

private fun selectedPackIdOf(filterKey: String): Long? =
    filterKey.removePrefix(FILTER_PACK_PREFIX).takeIf { filterKey.startsWith(FILTER_PACK_PREFIX) }?.toLongOrNull()

private fun parseCommaTags(raw: String): List<String> =
    raw.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }

private data class TagStat(val id: Long, val name: String, val count: Int)

/** Màn hình Kho của tôi: nhập từ máy / Telegram / Zalo / ZIP, 2 tab Kho ảnh & Bộ, lọc loại/tag/chưa gán, sắp xếp và chọn nhiều. */
@Composable
fun StickerScreen(
    userData: UserData,
    importer: MediaImporter,
    settings: KeyboardSettings,
    previewCache: OnlinePreviewCache,
    downloadScheduler: DownloadScheduler,
    onOpenStorage: () -> Unit,
    onBack: () -> Unit,
    apiClient: KeyboardApiClient? = null,
) {
    val allItems by userData.media.items.collectAsState(initial = emptyList())
    val packs by userData.packs.packs.collectAsState(initial = emptyList())
    val memberships by userData.packs.observeAllMemberships().collectAsState(initial = emptyList())
    val allTagsState by userData.tags.observeAllTags().collectAsState(initial = null)
    val allItemTagsState by userData.tags.observeAllItemTags().collectAsState(initial = null)
    val allTags = allTagsState.orEmpty()
    val allItemTags = allItemTagsState.orEmpty()
    val tagsSnapshotReady = allTagsState != null && allItemTagsState != null
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var vaultTab by rememberSaveable { mutableIntStateOf(VAULT_TAB_ITEMS) }
    var importing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeFilter by rememberSaveable { mutableStateOf(FILTER_ALL) }
    var kindFilter by rememberSaveable { mutableStateOf(KIND_ALL) }
    var onlyUnassigned by rememberSaveable { mutableStateOf(false) }
    var activeTagId by rememberSaveable { mutableStateOf<Long?>(null) }
    var sortMode by rememberSaveable { mutableStateOf(SORT_RECENT) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var gridColumns by rememberSaveable { mutableIntStateOf(4) }

    var multiSelectMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var reorderItemsMode by remember { mutableStateOf(false) }
    var focusedReorderItemId by remember { mutableStateOf<Long?>(null) }

    var pendingDelete by remember { mutableStateOf<MediaItem?>(null) }
    var detailItemId by remember { mutableStateOf<Long?>(null) }
    var externalImportOpen by remember { mutableStateOf(false) }
    var createPackOpen by remember { mutableStateOf(false) }
    var renamingPack by remember { mutableStateOf<PackEntity?>(null) }
    var deletingPack by remember { mutableStateOf<PackEntity?>(null) }
    var bulkPackDialogOpen by remember { mutableStateOf(false) }
    var bulkTagDialogOpen by remember { mutableStateOf(false) }
    var bulkDeleteConfirmOpen by remember { mutableStateOf(false) }

    val selectedPackId = selectedPackIdOf(activeFilter)
    val selectedPack = packs.firstOrNull { it.id == selectedPackId }

    val itemsById = remember(allItems) { allItems.associateBy { it.id } }
    val assignedItemIds = remember(memberships) { memberships.mapTo(HashSet()) { it.itemId } }
    val packMembersByPack = remember(memberships) {
        memberships.groupBy({ it.packId }, { it.itemId })
    }
    val itemIdsByTag = remember(allItemTags) {
        allItemTags.groupBy({ it.tagId }, { it.itemId }).mapValues { (_, ids) -> ids.toHashSet() }
    }
    val tagStats = remember(allTags, itemIdsByTag) {
        allTags.mapNotNull { tag ->
            val count = itemIdsByTag[tag.id]?.size ?: 0
            if (count > 0) TagStat(tag.id, tag.name, count) else null
        }.sortedWith(compareByDescending<TagStat> { it.count }.thenBy { it.name })
    }

    val stickerCount = remember(allItems) { allItems.count { it.kind == MediaKind.STICKER } }
    val gifCount = allItems.size - stickerCount
    val downloadedBytes = remember(allItems) { allItems.sumOf { if (it.isDownloaded) it.sizeBytes else 0L } }

    // Khi bộ hoặc tag đang chọn bị xoá từ nơi khác, tự quay về mặc định.
    LaunchedEffect(selectedPackId, packs) {
        if (selectedPackId != null && packs.none { it.id == selectedPackId }) {
            activeFilter = FILTER_ALL
            reorderItemsMode = false
        }
    }
    LaunchedEffect(activeTagId, tagStats) {
        if (activeTagId != null && tagStats.none { it.id == activeTagId }) {
            activeTagId = null
        }
    }

    // Chỉ đăng ký collector tìm kiếm/bộ khi đang lọc để tránh cấp phát flowOf mới mỗi lần recompose.
    val baseItems = if (searchQuery.isBlank()) {
        allItems
    } else {
        val searchFlow = remember(userData, searchQuery) { userData.media.search(searchQuery) }
        val searchedItems by searchFlow.collectAsState(initial = allItems)
        searchedItems
    }

    val packItems = if (selectedPackId != null) {
        val packItemsFlow = remember(userData, selectedPackId) { userData.packs.observePackItems(selectedPackId) }
        packItemsFlow.collectAsState(initial = emptyList()).value
    } else {
        emptyList()
    }

    val visibleItems = remember(
        baseItems,
        packItems,
        activeFilter,
        searchQuery,
        kindFilter,
        onlyUnassigned,
        assignedItemIds,
        activeTagId,
        itemIdsByTag,
        sortMode,
        selectedPackId,
        reorderItemsMode,
    ) {
        val scoped = when {
            activeFilter == FILTER_ALL -> baseItems
            activeFilter == FILTER_FAVORITES -> baseItems.filter { it.isFavorite }
            activeFilter == FILTER_DOWNLOADED -> baseItems.filter { it.isDownloaded }
            activeFilter == FILTER_ONLINE -> baseItems.filter { !it.isDownloaded }
            selectedPackId != null -> {
                if (searchQuery.isBlank()) {
                    packItems
                } else {
                    val matchedIds = baseItems.mapTo(HashSet()) { it.id }
                    packItems.filter { it.id in matchedIds }
                }
            }
            else -> baseItems
        }
        val filtered = scoped.filter { item ->
            val kindOk = when (kindFilter) {
                KIND_STICKER -> item.kind == MediaKind.STICKER
                KIND_GIF -> item.kind == MediaKind.GIF
                else -> true
            }
            val unassignedOk = !onlyUnassigned || selectedPackId != null || item.id !in assignedItemIds
            val tagOk = activeTagId == null || (itemIdsByTag[activeTagId]?.contains(item.id) == true)
            kindOk && unassignedOk && tagOk
        }
        // Khi đang sắp xếp thủ công trong bộ hoặc ở chế độ mặc định của bộ, giữ đúng sortOrder của bộ.
        if (selectedPackId != null && (reorderItemsMode || sortMode == SORT_RECENT)) {
            filtered
        } else {
            when (sortMode) {
                SORT_MOST_USED -> filtered.sortedWith(
                    compareByDescending<MediaItem> { it.useCount }
                        .thenByDescending { it.lastUsedAt ?: 0L }
                        .thenByDescending { it.addedAt },
                )
                SORT_NEWEST -> filtered.sortedWith(
                    compareByDescending<MediaItem> { it.addedAt }.thenByDescending { it.id },
                )
                SORT_NAME -> filtered.sortedWith(
                    compareBy<MediaItem> { it.name.isBlank() }
                        .thenBy { it.name.lowercase(Locale.ROOT) }
                        .thenByDescending { it.addedAt },
                )
                SORT_SIZE -> filtered.sortedWith(
                    compareByDescending<MediaItem> { it.sizeBytes }.thenByDescending { it.addedAt },
                )
                else -> filtered
            }
        }
    }

    // Bỏ chọn các mục không còn hiển thị dưới bộ lọc hiện tại để tránh thao tác hàng loạt lên mục đang ẩn.
    LaunchedEffect(visibleItems) {
        if (selectedIds.isNotEmpty()) {
            val visibleIdSet = visibleItems.mapTo(HashSet()) { it.id }
            val pruned = selectedIds.filterTo(HashSet()) { it in visibleIdSet }
            if (pruned.size != selectedIds.size) {
                selectedIds = pruned
            }
        }
    }

    val attributionText = remember(visibleItems) {
        val hasGiphy = visibleItems.any { it.source == MediaSource.GIPHY }
        val hasKlipy = visibleItems.any { it.source == MediaSource.KLIPY }
        when {
            hasGiphy && hasKlipy -> "Powered by GIPHY · KLIPY"
            hasGiphy -> "Powered by GIPHY"
            hasKlipy -> "Powered by KLIPY"
            else -> null
        }
    }

    fun showMessage(message: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }

    fun launchWrite(errorMessage: String, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, errorMessage, e)
                showMessage(errorMessage)
            }
        }
    }

    fun enqueueOfflineItems(itemsToDownload: List<MediaItem>, label: String) {
        val eligible = itemsToDownload.filter { !it.isDownloaded && it.canDownloadOffline }
        if (eligible.isEmpty()) return
        try {
            eligible.forEach { item ->
                downloadScheduler.enqueueMediaItem(item.id, settings.serverBaseUrl, settings.wifiOnlyDownload)
            }
            showMessage("Đã xếp hàng tải ${eligible.size} mục ($label)")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Không xếp hàng tải offline được", e)
            showMessage("Không xếp hàng tải được mục về máy")
        }
    }

    fun movePack(packIndex: Int, delta: Int) {
        val target = packIndex + delta
        if (packIndex !in packs.indices || target !in packs.indices) return
        val reordered = packs.map { it.id }.toMutableList().apply {
            val id = removeAt(packIndex)
            add(target, id)
        }
        launchWrite("Không thể đổi thứ tự bộ") { userData.packs.reorderPacks(reordered) }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK)) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            try {
                result = SettingsSummaries.importResult(importer.import(uris))
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                Log.w(TAG, "Không nhập được sticker/GIF", e)
                result = "Không nhập được: bộ nhớ máy đầy hoặc lỗi ghi file"
            } catch (e: Exception) {
                Log.w(TAG, "Không nhập được sticker/GIF", e)
                result = "Không nhập được ảnh đã chọn"
            } finally {
                importing = false
            }
        }
    }

    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            try {
                val imported = importer.importZipArchive(uri)
                if (imported.itemIds.isEmpty()) {
                    result = "Gói ZIP không chứa ảnh hợp lệ (.webp, .png, .jpg, .gif)."
                } else {
                    val slugKey = "zip:${imported.packName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "pack" }}-${System.currentTimeMillis() % 100_000}"
                    val packId = userData.packs.upsertImportedPack(
                        slug = slugKey,
                        name = imported.packName,
                        coverItemId = imported.itemIds.firstOrNull(),
                    )
                    userData.packs.addItemsToPack(packId, imported.itemIds)
                    val summaryParts = buildList {
                        if (imported.added > 0) add("thêm ${imported.added}")
                        if (imported.duplicates > 0) add("trùng ${imported.duplicates}")
                        if (imported.tooLarge > 0) add("quá lớn ${imported.tooLarge}")
                        if (imported.skipped > 0) add("bỏ qua ${imported.skipped}")
                    }
                    val suffix = if (imported.truncated) " (giới hạn ${MediaImporter.MAX_ZIP_ENTRIES} ảnh)" else ""
                    val msg = "Đã nhập bộ «${imported.packName}» (${summaryParts.joinToString(", ")})$suffix"
                    result = msg
                    vaultTab = VAULT_TAB_ITEMS
                    activeFilter = packFilterKey(packId)
                    showMessage(msg)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                Log.w(TAG, "Không nhập được gói ZIP", e)
                result = e.message ?: "Không đọc được tệp gói ZIP"
            } catch (e: Exception) {
                Log.w(TAG, "Không nhập được gói ZIP", e)
                result = "Không nhập được gói ZIP đã chọn"
            } finally {
                importing = false
            }
        }
    }

    fun launchZipPicker() {
        try {
            zipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
        } catch (_: ActivityNotFoundException) {
            result = "Không tìm thấy trình chọn tệp trên thiết bị"
        }
    }

    val selectedItems = remember(visibleItems, selectedIds) {
        if (selectedIds.isEmpty()) emptyList() else visibleItems.filter { it.id in selectedIds }
    }
    val hasDownloadableSelected = remember(selectedItems) {
        selectedItems.any { !it.isDownloaded && it.canDownloadOffline }
    }
    val allVisibleSelected = visibleItems.isNotEmpty() && selectedIds.size == visibleItems.size
    val shouldMarkFavorite = selectedItems.any { !it.isFavorite }

    SubScreen(
        title = "Kho của tôi",
        onBack = onBack,
        scrollable = false,
        snackbarHost = snackbar,
        actions = {
            if (vaultTab == VAULT_TAB_ITEMS) {
                TextButton(onClick = {
                    multiSelectMode = !multiSelectMode
                    if (!multiSelectMode) selectedIds = emptySet() else reorderItemsMode = false
                }) { Text(if (multiSelectMode) "Xong" else "Chọn nhiều") }
            }
            TextButton(onClick = onOpenStorage) { Text("Dung lượng") }
        },
        bottomBar = {
            // Đặt thanh thao tác chọn nhiều vào bottomBar của Scaffold để snackbar tự đẩy lên trên, không che nút.
            if (multiSelectMode && vaultTab == VAULT_TAB_ITEMS) {
                MultiSelectActionBar(
                    selectedCount = selectedIds.size,
                    allSelected = allVisibleSelected,
                    inPack = selectedPack != null,
                    hasDownloadable = hasDownloadableSelected,
                    markFavorite = shouldMarkFavorite,
                    onToggleSelectAll = {
                        selectedIds = if (allVisibleSelected) emptySet() else visibleItems.mapTo(HashSet()) { it.id }
                    },
                    onToggleFavorite = {
                        val ids = selectedIds.toList()
                        val target = shouldMarkFavorite
                        launchWrite("Không thể cập nhật yêu thích") {
                            userData.media.setFavoriteMany(ids, target)
                            showMessage(if (target) "Đã đánh dấu thích ${ids.size} mục" else "Đã bỏ thích ${ids.size} mục")
                        }
                    },
                    onAddToPack = { bulkPackDialogOpen = true },
                    onRemoveFromPack = {
                        val pack = selectedPack ?: return@MultiSelectActionBar
                        val ids = selectedIds.toList()
                        multiSelectMode = false
                        selectedIds = emptySet()
                        launchWrite("Không thể gỡ khỏi bộ") {
                            userData.packs.removeItemsFromPack(pack.id, ids)
                            showMessage("Đã gỡ ${ids.size} mục khỏi bộ «${pack.name}»")
                        }
                    },
                    onAddTags = { bulkTagDialogOpen = true },
                    onDownloadOffline = {
                        enqueueOfflineItems(selectedItems, "chọn nhiều")
                        multiSelectMode = false
                        selectedIds = emptySet()
                    },
                    onDeleteSelected = { bulkDeleteConfirmOpen = true },
                    onCancel = {
                        multiSelectMode = false
                        selectedIds = emptySet()
                    },
                )
            }
        },
    ) {
        // Thanh tóm tắt & chuyển đổi giữa Kho ảnh và trình quản lý Bộ trực quan.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CleanTabBar(
                tabs = listOf("Kho ảnh", "Bộ (${packs.size})"),
                selectedIndex = vaultTab,
                onSelect = { idx ->
                    vaultTab = idx
                    if (idx != VAULT_TAB_ITEMS) {
                        multiSelectMode = false
                        selectedIds = emptySet()
                        reorderItemsMode = false
                    }
                },
            )
        }

        if (allItems.isNotEmpty() || packs.isNotEmpty()) {
            Text(
                text = "$stickerCount sticker · $gifCount GIF · ${packs.size} bộ · ${SettingsSummaries.formatBytes(downloadedBytes)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 1.dp),
            )
        }

        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    try {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    } catch (_: ActivityNotFoundException) {
                        result = "Không tìm thấy trình chọn ảnh trên thiết bị"
                    }
                },
                enabled = !importing,
                shape = ProjectBCornerShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) { Text("Nhập từ máy") }

            OutlinedButton(
                onClick = { externalImportOpen = true },
                enabled = !importing,
                shape = ProjectBCornerShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Icon(AppIcons.link, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Nhập link / ZIP")
            }

            if (importing) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        }

        result?.let {
            Text(
                it,
                Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (vaultTab == VAULT_TAB_PACKS) {
            PacksManagerTab(
                packs = packs,
                itemsById = itemsById,
                packMembersByPack = packMembersByPack,
                userData = userData,
                baseUrl = settings.serverBaseUrl,
                previewCache = previewCache,
                onCreatePack = { createPackOpen = true },
                onImportExternal = { externalImportOpen = true },
                onOpenPack = { pack ->
                    activeFilter = packFilterKey(pack.id)
                    onlyUnassigned = false
                    reorderItemsMode = false
                    vaultTab = VAULT_TAB_ITEMS
                },
                onMoveUp = { idx -> movePack(idx, -1) },
                onMoveDown = { idx -> movePack(idx, +1) },
                onRename = { pack -> renamingPack = pack },
                onDownloadAll = { pack, items -> enqueueOfflineItems(items, pack.name) },
                onDelete = { pack -> deletingPack = pack },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        } else {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Tìm theo tên hoặc tag…") },
                singleLine = true,
                leadingIcon = { Icon(AppIcons.search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(AppIcons.close, contentDescription = "Xoá từ khoá", modifier = Modifier.size(18.dp))
                        }
                    }
                } else {
                    null
                },
                shape = ProjectBCornerShape,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp),
            )

            // Giữ thứ tự chip gọn để Tất cả / Yêu thích / Đã tải / Online / Bộ 1 / + Tạo bộ luôn trong tầm chạm đầu tiên.
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = FILTER_ALL) {
                    CleanChip(
                        label = "Tất cả",
                        selected = activeFilter == FILTER_ALL,
                        onClick = {
                            activeFilter = FILTER_ALL
                            reorderItemsMode = false
                        },
                    )
                }
                item(key = FILTER_FAVORITES) {
                    CleanChip(
                        label = "Yêu thích",
                        selected = activeFilter == FILTER_FAVORITES,
                        onClick = {
                            activeFilter = FILTER_FAVORITES
                            reorderItemsMode = false
                        },
                    )
                }
                item(key = FILTER_DOWNLOADED) {
                    CleanChip(
                        label = "Đã tải",
                        selected = activeFilter == FILTER_DOWNLOADED,
                        onClick = {
                            activeFilter = FILTER_DOWNLOADED
                            reorderItemsMode = false
                        },
                    )
                }
                item(key = FILTER_ONLINE) {
                    CleanChip(
                        label = "Online",
                        selected = activeFilter == FILTER_ONLINE,
                        onClick = {
                            activeFilter = FILTER_ONLINE
                            reorderItemsMode = false
                        },
                    )
                }
                items(packs, key = { "pack-${it.id}" }) { pack ->
                    val key = packFilterKey(pack.id)
                    CleanChip(
                        label = pack.name,
                        selected = activeFilter == key,
                        onClick = {
                            activeFilter = key
                            onlyUnassigned = false
                            reorderItemsMode = false
                            focusedReorderItemId = null
                        },
                    )
                }
                item(key = "create-pack") {
                    CleanChip(
                        label = "+ Tạo bộ",
                        selected = false,
                        onClick = { createPackOpen = true },
                    )
                }
            }

            // Hàng lọc phụ: loại (Sticker / GIF), chưa vào bộ, sắp xếp và mật độ lưới (3/4/5 cột).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiniFilterPill(
                    label = "Sticker",
                    selected = kindFilter == KIND_STICKER,
                    onClick = { kindFilter = if (kindFilter == KIND_STICKER) KIND_ALL else KIND_STICKER },
                )
                MiniFilterPill(
                    label = "GIF",
                    selected = kindFilter == KIND_GIF,
                    onClick = { kindFilter = if (kindFilter == KIND_GIF) KIND_ALL else KIND_GIF },
                )
                if (selectedPackId == null) {
                    MiniFilterPill(
                        label = "Chưa vào bộ",
                        selected = onlyUnassigned,
                        onClick = { onlyUnassigned = !onlyUnassigned },
                    )
                }
                Box {
                    MiniActionPill(
                        icon = AppIcons.sort,
                        label = sortLabel(sortMode),
                        contentDescription = "Sắp xếp danh sách",
                        onClick = { sortMenuOpen = true },
                    )
                    DropdownMenu(
                        expanded = sortMenuOpen,
                        onDismissRequest = { sortMenuOpen = false },
                    ) {
                        listOf(SORT_RECENT, SORT_MOST_USED, SORT_NEWEST, SORT_NAME, SORT_SIZE).forEach { key ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        sortLabel(key),
                                        fontWeight = if (sortMode == key) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    sortMode = key
                                    sortMenuOpen = false
                                },
                            )
                        }
                    }
                }
                MiniActionPill(
                    icon = AppIcons.grid,
                    label = "$gridColumns cột",
                    contentDescription = "Đổi số cột lưới",
                    onClick = {
                        gridColumns = when (gridColumns) {
                            3 -> 4
                            4 -> 5
                            else -> 3
                        }
                    },
                )
            }

            // Thanh lọc nhanh theo tag hiện có.
            if (tagStats.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(tagStats.take(24), key = { "tag-${it.id}" }) { stat ->
                        MiniFilterPill(
                            label = "#${stat.name} (${stat.count})",
                            selected = activeTagId == stat.id,
                            onClick = { activeTagId = if (activeTagId == stat.id) null else stat.id },
                        )
                    }
                }
            }

            if (selectedPack != null) {
                val packIndex = packs.indexOfFirst { it.id == selectedPack.id }
                val packOnlineCount = remember(packItems) {
                    packItems.count { !it.isDownloaded && it.canDownloadOffline }
                }
                PackActionBar(
                    pack = selectedPack,
                    canMoveUp = packIndex > 0,
                    canMoveDown = packIndex in 0 until packs.lastIndex,
                    onlineCount = packOnlineCount,
                    reorderItemsMode = reorderItemsMode,
                    onRename = { renamingPack = selectedPack },
                    onMoveUp = { movePack(packIndex, -1) },
                    onMoveDown = { movePack(packIndex, +1) },
                    onDownloadAll = { enqueueOfflineItems(packItems, selectedPack.name) },
                    onToggleReorderItems = {
                        reorderItemsMode = !reorderItemsMode
                        if (reorderItemsMode) {
                            multiSelectMode = false
                            selectedIds = emptySet()
                            focusedReorderItemId = packItems.firstOrNull()?.id
                        } else {
                            focusedReorderItemId = null
                        }
                    },
                    onDeletePack = { deletingPack = selectedPack },
                )

                if (reorderItemsMode && packItems.isNotEmpty()) {
                    val activeId = focusedReorderItemId?.takeIf { id -> packItems.any { it.id == id } } ?: packItems.first().id
                    val itemIdx = packItems.indexOfFirst { it.id == activeId }
                    PackItemReorderBar(
                        canMoveLeft = itemIdx > 0,
                        canMoveRight = itemIdx in 0 until packItems.lastIndex,
                        onMoveLeft = {
                            if (itemIdx > 0) {
                                val reordered = packItems.map { it.id }.toMutableList().apply {
                                    val id = removeAt(itemIdx)
                                    add(itemIdx - 1, id)
                                }
                                focusedReorderItemId = activeId
                                launchWrite("Không thể đổi thứ tự mục") {
                                    userData.packs.reorderPackItems(selectedPack.id, reordered)
                                }
                            }
                        },
                        onMoveRight = {
                            if (itemIdx in 0 until packItems.lastIndex) {
                                val reordered = packItems.map { it.id }.toMutableList().apply {
                                    val id = removeAt(itemIdx)
                                    add(itemIdx + 1, id)
                                }
                                focusedReorderItemId = activeId
                                launchWrite("Không thể đổi thứ tự mục") {
                                    userData.packs.reorderPackItems(selectedPack.id, reordered)
                                }
                            }
                        },
                    )
                }
            }

            if (allItems.isEmpty()) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Chưa có mục nào.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "Chọn ảnh/GIF từ máy, dán link Telegram/Zalo hoặc nhập gói .zip để bắt đầu xây kho.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (visibleItems.isEmpty()) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Không có mục nào khớp bộ lọc.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (kindFilter != KIND_ALL || onlyUnassigned || activeTagId != null || searchQuery.isNotBlank()) {
                        TextButton(
                            onClick = {
                                kindFilter = KIND_ALL
                                onlyUnassigned = false
                                activeTagId = null
                                searchQuery = ""
                            },
                            contentPadding = PaddingValues(horizontal = 0.dp),
                        ) { Text("Xoá bộ lọc phụ") }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(gridColumns.coerceIn(3, 5)),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(8.dp),
                ) {
                    items(visibleItems, key = { it.id }) { item ->
                        val isSelected = item.id in selectedIds
                        val isReorderFocused = reorderItemsMode && focusedReorderItemId == item.id
                        VaultMediaCell(
                            localFile = userData.media.fileOrNull(item),
                            baseUrl = settings.serverBaseUrl,
                            previewCache = previewCache,
                            item = item,
                            multiSelectMode = multiSelectMode,
                            selected = isSelected,
                            focusedForReorder = isReorderFocused,
                            onClick = {
                                when {
                                    multiSelectMode -> {
                                        selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                    }
                                    reorderItemsMode && selectedPack != null -> {
                                        focusedReorderItemId = item.id
                                    }
                                    else -> {
                                        detailItemId = item.id
                                    }
                                }
                            },
                            onLongClick = {
                                if (multiSelectMode) {
                                    selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                } else {
                                    pendingDelete = item
                                }
                            },
                        )
                    }
                }
                if (attributionText != null) {
                    Text(
                        attributionText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }

    if (externalImportOpen) {
        ExternalStickerImportDialog(
            baseUrl = settings.serverBaseUrl,
            apiClient = apiClient,
            previewCache = previewCache,
            importer = importer,
            userData = userData,
            onPickZip = ::launchZipPicker,
            onImported = { packId, summary ->
                externalImportOpen = false
                result = summary
                vaultTab = VAULT_TAB_ITEMS
                activeFilter = packFilterKey(packId)
                onlyUnassigned = false
                showMessage(summary)
            },
            onDismiss = { externalImportOpen = false },
        )
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Xoá ảnh này khỏi kho?") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    launchWrite("Không thể xoá ảnh khỏi kho") { userData.media.delete(item) }
                }) { Text("Xoá") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Huỷ") } },
        )
    }

    val detailItem = detailItemId?.let { id -> allItems.firstOrNull { it.id == id } }
    if (detailItem != null) {
        val itemPackIds = remember(memberships, detailItem.id) {
            memberships.filter { it.itemId == detailItem.id }.mapTo(HashSet()) { it.packId }
        }
        val canSetPackCover = selectedPack != null &&
            selectedPack.id in itemPackIds &&
            selectedPack.coverItemId != detailItem.id
        val preloadedItemTags = remember(tagsSnapshotReady, allTags, allItemTags, detailItem.id) {
            if (!tagsSnapshotReady) null
            else {
                val tagNameById = allTags.associate { it.id to it.name }
                allItemTags
                    .filter { it.itemId == detailItem.id }
                    .mapNotNull { tagNameById[it.tagId] }
                    .sorted()
            }
        }
        MediaItemDetailDialog(
            item = detailItem,
            localFile = userData.media.fileOrNull(detailItem),
            baseUrl = settings.serverBaseUrl,
            previewCache = previewCache,
            packs = packs,
            itemPackIds = itemPackIds,
            suggestedTags = tagStats.map { it.name }.take(12),
            preloadedTags = preloadedItemTags,
            activePackName = if (canSetPackCover) selectedPack?.name else null,
            userData = userData,
            onToggleFavorite = {
                launchWrite("Không thể cập nhật trạng thái yêu thích") {
                    userData.media.setFavorite(detailItem.id, !detailItem.isFavorite)
                }
            },
            onTogglePack = { packId, currentlyInPack ->
                launchWrite("Không thể cập nhật bộ của mục") {
                    if (currentlyInPack) {
                        userData.packs.removeItemsFromPack(packId, listOf(detailItem.id))
                    } else {
                        userData.packs.addItemsToPack(packId, listOf(detailItem.id))
                    }
                }
            },
            onSetAsPackCover = {
                val pack = selectedPack ?: return@MediaItemDetailDialog
                launchWrite("Không đặt được ảnh bìa bộ") {
                    userData.packs.setCoverItem(pack.id, detailItem.id)
                    showMessage("Đã đặt làm ảnh bìa bộ «${pack.name}»")
                }
            },
            onSaveMeta = { newName, tags ->
                launchWrite("Không lưu được thông tin mục") {
                    userData.media.rename(detailItem.id, newName)
                    if (tags != null) {
                        userData.tags.setTagsForItem(detailItem.id, tags)
                    }
                    detailItemId = null
                    showMessage("Đã lưu thông tin mục")
                }
            },
            onDownloadOffline = {
                try {
                    downloadScheduler.enqueueMediaItem(detailItem.id, settings.serverBaseUrl, settings.wifiOnlyDownload)
                    detailItemId = null
                    showMessage("Đã xếp hàng tải mục về máy")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Không xếp hàng tải được mục ${detailItem.id}", e)
                    showMessage("Không xếp hàng tải được mục về máy")
                }
            },
            onRemoveLocalFile = {
                launchWrite("Không thể xoá tệp khỏi máy") {
                    val removed = userData.media.removeLocalFileKeepBookmark(detailItem)
                    detailItemId = null
                    if (removed) showMessage("Đã xoá file, giữ đánh dấu online")
                }
            },
            onDelete = {
                detailItemId = null
                launchWrite("Không thể xoá mục khỏi kho") { userData.media.delete(detailItem) }
            },
            onDismiss = { detailItemId = null },
        )
    }

    if (createPackOpen) {
        PackNameDialog(
            title = "Tạo bộ mới",
            initialName = "",
            confirmLabel = "Tạo",
            onDismiss = { createPackOpen = false },
            onConfirm = { name ->
                createPackOpen = false
                launchWrite("Không thể tạo bộ mới") {
                    val newId = userData.packs.createUserPack(name)
                    activeFilter = packFilterKey(newId)
                    showMessage("Đã tạo bộ «$name»")
                }
            },
        )
    }

    renamingPack?.let { pack ->
        PackNameDialog(
            title = "Đổi tên bộ",
            initialName = pack.name,
            confirmLabel = "Lưu",
            onDismiss = { renamingPack = null },
            onConfirm = { newName ->
                renamingPack = null
                launchWrite("Không thể đổi tên bộ") {
                    userData.packs.renamePack(pack.id, newName)
                    showMessage("Đã đổi tên bộ")
                }
            },
        )
    }

    deletingPack?.let { pack ->
        DeletePackDialog(
            pack = pack,
            userData = userData,
            onDismiss = { deletingPack = null },
            onConfirm = { deleteExclusiveItems ->
                deletingPack = null
                if (activeFilter == packFilterKey(pack.id)) {
                    activeFilter = FILTER_ALL
                }
                reorderItemsMode = false
                launchWrite("Không thể xoá bộ") {
                    val exclusiveIds = if (deleteExclusiveItems) {
                        userData.packs.listExclusiveItemIds(pack.id)
                    } else {
                        emptyList()
                    }
                    userData.packs.deletePack(pack.id)
                    if (exclusiveIds.isNotEmpty()) {
                        userData.media.deleteMany(exclusiveIds)
                        showMessage("Đã xoá bộ «${pack.name}» và ${exclusiveIds.size} mục riêng")
                    } else {
                        showMessage("Đã xoá bộ «${pack.name}»")
                    }
                }
            },
        )
    }

    if (bulkPackDialogOpen) {
        BulkPackPickerDialog(
            packs = packs,
            onDismiss = { bulkPackDialogOpen = false },
            onPickPack = { targetPack ->
                bulkPackDialogOpen = false
                val ids = selectedIds.toList()
                multiSelectMode = false
                selectedIds = emptySet()
                launchWrite("Không thể thêm vào bộ") {
                    userData.packs.addItemsToPack(targetPack.id, ids)
                    showMessage("Đã thêm ${ids.size} mục vào bộ «${targetPack.name}»")
                }
            },
        )
    }

    if (bulkTagDialogOpen) {
        BulkTagDialog(
            suggestedTags = tagStats.map { it.name }.take(12),
            onDismiss = { bulkTagDialogOpen = false },
            onConfirm = { tags ->
                bulkTagDialogOpen = false
                val ids = selectedIds.toList()
                multiSelectMode = false
                selectedIds = emptySet()
                launchWrite("Không thể gắn tag") {
                    userData.tags.addTagsToItems(ids, tags)
                    showMessage("Đã gắn tag cho ${ids.size} mục")
                }
            },
        )
    }

    if (bulkDeleteConfirmOpen) {
        val count = selectedIds.size
        AlertDialog(
            onDismissRequest = { bulkDeleteConfirmOpen = false },
            title = { Text("Xoá $count mục đã chọn?") },
            text = { Text("Các mục và tệp offline tương ứng sẽ bị xoá khỏi kho.") },
            dismissButton = { TextButton(onClick = { bulkDeleteConfirmOpen = false }) { Text("Huỷ") } },
            confirmButton = {
                TextButton(onClick = {
                    bulkDeleteConfirmOpen = false
                    val ids = selectedIds.toList()
                    multiSelectMode = false
                    selectedIds = emptySet()
                    launchWrite("Không thể xoá các mục đã chọn") {
                        userData.media.deleteMany(ids)
                        showMessage("Đã xoá $count mục")
                    }
                }) { Text("Xoá") }
            },
        )
    }
}

@Composable
private fun PacksManagerTab(
    packs: List<PackEntity>,
    itemsById: Map<Long, MediaItem>,
    packMembersByPack: Map<Long, List<Long>>,
    userData: UserData,
    baseUrl: String,
    previewCache: OnlinePreviewCache,
    onCreatePack: () -> Unit,
    onImportExternal: () -> Unit,
    onOpenPack: (PackEntity) -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
    onRename: (PackEntity) -> Unit,
    onDownloadAll: (PackEntity, List<MediaItem>) -> Unit,
    onDelete: (PackEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CleanChip(label = "+ Tạo bộ mới", selected = false, onClick = onCreatePack)
            Text(
                "${packs.size} bộ hiện có",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (packs.isEmpty()) {
            Surface(
                color = LocalProjectBColors.current.groupSurface,
                shape = ProjectBCornerShape,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Chưa có bộ sticker / GIF nào",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Tạo bộ thủ công để gom ảnh yêu thích, hoặc nhập trọn bộ từ Telegram, Zalo Store và tệp .zip.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onCreatePack, shape = ProjectBCornerShape) { Text("Tạo bộ") }
                        OutlinedButton(onClick = onImportExternal, shape = ProjectBCornerShape) { Text("Nhập từ link") }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(packs, key = { _, p -> p.id }) { index, pack ->
                    val memberIds = packMembersByPack[pack.id].orEmpty()
                    val members = remember(memberIds, itemsById) { memberIds.mapNotNull { itemsById[it] } }
                    val previewItems = remember(pack.coverItemId, members, itemsById) {
                        val cover = pack.coverItemId?.let { itemsById[it] }
                        buildList {
                            if (cover != null) add(cover)
                            for (m in members) {
                                if (size >= 4) break
                                if (m.id != cover?.id) add(m)
                            }
                        }
                    }
                    val totalSize = remember(members) { members.sumOf { if (it.isDownloaded) it.sizeBytes else 0L } }
                    val onlineDownloadable = remember(members) {
                        members.count { !it.isDownloaded && it.canDownloadOffline }
                    }
                    val sourceBadge = packSourceLabel(pack)

                    Surface(
                        color = LocalProjectBColors.current.groupSurface,
                        shape = ProjectBCornerShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ProjectBCornerShape)
                            .clickable(role = Role.Button) { onOpenPack(pack) },
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                PackCollageThumbnail(
                                    items = previewItems,
                                    userData = userData,
                                    baseUrl = baseUrl,
                                    previewCache = previewCache,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = pack.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                            shape = RoundedCornerShape(4.dp),
                                        ) {
                                            Text(
                                                text = sourceBadge,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                    val statsText = buildString {
                                        append("${members.size} mục")
                                        if (totalSize > 0L) append(" · ${SettingsSummaries.formatBytes(totalSize)}")
                                        if (onlineDownloadable > 0) append(" · $onlineDownloadable online")
                                    }
                                    Text(
                                        text = statsText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(
                                    AppIcons.chevronRight,
                                    contentDescription = "Mở bộ ${pack.name}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = { onMoveUp(index) },
                                    enabled = index > 0,
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(AppIcons.arrowUp, contentDescription = "Đưa bộ ${pack.name} lên", modifier = Modifier.size(15.dp))
                                }
                                IconButton(
                                    onClick = { onMoveDown(index) },
                                    enabled = index < packs.lastIndex,
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(AppIcons.arrowDown, contentDescription = "Đưa bộ ${pack.name} xuống", modifier = Modifier.size(15.dp))
                                }
                                TextButton(
                                    onClick = { onRename(pack) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                ) { Text("Đổi tên") }
                                if (onlineDownloadable > 0) {
                                    TextButton(
                                        onClick = { onDownloadAll(pack, members) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    ) { Text("Tải offline ($onlineDownloadable)") }
                                }
                                TextButton(
                                    onClick = { onDelete(pack) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                ) { Text("Xoá bộ", color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PackCollageThumbnail(
    items: List<MediaItem>,
    userData: UserData,
    baseUrl: String,
    previewCache: OnlinePreviewCache,
) {
    Box(
        modifier = Modifier
            .size(62.dp)
            .clip(ProjectBCornerShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, ProjectBCornerShape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            items.isEmpty() -> Icon(
                AppIcons.stickers,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            items.size == 1 -> {
                val first = items[0]
                LocalOrOnlineMediaPreview(
                    localFile = userData.media.fileOrNull(first),
                    baseUrl = baseUrl,
                    remoteUrl = first.previewUrl ?: first.fullUrl,
                    previewCache = previewCache,
                    sizeDp = 62.dp,
                    animate = false,
                    modifier = Modifier.fillMaxSize().padding(3.dp),
                )
            }
            else -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    for (r in 0 until 2) {
                        Row(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            for (c in 0 until 2) {
                                val entry = items.getOrNull(r * 2 + c)
                                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                                    if (entry != null) {
                                        LocalOrOnlineMediaPreview(
                                            localFile = userData.media.fileOrNull(entry),
                                            baseUrl = baseUrl,
                                            remoteUrl = entry.previewUrl ?: entry.fullUrl,
                                            previewCache = previewCache,
                                            sizeDp = 28.dp,
                                            animate = false,
                                            modifier = Modifier.fillMaxSize(),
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
}

@Composable
private fun MiniFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val ext = LocalProjectBColors.current
    Surface(
        color = if (selected) colors.primaryContainer else ext.chipSurface,
        contentColor = if (selected) colors.primary else colors.onSurfaceVariant,
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun MiniActionPill(
    icon: Painter,
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Surface(
        color = LocalProjectBColors.current.chipSurface,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(13.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
private fun PackActionBar(
    pack: PackEntity,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onlineCount: Int,
    reorderItemsMode: Boolean,
    onRename: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDownloadAll: () -> Unit,
    onToggleReorderItems: () -> Unit,
    onDeletePack: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onRename, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Đổi tên") }
        IconButton(
            onClick = onMoveUp,
            enabled = canMoveUp,
            modifier = Modifier.size(34.dp),
        ) {
            Icon(AppIcons.arrowUp, contentDescription = "Đưa bộ ${pack.name} lên", modifier = Modifier.size(16.dp))
        }
        IconButton(
            onClick = onMoveDown,
            enabled = canMoveDown,
            modifier = Modifier.size(34.dp),
        ) {
            Icon(AppIcons.arrowDown, contentDescription = "Đưa bộ ${pack.name} xuống", modifier = Modifier.size(16.dp))
        }
        CleanChip(
            label = "Sắp xếp mục",
            selected = reorderItemsMode,
            onClick = onToggleReorderItems,
        )
        if (onlineCount > 0) {
            TextButton(onClick = onDownloadAll, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text("Tải cả bộ ($onlineCount)")
            }
        }
        TextButton(onClick = onDeletePack, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Xoá bộ") }
    }
}

@Composable
private fun PackItemReorderBar(
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
) {
    Surface(
        color = LocalProjectBColors.current.groupSurface,
        shape = ProjectBCornerShape,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Chọn mục rồi đổi vị trí",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onMoveLeft, enabled = canMoveLeft, modifier = Modifier.size(34.dp)) {
                Icon(AppIcons.arrowLeft, contentDescription = "Di chuyển sang trái", modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = onMoveRight, enabled = canMoveRight, modifier = Modifier.size(34.dp)) {
                Icon(AppIcons.arrowRight, contentDescription = "Di chuyển sang phải", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun MultiSelectActionBar(
    selectedCount: Int,
    allSelected: Boolean,
    inPack: Boolean,
    hasDownloadable: Boolean,
    markFavorite: Boolean,
    onToggleSelectAll: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPack: () -> Unit,
    onRemoveFromPack: () -> Unit,
    onAddTags: () -> Unit,
    onDownloadOffline: () -> Unit,
    onDeleteSelected: () -> Unit,
    onCancel: () -> Unit,
) {
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onToggleSelectAll, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text(if (allSelected) "Bỏ chọn" else "Chọn hết")
            }
            TextButton(
                onClick = onToggleFavorite,
                enabled = selectedCount > 0,
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Text(if (markFavorite) "Thích" else "Bỏ thích")
            }
            TextButton(
                onClick = onAddToPack,
                enabled = selectedCount > 0,
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) { Text("Thêm vào bộ") }
            if (inPack) {
                TextButton(
                    onClick = onRemoveFromPack,
                    enabled = selectedCount > 0,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) { Text("Gỡ khỏi bộ") }
            }
            TextButton(
                onClick = onAddTags,
                enabled = selectedCount > 0,
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) { Text("Gắn tag") }
            if (hasDownloadable) {
                TextButton(
                    onClick = onDownloadOffline,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) { Text("Tải offline") }
            }
            TextButton(
                onClick = onDeleteSelected,
                enabled = selectedCount > 0,
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) { Text("Xoá ($selectedCount)") }
            TextButton(onClick = onCancel, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Huỷ") }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultMediaCell(
    localFile: File?,
    baseUrl: String,
    previewCache: OnlinePreviewCache,
    item: MediaItem,
    multiSelectMode: Boolean,
    selected: Boolean,
    focusedForReorder: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val label = item.name.ifBlank { if (item.kind == MediaKind.GIF) "Ảnh GIF" else "Sticker" }
    val highlighted = selected || focusedForReorder
    val borderColor = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Box(
        Modifier
            .aspectRatio(1f)
            .padding(3.dp)
            .clip(ProjectBCornerShape)
            .border(if (highlighted) 2.dp else 1.dp, borderColor, ProjectBCornerShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = "Xoá",
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        LocalOrOnlineMediaPreview(
            localFile = localFile,
            baseUrl = baseUrl,
            remoteUrl = item.previewUrl ?: item.fullUrl,
            previewCache = previewCache,
            sizeDp = CELL,
            modifier = Modifier.fillMaxSize(),
        )
        if (!item.isDownloaded) {
            BadgeIcon(AppIcons.cloud, "Lưu trực tuyến", Modifier.align(Alignment.TopStart).padding(4.dp))
        }
        if (item.kind == MediaKind.GIF) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
                    .clearAndSetSemantics {},
            ) {
                Text(
                    text = if (item.mime == "image/webp") "ĐỘNG" else "GIF",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        if (multiSelectMode) {
            BadgeIcon(
                icon = if (selected) AppIcons.check else AppIcons.circleOutline,
                description = if (selected) "Đã chọn" else "Chưa chọn",
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                highlighted = selected,
            )
        } else if (item.isFavorite) {
            BadgeIcon(AppIcons.starFilled, "Yêu thích", Modifier.align(Alignment.TopEnd).padding(4.dp), accentTint = true)
        }
    }
}

@Composable
private fun BadgeIcon(
    icon: Painter,
    description: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    accentTint: Boolean = false,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(
                if (highlighted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)
                },
            )
            .padding(3.dp),
    ) {
        Icon(
            painter = icon,
            contentDescription = description,
            tint = when {
                highlighted -> MaterialTheme.colorScheme.onPrimary
                accentTint -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(12.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MediaItemDetailDialog(
    item: MediaItem,
    localFile: File?,
    baseUrl: String,
    previewCache: OnlinePreviewCache,
    packs: List<PackEntity>,
    itemPackIds: Set<Long>,
    suggestedTags: List<String>,
    preloadedTags: List<String>?,
    activePackName: String?,
    userData: UserData,
    onToggleFavorite: () -> Unit,
    onTogglePack: (packId: Long, currentlyInPack: Boolean) -> Unit,
    onSetAsPackCover: () -> Unit,
    onSaveMeta: (name: String, tags: List<String>?) -> Unit,
    onDownloadOffline: () -> Unit,
    onRemoveLocalFile: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var nameDraft by remember(item.id) { mutableStateOf(item.name) }
    var tagsDraft by remember(item.id) { mutableStateOf(preloadedTags?.joinToString(", ").orEmpty()) }
    var tagsLoaded by remember(item.id) { mutableStateOf(preloadedTags != null) }
    var tagsDirty by remember(item.id) { mutableStateOf(false) }
    var playing by remember(item.id) { mutableStateOf(true) }

    // Khi snapshot tag chung đã sẵn sàng thì mở ô tag ngay; nếu chưa thì tải một lần từ Room để không xoá nhầm tag cũ khi bấm Lưu nhanh.
    LaunchedEffect(item.id, preloadedTags) {
        if (preloadedTags != null) {
            if (!tagsDirty && !tagsLoaded) {
                tagsDraft = preloadedTags.joinToString(", ")
            }
            tagsLoaded = true
            return@LaunchedEffect
        }
        try {
            val initial = userData.tags.observeTagsForItem(item.id).first()
            if (!tagsDirty) {
                tagsDraft = initial.joinToString(", ") { it.name }
            }
            tagsLoaded = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Không tải được tag của mục ${item.id}", e)
        }
    }

    val sourceAttribution = when (item.source) {
        MediaSource.GIPHY -> "Nguồn: Powered by GIPHY"
        MediaSource.KLIPY -> "Nguồn: Powered by KLIPY"
        else -> null
    }
    val isAnimated = item.kind == MediaKind.GIF
    val currentTagSet = remember(tagsDraft) {
        parseCommaTags(tagsDraft).mapTo(HashSet()) { it.lowercase(Locale.ROOT) }
    }
    val remainingSuggestions = remember(suggestedTags, currentTagSet) {
        suggestedTags.filter { it.lowercase(Locale.ROOT) !in currentTagSet }.take(8)
    }

    // Dùng Dialog tuỳ biến có giới hạn chiều cao + footer ghim gọn: Xoá bên trái, Đóng & Lưu bên phải, không còn khoảng trống thừa.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            val boundedMaxHeight = if (constraints.hasBoundedHeight) {
                (maxHeight * 0.88f).coerceAtLeast(240.dp)
            } else {
                640.dp
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .heightIn(max = boundedMaxHeight),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Chi tiết mục",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp),
                    )

                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(100.dp)
                                        .clip(ProjectBCornerShape)
                                        .background(LocalProjectBColors.current.groupSurface)
                                        .then(
                                            if (isAnimated) {
                                                Modifier.clickable(role = Role.Button) { playing = !playing }
                                            } else {
                                                Modifier
                                            },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    LocalOrOnlineMediaPreview(
                                        localFile = localFile,
                                        baseUrl = baseUrl,
                                        remoteUrl = item.previewUrl ?: item.fullUrl,
                                        previewCache = previewCache,
                                        sizeDp = 100.dp,
                                        animate = playing,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                // Đặt nhãn trạng thái phát dưới ô ảnh để không che phần chân sticker.
                                if (isAnimated) {
                                    Surface(
                                        color = LocalProjectBColors.current.groupSurface,
                                        shape = RoundedCornerShape(4.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable(role = Role.Button) { playing = !playing },
                                    ) {
                                        Text(
                                            if (playing) "ĐANG PHÁT" else "TẠM DỪNG",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    if (item.isDownloaded) "Đã tải về máy" else "Đánh dấu online",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                val metaLine = buildList {
                                    add(if (item.kind == MediaKind.GIF) (if (item.mime == "image/webp") "WebP động" else "GIF") else "Sticker")
                                    if (item.width > 0 && item.height > 0) add("${item.width}×${item.height}")
                                    if (item.sizeBytes > 0L) add(SettingsSummaries.formatBytes(item.sizeBytes))
                                }.joinToString(" · ")
                                Text(
                                    metaLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (item.useCount > 0) {
                                    Text(
                                        "Đã gửi ${item.useCount} lần",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (sourceAttribution != null) {
                                    Text(
                                        sourceAttribution,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                OutlinedButton(
                                    onClick = onToggleFavorite,
                                    shape = ProjectBCornerShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Icon(
                                        painter = if (item.isFavorite) AppIcons.starFilled else AppIcons.starOutline,
                                        contentDescription = null,
                                        tint = if (item.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(Modifier.size(6.dp))
                                    Text(if (item.isFavorite) "Bỏ yêu thích" else "Yêu thích")
                                }
                            }
                        }

                        OutlinedTextField(
                            value = nameDraft,
                            onValueChange = { nameDraft = it },
                            label = { Text("Tên mục") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        OutlinedTextField(
                            value = tagsDraft,
                            onValueChange = {
                                tagsDraft = it
                                tagsDirty = true
                            },
                            enabled = tagsLoaded,
                            label = { Text("Tag (ngăn cách bằng dấu phẩy)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (tagsLoaded && remainingSuggestions.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                remainingSuggestions.forEach { tag ->
                                    MiniFilterPill(
                                        label = "+ #$tag",
                                        selected = false,
                                        onClick = {
                                            val prefix = tagsDraft.trim().trimEnd(',')
                                            tagsDraft = if (prefix.isEmpty()) tag else "$prefix, $tag"
                                            tagsDirty = true
                                        },
                                    )
                                }
                            }
                        }

                        Text("Thuộc bộ", style = MaterialTheme.typography.labelLarge)
                        if (packs.isEmpty()) {
                            Text(
                                "Chưa có bộ nào. Dùng nút «+ Tạo bộ» để tạo bộ mới.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                packs.forEach { pack ->
                                    val inPack = pack.id in itemPackIds
                                    CleanChip(
                                        label = pack.name,
                                        selected = inPack,
                                        onClick = { onTogglePack(pack.id, inPack) },
                                    )
                                }
                            }
                        }

                        if (activePackName != null) {
                            OutlinedButton(
                                onClick = onSetAsPackCover,
                                shape = ProjectBCornerShape,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Đặt làm ảnh bìa «$activePackName»")
                            }
                        }
                        if (!item.isDownloaded && item.canDownloadOffline) {
                            Button(
                                onClick = onDownloadOffline,
                                shape = ProjectBCornerShape,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Tải về máy")
                            }
                        }
                        if (item.isDownloaded && item.source == MediaSource.SERVER && !item.fullUrl.isNullOrEmpty()) {
                            OutlinedButton(
                                onClick = onRemoveLocalFile,
                                shape = ProjectBCornerShape,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Xoá file (giữ đánh dấu)")
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = onDelete) {
                            Text("Xoá", color = MaterialTheme.colorScheme.error)
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = onDismiss) { Text("Đóng") }
                        Spacer(Modifier.size(4.dp))
                        Button(
                            onClick = {
                                val updatedTags = if (tagsLoaded && tagsDirty) parseCommaTags(tagsDraft) else null
                                onSaveMeta(nameDraft, updatedTags)
                            },
                        ) { Text("Lưu") }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeletePackDialog(
    pack: PackEntity,
    userData: UserData,
    onDismiss: () -> Unit,
    onConfirm: (deleteExclusiveItems: Boolean) -> Unit,
) {
    var exclusiveCount by remember(pack.id) { mutableIntStateOf(0) }
    var deleteExclusive by remember(pack.id) { mutableStateOf(false) }

    LaunchedEffect(pack.id) {
        exclusiveCount = try {
            userData.packs.listExclusiveItemIds(pack.id).size
        } catch (_: Exception) {
            0
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Xoá bộ «${pack.name}»?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Mặc định các sticker và GIF trong bộ vẫn được giữ lại trong kho của bạn.")
                if (exclusiveCount > 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ProjectBCornerShape)
                            .clickable(role = Role.Checkbox) { deleteExclusive = !deleteExclusive }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Checkbox(checked = deleteExclusive, onCheckedChange = null)
                        Text(
                            "Xoá luôn $exclusiveCount mục chỉ thuộc bộ này",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
        confirmButton = {
            TextButton(onClick = { onConfirm(deleteExclusive) }) { Text("Xoá bộ") }
        },
    )
}

@Composable
private fun PackNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    val clean = name.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 420.dp),
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Tên bộ") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
        confirmButton = {
            TextButton(enabled = clean.isNotEmpty(), onClick = { onConfirm(clean) }) { Text(confirmLabel) }
        },
    )
}

@Composable
private fun BulkPackPickerDialog(
    packs: List<PackEntity>,
    onDismiss: () -> Unit,
    onPickPack: (PackEntity) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chọn bộ để thêm") },
        text = {
            if (packs.isEmpty()) {
                Text("Chưa có bộ nào. Hãy tạo bộ mới trước.")
            } else {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    packs.forEach { pack ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { onPickPack(pack) }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                        ) {
                            Text(pack.name, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BulkTagDialog(
    suggestedTags: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit,
) {
    var rawTags by remember { mutableStateOf("") }
    val parsed = parseCommaTags(rawTags)
    val currentSet = remember(rawTags) { parsed.mapTo(HashSet()) { it.lowercase(Locale.ROOT) } }
    val suggestions = remember(suggestedTags, currentSet) {
        suggestedTags.filter { it.lowercase(Locale.ROOT) !in currentSet }.take(8)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 420.dp),
        title = { Text("Gắn tag cho các mục đã chọn") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = rawTags,
                    onValueChange = { rawTags = it },
                    label = { Text("Tag (ngăn cách bằng dấu phẩy)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (suggestions.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        suggestions.forEach { tag ->
                            MiniFilterPill(
                                label = "+ #$tag",
                                selected = false,
                                onClick = {
                                    val prefix = rawTags.trim().trimEnd(',')
                                    rawTags = if (prefix.isEmpty()) tag else "$prefix, $tag"
                                },
                            )
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
        confirmButton = {
            TextButton(enabled = parsed.isNotEmpty(), onClick = { onConfirm(parsed) }) { Text("Gắn tag") }
        },
    )
}
