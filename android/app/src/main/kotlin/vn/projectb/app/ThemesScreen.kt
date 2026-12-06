package vn.projectb.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.widget.ImageView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.projectb.data.BuiltInThemes
import vn.projectb.data.CustomThemeEntity
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.ThemeBackgroundType
import vn.projectb.data.ThemeRepository
import vn.projectb.data.ThemeSlot
import vn.projectb.keyboard.theme.BackgroundBitmapCache
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme
import vn.projectb.keyboard.theme.ThemeCardDrawable
import vn.projectb.keyboard.theme.ThemeResolver

/** Màn hình tab Chủ đề: ghép cặp Sáng/Tối, lưới thẻ xem trước bàn phím và nhập/xuất `.kbtheme`. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemesScreen(
    settings: KeyboardSettings,
    customThemes: List<CustomThemeEntity>,
    themeRepo: ThemeRepository,
    editor: SettingsEditor,
    onOpenTry: () -> Unit,
    onOpenEditor: (id: String?, from: String?, slot: ThemeSlot?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val systemDark = isSystemInDarkTheme()
    var activeSlot by rememberSaveable { mutableStateOf(if (systemDark) ThemeSlot.DARK else ThemeSlot.LIGHT) }
    var deleteTarget by remember { mutableStateOf<CustomThemeEntity?>(null) }
    var exportTarget by remember { mutableStateOf<CustomThemeEntity?>(null) }
    // Giữ bằng rememberSaveable để không mất ID chủ đề cần xuất nếu Activity tạo lại lúc mở hộp chọn tệp SAF.
    var pendingSaveId by rememberSaveable { mutableStateOf<String?>(null) }

    val thumbCache = remember(scope) { BackgroundBitmapCache(scope, maxEntries = 8) }
    DisposableEffect(thumbCache) { onDispose { thumbCache.clear() } }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { ThemeShareHelper.cleanShareCache(context) } }

    // Android không định nghĩa MIME cố định cho đuôi .kbtheme nên phải mở */* rồi KbThemeArchive tự xác thực zip.
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(uri)?.use { themeRepo.importKbTheme(it) }
                        ?: ThemeRepository.ImportThemeResult.Error("Không mở được tệp đã chọn")
                } catch (_: IOException) {
                    ThemeRepository.ImportThemeResult.Error("Không mở được tệp đã chọn")
                } catch (_: SecurityException) {
                    ThemeRepository.ImportThemeResult.Error("Không mở được tệp đã chọn")
                }
            }
            when (result) {
                is ThemeRepository.ImportThemeResult.Success -> snackbar.showSnackbar("Đã nhập chủ đề «${result.theme.name}»")
                is ThemeRepository.ImportThemeResult.Error -> snackbar.showSnackbar(result.reason)
            }
        }
    }

    val saveFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val id = pendingSaveId
        pendingSaveId = null
        if (uri == null || id == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { themeRepo.exportKbTheme(id, it) } ?: false
                } catch (_: IOException) {
                    false
                } catch (_: SecurityException) {
                    false
                }
            }
            snackbar.showSnackbar(if (ok) "Đã lưu tệp .kbtheme" else "Không xuất được tệp .kbtheme")
        }
    }

    val builtInAll = remember { BuiltInThemes.all(Build.VERSION.SDK_INT) }
    val adaptive = remember(builtInAll) { builtInAll.filter { it.adaptive } }
    val seasonBuiltIns = remember(builtInAll) { builtInAll.filter { !it.adaptive && it.category == BuiltInThemes.CATEGORY_SEASONS } }
    val scenicBuiltIns = remember(builtInAll) { builtInAll.filter { !it.adaptive && it.category == BuiltInThemes.CATEGORY_SCENIC } }
    val staticBuiltIns = remember(builtInAll) { builtInAll.filter { !it.adaptive && it.category == BuiltInThemes.CATEGORY_DEFAULT } }
    val latestSlot by rememberUpdatedState(if (settings.themePairEnabled) activeSlot else null)

    fun nameOf(id: String): String =
        customThemes.firstOrNull { it.id == id }?.name ?: BuiltInThemes.find(id)?.name ?: "Mặc định (theo máy)"

    // Chụp giá trị latestSlot trên luồng chính trước khi vào lambda DataStore (chạy trên IO) để không đọc snapshot từ luồng nền.
    val onPick: (String) -> Unit = remember(editor) {
        { id ->
            val slot = latestSlot
            editor.update { it.withThemeSelection(id, slot) }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Chủ đề", style = MaterialTheme.typography.headlineMedium) },
                actions = {
                    TextButton(
                        onClick = {
                            try {
                                importLauncher.launch(arrayOf("*/*"))
                            } catch (_: ActivityNotFoundException) {
                                scope.launch { snackbar.showSnackbar("Thiết bị không có trình chọn tệp") }
                            }
                        },
                        shape = ProjectBCornerShape,
                    ) { Text("Nhập") }
                    IconButton(onClick = onOpenTry) { Icon(AppIcons.keyboard, contentDescription = "Gõ thử", modifier = Modifier.size(20.dp)) }
                },
                colors = cleanTopBarColors(),
            )
        },
        floatingActionButton = {
            SmallFloatingActionButton(
                onClick = { onOpenEditor(null, null, latestSlot) },
                shape = ProjectBCornerShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp),
            ) { Icon(AppIcons.add, contentDescription = "Tạo chủ đề mới", modifier = Modifier.size(18.dp)) }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 156.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                ThemePairCard(
                    settings = settings,
                    activeSlot = activeSlot,
                    nameOf = ::nameOf,
                    onTogglePair = { enabled -> editor.update { it.copy(themePairEnabled = enabled) } },
                    onSelectSlot = { activeSlot = it },
                )
            }

            if (customThemes.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { SectionHeader("Của tôi") }
                items(customThemes, key = { it.id }) { entity ->
                    val initialResolved = remember(entity.id, entity.isDark, entity.name) {
                        ResolvedKeyboardTheme.fromSpec(
                            entity.id,
                            (if (entity.isDark) BuiltInThemes.DARK_SPEC else BuiltInThemes.LIGHT_SPEC).copy(name = entity.name),
                        )
                    }
                    // Đọc theme.json và kiểm tra tệp nền ngoài luồng chính để cuộn lưới không bị khựng.
                    val resolved by produceState(initialResolved, entity.id, entity.updatedAt, systemDark) {
                        value = withContext(Dispatchers.IO) {
                            ThemeResolver.resolveById(context, entity.id, systemDark, themeRepo, customThemes)
                        }
                    }
                    ThemeGridCard(
                        id = entity.id,
                        name = entity.name,
                        resolved = resolved,
                        settings = settings,
                        thumbCache = thumbCache,
                        onSelect = { onPick(entity.id) },
                        menu = { dismiss ->
                            DropdownMenuItem(text = { Text("Sửa") }, onClick = {
                                dismiss()
                                onOpenEditor(entity.id, null, latestSlot)
                            })
                            DropdownMenuItem(text = { Text("Nhân bản") }, onClick = {
                                dismiss()
                                onOpenEditor(null, entity.id, latestSlot)
                            })
                            DropdownMenuItem(text = { Text("Xuất .kbtheme") }, onClick = {
                                dismiss()
                                exportTarget = entity
                            })
                            DropdownMenuItem(text = { Text("Xoá") }, onClick = {
                                dismiss()
                                deleteTarget = entity
                            })
                        },
                    )
                }
            }

            builtInThemeSection(
                title = "Tự thích nghi",
                entries = adaptive,
                context = context,
                systemDark = systemDark,
                settings = settings,
                thumbCache = thumbCache,
                onPick = onPick,
                onDuplicate = { id -> onOpenEditor(null, id, latestSlot) },
            )

            builtInThemeSection(
                title = BuiltInThemes.CATEGORY_SEASONS,
                entries = seasonBuiltIns,
                context = context,
                systemDark = systemDark,
                settings = settings,
                thumbCache = thumbCache,
                onPick = onPick,
                onDuplicate = { id -> onOpenEditor(null, id, latestSlot) },
            )

            builtInThemeSection(
                title = BuiltInThemes.CATEGORY_SCENIC,
                entries = scenicBuiltIns,
                context = context,
                systemDark = systemDark,
                settings = settings,
                thumbCache = thumbCache,
                onPick = onPick,
                onDuplicate = { id -> onOpenEditor(null, id, latestSlot) },
            )

            builtInThemeSection(
                title = "Có sẵn",
                entries = staticBuiltIns,
                context = context,
                systemDark = systemDark,
                settings = settings,
                thumbCache = thumbCache,
                onPick = onPick,
                onDuplicate = { id -> onOpenEditor(null, id, latestSlot) },
            )
        }
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Xoá chủ đề «${target.name}»?") },
            text = { Text("Chủ đề và ảnh nền lưu trên máy sẽ bị xoá khỏi kho.") },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Huỷ") } },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    scope.launch {
                        themeRepo.delete(target.id)
                        // Đẩy các khoá cài đặt đang trỏ vào chủ đề vừa xoá về mặc định để bàn phím không rơi vào ID mồ côi.
                        editor.update { it.clearDeletedTheme(target.id) }
                    }
                }) { Text("Xoá") }
            },
        )
    }

    exportTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { exportTarget = null },
            title = { Text("Xuất «${target.name}»") },
            text = { Text("Chọn cách xuất tệp .kbtheme để lưu trữ hoặc gửi cho máy khác.") },
            dismissButton = {
                TextButton(onClick = {
                    exportTarget = null
                    pendingSaveId = target.id
                    try {
                        saveFileLauncher.launch(ThemeShareHelper.suggestedFileName(target.name))
                    } catch (_: ActivityNotFoundException) {
                        pendingSaveId = null
                        scope.launch { snackbar.showSnackbar("Thiết bị không có trình lưu tệp") }
                    }
                }) { Text("Lưu vào máy") }
            },
            confirmButton = {
                TextButton(onClick = {
                    exportTarget = null
                    scope.launch {
                        val ok = ThemeShareHelper.shareKbTheme(context, target.name) { out ->
                            themeRepo.exportKbTheme(target.id, out)
                        }
                        if (!ok) snackbar.showSnackbar("Không chia sẻ được tệp .kbtheme")
                    }
                }) { Text("Chia sẻ") }
            },
        )
    }
}

private fun LazyGridScope.builtInThemeSection(
    title: String,
    entries: List<BuiltInThemes.Entry>,
    context: Context,
    systemDark: Boolean,
    settings: KeyboardSettings,
    thumbCache: BackgroundBitmapCache,
    onPick: (String) -> Unit,
    onDuplicate: (String) -> Unit,
) {
    item(span = { GridItemSpan(maxLineSpan) }) { SectionHeader(title) }
    items(entries, key = { it.id }) { entry ->
        val resolved = remember(entry.id, systemDark) { ThemeResolver.resolveById(context, entry.id, systemDark, null) }
        ThemeGridCard(
            id = entry.id,
            name = entry.name,
            resolved = resolved,
            settings = settings,
            thumbCache = thumbCache,
            onSelect = { onPick(entry.id) },
            menu = { dismiss ->
                DropdownMenuItem(text = { Text("Nhân bản để tuỳ biến") }, onClick = {
                    dismiss()
                    onDuplicate(entry.id)
                })
            },
        )
    }
}

@Composable
private fun ThemePairCard(
    settings: KeyboardSettings,
    activeSlot: ThemeSlot,
    nameOf: (String) -> String,
    onTogglePair: (Boolean) -> Unit,
    onSelectSlot: (ThemeSlot) -> Unit,
) {
    Surface(
        color = LocalProjectBColors.current.groupSurface,
        shape = ProjectBCornerShape,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(bottom = if (settings.themePairEnabled) 12.dp else 4.dp)) {
            SettingSwitch(
                label = "Ghép cặp Sáng / Tối riêng",
                checked = settings.themePairEnabled,
                note = if (settings.themePairEnabled) {
                    "Chọn khe bên dưới rồi chạm một chủ đề để gán."
                } else {
                    "Đang dùng: ${nameOf(settings.themeId)}"
                },
                onChange = onTogglePair,
            )
            if (settings.themePairEnabled) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SlotTile("Ban ngày", nameOf(settings.lightThemeId), activeSlot == ThemeSlot.LIGHT, Modifier.weight(1f)) {
                        onSelectSlot(ThemeSlot.LIGHT)
                    }
                    SlotTile("Ban đêm", nameOf(settings.darkThemeId), activeSlot == ThemeSlot.DARK, Modifier.weight(1f)) {
                        onSelectSlot(ThemeSlot.DARK)
                    }
                }
            }
        }
    }
}

@Composable
private fun SlotTile(label: String, value: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    OutlinedCard(
        modifier = modifier.clickable(onClick = onClick),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.outlinedCardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ThemeGridCard(
    id: String,
    name: String,
    resolved: ResolvedKeyboardTheme,
    settings: KeyboardSettings,
    thumbCache: BackgroundBitmapCache,
    onSelect: () -> Unit,
    menu: @Composable (dismiss: () -> Unit) -> Unit,
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    var thumb by remember(resolved.background.imageFile, resolved.background.assetPath, resolved.background.updatedAt) {
        mutableStateOf<Bitmap?>(null)
    }
    LaunchedEffect(resolved.background.imageFile, resolved.background.assetPath, resolved.background.updatedAt, resolved.background.blurRadius) {
        val bg = resolved.background
        val file = bg.imageFile
        val assetPath = bg.assetPath
        when {
            bg.type == ThemeBackgroundType.IMAGE && file != null -> {
                // Thu nhỏ và giảm bán kính mờ tỷ lệ với thẻ xem trước để cuộn lưới mượt, ít tốn RAM.
                thumbCache.request(file, bg.updatedAt, 320, 180, blurRadius = bg.blurRadius / 3) { thumb = it }
            }
            bg.type == ThemeBackgroundType.IMAGE && assetPath != null -> {
                thumbCache.requestAsset(context.assets, assetPath, 320, 180, blurRadius = bg.blurRadius / 3) { thumb = it }
            }
            else -> thumb = null
        }
    }

    val badge = when {
        !settings.themePairEnabled && settings.themeId == id -> "✓"
        settings.themePairEnabled && settings.lightThemeId == id && settings.darkThemeId == id -> "Ngày/Đêm"
        settings.themePairEnabled && settings.lightThemeId == id -> "Ngày"
        settings.themePairEnabled && settings.darkThemeId == id -> "Đêm"
        else -> null
    }

    val density = LocalDensity.current.density
    val cardDrawable = remember(resolved, density, thumb) { ThemeCardDrawable(resolved, density, thumb) }

    Surface(
        color = LocalProjectBColors.current.groupSurface,
        shape = ProjectBCornerShape,
        border = if (badge != null) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier.fillMaxWidth().clip(ProjectBCornerShape).clickable(onClick = onSelect),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().height(92.dp).padding(6.dp)) {
                AndroidView(
                    factory = { ctx -> ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_XY } },
                    update = { iv -> if (iv.drawable !== cardDrawable) iv.setImageDrawable(cardDrawable) },
                    // Gỡ drawable khi thẻ rời cây hiển thị để tránh giữ tham chiếu bitmap sau khi cuộn qua.
                    onRelease = { iv -> iv.setImageDrawable(null) },
                    modifier = Modifier.fillMaxSize(),
                )
                if (badge != null) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    ) {
                        if (badge == "✓") {
                            Icon(AppIcons.check, contentDescription = "Đang dùng", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(13.dp))
                        } else {
                            Text(badge, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (badge != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                        Icon(AppIcons.moreVert, contentDescription = "Tuỳ chọn cho $name", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        menu { menuOpen = false }
                    }
                }
            }
        }
    }
}
