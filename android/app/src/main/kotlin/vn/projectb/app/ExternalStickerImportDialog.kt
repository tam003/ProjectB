package vn.projectb.app

import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import vn.projectb.data.MediaImporter
import vn.projectb.data.PackEntity
import vn.projectb.data.PackSource
import vn.projectb.data.UserData
import vn.projectb.keyboard.media.OnlinePreviewCache
import vn.projectb.network.CatalogResult
import vn.projectb.network.DownloadResult
import vn.projectb.network.KeyboardApiClient
import vn.projectb.network.RemoteExternalStickerPack
import vn.projectb.network.RemoteZaloCatalogPack

private const val IMPORT_DIALOG_TAG = "StickerImportDialog"
private const val IMPORT_TAB_TELEGRAM = 0
private const val IMPORT_TAB_ZALO = 1
private const val IMPORT_TAB_ZIP = 2

internal fun packSourceLabel(pack: PackEntity): String {
    val slug = pack.serverSlug.orEmpty()
    return when {
        slug.startsWith("tg:") -> "Telegram"
        slug.startsWith("zalo:") -> "Zalo"
        slug.startsWith("zip:") -> "ZIP"
        pack.source == PackSource.SERVER -> "Cửa hàng"
        else -> "Tự tạo"
    }
}

private val EMBEDDED_SCHEME_URL_REGEX = Regex("""(?:https?://|tg://)[^\s"'<>]+""", RegexOption.IGNORE_CASE)
private val EMBEDDED_HOST_URL_REGEX = Regex(
    """(?:www\.)?(?:t\.me|telegram\.me|telegram\.dog|stickers?\.zaloapp\.com)/[^\s"'<>]+""",
    RegexOption.IGNORE_CASE,
)
private val TRAILING_URL_PUNCTUATION = charArrayOf('.', ',', ';', '!', '?', ')', '>', ']')
private val ZALO_NUMERIC_CID_REGEX = Regex("""^\d{1,16}$""")
private val ZALO_HEX_CID_REGEX = Regex("""^[0-9a-fA-F]{16,40}$""")

/** Phân biệt ô nhập tab Zalo là link/mã `cid` trực tiếp hay từ khoá tìm kiếm bằng văn bản. */
internal fun isDirectZaloPackInput(raw: String): Boolean {
    val clean = raw.trim().trim('<', '>', '"', '\'').trim()
    if (clean.isEmpty()) return false
    if (
        clean.contains("://") ||
        clean.startsWith("zalo:", ignoreCase = true) ||
        clean.startsWith("telegram:", ignoreCase = true) ||
        clean.startsWith("tg:", ignoreCase = true) ||
        clean.contains("zaloapp.com/", ignoreCase = true) ||
        clean.contains("t.me/", ignoreCase = true) ||
        clean.contains("telegram.me/", ignoreCase = true) ||
        clean.contains("telegram.dog/", ignoreCase = true)
    ) {
        return true
    }
    if (clean.any { it.isWhitespace() }) {
        return EMBEDDED_SCHEME_URL_REGEX.containsMatchIn(clean) ||
            EMBEDDED_HOST_URL_REGEX.containsMatchIn(clean)
    }
    return ZALO_NUMERIC_CID_REGEX.matches(clean) || ZALO_HEX_CID_REGEX.matches(clean)
}

/** Gắn `&preview=1` cho ảnh xem trước trong lưới để tải bản tĩnh nhẹ, còn khi bấm Nhập vẫn tải bản WebP động gốc. */
internal fun previewAssetUrl(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty() || !trimmed.contains("/api/keyboard/v1/stickers/asset")) return trimmed
    if (trimmed.contains("preview=1") || trimmed.contains("preview=true")) return trimmed
    return if (trimmed.contains('?')) "$trimmed&preview=1" else "$trimmed?preview=1"
}

internal fun normalizeExternalStickerInput(raw: String, tab: Int): String {
    val trimmed = raw.trim().trim('<', '>', '"', '\'').trim()
    if (trimmed.isEmpty()) return ""
    val clean = if (trimmed.any { it.isWhitespace() }) {
        val extracted = EMBEDDED_SCHEME_URL_REGEX.find(trimmed)?.value
            ?: EMBEDDED_HOST_URL_REGEX.find(trimmed)?.value
        extracted?.trimEnd(*TRAILING_URL_PUNCTUATION) ?: trimmed
    } else {
        trimmed
    }
    if (clean.contains("://") || clean.startsWith("telegram:", true) || clean.startsWith("tg:", true) || clean.startsWith("zalo:", true)) {
        return clean
    }
    if (
        clean.contains("t.me/", true) ||
        clean.contains("telegram.me/", true) ||
        clean.contains("telegram.dog/", true) ||
        clean.contains("zaloapp.com/", true)
    ) {
        return "https://$clean"
    }
    return when (tab) {
        IMPORT_TAB_TELEGRAM -> "https://t.me/addstickers/$clean"
        IMPORT_TAB_ZALO -> "zalo:$clean"
        else -> clean
    }
}

private fun importedPackSlug(pack: RemoteExternalStickerPack): String =
    when (pack.provider.lowercase()) {
        "telegram" -> "tg:${pack.sourceId}"
        "zalo" -> "zalo:${pack.sourceId}"
        else -> "${pack.provider}:${pack.sourceId}"
    }

/** Hộp thoại nhập trọn bộ sticker từ link Telegram, Zalo Store (qua máy chủ `tam003`) hoặc tệp `.zip` / `.wastickers` offline. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExternalStickerImportDialog(
    baseUrl: String,
    apiClient: KeyboardApiClient?,
    previewCache: OnlinePreviewCache,
    importer: MediaImporter,
    userData: UserData,
    onPickZip: () -> Unit,
    onImported: (packId: Long, summary: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableIntStateOf(IMPORT_TAB_TELEGRAM) }
    var urlInput by remember { mutableStateOf("") }
    var resolving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<RemoteExternalStickerPack?>(null) }
    var selectedItemIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var packNameDraft by remember { mutableStateOf("") }
    var tagsDraft by remember { mutableStateOf("") }

    var downloading by remember { mutableStateOf(false) }
    var downloadDone by remember { mutableIntStateOf(0) }
    var downloadTotal by remember { mutableIntStateOf(0) }

    var batchNotice by remember { mutableStateOf<String?>(null) }
    var lastImportedPackId by remember { mutableStateOf<Long?>(null) }
    var lastImportedPackName by remember { mutableStateOf("") }
    var totalBatchAdded by remember { mutableIntStateOf(0) }
    var totalBatchDup by remember { mutableIntStateOf(0) }
    var totalBatchFailed by remember { mutableIntStateOf(0) }

    var zaloSection by remember { mutableStateOf("hot") }
    var zaloCatalogItems by remember { mutableStateOf<List<RemoteZaloCatalogPack>>(emptyList()) }
    var zaloCatalogTotal by remember { mutableIntStateOf(0) }
    var zaloCatalogLoaded by remember { mutableStateOf(false) }
    var zaloCatalogLoading by remember { mutableStateOf(false) }
    var zaloSearchSeq by remember { mutableIntStateOf(0) }

    val busy = resolving || downloading
    val isZaloTextQuery = activeTab == IMPORT_TAB_ZALO && urlInput.isNotBlank() && !isDirectZaloPackInput(urlInput)

    fun formatBatchSummary(packName: String, added: Int, duplicates: Int, failed: Int): String {
        val parts = buildList {
            if (added > 0) add("thêm mới $added")
            if (duplicates > 0) add("trùng $duplicates")
            if (failed > 0) add("lỗi $failed")
        }
        return "Đã nhập bộ «$packName» (${parts.joinToString(", ")})"
    }

    fun finishOrDismiss() {
        val importedId = lastImportedPackId
        if (importedId != null) {
            onImported(
                importedId,
                formatBatchSummary(lastImportedPackName, totalBatchAdded, totalBatchDup, totalBatchFailed),
            )
        } else {
            onDismiss()
        }
    }

    fun resetPreview() {
        preview = null
        selectedItemIds = emptySet()
        errorMessage = null
        batchNotice = null
        lastImportedPackId = null
        lastImportedPackName = ""
        totalBatchAdded = 0
        totalBatchDup = 0
        totalBatchFailed = 0
    }

    suspend fun runZaloCatalogQuery(query: String, section: String, showErrors: Boolean) {
        val client = apiClient
        if (client == null) {
            if (showErrors) {
                errorMessage = "Chưa có kết nối máy chủ để tìm Zalo Store. Hãy dùng tab ZIP để nhập offline."
            }
            return
        }
        val reqId = ++zaloSearchSeq
        zaloCatalogLoading = true
        if (showErrors) errorMessage = null
        try {
            val res = client.searchZaloStickerCatalog(
                baseUrl = baseUrl,
                query = query,
                section = if (query.isNotEmpty()) "all" else section,
                limit = if (query.isNotEmpty()) 30 else 24,
            )
            if (reqId != zaloSearchSeq) return
            when (res) {
                is CatalogResult.Fresh -> {
                    zaloCatalogItems = res.data.items
                    zaloCatalogTotal = res.data.total
                    zaloCatalogLoaded = true
                }
                is CatalogResult.CachedOffline -> {
                    zaloCatalogItems = res.data.items
                    zaloCatalogTotal = res.data.total
                    zaloCatalogLoaded = true
                }
                is CatalogResult.Error -> {
                    if (showErrors) {
                        errorMessage = res.message
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (reqId == zaloSearchSeq && showErrors) {
                Log.w(IMPORT_DIALOG_TAG, "Lỗi tìm danh mục Zalo Store", e)
                errorMessage = "Không tìm được bộ sticker trên Zalo Store. Kiểm tra lại mạng."
            }
        } finally {
            if (reqId == zaloSearchSeq) {
                zaloCatalogLoading = false
            }
        }
    }

    LaunchedEffect(activeTab, urlInput, zaloSection, preview) {
        if (activeTab != IMPORT_TAB_ZALO || preview != null || apiClient == null) return@LaunchedEffect
        val trimmed = urlInput.trim()
        if (trimmed.isNotEmpty() && isDirectZaloPackInput(trimmed)) return@LaunchedEffect
        if (trimmed.isNotEmpty()) {
            delay(280)
        }
        runZaloCatalogQuery(query = trimmed, section = zaloSection, showErrors = false)
    }

    fun pasteFromClipboard() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val text = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
        if (!text.isNullOrEmpty()) {
            urlInput = text
            errorMessage = null
        } else {
            errorMessage = "Bộ nhớ tạm chưa có đường dẫn nào."
        }
    }

    suspend fun fetchPackPage(
        client: KeyboardApiClient,
        normalized: String,
        offset: Int,
        preserveMeta: Boolean,
    ) {
        resolving = true
        errorMessage = null
        if (!preserveMeta) {
            preview = null
            batchNotice = null
            lastImportedPackId = null
            lastImportedPackName = ""
            totalBatchAdded = 0
            totalBatchDup = 0
            totalBatchFailed = 0
        }
        try {
            when (val res = client.resolveExternalStickerPack(baseUrl, normalized, offset = offset)) {
                is CatalogResult.Fresh -> {
                    val pack = res.data
                    preview = pack
                    selectedItemIds = pack.items.mapTo(LinkedHashSet()) { it.id }
                    if (!preserveMeta || packNameDraft.isBlank()) {
                        packNameDraft = pack.title
                    }
                    if (!preserveMeta) {
                        tagsDraft = if (pack.provider == "telegram") "telegram" else "zalo"
                    }
                }
                is CatalogResult.CachedOffline -> {
                    val pack = res.data
                    preview = pack
                    selectedItemIds = pack.items.mapTo(LinkedHashSet()) { it.id }
                    if (!preserveMeta || packNameDraft.isBlank()) {
                        packNameDraft = pack.title
                    }
                    if (!preserveMeta) {
                        tagsDraft = if (pack.provider == "telegram") "telegram" else "zalo"
                    }
                }
                is CatalogResult.Error -> {
                    errorMessage = res.message
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(IMPORT_DIALOG_TAG, "Lỗi phân giải link sticker", e)
            errorMessage = "Không thể phân giải bộ sticker. Hãy kiểm tra kết nối mạng."
        } finally {
            resolving = false
        }
    }

    fun resolvePack(
        explicitInput: String = urlInput,
        offset: Int = 0,
        preserveMeta: Boolean = false,
    ) {
        val client = apiClient
        if (client == null) {
            errorMessage = "Chưa có kết nối máy chủ để phân giải link. Hãy dùng tab ZIP để nhập offline."
            return
        }
        val normalized = normalizeExternalStickerInput(explicitInput, activeTab)
        if (normalized.isEmpty()) {
            errorMessage = "Hãy nhập đường dẫn hoặc mã bộ sticker."
            return
        }
        scope.launch {
            fetchPackPage(client, normalized, offset = offset, preserveMeta = preserveMeta)
        }
    }

    fun submitInputAction() {
        if (busy || urlInput.isBlank()) return
        if (isZaloTextQuery) {
            val q = urlInput.trim()
            scope.launch { runZaloCatalogQuery(query = q, section = "all", showErrors = true) }
        } else {
            resolvePack()
        }
    }

    fun downloadSelectedPack() {
        val client = apiClient ?: return
        val currentPreview = preview ?: return
        val chosen = currentPreview.items.filter { it.id in selectedItemIds }
        if (chosen.isEmpty()) return

        downloading = true
        downloadDone = 0
        downloadTotal = chosen.size
        errorMessage = null

        scope.launch {
            val tempDir = File(context.cacheDir, "ext-sticker-dl").apply { mkdirs() }
            val importedIds = ArrayList<Long>(chosen.size)
            val seenIds = HashSet<Long>()
            var added = 0
            var duplicates = 0
            var failed = 0

            try {
                for (item in chosen) {
                    val tempFile = File.createTempFile("ext-", ".bin", tempDir)
                    try {
                        val dl = client.downloadVerifiedFile(
                            baseUrl = baseUrl,
                            rawUrl = item.assetUrl,
                            target = tempFile,
                            expectedSha256 = null,
                            maxBytes = MediaImporter.MAX_ANIMATED_BYTES,
                        )
                        if (dl is DownloadResult.Success) {
                            when (val imported = importer.importFile(tempFile, suggestedName = item.label)) {
                                is MediaImporter.SingleImportResult.Added -> {
                                    added++
                                    if (seenIds.add(imported.id)) importedIds.add(imported.id)
                                }
                                is MediaImporter.SingleImportResult.Duplicate -> {
                                    duplicates++
                                    if (imported.existingId > 0L && seenIds.add(imported.existingId)) {
                                        importedIds.add(imported.existingId)
                                    }
                                }
                                MediaImporter.SingleImportResult.TooLarge,
                                MediaImporter.SingleImportResult.Unreadable,
                                -> failed++
                            }
                        } else {
                            failed++
                        }
                    } finally {
                        tempFile.delete()
                    }
                    downloadDone++
                }

                if (importedIds.isEmpty()) {
                    errorMessage = "Không tải được sticker hợp lệ nào (lỗi $failed/${chosen.size})."
                    return@launch
                }

                val targetName = packNameDraft.trim().ifEmpty { currentPreview.title }
                val slug = importedPackSlug(currentPreview)
                val packId = userData.packs.upsertImportedPack(
                    slug = slug,
                    name = targetName,
                    coverItemId = importedIds.firstOrNull(),
                )
                userData.packs.addItemsToPack(packId, importedIds)

                val parsedTags = tagsDraft.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
                if (parsedTags.isNotEmpty()) {
                    userData.tags.addTagsToItems(importedIds, parsedTags)
                }

                val batchParts = buildList {
                    if (added > 0) add("thêm mới $added")
                    if (duplicates > 0) add("trùng $duplicates")
                    if (failed > 0) add("lỗi $failed")
                }
                lastImportedPackId = packId
                lastImportedPackName = targetName
                totalBatchAdded += added
                totalBatchDup += duplicates
                totalBatchFailed += failed

                val nextOff = currentPreview.nextOffset
                    ?: if (currentPreview.hasMore) currentPreview.offset + currentPreview.items.size else null
                if (currentPreview.hasMore && nextOff != null) {
                    val rangeStart = currentPreview.offset + 1
                    val rangeEnd = currentPreview.offset + currentPreview.items.size
                    batchNotice = "Đã nhập mục $rangeStart–$rangeEnd (${batchParts.joinToString(", ")}). Đang mở đợt tiếp theo…"
                    downloading = false
                    val nextTarget = normalizeExternalStickerInput(
                        currentPreview.canonicalUrl.ifBlank { urlInput },
                        activeTab,
                    )
                    if (nextTarget.isNotEmpty()) {
                        fetchPackPage(client, nextTarget, offset = nextOff, preserveMeta = true)
                    }
                } else {
                    val summary = formatBatchSummary(targetName, totalBatchAdded, totalBatchDup, totalBatchFailed)
                    onImported(packId, summary)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(IMPORT_DIALOG_TAG, "Lỗi tải bộ sticker ngoài", e)
                errorMessage = "Không lưu được bộ sticker vào kho. Kiểm tra dung lượng bộ nhớ."
            } finally {
                downloading = false
            }
        }
    }

    // Dùng Dialog tuỳ biến có header & footer ghim cố định để nút Nhập (N)/Đóng không bao giờ bị cắt khi bộ có nhiều sticker.
    Dialog(
        onDismissRequest = { if (!downloading) finishOrDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 14.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            val boundedMaxHeight = if (constraints.hasBoundedHeight) {
                (maxHeight * 0.86f).coerceAtLeast(240.dp)
            } else {
                640.dp
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .heightIn(max = boundedMaxHeight),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header ghim cố định: tiêu đề + tab nguồn.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Nhập bộ sticker",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CleanChip(
                                label = "Telegram",
                                selected = activeTab == IMPORT_TAB_TELEGRAM,
                                enabled = !busy,
                                onClick = {
                                    if (activeTab != IMPORT_TAB_TELEGRAM) {
                                        activeTab = IMPORT_TAB_TELEGRAM
                                        resetPreview()
                                    }
                                },
                            )
                            CleanChip(
                                label = "Zalo Store",
                                selected = activeTab == IMPORT_TAB_ZALO,
                                enabled = !busy,
                                onClick = {
                                    if (activeTab != IMPORT_TAB_ZALO) {
                                        activeTab = IMPORT_TAB_ZALO
                                        resetPreview()
                                    }
                                },
                            )
                            CleanChip(
                                label = "Gói ZIP",
                                selected = activeTab == IMPORT_TAB_ZIP,
                                enabled = !busy,
                                onClick = {
                                    if (activeTab != IMPORT_TAB_ZIP) {
                                        activeTab = IMPORT_TAB_ZIP
                                        resetPreview()
                                    }
                                },
                            )
                        }
                    }

                    // Thân cuộn dọc tự giới hạn chiều cao bằng weight(1f, fill = false).
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (activeTab == IMPORT_TAB_ZIP) {
                            Surface(
                                color = LocalProjectBColors.current.groupSurface,
                                shape = ProjectBCornerShape,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        "Nhập gói .zip / .wastickers ngoại tuyến",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        "Hỗ trợ tệp nén chứa ảnh .webp, .png, .jpg, .gif (tối đa ${MediaImporter.MAX_ZIP_ENTRIES} ảnh, 64 MB). Tự động tạo thành một bộ mới trong kho và không cần mạng.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Button(
                                        onClick = {
                                            onDismiss()
                                            onPickZip()
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text("Chọn tệp .zip / .wastickers")
                                    }
                                }
                            }
                        } else {
                            // Ẩn đoạn hướng dẫn dài sau khi đã có xem trước để ưu tiên không gian cho lưới sticker.
                            if (preview == null) {
                                val hint = if (activeTab == IMPORT_TAB_TELEGRAM) {
                                    "Dán link như https://t.me/addstickers/yabo66, tg://addstickers?set=yabo66 hoặc tên ngắn (yabo66). Video .webm tự đổi sang WebP động; .tgs lấy ảnh tĩnh thu nhỏ."
                                } else {
                                    "Gõ tên bộ (hỗ trợ không dấu) để tìm như web store, hoặc dán link Zalo Store (?cid=...). Bộ động tự động giữ animation WebP khi nhập."
                                }
                                Text(
                                    hint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            OutlinedTextField(
                                value = urlInput,
                                onValueChange = {
                                    urlInput = it
                                    errorMessage = null
                                },
                                enabled = !busy,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    imeAction = if (isZaloTextQuery) ImeAction.Search else ImeAction.Go,
                                ),
                                keyboardActions = KeyboardActions(
                                    onSearch = { submitInputAction() },
                                    onGo = { submitInputAction() },
                                ),
                                label = {
                                    Text(
                                        if (activeTab == IMPORT_TAB_TELEGRAM) "Link Telegram hoặc tên bộ"
                                        else "Tìm tên, link Zalo hoặc mã cid",
                                    )
                                },
                                placeholder = {
                                    Text(
                                        if (activeTab == IMPORT_TAB_TELEGRAM) "https://t.me/addstickers/yabo66"
                                        else "VD: zapy, mèo, hoặc dán link cid…",
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedButton(
                                    onClick = ::pasteFromClipboard,
                                    enabled = !busy,
                                    shape = ProjectBCornerShape,
                                ) { Text("Dán link") }
                                Button(
                                    onClick = ::submitInputAction,
                                    enabled = !busy && urlInput.isNotBlank(),
                                    shape = ProjectBCornerShape,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    if (resolving) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                        Spacer(Modifier.size(8.dp))
                                        Text("Đang kiểm tra…")
                                    } else if (isZaloTextQuery && zaloCatalogLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                        Spacer(Modifier.size(8.dp))
                                        Text("Đang tìm…")
                                    } else {
                                        Text(if (isZaloTextQuery) "Tìm bộ" else "Kiểm tra bộ")
                                    }
                                }
                            }

                            errorMessage?.let { err ->
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                                    shape = ProjectBCornerShape,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Icon(
                                            AppIcons.warning,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(16.dp).padding(top = 1.dp),
                                        )
                                        Text(
                                            err,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                    }
                                }
                            }

                            // Danh mục duyệt & kết quả tìm kiếm trực tiếp Zalo Store (ẩn khi đã chọn 1 bộ để xem chi tiết).
                            if (activeTab == IMPORT_TAB_ZALO && preview == null && !isDirectZaloPackInput(urlInput)) {
                                if (urlInput.isBlank()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        listOf(
                                            "hot" to "Nổi bật",
                                            "popular" to "Phổ biến",
                                            "promote" to "Đề xuất",
                                            "all" to "Tất cả",
                                        ).forEach { (key, label) ->
                                            CleanChip(
                                                label = label,
                                                selected = zaloSection == key,
                                                enabled = !busy,
                                                onClick = { zaloSection = key },
                                            )
                                        }
                                    }
                                } else if (zaloCatalogLoaded && !zaloCatalogLoading) {
                                    Text(
                                        if (zaloCatalogItems.isEmpty()) "Không tìm thấy bộ Zalo khớp «${urlInput.trim()}»."
                                        else "Tìm thấy $zaloCatalogTotal bộ (hiện ${zaloCatalogItems.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                if (zaloCatalogLoading && zaloCatalogItems.isEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.size(8.dp))
                                        Text(
                                            "Đang tải kho Zalo…",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                } else if (zaloCatalogItems.isNotEmpty()) {
                                    val catalogRows = remember(zaloCatalogItems) { zaloCatalogItems.chunked(2) }
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        catalogRows.forEach { pair ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                pair.forEach { item ->
                                                    Surface(
                                                        color = LocalProjectBColors.current.groupSurface,
                                                        shape = ProjectBCornerShape,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .clip(ProjectBCornerShape)
                                                            .clickable(enabled = !busy) {
                                                                val target = item.canonicalUrl.ifBlank { "zalo:${item.id}" }
                                                                urlInput = target
                                                                resolvePack(target)
                                                            },
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(8.dp),
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                        ) {
                                                            if (item.thumbUrl.isNotBlank()) {
                                                                RemotePreviewImage(
                                                                    baseUrl = baseUrl,
                                                                    rawUrl = previewAssetUrl(item.thumbUrl),
                                                                    previewCache = previewCache,
                                                                    sizeDp = 42.dp,
                                                                    animate = false,
                                                                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(6.dp)),
                                                                )
                                                            }
                                                            Column(
                                                                modifier = Modifier.weight(1f),
                                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                                            ) {
                                                                Text(
                                                                    item.name,
                                                                    style = MaterialTheme.typography.labelMedium,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    maxLines = 2,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                )
                                                                val subtitle = item.totalLabel.ifBlank {
                                                                    if (item.totalCount > 0) "${item.totalCount} sticker" else item.author
                                                                }
                                                                if (subtitle.isNotBlank()) {
                                                                    Text(
                                                                        subtitle,
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis,
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                if (pair.size == 1) {
                                                    Spacer(Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            batchNotice?.let { note ->
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    shape = ProjectBCornerShape,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }

                            preview?.let { pack ->
                                Surface(
                                    color = LocalProjectBColors.current.groupSurface,
                                    shape = ProjectBCornerShape,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                pack.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (activeTab == IMPORT_TAB_ZALO && zaloCatalogItems.isNotEmpty()) {
                                                TextButton(
                                                    enabled = !downloading,
                                                    onClick = {
                                                        preview = null
                                                        selectedItemIds = emptySet()
                                                        urlInput = ""
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                ) { Text("← Danh sách") }
                                            }
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            FormatPill("${pack.items.size}/${pack.totalCount} mục")
                                            val totalSupported = pack.supportedCount.coerceAtLeast(pack.offset + pack.items.size)
                                            val isPaged = pack.offset > 0 || pack.hasMore || pack.truncated
                                            if (isPaged && pack.items.isNotEmpty()) {
                                                FormatPill("Mục ${pack.offset + 1}–${pack.offset + pack.items.size} / $totalSupported")
                                            }
                                            val staticCount = pack.counts.staticWebp + pack.counts.zaloWebp
                                            if (staticCount > 0) FormatPill("$staticCount WebP tĩnh")
                                            if (pack.counts.videoWebm > 0) FormatPill("${pack.counts.videoWebm} WebM động")
                                            if (pack.counts.zaloSprite > 0) FormatPill("${pack.counts.zaloSprite} WebP động")
                                            if (pack.counts.tgsThumb > 0) FormatPill("${pack.counts.tgsThumb} TGS ảnh tĩnh")
                                        }
                                        val nextOff = pack.nextOffset
                                            ?: if (pack.hasMore) pack.offset + pack.items.size else null
                                        if (pack.offset > 0 || (pack.hasMore && nextOff != null)) {
                                            val pageStep = pack.limit.takeIf { it > 0 } ?: pack.items.size.coerceAtLeast(1)
                                            val pageSource = pack.canonicalUrl.ifBlank { urlInput }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                TextButton(
                                                    enabled = !busy && pack.offset > 0,
                                                    onClick = {
                                                        resolvePack(
                                                            explicitInput = pageSource,
                                                            offset = (pack.offset - pageStep).coerceAtLeast(0),
                                                            preserveMeta = true,
                                                        )
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                                ) { Text("← Đợt trước") }
                                                TextButton(
                                                    enabled = !busy && pack.hasMore && nextOff != null,
                                                    onClick = {
                                                        if (nextOff != null) {
                                                            resolvePack(
                                                                explicitInput = pageSource,
                                                                offset = nextOff,
                                                                preserveMeta = true,
                                                            )
                                                        }
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                                ) { Text("Đợt tiếp →") }
                                            }
                                        }
                                        pack.warnings.forEach { warn ->
                                            Text(
                                                "• $warn",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = packNameDraft,
                                    onValueChange = { packNameDraft = it },
                                    enabled = !downloading,
                                    singleLine = true,
                                    label = { Text("Tên bộ khi lưu") },
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                OutlinedTextField(
                                    value = tagsDraft,
                                    onValueChange = { tagsDraft = it },
                                    enabled = !downloading,
                                    singleLine = true,
                                    label = { Text("Tag tự động (tuỳ chọn)") },
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        "Đã chọn ${selectedItemIds.size}/${pack.items.size}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(
                                            enabled = !downloading && selectedItemIds.size < pack.items.size,
                                            onClick = { selectedItemIds = pack.items.mapTo(LinkedHashSet()) { it.id } },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        ) { Text("Chọn hết") }
                                        TextButton(
                                            enabled = !downloading && selectedItemIds.isNotEmpty(),
                                            onClick = { selectedItemIds = emptySet() },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        ) { Text("Bỏ chọn") }
                                    }
                                }

                                // Lưới xem trước tĩnh 4 cột để tránh lồng LazyVerticalGrid trong Column cuộn dọc.
                                val rows = remember(pack.items) { pack.items.chunked(4) }
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    rows.forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            rowItems.forEach { st ->
                                                val checked = st.id in selectedItemIds
                                                val borderColor = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .aspectRatio(1f)
                                                        .clip(ProjectBCornerShape)
                                                        .border(if (checked) 2.dp else 1.dp, borderColor, ProjectBCornerShape)
                                                        .clickable(enabled = !downloading, role = Role.Checkbox) {
                                                            selectedItemIds = if (checked) selectedItemIds - st.id else selectedItemIds + st.id
                                                        }
                                                        .semantics { contentDescription = st.label.ifBlank { st.id } },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    RemotePreviewImage(
                                                        baseUrl = baseUrl,
                                                        rawUrl = previewAssetUrl(st.assetUrl),
                                                        previewCache = previewCache,
                                                        sizeDp = 64.dp,
                                                        animate = false,
                                                        modifier = Modifier.fillMaxSize(),
                                                    )
                                                    if (st.animated || st.format == "tgs_thumb") {
                                                        Box(
                                                            modifier = Modifier
                                                                .align(Alignment.BottomStart)
                                                                .padding(3.dp)
                                                                .clip(RoundedCornerShape(3.dp))
                                                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
                                                                .padding(horizontal = 3.dp, vertical = 1.dp),
                                                        ) {
                                                            Text(
                                                                if (st.animated) "ĐỘNG" else "TGS",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.SemiBold,
                                                            )
                                                        }
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .padding(3.dp)
                                                            .clip(RoundedCornerShape(4.dp))
                                                            .background(
                                                                if (checked) MaterialTheme.colorScheme.primary
                                                                else MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                                                            )
                                                            .padding(2.dp),
                                                    ) {
                                                        Icon(
                                                            painter = if (checked) AppIcons.check else AppIcons.circleOutline,
                                                            contentDescription = null,
                                                            tint = if (checked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(11.dp),
                                                        )
                                                    }
                                                }
                                            }
                                            repeat(4 - rowItems.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.size(4.dp))
                    }

                    // Footer ghim cố định ở đáy hộp thoại: thanh tiến độ (khi tải) + nút Đóng / Nhập (N).
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (downloading) {
                            val progress = if (downloadTotal > 0) downloadDone.toFloat() / downloadTotal else 0f
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                            Text(
                                "Đang tải về kho ($downloadDone/$downloadTotal)…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(enabled = !downloading, onClick = ::finishOrDismiss) {
                                Text(if (lastImportedPackId != null) "Xong" else "Đóng")
                            }
                            if (activeTab != IMPORT_TAB_ZIP && preview != null) {
                                Button(
                                    enabled = !busy && selectedItemIds.isNotEmpty(),
                                    onClick = ::downloadSelectedPack,
                                ) {
                                    Text("Nhập (${selectedItemIds.size})")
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
private fun FormatPill(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        shape = RoundedCornerShape(4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
