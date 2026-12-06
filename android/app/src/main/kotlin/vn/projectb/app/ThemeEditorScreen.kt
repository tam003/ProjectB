package vn.projectb.app

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.projectb.data.BuiltInThemes
import vn.projectb.data.ImageHeader
import vn.projectb.data.ImageSniffer
import vn.projectb.data.KbThemeArchive
import vn.projectb.data.KeyBorderMode
import vn.projectb.data.KeyEffectType
import vn.projectb.data.KeyShape
import vn.projectb.data.KeyTemplate
import vn.projectb.data.KeyTemplates
import vn.projectb.data.capabilities
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.SoundPack
import vn.projectb.data.ThemeBackgroundSpec
import vn.projectb.data.ThemeBackgroundType
import vn.projectb.data.ThemeColor
import vn.projectb.data.ThemeFont
import vn.projectb.data.ThemeImageCodec
import vn.projectb.data.ThemeKeySpec
import vn.projectb.data.ThemeRepository
import vn.projectb.data.ThemeSlot
import vn.projectb.data.ThemeSpec
import vn.projectb.keyboard.input.Graphemes
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.LayoutChooser
import vn.projectb.keyboard.layout.LayoutRepository
import vn.projectb.keyboard.layout.Page
import vn.projectb.keyboard.sound.KeySoundKind
import vn.projectb.keyboard.sound.KeySoundPlayer
import vn.projectb.keyboard.theme.BackgroundBitmapCache
import vn.projectb.keyboard.theme.FontCatalog
import vn.projectb.keyboard.theme.KeyShapeDrawer
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme
import vn.projectb.keyboard.theme.StackBlur
import vn.projectb.keyboard.theme.ThemeResolver
import vn.projectb.keyboard.view.EffectOverlayView
import vn.projectb.keyboard.view.KeyboardView
import vn.projectb.keyboard.view.PopupOverlayView
import vn.projectb.vietnamese.VietnameseEngine

private const val TAG = "ThemeEditorScreen"
private const val MAX_PREVIEW_CHARS = 120

// Dọn file ảnh nháp trên IO độc lập để không bị huỷ dở khi màn hình đóng và huỷ rememberCoroutineScope.
private val tempFileCleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

private fun deleteTempFileAsync(path: String) {
    tempFileCleanupScope.launch {
        File(path).delete()
    }
}

private fun trimPreviewText(text: String): String =
    if (text.length <= MAX_PREVIEW_CHARS) text else text.takeLast(MAX_PREVIEW_CHARS)

private fun dropLastPreviewWord(text: String): String {
    var end = text.length
    while (end > 0 && text[end - 1].isWhitespace()) end--
    while (end > 0 && !text[end - 1].isWhitespace()) end--
    return text.substring(0, end)
}

private data class ColorTarget(
    val title: String,
    val initialHex: String,
    val allowAlpha: Boolean = false,
    val contrastAgainstHex: String? = null,
    val applyAllLabel: String? = null,
    val applyAllNote: String? = null,
    val applyAll: ((ThemeSpec, String) -> ThemeSpec)? = null,
    val apply: (ThemeSpec, String) -> ThemeSpec,
)

private const val APPLY_ALL_BG_LABEL = "Áp dụng toàn bộ màu nền"
private const val APPLY_ALL_BG_NOTE = "Nền chính, màu cuối gradient, thanh trên cùng và popup"
private const val APPLY_ALL_KEY_LABEL = "Áp dụng toàn bộ màu phím"
private const val APPLY_ALL_TEXT_LABEL = "Áp dụng toàn bộ màu chữ"
private const val APPLY_ALL_TEXT_NOTE = "Chữ chính, phím chức năng, ký tự góc, thanh trên và popup"

private fun toOpaqueHex(hex: String): String =
    ThemeColor.parse(hex)?.let { ThemeColor.formatArgb(ThemeColor.withAlpha(it, 255)) } ?: hex

private fun applyAllBackgroundColors(
    spec: ThemeSpec,
    hex: String,
    preserveTopBarAlpha: Boolean = false,
): ThemeSpec {
    val opaque = toOpaqueHex(hex)
    val guessedDark = ThemeColor.parse(opaque)?.let(ThemeColor::isDark) ?: spec.isDark
    return spec.copy(
        isDark = guessedDark,
        background = spec.background.copy(color = opaque, gradientEnd = opaque),
        colors = spec.colors.copy(
            topBarBg = if (preserveTopBarAlpha) hex else opaque,
            popupBg = opaque,
        ),
    )
}

private fun applyAllKeyColors(
    spec: ThemeSpec,
    hex: String,
    includeBorder: Boolean = false,
): ThemeSpec {
    val opaque = toOpaqueHex(hex)
    val caps = spec.key.shape.capabilities()
    return spec.copy(
        key = spec.key.copy(
            fillColor = if (caps.keyFillColors) opaque else spec.key.fillColor,
            functionFillColor = if (caps.keyFillColors) opaque else spec.key.functionFillColor,
            pressedColor = opaque,
            accentColor = opaque,
            borderEnabled = if (includeBorder && caps.border == KeyBorderMode.REQUIRED) true else spec.key.borderEnabled,
            borderColor = if (includeBorder) hex else spec.key.borderColor,
        ),
        colors = spec.colors.copy(popupAccent = opaque),
    )
}

private fun applyAllTextColors(spec: ThemeSpec, hex: String): ThemeSpec = spec.copy(
    colors = spec.colors.copy(
        text = hex,
        functionText = hex,
        hint = hex,
        topBarText = hex,
        popupText = hex,
    ),
)

private class PendingAnimatedBackground(val bytes: ByteArray, val mime: String)

private sealed interface PickedImageResult {
    data class Animated(val bytes: ByteArray, val mime: String) : PickedImageResult
    data object AnimatedTooLarge : PickedImageResult
    data class Static(val bitmap: Bitmap) : PickedImageResult
    data object Unreadable : PickedImageResult
}

private fun decodeBitmapSafely(path: String): Bitmap? = try {
    BitmapFactory.decodeFile(path)
} catch (_: RuntimeException) {
    null
}

private fun inspectPickedImage(resolver: ContentResolver, uri: Uri): PickedImageResult {
    val input = try {
        resolver.openInputStream(uri)
    } catch (_: Exception) {
        null
    } ?: return PickedImageResult.Unreadable

    var sniffedHeader: ImageHeader? = null
    val animatedBytes = try {
        input.use { stream ->
            val head = ByteArray(ImageSniffer.HEADER_BYTES)
            var headLen = 0
            while (headLen < head.size) {
                val n = stream.read(head, headLen, head.size - headLen)
                if (n < 0) break
                headLen += n
            }
            val sniff = ImageSniffer.sniff(head.copyOf(headLen))
            sniffedHeader = sniff
            if (sniff?.animated != true) {
                null
            } else {
                val out = ByteArrayOutputStream()
                out.write(head, 0, headLen)
                val buf = ByteArray(16 * 1024)
                var total = headLen
                while (true) {
                    val n = stream.read(buf)
                    if (n < 0) break
                    total += n
                    // Dừng đọc ngay khi ảnh động vượt ngưỡng 4 MB để không chiếm bộ nhớ vô ích.
                    if (total > KbThemeArchive.MAX_IMAGE_BYTES) return PickedImageResult.AnimatedTooLarge
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
        }
    } catch (_: IOException) {
        return PickedImageResult.Unreadable
    } catch (_: RuntimeException) {
        return PickedImageResult.Unreadable
    }

    val sniff = sniffedHeader
    if (sniff?.animated == true && animatedBytes != null) {
        return PickedImageResult.Animated(animatedBytes, sniff.mime)
    }
    val bmp = try {
        ThemeImageCodec.decodePreviewBitmap(resolver, uri)
    } catch (_: RuntimeException) {
        null
    }
    return if (bmp != null) PickedImageResult.Static(bmp) else PickedImageResult.Unreadable
}

/** Màn hình tạo mới hoặc sửa chủ đề với khung xem trước ghim cố định và 4 tab chỉnh sửa chi tiết. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeEditorScreen(
    editId: String?,
    fromId: String?,
    slot: ThemeSlot?,
    settings: KeyboardSettings,
    themeRepo: ThemeRepository,
    editor: SettingsEditor,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val editingExisting = editId != null

    // Đọc theme.json và tệp nền của chủ đề nguồn trên Dispatchers.IO để không chặn luồng chính lúc mở màn hình.
    val initialPair by produceState<Pair<ThemeSpec, File?>?>(
        initialValue = if (editId == null && fromId == null) {
            KeyTemplates.newThemeDraft(BuiltInThemes.LIGHT_SPEC) to null
        } else {
            null
        },
        editId,
        fromId,
    ) {
        if (editId == null && fromId == null) {
            value = KeyTemplates.newThemeDraft(BuiltInThemes.LIGHT_SPEC) to null
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            when {
                editId != null -> ThemeResolver.editableSpecFor(context, editId, systemDark, themeRepo)
                fromId != null -> {
                    val (src, bg) = ThemeResolver.editableSpecFor(context, fromId, systemDark, themeRepo)
                    src.copy(name = "${src.name} (bản sao)".take(ThemeSpec.MAX_NAME_LENGTH)) to bg
                }
                else -> KeyTemplates.newThemeDraft(BuiltInThemes.LIGHT_SPEC) to null
            }
        }
    }

    val loaded = initialPair
    if (loaded == null) {
        BackHandler(onBack = onDone)
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(if (editingExisting) "Sửa chủ đề" else "Tạo chủ đề", style = MaterialTheme.typography.titleLarge) },
                    navigationIcon = {
                        IconButton(onClick = onDone) { Icon(AppIcons.close, contentDescription = "Đóng", modifier = Modifier.size(20.dp)) }
                    },
                    actions = {
                        TextButton(enabled = false, onClick = {}) { Text("Lưu") }
                    },
                    colors = cleanTopBarColors(),
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding))
        }
        return
    }

    ThemeEditorContent(
        editId = editId,
        fromId = fromId,
        slot = slot,
        originalSpec = loaded.first,
        originalBgFile = loaded.second,
        settings = settings,
        themeRepo = themeRepo,
        editor = editor,
        onDone = onDone,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeEditorContent(
    editId: String?,
    fromId: String?,
    slot: ThemeSlot?,
    originalSpec: ThemeSpec,
    originalBgFile: File?,
    settings: KeyboardSettings,
    themeRepo: ThemeRepository,
    editor: SettingsEditor,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val systemDark = isSystemInDarkTheme()
    val editingExisting = editId != null

    var draftJson by rememberSaveable(editId, fromId, originalSpec) { mutableStateOf(originalSpec.encodeRaw()) }
    val draft = remember(draftJson, originalSpec) { ThemeSpec.decodeRaw(draftJson) ?: originalSpec }
    fun updateDraft(next: ThemeSpec) {
        draftJson = next.encodeRaw()
    }
    var tempBgPath by rememberSaveable(editId, fromId, originalSpec) { mutableStateOf<String?>(null) }
    var cropBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pendingAnimated by remember { mutableStateOf<PendingAnimatedBackground?>(null) }
    var previewRawBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBlurredBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewAnimatedDrawable by remember { mutableStateOf<Drawable?>(null) }
    var tabIndex by rememberSaveable(editId, fromId) { mutableIntStateOf(0) }
    var committedPreview by rememberSaveable(editId, fromId) { mutableStateOf("") }
    var composingPreview by remember(editId, fromId) { mutableStateOf("") }
    var previewPageName by rememberSaveable(editId, fromId) { mutableStateOf(Page.ALPHABET.name) }
    val previewPage = Page.entries.firstOrNull { it.name == previewPageName } ?: Page.ALPHABET
    var previewVietnamese by rememberSaveable(editId, fromId, settings.vietnameseEnabled) {
        mutableStateOf(settings.vietnameseEnabled)
    }
    val previewEngine = remember(editId, fromId) { VietnameseEngine(settings.toEngineConfig()) }
    LaunchedEffect(settings.inputMethod, settings.newToneStyle, settings.restoreInvalid, settings.telexWAsU, settings.telexBrackets) {
        previewEngine.config = settings.toEngineConfig()
    }
    val previewShift = remember(editId, fromId) { ShiftState() }
    var previewShiftMode by remember(editId, fromId) { mutableStateOf(ShiftState.Mode.OFF) }
    val soundPlayer = remember(context.applicationContext) { KeySoundPlayer(context.applicationContext) }
    DisposableEffect(soundPlayer) {
        onDispose { soundPlayer.release() }
    }
    val draftSoundPack = SoundPack.fromId(draft.soundPack)
    LaunchedEffect(draftSoundPack, settings.soundEnabled) {
        if (settings.soundEnabled && draftSoundPack != SoundPack.SYSTEM) {
            soundPlayer.preload(draftSoundPack)
        }
    }
    var colorTarget by remember { mutableStateOf<ColorTarget?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    val hasChanges = draft != originalSpec || tempBgPath != null
    val latestTargetSlot by rememberUpdatedState(slot ?: if (systemDark) ThemeSlot.DARK else ThemeSlot.LIGHT)

    // Giải mã bitmap thô (từ file nháp mới cắt hoặc ảnh có sẵn của theme nguồn) ngoài luồng chính.
    LaunchedEffect(tempBgPath, originalBgFile) {
        val pathSnapshot = tempBgPath
        val origSnapshot = originalBgFile
        val decoded = withContext(Dispatchers.IO) {
            when {
                pathSnapshot != null -> decodeBitmapSafely(pathSnapshot)
                origSnapshot?.isFile == true -> decodeBitmapSafely(origSnapshot.path)
                else -> null
            }
        }
        previewRawBitmap = decoded
    }

    // Giải mã nền động GIF/WebP (API 28+) để xem trước chuyển động trực tiếp ngay trong trình sửa chủ đề.
    LaunchedEffect(tempBgPath, originalBgFile, draft.background.animatedImage) {
        if (!draft.background.animatedImage || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            previewAnimatedDrawable = null
            return@LaunchedEffect
        }
        val pathSnapshot = tempBgPath
        val origSnapshot = originalBgFile
        val decoded = withContext(Dispatchers.IO) {
            val file = when {
                pathSnapshot != null -> File(pathSnapshot)
                origSnapshot?.isFile == true -> origSnapshot
                else -> null
            }
            if (file != null && file.isFile) BackgroundBitmapCache.decodeAnimatedDrawable(file) else null
        }
        previewAnimatedDrawable = decoded?.takeIf { it is Animatable }
    }
    DisposableEffect(previewAnimatedDrawable) {
        val current = previewAnimatedDrawable
        onDispose {
            (current as? Animatable)?.stop()
        }
    }

    // Tạo bản làm mờ mỗi khi blurRadius hoặc ảnh nguồn thay đổi.
    LaunchedEffect(previewRawBitmap, draft.background.blurRadius) {
        val raw = previewRawBitmap
        val blurRadius = draft.background.blurRadius
        previewBlurredBitmap = if (raw == null || raw.isRecycled) {
            null
        } else {
            withContext(Dispatchers.Default) { StackBlur.blurBitmap(raw, blurRadius) }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) { inspectPickedImage(context.contentResolver, uri) }
            withContext(Dispatchers.Main.immediate) {
                when (result) {
                    is PickedImageResult.Animated -> {
                        pendingAnimated = PendingAnimatedBackground(result.bytes, result.mime)
                    }
                    PickedImageResult.AnimatedTooLarge -> {
                        snackbar.showSnackbar("Ảnh động vượt quá giới hạn 4 MB")
                    }
                    is PickedImageResult.Static -> {
                        cropBitmap = result.bitmap
                    }
                    PickedImageResult.Unreadable -> {
                        snackbar.showSnackbar("Không đọc được ảnh đã chọn")
                    }
                }
            }
        }
    }

    fun requestClose() {
        if (saving) return
        if (hasChanges) confirmDiscard = true else onDone()
    }

    BackHandler(onBack = ::requestClose)

    val activePreviewAnimated = if (draft.background.animatedImage) previewAnimatedDrawable else null
    val effectiveHasImage = previewBlurredBitmap != null || activePreviewAnimated != null
    val resolvedPreview = remember(draft, effectiveHasImage) {
        ResolvedKeyboardTheme.fromSpec(
            id = editId ?: "draft",
            spec = draft,
            imageFile = null,
            hasPreviewBitmap = effectiveHasImage,
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (editingExisting) "Sửa chủ đề" else "Tạo chủ đề", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = ::requestClose) { Icon(AppIcons.close, contentDescription = "Đóng", modifier = Modifier.size(20.dp)) }
                },
                colors = cleanTopBarColors(),
                actions = {
                    TextButton(
                        enabled = !saving,
                        onClick = {
                            // Chụp trạng thái bản nháp, đường dẫn ảnh nháp và slot mục tiêu trên luồng chính trước khi vào Dispatchers.IO.
                            val specSnapshot = draft
                            val tempPathSnapshot = tempBgPath
                            val targetSlotSnapshot = latestTargetSlot
                            saving = true
                            scope.launch {
                                try {
                                    val savedId = withContext(Dispatchers.IO) {
                                        val id = if (editId != null) {
                                            val bgChange = when {
                                                specSnapshot.background.type != ThemeBackgroundType.IMAGE ->
                                                    ThemeRepository.BackgroundChange.Clear
                                                tempPathSnapshot != null ->
                                                    ThemeRepository.BackgroundChange.Replace(File(tempPathSnapshot).readBytes())
                                                else -> ThemeRepository.BackgroundChange.Keep
                                            }
                                            themeRepo.update(editId, specSnapshot, bgChange)?.id
                                        } else {
                                            val bytes = when {
                                                specSnapshot.background.type != ThemeBackgroundType.IMAGE -> null
                                                tempPathSnapshot != null -> File(tempPathSnapshot).readBytes()
                                                originalBgFile != null -> originalBgFile.readBytes()
                                                else -> null
                                            }
                                            themeRepo.saveNew(specSnapshot, bytes).id
                                        }
                                        tempPathSnapshot?.let { File(it).delete() }
                                        id
                                    }
                                    withContext(Dispatchers.Main.immediate) {
                                        tempBgPath = null
                                        if (savedId != null) {
                                            editor.update { it.withThemeSelection(savedId, targetSlotSnapshot) }
                                        }
                                        saving = false
                                        onDone()
                                    }
                                } catch (e: IOException) {
                                    Log.w(TAG, "Không lưu được chủ đề", e)
                                    withContext(Dispatchers.Main.immediate) {
                                        saving = false
                                        snackbar.showSnackbar("Không lưu được chủ đề vào bộ nhớ")
                                    }
                                }
                            }
                        },
                    ) { Text(if (saving) "Đang lưu…" else "Lưu") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        // consumeWindowInsets + imePadding giúp ô nhập tên ở tab Chung không bị bàn phím che khi mở.
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            // Khung xem trước ghim cố định trên cùng: hiển thị kết quả gõ thử trực tiếp từ KeyboardView + Effect/Popup overlay thật.
            fun commitPreviewComposing() {
                if (composingPreview.isNotEmpty()) {
                    committedPreview = trimPreviewText(committedPreview + previewEngine.finishWord())
                    composingPreview = ""
                }
            }

            fun playPreviewSound(kind: KeySoundKind) {
                soundPlayer.play(draftSoundPack, kind, settings.soundVolume, settings.soundEnabled)
            }

            val previewListener = object : KeyboardView.Listener {
                override fun onKey(key: KeySpec) {
                    when (key.code) {
                        KeyCode.CHAR -> {
                            val raw = key.label.orEmpty()
                            if (raw.isEmpty()) return
                            val typed = if (previewShift.isUpper) raw.uppercase(Locale.ROOT) else raw
                            playPreviewSound(KeySoundKind.STANDARD)
                            if (previewVietnamese && typed.length == 1 && previewEngine.accepts(typed[0])) {
                                composingPreview = previewEngine.type(typed[0])
                            } else {
                                commitPreviewComposing()
                                committedPreview = trimPreviewText(committedPreview + typed)
                            }
                            previewShift.onCharacterTyped()
                            previewShiftMode = previewShift.mode
                        }
                        KeyCode.SHIFT -> {
                            playPreviewSound(KeySoundKind.STANDARD)
                            previewShift.onShiftTap(SystemClock.uptimeMillis())
                            previewShiftMode = previewShift.mode
                        }
                        KeyCode.BACKSPACE -> {
                            playPreviewSound(KeySoundKind.DELETE)
                            if (composingPreview.isNotEmpty()) {
                                composingPreview = previewEngine.backspace()
                            } else if (committedPreview.isNotEmpty()) {
                                val count = Graphemes.lastLength(committedPreview).coerceAtLeast(1)
                                committedPreview = committedPreview.dropLast(count)
                            }
                        }
                        KeyCode.SPACE -> {
                            playPreviewSound(KeySoundKind.SPACE)
                            commitPreviewComposing()
                            committedPreview = trimPreviewText("$committedPreview ")
                        }
                        KeyCode.ENTER -> {
                            playPreviewSound(KeySoundKind.ENTER)
                            commitPreviewComposing()
                            committedPreview = trimPreviewText("$committedPreview ↵ ")
                        }
                        KeyCode.SYMBOLS -> {
                            playPreviewSound(KeySoundKind.STANDARD)
                            commitPreviewComposing()
                            previewPageName = Page.SYMBOLS.name
                        }
                        KeyCode.SYMBOLS_SHIFT -> {
                            playPreviewSound(KeySoundKind.STANDARD)
                            previewPageName = Page.SYMBOLS_SHIFT.name
                        }
                        KeyCode.ALPHABET -> {
                            playPreviewSound(KeySoundKind.STANDARD)
                            previewPageName = Page.ALPHABET.name
                        }
                        KeyCode.LANGUAGE -> {
                            playPreviewSound(KeySoundKind.STANDARD)
                            commitPreviewComposing()
                            previewVietnamese = !previewVietnamese
                        }
                        else -> Unit
                    }
                }

                override fun onKeyLongPress(key: KeySpec): Boolean {
                    if (key.code == KeyCode.SHIFT) {
                        previewShift.lock()
                        previewShiftMode = previewShift.mode
                        return true
                    }
                    return false
                }

                override fun onPopupCharacter(key: KeySpec, text: String) {
                    playPreviewSound(KeySoundKind.STANDARD)
                    commitPreviewComposing()
                    committedPreview = trimPreviewText(committedPreview + text)
                    previewShift.onCharacterTyped()
                    previewShiftMode = previewShift.mode
                }

                override fun onCursorSwipe(steps: Int) = Unit

                override fun onDeleteWordSwipe() {
                    playPreviewSound(KeySoundKind.DELETE)
                    if (composingPreview.isNotEmpty()) {
                        previewEngine.reset()
                        composingPreview = ""
                    } else if (committedPreview.isNotEmpty()) {
                        committedPreview = dropLastPreviewWord(committedPreview)
                    }
                }
            }

            PreviewResultBar(
                committed = committedPreview,
                composing = composingPreview,
                theme = resolvedPreview,
                onClear = {
                    previewEngine.reset()
                    committedPreview = ""
                    composingPreview = ""
                },
            )
            EditorKeyboardPreview(
                settings = settings,
                theme = resolvedPreview,
                previewBitmap = previewBlurredBitmap,
                previewAnimatedDrawable = activePreviewAnimated,
                page = previewPage,
                shiftMode = previewShiftMode,
                vietnameseActive = previewVietnamese,
                listener = previewListener,
            )

            val tabs = listOf("Nền", "Phím", "Chữ & Font", "Chung")
            CleanTabBar(
                tabs = tabs,
                selectedIndex = tabIndex,
                onSelect = { tabIndex = it },
                scrollable = true,
            )

            val hasBackgroundImage = previewRawBitmap != null ||
                (draft.background.animatedImage && (tempBgPath != null || originalBgFile?.isFile == true))
            AnimatedContent(
                targetState = tabIndex,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val forward = targetState >= initialState
                    val slideSpec = tween<IntOffset>(220, easing = FastOutSlowInEasing)
                    (slideInHorizontally(slideSpec) { if (forward) it else -it } + fadeIn(tween(160)))
                        .togetherWith(slideOutHorizontally(slideSpec) { if (forward) -it / 3 else it / 3 } + fadeOut(tween(120)))
                        .using(SizeTransform(clip = true))
                },
                label = "editorTabSlide",
            ) { activeTab ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                    when (activeTab) {
                        0 -> BackgroundTab(
                            spec = draft,
                            hasImage = hasBackgroundImage,
                            onUpdate = ::updateDraft,
                            onPickImage = {
                                try {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                } catch (_: ActivityNotFoundException) {
                                    scope.launch { snackbar.showSnackbar("Thiết bị không có trình chọn ảnh") }
                                }
                            },
                            onRecrop = {
                                previewRawBitmap?.takeUnless { it.isRecycled }?.let { raw ->
                                    val copy = raw.copy(Bitmap.Config.ARGB_8888, false)
                                    if (copy != null) {
                                        cropBitmap = copy
                                    }
                                }
                            },
                            onPickColor = { colorTarget = it },
                        )
                        1 -> KeyStyleTab(
                            spec = draft,
                            defaultKeyGapDp = settings.keyGapDp,
                            previewBitmap = previewBlurredBitmap,
                            onUpdate = ::updateDraft,
                            onPickColor = { colorTarget = it },
                        )
                        2 -> TextFontTab(spec = draft, onUpdate = ::updateDraft, onPickColor = { colorTarget = it })
                        3 -> GeneralTab(
                            spec = draft,
                            canReset = editingExisting,
                            onUpdate = ::updateDraft,
                            onReset = {
                                val pathToDelete = tempBgPath
                                draftJson = originalSpec.encodeRaw()
                                tempBgPath = null
                                if (pathToDelete != null) deleteTempFileAsync(pathToDelete)
                            },
                        )
                    }
                }
            }
        }
    }

    colorTarget?.let { target ->
        ColorPickerDialog(
            title = target.title,
            initialHex = target.initialHex,
            allowAlpha = target.allowAlpha,
            contrastAgainstHex = target.contrastAgainstHex,
            applyAllLabel = target.applyAllLabel,
            applyAllNote = target.applyAllNote,
            onDismiss = { colorTarget = null },
            onConfirm = { hex ->
                updateDraft(target.apply(draft, hex))
                colorTarget = null
            },
            onConfirmAll = target.applyAll?.let { applyAll ->
                { hex ->
                    updateDraft(applyAll(draft, hex))
                    colorTarget = null
                }
            },
        )
    }

    cropBitmap?.let { bmp ->
        // Chỉ recycle bitmap sau khi ImageCropDialog đã rời cây Compose để tránh Canvas vẽ phải bitmap đã giải phóng.
        DisposableEffect(bmp) {
            onDispose {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
        ImageCropDialog(
            bitmap = bmp,
            onDismiss = { cropBitmap = null },
            onConfirm = { bytes ->
                val prevPath = tempBgPath
                val cacheDir = context.applicationContext.cacheDir
                cropBitmap = null
                scope.launch {
                    val file = File(cacheDir, "editor-draft-${UUID.randomUUID()}.webp")
                    try {
                        withContext(Dispatchers.IO) {
                            file.writeBytes(bytes)
                        }
                    } catch (t: Throwable) {
                        withContext(NonCancellable + Dispatchers.IO) { file.delete() }
                        if (t is IOException) {
                            Log.w(TAG, "Không lưu được ảnh tạm trình sửa theme", t)
                            snackbar.showSnackbar("Không lưu được ảnh đã cắt")
                            return@launch
                        }
                        throw t
                    }
                    tempBgPath = file.path
                    // Đọc lại bản nháp mới nhất từ draftJson để không ghi đè các chỉnh sửa khác thực hiện lúc ghi tệp trên IO.
                    val latestDraft = ThemeSpec.decodeRaw(draftJson) ?: draft
                    updateDraft(
                        KeyTemplates.applyFrostedDefaultForImage(
                            latestDraft.copy(
                                background = latestDraft.background.copy(
                                    type = ThemeBackgroundType.IMAGE,
                                    imageFile = KbThemeArchive.BACKGROUND_WEBP,
                                    animatedImage = false,
                                ),
                            ),
                        ),
                    )
                    if (prevPath != null && prevPath != file.path) {
                        deleteTempFileAsync(prevPath)
                    }
                }
            },
        )
    }

    pendingAnimated?.let { pending ->
        AlertDialog(
            onDismissRequest = { pendingAnimated = null },
            title = { Text("Dùng nền động?") },
            text = { Text("Nền động (GIF/WebP) có thể tốn pin hơn nền tĩnh. Bạn có muốn sử dụng làm nền bàn phím không?") },
            dismissButton = { TextButton(onClick = { pendingAnimated = null }) { Text("Huỷ") } },
            confirmButton = {
                TextButton(onClick = {
                    val prevPath = tempBgPath
                    val cacheDir = context.applicationContext.cacheDir
                    val isGif = pending.mime == "image/gif"
                    val ext = if (isGif) "gif" else "webp"
                    val imageFileName = if (isGif) KbThemeArchive.BACKGROUND_GIF else KbThemeArchive.BACKGROUND_WEBP
                    pendingAnimated = null
                    scope.launch {
                        val file = File(cacheDir, "editor-draft-${UUID.randomUUID()}.$ext")
                        try {
                            withContext(Dispatchers.IO) {
                                file.writeBytes(pending.bytes)
                            }
                        } catch (t: Throwable) {
                            withContext(NonCancellable + Dispatchers.IO) { file.delete() }
                            if (t is IOException) {
                                Log.w(TAG, "Không lưu được ảnh nền động tạm trình sửa theme", t)
                                snackbar.showSnackbar("Không lưu được ảnh nền động")
                                return@launch
                            }
                            throw t
                        }
                        tempBgPath = file.path
                        // Đọc lại bản nháp mới nhất từ draftJson để không ghi đè các chỉnh sửa khác thực hiện lúc ghi tệp trên IO.
                        val latestDraft = ThemeSpec.decodeRaw(draftJson) ?: draft
                        updateDraft(
                            KeyTemplates.applyFrostedDefaultForImage(
                                latestDraft.copy(
                                    background = latestDraft.background.copy(
                                        type = ThemeBackgroundType.IMAGE,
                                        imageFile = imageFileName,
                                        animatedImage = true,
                                        blurRadius = 0,
                                    ),
                                ),
                            ),
                        )
                        if (prevPath != null && prevPath != file.path) {
                            deleteTempFileAsync(prevPath)
                        }
                    }
                }) { Text("Tiếp tục") }
            },
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Bỏ thay đổi?") },
            text = { Text("Các chỉnh sửa chưa lưu sẽ bị mất.") },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Ở lại") } },
            confirmButton = {
                TextButton(onClick = {
                    val pathToDelete = tempBgPath
                    tempBgPath = null
                    confirmDiscard = false
                    if (pathToDelete != null) deleteTempFileAsync(pathToDelete)
                    onDone()
                }) { Text("Bỏ thay đổi") }
            },
        )
    }
}

private class PreviewViews(
    val keyboard: KeyboardView,
    val effectOverlay: EffectOverlayView,
    val popupOverlay: PopupOverlayView,
) {
    var delegate: KeyboardView.Listener? = null
}

@Composable
private fun PreviewResultBar(
    committed: String,
    composing: String,
    theme: ResolvedKeyboardTheme,
    onClear: () -> Unit,
) {
    val barBg = Color(ThemeColor.blendOver(theme.topBarBg, theme.background.color))
    val barText = Color(theme.topBarText)
    val dividerColor = Color(theme.divider)
    val fullText = committed + composing
    val scroll = rememberScrollState()
    LaunchedEffect(fullText) {
        scroll.scrollTo(scroll.maxValue)
    }

    Column(Modifier.fillMaxWidth().background(barBg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scroll),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (fullText.isEmpty()) {
                    Text(
                        text = "Chạm phím bên dưới để thử…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = barText.copy(alpha = 0.58f),
                        maxLines = 1,
                    )
                } else {
                    Text(
                        text = buildAnnotatedString {
                            append(committed)
                            if (composing.isNotEmpty()) {
                                withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) {
                                    append(composing)
                                }
                            }
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = barText,
                        maxLines = 1,
                    )
                }
            }
            if (fullText.isNotEmpty()) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        painter = AppIcons.close,
                        contentDescription = "Xoá chữ thử",
                        tint = barText.copy(alpha = 0.72f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(dividerColor.copy(alpha = 0.65f)))
    }
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun EditorKeyboardPreview(
    settings: KeyboardSettings,
    theme: ResolvedKeyboardTheme,
    previewBitmap: Bitmap?,
    previewAnimatedDrawable: Drawable?,
    page: Page,
    shiftMode: ShiftState.Mode,
    vietnameseActive: Boolean,
    listener: KeyboardView.Listener,
) {
    val context = LocalContext.current
    val layouts = remember(context) { LayoutRepository(context.assets) }
    val layout = remember(layouts, page, settings.numberRowShown) {
        layouts.get(LayoutChooser.layoutName(page, settings.numberRowShown))
    }
    val latestListener by rememberUpdatedState(listener)

    AndroidView(
        factory = { ctx ->
            val kb = KeyboardView(ctx).apply {
                reserveNavigationInset = false
                drawOwnBackground = true
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
            val effectOverlay = EffectOverlayView(ctx).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
            val popupOverlay = PopupOverlayView(ctx).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
            val views = PreviewViews(kb, effectOverlay, popupOverlay)
            kb.popupOverlay = popupOverlay
            kb.effectOverlay = effectOverlay
            kb.listener = object : KeyboardView.Listener {
                override fun onKey(key: KeySpec) {
                    views.delegate?.onKey(key)
                }

                override fun onKeyLongPress(key: KeySpec): Boolean =
                    views.delegate?.onKeyLongPress(key) ?: false

                override fun onPopupCharacter(key: KeySpec, text: String) {
                    views.delegate?.onPopupCharacter(key, text)
                }

                override fun onCursorSwipe(steps: Int) {
                    views.delegate?.onCursorSwipe(steps)
                }

                override fun onDeleteWordSwipe() {
                    views.delegate?.onDeleteWordSwipe()
                }
            }
            FrameLayout(ctx).apply {
                tag = views
                addView(kb, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
                addView(effectOverlay, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                addView(popupOverlay, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            }
        },
        update = { frame ->
            val views = frame.tag as PreviewViews
            views.delegate = latestListener
            val spaceLabel = if (vietnameseActive) {
                "Tiếng Việt · ${SettingsSummaries.methodName(settings.inputMethod)}"
            } else {
                "English"
            }
            views.keyboard.setState(
                KeyboardView.State(
                    layout = layout,
                    uppercase = shiftMode != ShiftState.Mode.OFF,
                    shiftMode = shiftMode,
                    spaceLabel = spaceLabel,
                    enterLabel = "↵",
                    showHints = settings.showKeyHints,
                ),
            )
            views.keyboard.keyPreviewEnabled = settings.keyPopupEnabled
            views.keyboard.longPressMs = settings.longPressMs.toLong()
            views.keyboard.haptics.enabled = settings.hapticsEnabled
            views.keyboard.setAppearance(KeyboardView.Appearance.from(settings))
            views.keyboard.setTheme(
                newTheme = theme,
                previewBitmap = previewBitmap,
                previewAnimatedDrawable = previewAnimatedDrawable,
            )
            views.effectOverlay.setTheme(theme)
            views.effectOverlay.setEffect(theme.effect)
            views.popupOverlay.setTheme(theme)
        },
        onRelease = { frame ->
            val views = frame.tag as PreviewViews
            views.delegate = null
            views.keyboard.listener = null
            views.keyboard.popupOverlay = null
            views.keyboard.effectOverlay = null
            views.popupOverlay.hide()
            views.effectOverlay.clearEffects()
            views.effectOverlay.hideKeyPreview()
            // Gỡ tham chiếu previewBitmap khi view rời cây Compose để giải phóng bộ nhớ ảnh nền tạm.
            views.keyboard.setTheme(ResolvedKeyboardTheme.default(frame.context), previewBitmap = null)
        },
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Xem trước chủ đề bàn phím" },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BackgroundTab(
    spec: ThemeSpec,
    hasImage: Boolean,
    onUpdate: (ThemeSpec) -> Unit,
    onPickImage: () -> Unit,
    onRecrop: () -> Unit,
    onPickColor: (ColorTarget) -> Unit,
) {
    val bg = spec.background
    val types = listOf(ThemeBackgroundType.SOLID to "Màu đơn", ThemeBackgroundType.GRADIENT to "Gradient", ThemeBackgroundType.IMAGE to "Ảnh")
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        types.forEach { (type, label) ->
            CleanChip(
                label = label,
                selected = bg.type == type,
                onClick = { onUpdate(spec.copy(background = bg.copy(type = type))) },
                modifier = Modifier.weight(1f),
            )
        }
    }

    ColorRow("Màu nền" + if (bg.type == ThemeBackgroundType.IMAGE) " (dự phòng)" else "", bg.color) {
        onPickColor(
            ColorTarget(
                title = "Màu nền",
                initialHex = bg.color,
                applyAllLabel = APPLY_ALL_BG_LABEL,
                applyAllNote = APPLY_ALL_BG_NOTE,
                applyAll = { s, hex -> applyAllBackgroundColors(s, hex) },
            ) { s, hex ->
                val guessedDark = ThemeColor.parse(hex)?.let(ThemeColor::isDark) ?: s.isDark
                s.copy(isDark = guessedDark, background = s.background.copy(color = hex))
            },
        )
    }

    if (bg.type == ThemeBackgroundType.GRADIENT) {
        ColorRow("Màu kết thúc gradient", bg.gradientEnd) {
            onPickColor(
                ColorTarget(
                    title = "Màu kết thúc",
                    initialHex = bg.gradientEnd,
                    applyAllLabel = APPLY_ALL_BG_LABEL,
                    applyAllNote = APPLY_ALL_BG_NOTE,
                    applyAll = { s, hex -> applyAllBackgroundColors(s, hex) },
                ) { s, hex -> s.copy(background = s.background.copy(gradientEnd = hex)) },
            )
        }
        SectionHeader("Góc gradient")
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ThemeBackgroundSpec.VALID_ANGLES.forEach { angle ->
                CleanChip(
                    label = "$angle°",
                    selected = bg.gradientAngle == angle,
                    onClick = { onUpdate(spec.copy(background = bg.copy(gradientAngle = angle))) },
                )
            }
        }
    }

    if (bg.type == ThemeBackgroundType.IMAGE) {
        val imageControlNote = if (!hasImage) "Chọn ảnh nền trước để chỉnh" else null
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onPickImage, modifier = Modifier.weight(1f)) {
                Text(if (hasImage) "Đổi ảnh nền" else "Chọn ảnh nền")
            }
            if (hasImage && !bg.animatedImage) {
                OutlinedButton(onClick = onRecrop) { Text("Cắt lại") }
            }
        }
        if (bg.animatedImage) {
            Note("Đang dùng nền động (GIF/WebP). Chỉnh độ phủ tối bên dưới để chữ dễ đọc hơn.")
        } else {
            SliderRow(
                label = "Độ mờ ảnh nền",
                valueText = "${bg.blurRadius}",
                value = bg.blurRadius.toFloat(),
                range = 0f..ThemeBackgroundSpec.MAX_BLUR_RADIUS.toFloat(),
                steps = ThemeBackgroundSpec.MAX_BLUR_RADIUS - 1,
                onChange = { onUpdate(spec.copy(background = bg.copy(blurRadius = it.roundToInt()))) },
                onDone = {},
                enabled = hasImage,
                note = imageControlNote,
            )
        }
        SliderRow(
            label = "Độ phủ tối",
            valueText = "${bg.dimAlpha}%",
            value = bg.dimAlpha.toFloat(),
            range = 0f..ThemeBackgroundSpec.MAX_DIM_ALPHA.toFloat(),
            steps = 15,
            onChange = { onUpdate(spec.copy(background = bg.copy(dimAlpha = (it / 5f).roundToInt() * 5))) },
            onDone = {},
            enabled = hasImage,
            note = imageControlNote,
        )
    }
}

@Composable
private fun KeyStyleTab(
    spec: ThemeSpec,
    defaultKeyGapDp: Int,
    previewBitmap: Bitmap?,
    onUpdate: (ThemeSpec) -> Unit,
    onPickColor: (ColorTarget) -> Unit,
) {
    val k = spec.key
    val exactTemplate = remember(k) { KeyTemplates.matching(k) }
    var showAllTemplates by rememberSaveable { mutableStateOf(KeyTemplates.isInExtra(k)) }
    val tileBgImage = remember(previewBitmap) {
        previewBitmap?.takeUnless { it.isRecycled }?.asImageBitmap()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Mẫu phím phổ biến",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        TextButton(onClick = { showAllTemplates = !showAllTemplates }) {
            Text(
                text = if (showAllTemplates) "Thu gọn" else "Xem thêm (${KeyTemplates.EXTRA.size})",
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        KeyTemplateGridRows(
            templates = KeyTemplates.POPULAR,
            spec = spec,
            exactTemplate = exactTemplate,
            tileBgImage = tileBgImage,
            onSelect = { onUpdate(it.applyTo(spec)) },
        )
        AnimatedVisibility(
            visible = showAllTemplates,
            enter = expandVertically(tween(200)) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(160)) + fadeOut(tween(120)),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Thêm mẫu phím",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
                KeyTemplateGridRows(
                    templates = KeyTemplates.EXTRA,
                    spec = spec,
                    exactTemplate = exactTemplate,
                    tileBgImage = tileBgImage,
                    onSelect = { onUpdate(it.applyTo(spec)) },
                )
            }
        }
    }

    val caps = remember(k.shape) { k.shape.capabilities() }
    val cornerEnabled = caps.cornerRadius && (!caps.cornerRadiusRequiresOpacity || k.opacity > 0)
    val shownCorner = k.cornerRadiusDp.coerceIn(caps.cornerRadiusRange.first, caps.cornerRadiusRange.last)
    val cornerNote = when {
        !caps.cornerRadius -> "Hình dạng này bo góc cố định"
        caps.cornerRadiusRequiresOpacity && k.opacity == 0 -> "Cần độ mờ đục > 0%"
        else -> null
    }
    val shadowAvailable = caps.shadow && (!caps.shadowRequiresOpacity || k.opacity > 0)
    val shadowNote = when {
        !caps.shadow -> "Không áp dụng cho kiểu phím này"
        caps.shadowRequiresOpacity && k.opacity == 0 -> "Cần độ mờ đục > 0%"
        else -> null
    }
    val borderToggleEnabled = caps.border == KeyBorderMode.OPTIONAL
    val borderShownChecked = when (caps.border) {
        KeyBorderMode.OPTIONAL -> k.borderEnabled
        KeyBorderMode.REQUIRED -> true
        KeyBorderMode.NONE -> false
    }
    val borderToggleNote = when (caps.border) {
        KeyBorderMode.OPTIONAL -> null
        KeyBorderMode.REQUIRED -> "Luôn bật với kiểu phím này"
        KeyBorderMode.NONE -> "Không áp dụng cho kiểu phím này"
    }
    val fillEnabled = caps.keyFillColors && k.opacity > 0
    val fillNote = when {
        !caps.keyFillColors && !caps.opacity -> "Kiểu phím này không tô nền phím thường"
        !caps.keyFillColors -> "Kiểu phím này dùng nền khói tối cố định"
        k.opacity == 0 -> "Cần độ mờ đục > 0%"
        else -> null
    }
    val keyAllNote = if (caps.keyFillColors) {
        "Phím chữ, phím chức năng, khi bấm và màu nhấn"
    } else {
        "Màu khi bấm và màu nhấn"
    }
    val borderAllNote = if (caps.keyFillColors) {
        "Viền, phím chữ, phím chức năng, khi bấm và màu nhấn"
    } else {
        "Viền, màu khi bấm và màu nhấn"
    }

    SectionHeader("Tuỳ chỉnh chi tiết")
    SliderRow(
        label = "Độ mờ đục phím",
        valueText = if (caps.opacity) "${k.opacity}%" else "—",
        value = k.opacity.toFloat(),
        range = 0f..100f,
        steps = 19,
        onChange = { onUpdate(spec.copy(key = k.copy(opacity = (it / 5f).roundToInt() * 5))) },
        onDone = {},
        enabled = caps.opacity,
        note = if (!caps.opacity) "Kiểu phím này không có nền phím thường" else null,
    )
    SliderRow(
        label = caps.cornerRadiusLabel,
        valueText = if (caps.cornerRadius) "$shownCorner dp" else "Cố định",
        value = shownCorner.toFloat(),
        range = caps.cornerRadiusRange.first.toFloat()..caps.cornerRadiusRange.last.toFloat(),
        steps = (caps.cornerRadiusRange.last - caps.cornerRadiusRange.first - 1).coerceAtLeast(0),
        onChange = { onUpdate(spec.copy(key = k.copy(cornerRadiusDp = it.roundToInt()))) },
        onDone = {},
        enabled = cornerEnabled,
        note = cornerNote,
    )
    SettingSwitch(
        label = "Bóng phím",
        checked = if (shadowAvailable) k.shadowEnabled else false,
        enabled = shadowAvailable,
        note = shadowNote,
    ) { onUpdate(spec.copy(key = k.copy(shadowEnabled = it))) }
    SettingSwitch(
        label = "Viền phím",
        checked = borderShownChecked,
        enabled = borderToggleEnabled,
        note = borderToggleNote,
    ) { onUpdate(spec.copy(key = k.copy(borderEnabled = it))) }
    if (borderShownChecked) {
        ColorRow(caps.borderColorLabel, k.borderColor) {
            onPickColor(
                ColorTarget(
                    title = caps.borderColorLabel,
                    initialHex = k.borderColor,
                    allowAlpha = true,
                    applyAllLabel = APPLY_ALL_KEY_LABEL,
                    applyAllNote = borderAllNote,
                    applyAll = { s, hex -> applyAllKeyColors(s, hex, includeBorder = true) },
                ) { s, hex ->
                    s.copy(
                        key = s.key.copy(
                            borderEnabled = if (caps.border == KeyBorderMode.REQUIRED) true else s.key.borderEnabled,
                            borderColor = hex,
                        ),
                    )
                },
            )
        }
        SliderRow(
            label = caps.borderWidthLabel,
            valueText = String.format(Locale.ROOT, "%.1f dp", k.borderWidthDp),
            value = k.borderWidthDp,
            range = ThemeKeySpec.MIN_BORDER_WIDTH_DP..ThemeKeySpec.MAX_BORDER_WIDTH_DP,
            steps = 5,
            onChange = {
                val snapped = (it * 4f).roundToInt() / 4f
                onUpdate(spec.copy(key = k.copy(borderWidthDp = snapped)))
            },
            onDone = {},
        )
    }
    val hasCustomKeySize = k.heightPercent != ThemeKeySpec.DEFAULT_SIZE_PERCENT ||
        k.gapHorizontalDp != null ||
        k.gapVerticalDp != null
    val heightSteps = (ThemeKeySpec.MAX_HEIGHT_PERCENT - ThemeKeySpec.MIN_HEIGHT_PERCENT) / ThemeKeySpec.SIZE_PERCENT_STEP - 1
    val gapSteps = ThemeKeySpec.MAX_GAP_DP - ThemeKeySpec.MIN_GAP_DP - 1
    val shownGapX = k.gapHorizontalDp ?: defaultKeyGapDp
    val shownGapY = k.gapVerticalDp ?: defaultKeyGapDp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 8.dp, top = 13.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Kích thước phím",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (hasCustomKeySize) {
            TextButton(
                onClick = {
                    onUpdate(
                        spec.copy(
                            key = k.copy(
                                heightPercent = ThemeKeySpec.DEFAULT_SIZE_PERCENT,
                                gapHorizontalDp = null,
                                gapVerticalDp = null,
                            ),
                        ),
                    )
                },
            ) {
                Text("Mặc định", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    SliderRow(
        label = "Chiều cao phím",
        valueText = if (k.heightPercent == ThemeKeySpec.DEFAULT_SIZE_PERCENT) "100% (mặc định)" else "${k.heightPercent}%",
        value = k.heightPercent.toFloat(),
        range = ThemeKeySpec.MIN_HEIGHT_PERCENT.toFloat()..ThemeKeySpec.MAX_HEIGHT_PERCENT.toFloat(),
        steps = heightSteps,
        onChange = {
            val snapped = ((it / ThemeKeySpec.SIZE_PERCENT_STEP).roundToInt() * ThemeKeySpec.SIZE_PERCENT_STEP)
                .coerceIn(ThemeKeySpec.MIN_HEIGHT_PERCENT, ThemeKeySpec.MAX_HEIGHT_PERCENT)
            onUpdate(spec.copy(key = k.copy(heightPercent = snapped)))
        },
        onDone = {},
    )
    SliderRow(
        label = "Khe ngang giữa phím",
        valueText = k.gapHorizontalDp?.let { "$it dp" } ?: "Theo bố cục ($defaultKeyGapDp dp)",
        value = shownGapX.toFloat(),
        range = ThemeKeySpec.MIN_GAP_DP.toFloat()..ThemeKeySpec.MAX_GAP_DP.toFloat(),
        steps = gapSteps,
        onChange = {
            val next = it.roundToInt().coerceIn(ThemeKeySpec.MIN_GAP_DP, ThemeKeySpec.MAX_GAP_DP)
            onUpdate(spec.copy(key = k.copy(gapHorizontalDp = next)))
        },
        onDone = {},
        note = "Giảm để phím rộng hơn, tăng để thoáng ảnh nền",
    )
    SliderRow(
        label = "Khe dọc giữa hàng",
        valueText = k.gapVerticalDp?.let { "$it dp" } ?: "Theo bố cục ($defaultKeyGapDp dp)",
        value = shownGapY.toFloat(),
        range = ThemeKeySpec.MIN_GAP_DP.toFloat()..ThemeKeySpec.MAX_GAP_DP.toFloat(),
        steps = gapSteps,
        onChange = {
            val next = it.roundToInt().coerceIn(ThemeKeySpec.MIN_GAP_DP, ThemeKeySpec.MAX_GAP_DP)
            onUpdate(spec.copy(key = k.copy(gapVerticalDp = next)))
        },
        onDone = {},
    )

    SectionHeader("Màu sắc phím")
    ColorRow("Màu phím chữ", k.fillColor, enabled = fillEnabled, note = fillNote) {
        onPickColor(
            ColorTarget(
                title = "Màu phím chữ",
                initialHex = k.fillColor,
                contrastAgainstHex = if (k.opacity >= 60) spec.colors.text else null,
                applyAllLabel = APPLY_ALL_KEY_LABEL,
                applyAllNote = keyAllNote,
                applyAll = { s, hex -> applyAllKeyColors(s, hex) },
            ) { s, hex -> s.copy(key = s.key.copy(fillColor = hex)) },
        )
    }
    ColorRow("Màu phím chức năng", k.functionFillColor, enabled = fillEnabled, note = fillNote) {
        onPickColor(
            ColorTarget(
                title = "Màu phím chức năng",
                initialHex = k.functionFillColor,
                applyAllLabel = APPLY_ALL_KEY_LABEL,
                applyAllNote = keyAllNote,
                applyAll = { s, hex -> applyAllKeyColors(s, hex) },
            ) { s, hex -> s.copy(key = s.key.copy(functionFillColor = hex)) },
        )
    }
    ColorRow("Màu khi bấm phím", k.pressedColor) {
        onPickColor(
            ColorTarget(
                title = "Màu khi bấm phím",
                initialHex = k.pressedColor,
                applyAllLabel = APPLY_ALL_KEY_LABEL,
                applyAllNote = keyAllNote,
                applyAll = { s, hex -> applyAllKeyColors(s, hex) },
            ) { s, hex -> s.copy(key = s.key.copy(pressedColor = hex)) },
        )
    }
    ColorRow("Màu nhấn (Shift / chọn)", k.accentColor) {
        onPickColor(
            ColorTarget(
                title = "Màu nhấn",
                initialHex = k.accentColor,
                applyAllLabel = APPLY_ALL_KEY_LABEL,
                applyAllNote = keyAllNote,
                applyAll = { s, hex -> applyAllKeyColors(s, hex) },
            ) { s, hex ->
                s.copy(key = s.key.copy(accentColor = hex), colors = s.colors.copy(popupAccent = hex))
            },
        )
    }
}

@Composable
private fun TextFontTab(
    spec: ThemeSpec,
    onUpdate: (ThemeSpec) -> Unit,
    onPickColor: (ColorTarget) -> Unit,
) {
    val context = LocalContext.current
    val c = spec.colors
    SectionHeader("Font chữ")
    val ext = LocalProjectBColors.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ThemeFont.entries.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { font ->
                    val family = remember(font.id) { FontFamily(FontCatalog.typeface(context, font.id)) }
                    val selected = spec.font == font.id
                    val cardBorder = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    val cardBg = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else ext.groupSurface
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(ProjectBCornerShape)
                            .background(cardBg)
                            .border(width = if (selected) 1.75.dp else 1.dp, color = cardBorder, shape = ProjectBCornerShape)
                            .semantics { contentDescription = font.displayName }
                            .selectable(selected = selected, role = Role.RadioButton) {
                                onUpdate(spec.copy(font = font.id))
                            }
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Aa",
                            fontFamily = family,
                            fontSize = 22.sp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Text(
                            text = "ĂÂĐ",
                            fontFamily = family,
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = font.shortName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                repeat(3 - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    val textSizePercent = spec.key.textSizePercent
    val textSizeSteps = (ThemeKeySpec.MAX_TEXT_SIZE_PERCENT - ThemeKeySpec.MIN_TEXT_SIZE_PERCENT) / ThemeKeySpec.SIZE_PERCENT_STEP - 1
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 8.dp, top = 11.dp, bottom = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Cỡ chữ trên phím",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (textSizePercent != ThemeKeySpec.DEFAULT_SIZE_PERCENT) {
            TextButton(
                onClick = { onUpdate(spec.copy(key = spec.key.copy(textSizePercent = ThemeKeySpec.DEFAULT_SIZE_PERCENT))) },
            ) {
                Text("Mặc định", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    SliderRow(
        label = "Tỉ lệ chữ & biểu tượng",
        valueText = if (textSizePercent == ThemeKeySpec.DEFAULT_SIZE_PERCENT) "100% (mặc định)" else "$textSizePercent%",
        value = textSizePercent.toFloat(),
        range = ThemeKeySpec.MIN_TEXT_SIZE_PERCENT.toFloat()..ThemeKeySpec.MAX_TEXT_SIZE_PERCENT.toFloat(),
        steps = textSizeSteps,
        onChange = {
            val snapped = ((it / ThemeKeySpec.SIZE_PERCENT_STEP).roundToInt() * ThemeKeySpec.SIZE_PERCENT_STEP)
                .coerceIn(ThemeKeySpec.MIN_TEXT_SIZE_PERCENT, ThemeKeySpec.MAX_TEXT_SIZE_PERCENT)
            onUpdate(spec.copy(key = spec.key.copy(textSizePercent = snapped)))
        },
        onDone = {},
    )
    val textContrastBg = if (spec.key.shape.capabilities().keyFillColors && spec.key.opacity >= 60) {
        spec.key.fillColor
    } else {
        null
    }
    SectionHeader("Màu chữ và bảng phụ")
    ColorRow("Chữ phím chính", c.text) {
        onPickColor(
            ColorTarget(
                title = "Chữ phím chính",
                initialHex = c.text,
                contrastAgainstHex = textContrastBg,
                applyAllLabel = APPLY_ALL_TEXT_LABEL,
                applyAllNote = APPLY_ALL_TEXT_NOTE,
                applyAll = ::applyAllTextColors,
            ) { s, hex ->
                s.copy(colors = s.colors.copy(text = hex))
            },
        )
    }
    ColorRow("Chữ phím chức năng", c.functionText) {
        onPickColor(
            ColorTarget(
                title = "Chữ phím chức năng",
                initialHex = c.functionText,
                applyAllLabel = APPLY_ALL_TEXT_LABEL,
                applyAllNote = APPLY_ALL_TEXT_NOTE,
                applyAll = ::applyAllTextColors,
            ) { s, hex -> s.copy(colors = s.colors.copy(functionText = hex)) },
        )
    }
    ColorRow("Ký tự góc phím", c.hint) {
        onPickColor(
            ColorTarget(
                title = "Ký tự góc phím",
                initialHex = c.hint,
                applyAllLabel = APPLY_ALL_TEXT_LABEL,
                applyAllNote = APPLY_ALL_TEXT_NOTE,
                applyAll = ::applyAllTextColors,
            ) { s, hex -> s.copy(colors = s.colors.copy(hint = hex)) },
        )
    }
    ColorRow("Nền thanh trên cùng", c.topBarBg) {
        onPickColor(
            ColorTarget(
                title = "Nền thanh trên cùng",
                initialHex = c.topBarBg,
                allowAlpha = true,
                applyAllLabel = APPLY_ALL_BG_LABEL,
                applyAllNote = APPLY_ALL_BG_NOTE,
                applyAll = { s, hex -> applyAllBackgroundColors(s, hex, preserveTopBarAlpha = true) },
            ) { s, hex -> s.copy(colors = s.colors.copy(topBarBg = hex)) },
        )
    }
    ColorRow("Chữ thanh trên cùng", c.topBarText) {
        onPickColor(
            ColorTarget(
                title = "Chữ thanh trên cùng",
                initialHex = c.topBarText,
                applyAllLabel = APPLY_ALL_TEXT_LABEL,
                applyAllNote = APPLY_ALL_TEXT_NOTE,
                applyAll = ::applyAllTextColors,
            ) { s, hex -> s.copy(colors = s.colors.copy(topBarText = hex)) },
        )
    }
    ColorRow("Nền bảng nhấn giữ (popup)", c.popupBg) {
        onPickColor(
            ColorTarget(
                title = "Nền popup",
                initialHex = c.popupBg,
                applyAllLabel = APPLY_ALL_BG_LABEL,
                applyAllNote = APPLY_ALL_BG_NOTE,
                applyAll = { s, hex -> applyAllBackgroundColors(s, hex) },
            ) { s, hex -> s.copy(colors = s.colors.copy(popupBg = hex)) },
        )
    }
    ColorRow("Chữ bảng nhấn giữ (popup)", c.popupText) {
        onPickColor(
            ColorTarget(
                title = "Chữ popup",
                initialHex = c.popupText,
                contrastAgainstHex = c.popupBg,
                applyAllLabel = APPLY_ALL_TEXT_LABEL,
                applyAllNote = APPLY_ALL_TEXT_NOTE,
                applyAll = ::applyAllTextColors,
            ) { s, hex -> s.copy(colors = s.colors.copy(popupText = hex)) },
        )
    }
    SettingSwitch("Chủ đề tông tối", spec.isDark, note = "Ảnh hưởng màu lớp phủ mờ trên bảng Emoji, Bộ nhớ tạm và Sticker.") {
        onUpdate(spec.copy(isDark = it))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeneralTab(
    spec: ThemeSpec,
    canReset: Boolean,
    onUpdate: (ThemeSpec) -> Unit,
    onReset: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = spec.name,
            onValueChange = { onUpdate(spec.copy(name = it.take(ThemeSpec.MAX_NAME_LENGTH))) },
            label = { Text("Tên chủ đề") },
            singleLine = true,
            supportingText = { Text("${spec.name.length}/${ThemeSpec.MAX_NAME_LENGTH}") },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "Hiệu ứng mặc định của chủ đề",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            KeyEffectType.entries.forEach { effect ->
                CleanChip(
                    label = effect.displayName,
                    selected = spec.effect == effect,
                    onClick = { onUpdate(spec.copy(effect = effect)) },
                )
            }
        }
        Text(
            text = "Hiệu ứng chạm phím chỉ chạy lúc gõ (không hao pin khi nghỉ); riêng Viền RGB chạy liên tục khi mở bàn phím.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "Bộ âm mặc định của chủ đề",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SoundPack.entries.forEach { pack ->
                CleanChip(
                    label = pack.displayName,
                    selected = spec.soundPack == pack.id,
                    onClick = { onUpdate(spec.copy(soundPack = pack.id)) },
                )
            }
        }
        if (canReset) {
            OutlinedButton(onClick = onReset) { Text("Khôi phục về bản gốc") }
        }
    }
}

@Composable
private fun ColorRow(
    label: String,
    hex: String,
    enabled: Boolean = true,
    note: String? = null,
    onClick: () -> Unit,
) {
    val argb = ThemeColor.parseOrDefault(hex, 0xFF000000.toInt())
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .alpha(if (enabled) 1f else 0.45f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (note != null) {
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            hex.uppercase(),
            style = monoValueStyle(11.5f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp, end = 10.dp),
        )
        Box(
            Modifier
                .size(26.dp)
                .clip(ProjectBCornerShape)
                .background(Color(argb))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, ProjectBCornerShape),
        )
    }
}

@Composable
private fun KeyTemplateGridRows(
    templates: List<KeyTemplate>,
    spec: ThemeSpec,
    exactTemplate: KeyTemplate?,
    tileBgImage: ImageBitmap?,
    onSelect: (KeyTemplate) -> Unit,
) {
    val k = spec.key
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        templates.chunked(4).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { template ->
                    // Giữ đánh dấu dòng hình dạng riêng (3D, Tai mèo, Nền mờ...) ngay cả sau khi người dùng tinh chỉnh bo góc/độ mờ.
                    val selected = template == exactTemplate ||
                        (exactTemplate == null && template.shape != KeyShape.ROUNDED && k.shape == template.shape)
                    KeyTemplateTile(
                        template = template,
                        spec = spec,
                        tileBgImage = tileBgImage,
                        selected = selected,
                        onClick = { onSelect(template) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(4 - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Ô xem trước mẫu phím thu nhỏ dùng đúng `KeyShapeDrawer`, ảnh nền hiện tại và bảng màu bản nháp. */
@Composable
private fun KeyTemplateTile(
    template: KeyTemplate,
    spec: ThemeSpec,
    tileBgImage: ImageBitmap?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalProjectBColors.current
    val previewSpec = remember(template, spec) { template.applyTo(spec) }
    val rawBgStart = ThemeColor.parseOrDefault(
        spec.background.color,
        if (spec.isDark) 0xFF0C0D10.toInt() else 0xFFF1F2F5.toInt(),
    )
    val fillBase = ThemeColor.parseOrDefault(
        previewSpec.key.fillColor,
        if (spec.isDark) 0xFF191C23.toInt() else 0xFFFFFFFF.toInt(),
    )
    // Khi đang ở nền đơn quá gần màu phím (vd trắng 30% trên xám nhạt), tạo nền xanh dịu nhẹ trong ô mẫu để phân biệt rõ các kiểu mờ/kính.
    val lowSolidContrast = spec.background.type == ThemeBackgroundType.SOLID &&
        ThemeColor.contrastRatio(fillBase, rawBgStart) < 1.18
    val bgStart = when {
        lowSolidContrast && !spec.isDark -> 0xFFD2DCE8.toInt()
        lowSolidContrast && spec.isDark -> 0xFF1E2633.toInt()
        else -> rawBgStart
    }
    val bgEnd = when {
        spec.background.type == ThemeBackgroundType.GRADIENT ->
            ThemeColor.parseOrDefault(spec.background.gradientEnd, rawBgStart)
        lowSolidContrast && !spec.isDark -> 0xFFB8C9DC.toInt()
        lowSolidContrast && spec.isDark -> 0xFF141A24.toInt()
        else -> rawBgStart
    }
    val effectiveFill = ThemeColor.withOpacityPercent(fillBase, previewSpec.key.opacity)
    val borderArgb = ThemeColor.parseOrDefault(
        previewSpec.key.borderColor,
        if (spec.isDark) 0x80FFFFFF.toInt() else 0x60111318.toInt(),
    )
    val textArgb = ThemeColor.parseOrDefault(
        spec.colors.text,
        if (spec.isDark) 0xFFF3F4F6.toInt() else 0xFF111318.toInt(),
    )
    val fallbackStroke = (0x73 shl 24) or (textArgb and 0x00FFFFFF)
    val drawer = remember { KeyShapeDrawer() }
    val keyRect = remember { RectF() }

    val cardBorder = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val cardBg = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else ext.groupSurface

    Column(
        modifier = modifier
            .clip(ProjectBCornerShape)
            .background(cardBg)
            .border(width = if (selected) 1.75.dp else 1.dp, color = cardBorder, shape = ProjectBCornerShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(ProjectBCornerShape)
                .background(Brush.linearGradient(listOf(Color(bgStart), Color(bgEnd)))),
            contentAlignment = Alignment.Center,
        ) {
            if (spec.background.type == ThemeBackgroundType.IMAGE && tileBgImage != null) {
                Image(
                    bitmap = tileBgImage,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                val dim = spec.background.dimAlpha.coerceIn(0, ThemeBackgroundSpec.MAX_DIM_ALPHA)
                if (dim > 0) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim / 100f)))
                }
            }
            Canvas(Modifier.fillMaxSize()) {
                val keyH = (size.height * 0.76f).coerceAtLeast(16f)
                // Giữ tỉ lệ giống phím chữ thật để Tròn mềm/Đánh chữ/Trái tim cân tâm, còn Viên thuốc rộng nhẹ dễ phân biệt.
                val aspect = if (template.shape == KeyShape.PILL) 1.38f else 1.04f
                val keyW = minOf(size.width * 0.80f, keyH * aspect)
                val left = (size.width - keyW) * 0.5f
                val top = (size.height - keyH) * 0.5f
                keyRect.set(left, top, left + keyW, top + keyH)
                drawIntoCanvas { canvas ->
                    drawer.drawKey(
                        canvas = canvas.nativeCanvas,
                        bounds = keyRect,
                        shape = template.shape,
                        cornerRadiusPx = template.cornerRadiusDp * density * 0.85f,
                        fillColor = effectiveFill,
                        borderEnabled = template.borderEnabled,
                        borderColor = borderArgb,
                        borderWidthPx = template.borderWidthDp * density * 0.9f,
                        shadowEnabled = template.shadowEnabled,
                        keyOpacity = template.opacity,
                        isPressed = false,
                        isAccentFill = false,
                        isDarkTheme = spec.isDark,
                        fallbackStrokeColor = fallbackStroke,
                        density = density * 0.85f,
                    )
                }
            }
            Text(
                text = "A",
                color = Color(textArgb),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = when (template.shape) {
                    KeyShape.KEYCAP_3D -> Modifier.padding(bottom = 2.dp)
                    KeyShape.CAT_EAR -> Modifier.padding(top = 3.dp)
                    else -> Modifier
                },
            )
        }
        Text(
            text = template.name,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
