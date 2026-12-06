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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import java.io.IOException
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

private const val TAG = "StickerScreen"
private const val MAX_PICK = 30
private val CELL = 96.dp

private const val FILTER_ALL = "all"
private const val FILTER_FAVORITES = "favorites"
private const val FILTER_DOWNLOADED = "downloaded"
private const val FILTER_ONLINE = "online"
private const val FILTER_PACK_PREFIX = "pack:"

private fun packFilterKey(packId: Long): String = "$FILTER_PACK_PREFIX$packId"

private fun selectedPackIdOf(filterKey: String): Long? =
    filterKey.removePrefix(FILTER_PACK_PREFIX).takeIf { filterKey.startsWith(FILTER_PACK_PREFIX) }?.toLongOrNull()

private fun parseCommaTags(raw: String): List<String> =
    raw.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }

/** Màn hình Kho của tôi: nhập từ máy, lọc/tìm theo tên & tag, quản lý bộ, chọn nhiều và chi tiết từng mục. */
@Composable
fun StickerScreen(
    userData: UserData,
    importer: MediaImporter,
    settings: KeyboardSettings,
    previewCache: OnlinePreviewCache,
    downloadScheduler: DownloadScheduler,
    onOpenStorage: () -> Unit,
    onBack: () -> Unit,
) {
    val allItems by userData.media.items.collectAsState(initial = emptyList())
    val packs by userData.packs.packs.collectAsState(initial = emptyList())
    val memberships by userData.packs.observeAllMemberships().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var importing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeFilter by rememberSaveable { mutableStateOf(FILTER_ALL) }
    var multiSelectMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var reorderItemsMode by remember { mutableStateOf(false) }
    var focusedReorderItemId by remember { mutableStateOf<Long?>(null) }

    var pendingDelete by remember { mutableStateOf<MediaItem?>(null) }
    var detailItemId by remember { mutableStateOf<Long?>(null) }
    var createPackOpen by remember { mutableStateOf(false) }
    var renamingPack by remember { mutableStateOf<PackEntity?>(null) }
    var deletingPack by remember { mutableStateOf<PackEntity?>(null) }
    var bulkPackDialogOpen by remember { mutableStateOf(false) }
    var bulkTagDialogOpen by remember { mutableStateOf(false) }
    var bulkDeleteConfirmOpen by remember { mutableStateOf(false) }

    val selectedPackId = selectedPackIdOf(activeFilter)
    val selectedPack = packs.firstOrNull { it.id == selectedPackId }

    // Khi bộ đang chọn bị xoá từ nơi khác, tự quay về bộ lọc Tất cả.
    LaunchedEffect(selectedPackId, packs) {
        if (selectedPackId != null && packs.none { it.id == selectedPackId }) {
            activeFilter = FILTER_ALL
            reorderItemsMode = false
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

    val visibleItems = remember(baseItems, packItems, activeFilter, searchQuery) {
        when {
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

    SubScreen(
        title = "Kho của tôi",
        onBack = onBack,
        scrollable = false,
        snackbarHost = snackbar,
        actions = {
            TextButton(onClick = {
                multiSelectMode = !multiSelectMode
                if (!multiSelectMode) selectedIds = emptySet() else reorderItemsMode = false
            }) { Text(if (multiSelectMode) "Xong" else "Chọn nhiều") }
            TextButton(onClick = onOpenStorage) { Text("Dung lượng") }
        },
        bottomBar = {
            // Đặt thanh thao tác chọn nhiều vào bottomBar của Scaffold để snackbar tự đẩy lên trên, không che nút.
            if (multiSelectMode) {
                MultiSelectActionBar(
                    selectedCount = selectedIds.size,
                    onAddToPack = { bulkPackDialogOpen = true },
                    onAddTags = { bulkTagDialogOpen = true },
                    onDeleteSelected = { bulkDeleteConfirmOpen = true },
                    onCancel = {
                        multiSelectMode = false
                        selectedIds = emptySet()
                    },
                )
            }
        },
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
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
            ) { Text("Nhập từ máy") }
            if (importing) CircularProgressIndicator(Modifier.size(24.dp))
        }
        result?.let { Text(it, Modifier.padding(horizontal = 16.dp, vertical = 2.dp), style = MaterialTheme.typography.bodySmall) }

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
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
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

        if (selectedPack != null) {
            val packIndex = packs.indexOfFirst { it.id == selectedPack.id }
            PackActionBar(
                pack = selectedPack,
                canMoveUp = packIndex > 0,
                canMoveDown = packIndex in 0 until packs.lastIndex,
                reorderItemsMode = reorderItemsMode,
                onRename = { renamingPack = selectedPack },
                onMoveUp = {
                    if (packIndex > 0) {
                        val reordered = packs.map { it.id }.toMutableList().apply {
                            val id = removeAt(packIndex)
                            add(packIndex - 1, id)
                        }
                        launchWrite("Không thể đổi thứ tự bộ") { userData.packs.reorderPacks(reordered) }
                    }
                },
                onMoveDown = {
                    if (packIndex in 0 until packs.lastIndex) {
                        val reordered = packs.map { it.id }.toMutableList().apply {
                            val id = removeAt(packIndex)
                            add(packIndex + 1, id)
                        }
                        launchWrite("Không thể đổi thứ tự bộ") { userData.packs.reorderPacks(reordered) }
                    }
                },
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
            Text("Chưa có mục nào.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
        } else if (visibleItems.isEmpty()) {
            Text("Không có mục nào khớp bộ lọc.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(CELL),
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
        MediaItemDetailDialog(
            item = detailItem,
            localFile = userData.media.fileOrNull(detailItem),
            baseUrl = settings.serverBaseUrl,
            previewCache = previewCache,
            packs = packs,
            itemPackIds = itemPackIds,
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
        AlertDialog(
            onDismissRequest = { deletingPack = null },
            title = { Text("Xoá bộ «${pack.name}»?") },
            text = { Text("Các sticker và GIF trong bộ vẫn được giữ lại trong kho của bạn.") },
            dismissButton = { TextButton(onClick = { deletingPack = null }) { Text("Huỷ") } },
            confirmButton = {
                TextButton(onClick = {
                    deletingPack = null
                    activeFilter = FILTER_ALL
                    reorderItemsMode = false
                    launchWrite("Không thể xoá bộ") {
                        userData.packs.deletePack(pack.id)
                        showMessage("Đã xoá bộ «${pack.name}»")
                    }
                }) { Text("Xoá bộ") }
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
private fun PackActionBar(
    pack: PackEntity,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    reorderItemsMode: Boolean,
    onRename: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleReorderItems: () -> Unit,
    onDeletePack: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onRename) { Text("Đổi tên") }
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
        TextButton(onClick = onDeletePack) { Text("Xoá bộ") }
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
    onAddToPack: () -> Unit,
    onAddTags: () -> Unit,
    onDeleteSelected: () -> Unit,
    onCancel: () -> Unit,
) {
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onAddToPack, enabled = selectedCount > 0) { Text("Thêm vào bộ") }
            TextButton(onClick = onAddTags, enabled = selectedCount > 0) { Text("Gắn tag") }
            TextButton(onClick = onDeleteSelected, enabled = selectedCount > 0) { Text("Xoá ($selectedCount)") }
            TextButton(onClick = onCancel) { Text("Huỷ") }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultMediaCell(
    localFile: java.io.File?,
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
            .padding(4.dp)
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
    localFile: java.io.File?,
    baseUrl: String,
    previewCache: OnlinePreviewCache,
    packs: List<PackEntity>,
    itemPackIds: Set<Long>,
    userData: UserData,
    onToggleFavorite: () -> Unit,
    onTogglePack: (packId: Long, currentlyInPack: Boolean) -> Unit,
    onSaveMeta: (name: String, tags: List<String>?) -> Unit,
    onDownloadOffline: () -> Unit,
    onRemoveLocalFile: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var nameDraft by remember(item.id) { mutableStateOf(item.name) }
    var tagsDraft by remember(item.id) { mutableStateOf("") }
    var tagsLoaded by remember(item.id) { mutableStateOf(false) }
    var tagsDirty by remember(item.id) { mutableStateOf(false) }

    // Tải tag ban đầu một lần và chỉ mở ô tag sau khi tải xong để thao tác bấm Lưu nhanh không xoá nhầm tag cũ.
    LaunchedEffect(item.id) {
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

    AlertDialog(
        onDismissRequest = onDismiss,
        // Tắt bề rộng mặc định của nền tảng để tránh vòng lặp đo kích thước với OutlinedTextField trong Compose/Robolectric.
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 420.dp),
        title = { Text("Chi tiết mục") },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LocalOrOnlineMediaPreview(
                        localFile = localFile,
                        baseUrl = baseUrl,
                        remoteUrl = item.previewUrl ?: item.fullUrl,
                        previewCache = previewCache,
                        sizeDp = 72.dp,
                        modifier = Modifier.size(72.dp).clip(ProjectBCornerShape),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            if (item.isDownloaded) "Đã tải về máy" else "Đánh dấu online",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (item.sizeBytes > 0L) {
                            Text(
                                SettingsSummaries.formatBytes(item.sizeBytes),
                                style = MaterialTheme.typography.bodySmall,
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

                Spacer(Modifier.height(6.dp))

                if (!item.isDownloaded && item.canDownloadOffline) {
                    Button(onClick = onDownloadOffline, modifier = Modifier.fillMaxWidth()) {
                        Text("Tải về máy")
                    }
                }
                if (item.isDownloaded && item.source == MediaSource.SERVER && !item.fullUrl.isNullOrEmpty()) {
                    OutlinedButton(onClick = onRemoveLocalFile, modifier = Modifier.fillMaxWidth()) {
                        Text("Xoá file (giữ đánh dấu)")
                    }
                }
                TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                    Text("Xoá", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Đóng") } },
        confirmButton = {
            TextButton(onClick = {
                val updatedTags = if (tagsLoaded && tagsDirty) parseCommaTags(tagsDraft) else null
                onSaveMeta(nameDraft, updatedTags)
            }) { Text("Lưu") }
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

@Composable
private fun BulkTagDialog(
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit,
) {
    var rawTags by remember { mutableStateOf("") }
    val parsed = parseCommaTags(rawTags)

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 420.dp),
        title = { Text("Gắn tag cho các mục đã chọn") },
        text = {
            OutlinedTextField(
                value = rawTags,
                onValueChange = { rawTags = it },
                label = { Text("Tag (ngăn cách bằng dấu phẩy)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } },
        confirmButton = {
            TextButton(enabled = parsed.isNotEmpty(), onClick = { onConfirm(parsed) }) { Text("Gắn tag") }
        },
    )
}
