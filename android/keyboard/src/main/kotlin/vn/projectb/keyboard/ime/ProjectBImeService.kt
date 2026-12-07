package vn.projectb.keyboard.ime

import android.animation.ValueAnimator
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Paint
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.SystemClock
import android.text.InputType
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.annotation.VisibleForTesting
import androidx.core.content.ContextCompat
import androidx.core.os.UserManagerCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.inputmethod.EditorInfoCompat
import java.io.IOException
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.projectb.data.BuiltInThemes
import vn.projectb.data.ClipboardPolicy
import vn.projectb.data.CustomThemeEntity
import vn.projectb.data.DownloadScheduler
import vn.projectb.data.KeyEffectType
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.MediaItem
import vn.projectb.data.MediaKind
import vn.projectb.data.MediaSource
import vn.projectb.data.OneHanded
import vn.projectb.data.PackEntity
import vn.projectb.data.SettingsRepository
import vn.projectb.data.SoundPack
import vn.projectb.data.ThemeRepository
import vn.projectb.data.ThemeSlot
import vn.projectb.data.UserData
import vn.projectb.keyboard.R
import vn.projectb.keyboard.clipboard.ClipboardCapture
import vn.projectb.keyboard.emoji.EmojiCatalog
import vn.projectb.keyboard.emoji.Kaomoji
import vn.projectb.keyboard.input.CursorKey
import vn.projectb.keyboard.input.CursorTracker
import vn.projectb.keyboard.input.EditAction
import vn.projectb.keyboard.input.EditorPort
import vn.projectb.keyboard.input.FieldPolicy
import vn.projectb.keyboard.input.Graphemes
import vn.projectb.keyboard.input.InputController
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.input.SuggestionFlags
import vn.projectb.keyboard.input.SuggestionListener
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.LayoutChooser
import vn.projectb.keyboard.layout.LayoutRepository
import vn.projectb.keyboard.layout.LayoutSpec
import vn.projectb.keyboard.layout.NumberPad
import vn.projectb.keyboard.layout.Page
import vn.projectb.keyboard.media.MediaLinks
import vn.projectb.keyboard.media.MediaSender
import vn.projectb.keyboard.media.OnlinePreviewCache
import vn.projectb.keyboard.media.ThumbnailCache
import vn.projectb.keyboard.sound.KeySoundKind
import vn.projectb.keyboard.sound.KeySoundPlayer
import vn.projectb.keyboard.theme.BackgroundBitmapCache
import vn.projectb.keyboard.theme.KeyboardBackgroundDrawable
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme
import vn.projectb.keyboard.theme.ThemeResolver
import vn.projectb.keyboard.view.ClipboardPanelView
import vn.projectb.keyboard.view.EffectOverlayView
import vn.projectb.keyboard.view.EmojiPanelView
import vn.projectb.keyboard.view.EmojiSearchBar
import vn.projectb.keyboard.view.KeyboardView
import vn.projectb.keyboard.view.MediaSearchBar
import vn.projectb.keyboard.view.MediaSearchMode
import vn.projectb.keyboard.view.PopupOverlayView
import vn.projectb.keyboard.view.StickerPanelView
import vn.projectb.keyboard.view.StickerTab
import vn.projectb.keyboard.view.SuggestionStripView
import vn.projectb.keyboard.view.ThemePanelEntry
import vn.projectb.keyboard.view.ThemePanelView
import vn.projectb.keyboard.view.ToolbarButton
import vn.projectb.keyboard.view.ToolbarToggleView
import vn.projectb.keyboard.view.ToolbarView
import vn.projectb.keyboard.view.TopBarMode
import vn.projectb.network.CatalogResult
import vn.projectb.network.KeyboardApiClient
import vn.projectb.network.RemoteGifItem
import vn.projectb.suggest.ShortcutExpander
import vn.projectb.suggest.Suggester
import vn.projectb.suggest.Suggestion
import vn.projectb.vietnamese.InputMethod
import vn.projectb.vietnamese.VietnameseEngine

class ProjectBImeService :
    InputMethodService(),
    KeyboardView.Listener,
    SuggestionStripView.Listener,
    ToolbarView.Listener,
    EmojiPanelView.Listener,
    EmojiSearchBar.Listener,
    MediaSearchBar.Listener,
    ClipboardPanelView.Listener,
    StickerPanelView.Listener,
    ThemePanelView.Listener {
    /** Thứ đang chiếm chỗ vùng phím. */
    private enum class Panel { KEYBOARD, EMOJI, CLIPBOARD, STICKER, THEME }

    // Lỗi lọt khỏi coroutine (đọc/ghi cài đặt) chỉ được ghi log: để nó lên luồng chính là sập cả bàn phím.
    // Main: RoomUserStore.load phải quay lại luồng chính, nơi mọi lần đọc/ghi bộ nhớ đệm của nó diễn ra.
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            CoroutineExceptionHandler { _, e -> Log.e(TAG, "Lỗi trong coroutine của bàn phím", e) },
    )
    private val cursor = CursorTracker(SystemClock::uptimeMillis)
    private val editor = ImeEditor()
    private val suggester = Suggester()
    private val shortcutExpander = ShortcutExpander()
    private val controller = InputController(VietnameseEngine(), editor, suggester, shortcutExpander)
    private val shift = ShiftState()
    private lateinit var repository: SettingsRepository
    private lateinit var layouts: LayoutRepository
    private var settings = KeyboardSettings()
    private var page = Page.ALPHABET
    private var keyboardView: KeyboardView? = null
    private var stripView: SuggestionStripView? = null
    private var userData: UserData? = null
    private var dictionaryJob: Job? = null
    private val learningRetry = RetryGate(SystemClock::elapsedRealtime, LEARNING_RETRY_MS)
    private var userDataJob: Job? = null
    private var unlockReceiver: BroadcastReceiver? = null
    private lateinit var clipboardWatcher: ClipboardWatcher
    private lateinit var headphones: Headphones

    // Lưu ở onStartInputView: currentInputEditorInfo có thể chưa có (Robolectric) hoặc vẫn là của ô trước.
    private var fieldInputType = InputType.TYPE_NULL
    private var fieldImeOptions = 0
    private var panel = Panel.KEYBOARD
    private var searching = false
    private var mediaSearching = false
    private var selecting = false

    // Người dùng bấm ▦ để xem thanh công cụ dù vẫn còn gợi ý; gõ từ mới thì thôi.
    private var toolbarRequested = false
    private var lastSuggestions: List<Suggestion> = emptyList()
    private var overlay: PopupOverlayView? = null
    private var effectOverlay: EffectOverlayView? = null
    private var soundPlayer: KeySoundPlayer? = null
    private var toolbarView: ToolbarView? = null
    private var toggleView: ToolbarToggleView? = null
    private var searchBar: EmojiSearchBar? = null
    private var mediaSearchBar: MediaSearchBar? = null
    private var body: FrameLayout? = null
    private var emojiPanel: EmojiPanelView? = null
    private var clipboardPanel: ClipboardPanelView? = null
    private var stickerPanel: StickerPanelView? = null
    private var stickerExtraHeightPx = 0
    private var stickerHeightAnimator: ValueAnimator? = null
    private var themePanel: ThemePanelView? = null
    private data class ThemePanelSnapshot(
        val dark: Boolean,
        val themeId: String,
        val lightThemeId: String,
        val darkThemeId: String,
        val pairEnabled: Boolean,
        val unlocked: Boolean,
        val customThemes: List<CustomThemeEntity>,
    )

    private var themeBackground: KeyboardBackgroundDrawable? = null
    private var backgroundCache: BackgroundBitmapCache? = null
    private var customThemes: List<CustomThemeEntity> = emptyList()
    private var themeJob: Job? = null
    private var themeResolveJob: Job? = null
    private var themeResolveGen = 0
    private var themePanelJob: Job? = null
    private var themePanelGen = 0
    private var lastThemePanelSnapshot: ThemePanelSnapshot? = null
    private var currentTheme: ResolvedKeyboardTheme? = null
    private var lastSystemDark: Boolean? = null

    @get:VisibleForTesting
    internal val currentThemeForTest: ResolvedKeyboardTheme
        get() = currentTheme ?: ResolvedKeyboardTheme.default(this)

    private var catalog: EmojiCatalog? = null
    private var catalogJob: Job? = null
    private var clipboardJob: Job? = null
    private var stickerJob: Job? = null
    private var packListJob: Job? = null
    private var remoteGifJob: Job? = null
    private var mediaSendJob: Job? = null
    private var mediaSearchStatusJob: Job? = null
    private var activeStickerTab: StickerTab = StickerTab.Recent
    private var activeVaultSearchQuery: String = ""
    private var activeGifSearchQuery: String = ""
    private var cachedPacks: List<PackEntity> = emptyList()
    private var thumbnails: ThumbnailCache? = null
    private val mediaSender by lazy { MediaSender(this) }
    private var apiClient: KeyboardApiClient? = null
    private var onlinePreviewCache: OnlinePreviewCache? = null
    private var downloadScheduler: DownloadScheduler? = null

    private fun requireApiClient(): KeyboardApiClient =
        apiClient ?: KeyboardApiClient().also { apiClient = it }

    private fun requirePreviewCache(): OnlinePreviewCache =
        onlinePreviewCache ?: OnlinePreviewCache(applicationContext, requireApiClient()).also { onlinePreviewCache = it }

    private fun requireDownloadScheduler(): DownloadScheduler =
        downloadScheduler ?: DownloadScheduler(applicationContext).also { downloadScheduler = it }

    // Tăng mỗi khi đổi ô nhập: lần gửi ảnh đang chuẩn bị dở (đổi PNG) không được rơi vào ô mới.
    private var fieldSession = 0
    private var recentEmoji: List<String> = emptyList()
    private var emojiTones: Map<String, String> = emptyMap()
    private var searchResults: List<String> = emptyList()

    override fun onCreate() {
        super.onCreate()
        repository = SettingsRepository.get(this)
        layouts = LayoutRepository(assets)
        soundPlayer = KeySoundPlayer(this)
        controller.suggestionListener = SuggestionListener {
            lastSuggestions = it
            stripView?.setSuggestions(it)
            updateTopBar()
        }
        controller.onSuggestionError = { Log.w(TAG, "Lỗi khi tính gợi ý", it) }
        clipboardWatcher = ClipboardWatcher(this, ::onClipboardText).also { it.start() }
        headphones = Headphones(this) { render() }.also { it.start() }
        scope.launch {
            repository.settings
                .catch { e ->
                    Log.w(TAG, "Không đọc được cài đặt, dùng mặc định", e)
                    emit(KeyboardSettings())
                }
                .collect { newSettings ->
                    // Bắt từng lần: lỗi khi áp một bản cài đặt không được làm dừng hẳn việc theo dõi cài đặt.
                    try {
                        applySettings(newSettings)
                    } catch (e: RuntimeException) {
                        Log.e(TAG, "Không áp dụng được cài đặt", e)
                    }
                }
        }
    }

    override fun onDestroy() {
        soundPlayer?.release()
        soundPlayer = null
        themeBackground?.setAnimatedRunning(false)
        effectOverlay?.setPaused(true)
        clipboardWatcher.stop()
        headphones.stop()
        stopAwaitingUnlock()
        mediaSendJob?.cancel()
        mediaSendJob = null
        remoteGifJob?.cancel()
        remoteGifJob = null
        packListJob?.cancel()
        packListJob = null
        mediaSearchStatusJob?.cancel()
        mediaSearchStatusJob = null
        stickerJob?.cancel()
        stickerJob = null
        themeResolveJob = null
        themePanelJob = null
        // Huỷ toàn bộ coroutine trước khi đóng HTTP client để tránh tác vụ đang tải chạm vào client đã đóng.
        scope.cancel()
        apiClient?.close()
        apiClient = null
        onlinePreviewCache = null
        downloadScheduler = null
        stickerHeightAnimator?.cancel()
        stickerHeightAnimator = null
        stickerExtraHeightPx = 0
        thumbnails?.clear()
        backgroundCache?.clear()
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            thumbnails?.clear()
            backgroundCache?.clear()
        }
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View {
        clipboardJob?.cancel()
        clipboardJob = null
        stickerJob?.cancel()
        stickerJob = null
        packListJob?.cancel()
        packListJob = null
        remoteGifJob?.cancel()
        remoteGifJob = null
        mediaSendJob?.cancel()
        mediaSendJob = null
        mediaSearchStatusJob?.cancel()
        mediaSearchStatusJob = null
        themePanelJob?.cancel()
        themePanelJob = null
        themePanelGen++
        lastThemePanelSnapshot = null
        effectOverlay?.setPaused(true)
        val effectView = EffectOverlayView(this).also { effectOverlay = it }
        val popupOverlay = PopupOverlayView(this).also { overlay = it }
        val strip = SuggestionStripView(this).also {
            it.listener = this
            stripView = it
        }
        val toolbar = ToolbarView(this).also {
            it.listener = this
            toolbarView = it
        }
        val search = EmojiSearchBar(this).also {
            it.listener = this
            searchBar = it
        }
        val mediaSearch = MediaSearchBar(this).also {
            it.listener = this
            mediaSearchBar = it
        }
        val toggle = ToolbarToggleView(this).also {
            it.setOnClickListener { onToggleToolbar() }
            toggleView = it
        }
        val keyboard = KeyboardView(this).also {
            it.listener = this
            it.popupOverlay = popupOverlay
            it.effectOverlay = effectView
            it.onNavigationInsetChanged = { syncPanelInsets() }
            // Nền liền mạch do column vẽ qua themeBackground để ảnh/gradient nối suốt từ thanh trên xuống hết phím.
            it.drawOwnBackground = false
            keyboardView = it
        }
        val barHeight = resources.getDimensionPixelSize(R.dimen.suggestion_strip_height)
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        val topContent = FrameLayout(this).apply {
            addView(strip, FrameLayout.LayoutParams(match, wrap))
            addView(toolbar, FrameLayout.LayoutParams(match, wrap))
            addView(search, FrameLayout.LayoutParams(match, wrap))
            addView(mediaSearch, FrameLayout.LayoutParams(match, wrap))
        }
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(toggle, LinearLayout.LayoutParams(barHeight, barHeight))
            addView(topContent, LinearLayout.LayoutParams(0, wrap, 1f))
        }
        val bodyFrame = object : FrameLayout(this) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                // Đo bàn phím trước rồi ép bảng emoji/bộ nhớ tạm đúng chiều cao đó; riêng bảng sticker cho phép nở thêm khi cuộn.
                measureChildWithMargins(keyboard, widthMeasureSpec, 0, heightMeasureSpec, 0)
                val baseHeight = keyboard.measuredHeight
                val desiredHeight = if (panel == Panel.STICKER) baseHeight + stickerExtraHeightPx else baseHeight
                val targetHeight = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.AT_MOST) {
                    minOf(desiredHeight, MeasureSpec.getSize(heightMeasureSpec)).coerceAtLeast(baseHeight)
                } else {
                    desiredHeight
                }
                val wSpec = MeasureSpec.makeMeasureSpec(keyboard.measuredWidth, MeasureSpec.EXACTLY)
                val hSpec = MeasureSpec.makeMeasureSpec(targetHeight, MeasureSpec.EXACTLY)
                for (i in 0 until childCount) {
                    val child = getChildAt(i)
                    if (child !== keyboard && child.visibility != GONE) child.measure(wSpec, hSpec)
                }
                setMeasuredDimension(keyboard.measuredWidth, targetHeight)
            }
        }.apply { addView(keyboard, FrameLayout.LayoutParams(match, wrap)) }
        body = bodyFrame
        // View cũ (trước khi đổi cấu hình) đã bỏ: bảng tạo lại khi mở.
        stickerHeightAnimator?.cancel()
        stickerHeightAnimator = null
        stickerExtraHeightPx = 0
        emojiPanel = null
        clipboardPanel = null
        stickerPanel = null
        themePanel = null
        thumbnails?.clear()
        backgroundCache?.clear()
        themeBackground?.setAnimatedRunning(false)
        val bgCache = backgroundCache ?: BackgroundBitmapCache(scope, maxEntries = 2).also { backgroundCache = it }
        val bgDrawable = KeyboardBackgroundDrawable(bgCache, assets = assets).also { themeBackground = it }
        panel = Panel.KEYBOARD
        searching = false
        clearMediaSearchState()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bgDrawable
            addView(topBar, LinearLayout.LayoutParams(match, wrap))
            addView(bodyFrame, LinearLayout.LayoutParams(match, wrap))
        }
        // Đặt lại currentTheme để toàn bộ view mới tạo luôn được áp chủ đề ngay cả khi cấu hình không đổi ID.
        currentTheme = null
        applyViewSettings()
        applyTheme()
        render()
        controller.refreshSuggestions()
        return FrameLayout(this).apply {
            addView(column, FrameLayout.LayoutParams(match, wrap))
            // Đặt lớp hiệu ứng ngay dưới PopupOverlayView để bảng nhấn giữ luôn nổi trên cùng.
            addView(effectView, FrameLayout.LayoutParams(match, match))
            addView(popupOverlay, FrameLayout.LayoutParams(match, match))
        }
    }

    override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        // Chỉ ở đây EditorInfo mới: khi ẩn rồi hiện lại bàn phím, onStartInputView nhận lại EditorInfo cũ với
        // initialSelStart từ lần chạm đầu, còn tracker thì vẫn nhận bản báo trong lúc ẩn nên đã đúng vị trí.
        cursor.reset(attribute.initialSelStart, attribute.initialSelEnd)
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        fieldSession++
        // Compose dùng chung một View cho nhiều ô nhập nên chuyển ô gửi restarting = true kèm inputType mới.
        val inputTypeChanged = info.inputType != fieldInputType
        fieldInputType = info.inputType
        fieldImeOptions = info.imeOptions
        // Khởi động lại giữa chừng (xoay màn hình ở Chrome...) thì từ đang soạn vẫn là vùng soạn trong ô nhập:
        // không chốt lại thì lần setComposingText kế tiếp sẽ ghi đè mất từ đó.
        if (controller.isComposing) editor.finishComposing()
        controller.resetForNewField()
        controller.fieldAllowsVietnamese = FieldPolicy.allowsVietnamese(info.inputType)
        ensureDictionaries()
        ensureUserData()
        applyFlags(info)
        if (!restarting || inputTypeChanged) {
            shift.reset()
            page = LayoutChooser.initialPage(info.inputType)
            // Ô mới luôn mở ở bàn phím: bảng emoji/bộ nhớ tạm của ô trước không còn đúng chỗ.
            searching = false
            clearMediaSearchState()
            selecting = false
            toolbarRequested = false
            showPanel(Panel.KEYBOARD)
        } else {
            // onFinishInputView đã huỷ luồng theo dõi: khởi động lại cùng ô nhập thì nối lại bảng đang mở.
            watchClipboard()
            watchStickers()
        }
        updateAutoCaps()
        render()
        themeBackground?.setAnimatedRunning(true)
        effectOverlay?.setPaused(false)
        keyboardView?.refreshInsets()
        syncPanelInsets()
        syncSystemNavBarAppearance()
    }

    override fun onWindowShown() {
        super.onWindowShown()
        themeBackground?.setAnimatedRunning(true)
        effectOverlay?.setPaused(false)
        keyboardView?.refreshInsets()
        syncPanelInsets()
        syncSystemNavBarAppearance()
    }

    override fun onWindowHidden() {
        setStickerPanelExpanded(false, animate = false)
        themeBackground?.setAnimatedRunning(false)
        effectOverlay?.setPaused(true)
        super.onWindowHidden()
    }

    // Đổi kiểu điều hướng (cử chỉ ↔ 3 nút) hoặc Dark Mode đổi cấu hình: cập nhật chủ đề và đọc lại chiều cao thanh điều hướng.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val dark = (newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        if (lastSystemDark != dark) {
            lastSystemDark = dark
            applyTheme(isSystemDarkOverride = dark)
        }
        keyboardView?.refreshInsets()
        syncPanelInsets()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        setStickerPanelExpanded(false, animate = false)
        themeBackground?.setAnimatedRunning(false)
        effectOverlay?.setPaused(true)
        overlay?.hide()
        clipboardJob?.cancel()
        clipboardJob = null
        stickerJob?.cancel()
        stickerJob = null
        packListJob?.cancel()
        packListJob = null
        remoteGifJob?.cancel()
        remoteGifJob = null
        mediaSendJob?.cancel()
        mediaSendJob = null
        mediaSearchStatusJob?.cancel()
        mediaSearchStatusJob = null
        themePanelJob?.cancel()
        themePanelJob = null
        themePanelGen++
        lastThemePanelSnapshot = null
        fieldSession++
        // Không sửa chữ: ô nhập có thể đã bỏ vùng soạn, setComposing lúc này sẽ chèn lại chữ.
        controller.commitAsShown()
        super.onFinishInputView(finishingInput)
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        // Người dùng/app dời con trỏ (chạm chỗ khác, chọn chữ, app xoá ô nhập sau khi Gửi): chốt từ đang soạn tại chỗ cũ,
        // bỏ từ trước, quyền hoàn tác và dấu cách tự thêm sau gợi ý vì chúng thuộc về chỗ cũ (kể cả khi không soạn:
        // không thì dấu cách gõ ở chỗ mới bị nuốt như ngay sau gợi ý). Phải hỏi tracker mỗi lần để nó bỏ các vị trí
        // đã được báo.
        val external = cursor.isExternalMove(newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (external) controller.commitAsShown()
        if (!controller.isComposing && updateAutoCaps()) render()
    }

    override fun onKey(key: KeySpec) {
        playKeySound(soundKindFor(key.code))
        try {
            handleKey(key)
        } catch (e: RuntimeException) {
            // Bàn phím không được sập giữa chừng: bỏ từ đang soạn và gõ thẳng ký tự của phím vừa bấm.
            Log.e(TAG, "Lỗi khi xử lý phím $key", e)
            controller.resetForNewField()
            editor.finishComposing()
            if (key.code == KeyCode.CHAR) {
                key.label?.let {
                    editor.commit(withShift(it))
                    shift.onCharacterTyped()
                }
            }
        }
        render()
    }

    override fun onKeyLongPress(key: KeySpec): Boolean {
        return when (key.code) {
            KeyCode.SHIFT -> {
                shift.lock()
                render()
                true
            }
            // Giữ dấu cách cũng mở bảng chọn bàn phím: hàng dưới không có phím 🌐 riêng khi máy có nút đổi bàn phím.
            KeyCode.LANGUAGE, KeyCode.SPACE -> {
                getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
                true
            }
            else -> false
        }
    }

    // KeyboardView đã viết hoa [text] nếu bàn phím đang viết hoa.
    override fun onPopupCharacter(key: KeySpec, text: String) {
        playKeySound(KeySoundKind.STANDARD)
        when {
            searching -> {
                searchBar?.type(text)
                updateSearchResults()
                shift.onCharacterTyped()
            }
            isTypingMediaSearch() -> {
                mediaSearchBar?.type(text)
                updateMediaSearchStatus()
                shift.onCharacterTyped()
            }
            else -> {
                toolbarRequested = false
                runSafely("gõ ký tự từ bảng nhấn giữ") { controller.onLiteral(text) }
                shift.onCharacterTyped()
                if (!controller.isComposing || capsAllCharacters()) updateAutoCaps()
            }
        }
        render()
    }

    override fun onCursorSwipe(steps: Int) {
        if (steps == 0 || searching || isTypingMediaSearch()) return
        val key = if (steps < 0) CursorKey.LEFT else CursorKey.RIGHT
        runSafely("dời con trỏ") { controller.moveCursor(key, select = false, times = abs(steps)) }
        updateAutoCaps()
        render()
    }

    override fun onDeleteWordSwipe() {
        when {
            searching -> {
                searchBar?.clear()
                updateSearchResults()
            }
            isTypingMediaSearch() -> {
                mediaSearchBar?.clear()
                updateMediaSearchStatus()
            }
            else -> {
                runSafely("xoá từ") { controller.deleteWordBefore() }
                updateAutoCaps()
            }
        }
        render()
    }

    override fun onSuggestionPicked(suggestion: Suggestion) {
        try {
            controller.onSuggestionPicked(suggestion)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Lỗi khi chọn gợi ý", e)
            controller.resetForNewField()
            editor.finishComposing()
        }
        updateAutoCaps()
        render()
    }

    override fun onToolbarButton(button: ToolbarButton) {
        when (button) {
            ToolbarButton.EMOJI -> showPanel(Panel.EMOJI)
            ToolbarButton.CLIPBOARD -> showPanel(Panel.CLIPBOARD)
            ToolbarButton.EDIT -> {
                controller.commitAsShown()
                showPanel(Panel.KEYBOARD)
                page = Page.EDIT
                selecting = false
            }
            ToolbarButton.SETTINGS -> openSettings()
            ToolbarButton.ONE_HANDED -> saveSettings("chế độ một tay") { it.toggledOneHanded() }
            ToolbarButton.STICKER ->
                if (FieldPolicy.isPassword(fieldInputType)) {
                    Toast.makeText(this, "Không gửi ảnh vào ô mật khẩu", Toast.LENGTH_SHORT).show()
                } else {
                    showPanel(Panel.STICKER)
                }
            ToolbarButton.THEME -> showPanel(Panel.THEME)
        }
        render()
    }

    override fun onEmoji(text: String) {
        insertEmoji(text)
        render()
    }

    override fun onAlphabet() {
        page = Page.ALPHABET
        selecting = false
        showPanel(Panel.KEYBOARD)
        render()
    }

    override fun onSearch() {
        clearMediaSearchState()
        showPanel(Panel.KEYBOARD)
        page = Page.ALPHABET
        searching = true
        searchBar?.clear()
        ensureEmojiCatalog()
        updateSearchResults()
        render()
    }

    override fun onBackspace() {
        playKeySound(KeySoundKind.DELETE)
        runSafely("xoá") { controller.onBackspace() }
        render()
    }

    override fun onToneChosen(base: String, toned: String) {
        if (isPrivateField()) return
        val data = userData ?: return
        scope.launch { data.emoji.setTone(base, toned) }
    }

    override fun onSearchResultPicked(text: String) {
        insertEmoji(text)
        render()
    }

    override fun onSearchClosed() {
        searching = false
        showPanel(Panel.EMOJI)
        render()
    }

    override fun onMediaSearchModeChanged(mode: MediaSearchMode) {
        updateMediaSearchStatus()
        if (panel == Panel.STICKER) {
            val query = mediaSearchBar?.query.orEmpty()
            applyMediaSearch(query, mode)
        }
    }

    override fun onMediaSearchSubmitted(query: String, mode: MediaSearchMode) {
        mediaSearchStatusJob?.cancel()
        mediaSearchStatusJob = null
        applyMediaSearch(query, mode)
    }

    override fun onMediaSearchFocusRequested() {
        if (mediaSearching && panel != Panel.KEYBOARD) {
            showPanel(Panel.KEYBOARD, keepMediaSearch = true)
            page = Page.ALPHABET
            render()
        }
    }

    override fun onMediaSearchClosed() {
        clearMediaSearchState()
        showPanel(Panel.STICKER)
        render()
    }

    override fun onPaste(text: String) {
        runSafely("dán") { controller.insertText(text) }
        render()
    }

    override fun onPin(id: Long, pinned: Boolean) {
        val data = userData ?: return
        scope.launch { data.clipboard.setPinned(id, pinned) }
    }

    override fun onDelete(id: Long) {
        val data = userData ?: return
        scope.launch { data.clipboard.delete(id) }
    }

    override fun onClearUnpinned() {
        val data = userData ?: return
        scope.launch { data.clipboard.clearUnpinned() }
    }

    private fun handleKey(key: KeySpec) {
        if (searching && handleSearchKey(key)) return
        if (isTypingMediaSearch() && handleMediaSearchKey(key)) return
        toolbarRequested = false
        when (key.code) {
            KeyCode.CHAR -> {
                val label = key.label ?: return
                controller.onCharacter(withShift(label))
                shift.onCharacterTyped()
            }
            KeyCode.SPACE -> controller.onCharacter(" ")
            KeyCode.BACKSPACE -> controller.onBackspace()
            KeyCode.ENTER -> controller.onEnter()
            KeyCode.SHIFT -> shift.onShiftTap(SystemClock.uptimeMillis())
            KeyCode.SYMBOLS -> page = Page.SYMBOLS
            KeyCode.SYMBOLS_SHIFT -> page = Page.SYMBOLS_SHIFT
            KeyCode.ALPHABET -> {
                page = Page.ALPHABET
                selecting = false
            }
            KeyCode.LANGUAGE -> saveSettings("chế độ tiếng Việt") { it.copy(vietnameseEnabled = !it.vietnameseEnabled) }
            KeyCode.LEFT -> controller.moveCursor(CursorKey.LEFT, selecting)
            KeyCode.RIGHT -> controller.moveCursor(CursorKey.RIGHT, selecting)
            KeyCode.UP -> controller.moveCursor(CursorKey.UP, selecting)
            KeyCode.DOWN -> controller.moveCursor(CursorKey.DOWN, selecting)
            KeyCode.HOME -> controller.moveCursor(CursorKey.HOME, selecting)
            KeyCode.END -> controller.moveCursor(CursorKey.END, selecting)
            KeyCode.SELECT -> selecting = !selecting
            KeyCode.SELECT_ALL -> controller.performEdit(EditAction.SELECT_ALL)
            KeyCode.COPY -> finishSelection(EditAction.COPY)
            KeyCode.CUT -> finishSelection(EditAction.CUT)
            KeyCode.PASTE -> finishSelection(EditAction.PASTE)
            KeyCode.ONE_HANDED_SWITCH -> saveSettings("bên gõ một tay") { it.switchedOneHandedSide() }
            KeyCode.ONE_HANDED_EXIT -> saveSettings("chế độ một tay") { it.withOneHanded(OneHanded.OFF) }
        }
        if (key.code != KeyCode.SHIFT && (!controller.isComposing || capsAllCharacters())) updateAutoCaps()
    }

    // Chép/cắt/dán xong thì vùng chọn đã dùng xong: phím mũi tên lại chỉ dời con trỏ.
    private fun finishSelection(action: EditAction) {
        controller.performEdit(action)
        selecting = false
    }

    // Cài đặt đổi từ bàn phím đi qua DataStore như từ app; Flow cài đặt sẽ gọi applySettings để vẽ lại.
    private fun saveSettings(what: String, transform: (KeyboardSettings) -> KeyboardSettings) {
        scope.launch {
            try {
                repository.update(transform)
            } catch (e: IOException) {
                Log.w(TAG, "Không lưu được $what", e)
            }
        }
    }

    /**
     * Phím gõ vào ô tìm emoji thay vì ô nhập. Chữ không qua bộ gõ tiếng Việt: tìm đã bỏ dấu nên `cuoi` là đủ.
     * Trả false cho phím shift, đổi trang, đổi ngôn ngữ để xử lý như thường.
     */
    private fun handleSearchKey(key: KeySpec): Boolean {
        val bar = searchBar ?: return false
        when (key.code) {
            KeyCode.CHAR -> {
                val label = key.label ?: return true
                bar.type(withShift(label))
                shift.onCharacterTyped()
            }
            KeyCode.SPACE -> bar.type(" ")
            KeyCode.BACKSPACE -> bar.backspace()
            // Enter chèn kết quả đầu: gõ "tim" rồi Enter là có ❤️.
            KeyCode.ENTER -> searchResults.firstOrNull()?.let(::insertEmoji)
            else -> return false
        }
        updateSearchResults()
        return true
    }

    private fun isTypingMediaSearch(): Boolean = mediaSearching && panel == Panel.KEYBOARD

    /**
     * Phím gõ vào ô tìm sticker/GIF thay vì ô nhập của ứng dụng.
     * Chế độ `VAULT` chỉ lọc cục bộ; chế độ `GIF` chỉ gọi mạng khi người dùng bấm Xong/Enter.
     */
    private fun handleMediaSearchKey(key: KeySpec): Boolean {
        val bar = mediaSearchBar ?: return false
        when (key.code) {
            KeyCode.CHAR -> {
                val label = key.label ?: return true
                bar.type(withShift(label))
                shift.onCharacterTyped()
                updateMediaSearchStatus()
            }
            KeyCode.SPACE -> {
                bar.type(" ")
                updateMediaSearchStatus()
            }
            KeyCode.BACKSPACE -> {
                bar.backspace()
                updateMediaSearchStatus()
            }
            KeyCode.ENTER -> onMediaSearchSubmitted(bar.query, bar.mode)
            else -> return false
        }
        return true
    }

    private fun updateMediaSearchStatus() {
        mediaSearchStatusJob?.cancel()
        mediaSearchStatusJob = null
        val bar = mediaSearchBar ?: return
        val q = bar.query.trim()
        if (q.isEmpty()) {
            bar.setStatus(null)
            return
        }
        if (bar.mode == MediaSearchMode.GIF) {
            // Không gửi từng ký tự lên mạng khi đang gõ; chỉ báo người dùng nhấn Xong/Enter để tìm GIF.
            bar.setStatus("Nhấn Xong")
            return
        }
        val data = userData ?: return
        mediaSearchStatusJob = scope.launch {
            val matches = try {
                data.media.search(q).first()
            } catch (e: RuntimeException) {
                Log.w(TAG, "Không tìm được trong kho sticker", e)
                return@launch
            }
            if (mediaSearching && bar.mode == MediaSearchMode.VAULT && bar.query.trim() == q) {
                bar.setStatus("${matches.size} kết quả")
            }
        }
    }

    private fun applyMediaSearch(query: String, mode: MediaSearchMode) {
        val clean = query.trim()
        if (mode == MediaSearchMode.GIF) {
            activeGifSearchQuery = clean
            activeVaultSearchQuery = ""
            activeStickerTab = StickerTab.SearchGif
        } else {
            activeVaultSearchQuery = clean
            activeGifSearchQuery = ""
            if (activeStickerTab == StickerTab.SearchGif) {
                activeStickerTab = StickerTab.Recent
            }
        }
        showPanel(Panel.STICKER, keepMediaSearch = true)
        render()
    }

    private fun clearMediaSearchState() {
        mediaSearching = false
        activeVaultSearchQuery = ""
        activeGifSearchQuery = ""
        mediaSearchStatusJob?.cancel()
        mediaSearchStatusJob = null
        mediaSearchBar?.clear()
        mediaSearchBar?.setStatus(null)
    }

    private fun runSafely(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: RuntimeException) {
            // Như onKey: bỏ từ đang soạn chứ không để bàn phím sập.
            Log.e(TAG, "Lỗi khi $what", e)
            controller.resetForNewField()
            editor.finishComposing()
        }
    }

    private fun isPrivateField(): Boolean {
        val info = currentInputEditorInfo ?: return false
        return FieldPolicy.isPrivate(info.inputType, info.imeOptions)
    }

    private fun visibleIf(shown: Boolean): Int = if (shown) View.VISIBLE else View.GONE

    private fun currentTopBarMode(): TopBarMode =
        TopBarMode.of(searching || mediaSearching, lastSuggestions.isNotEmpty(), toolbarRequested)

    private fun updateTopBar() {
        val mode = currentTopBarMode()
        stripView?.visibility = visibleIf(mode == TopBarMode.SUGGESTIONS)
        toolbarView?.visibility = visibleIf(mode == TopBarMode.TOOLBAR)
        searchBar?.visibility = visibleIf(mode == TopBarMode.SEARCH && searching)
        mediaSearchBar?.visibility = visibleIf(mode == TopBarMode.SEARCH && mediaSearching)
        toggleView?.showFor(mode, lastSuggestions.isNotEmpty())
    }

    private fun onToggleToolbar() {
        toolbarRequested = currentTopBarMode() == TopBarMode.SUGGESTIONS
        updateTopBar()
    }

    private fun showPanel(target: Panel, keepMediaSearch: Boolean = false) {
        val frame = body ?: return
        val keyboard = keyboardView ?: return
        val popupOverlay = overlay ?: return
        popupOverlay.hide()
        if (target != Panel.KEYBOARD) {
            effectOverlay?.hideKeyPreview()
            controller.commitAsShown()
            searching = false
        }
        if (!keepMediaSearch) {
            clearMediaSearchState()
        }
        if (target != Panel.STICKER) {
            remoteGifJob?.cancel()
            remoteGifJob = null
        }
        panel = target
        toolbarView?.activeButton = when (target) {
            Panel.EMOJI -> ToolbarButton.EMOJI
            Panel.CLIPBOARD -> ToolbarButton.CLIPBOARD
            Panel.STICKER -> ToolbarButton.STICKER
            Panel.THEME -> ToolbarButton.THEME
            Panel.KEYBOARD -> null
        }
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        if (target == Panel.EMOJI) {
            val view = emojiPanel ?: EmojiPanelView(this, popupOverlay).also {
                it.listener = this
                currentTheme?.let(it::setTheme)
                catalog?.let(it::setCatalog)
                it.setRecent(recentEmoji)
                it.setTones(emojiTones)
                frame.addView(it, FrameLayout.LayoutParams(match, match))
                emojiPanel = it
            }
            view.setPadding(0, 0, 0, keyboard.navigationInset)
            view.showInitialTab()
            ensureEmojiCatalog()
        }
        if (target == Panel.CLIPBOARD) {
            val view = clipboardPanel ?: ClipboardPanelView(this, popupOverlay).also {
                it.listener = this
                currentTheme?.let(it::setTheme)
                frame.addView(it, FrameLayout.LayoutParams(match, match))
                clipboardPanel = it
            }
            view.setPadding(0, 0, 0, keyboard.navigationInset)
        }
        if (target == Panel.STICKER) {
            val cache = thumbnails ?: ThumbnailCache(resources, scope).also { thumbnails = it }
            val view = stickerPanel ?: StickerPanelView(
                context = this,
                thumbnails = cache,
                fileOf = { item -> userData?.media?.fileOrNull(item) },
                previewCache = null,
                baseUrlProvider = { settings.serverBaseUrl },
            ).also {
                it.listener = this
                currentTheme?.let(it::setTheme)
                it.setPacks(cachedPacks)
                it.selectTab(activeStickerTab)
                frame.addView(it, FrameLayout.LayoutParams(match, match))
                stickerPanel = it
            }
            view.setPadding(0, 0, 0, keyboard.navigationInset)
        }
        if (target == Panel.THEME) {
            val cache = backgroundCache ?: BackgroundBitmapCache(scope, maxEntries = 2).also { backgroundCache = it }
            val view = themePanel ?: ThemePanelView(this, cache).also {
                it.listener = this
                currentTheme?.let(it::setTheme)
                frame.addView(it, FrameLayout.LayoutParams(match, match))
                themePanel = it
            }
            view.setPadding(0, 0, 0, keyboard.navigationInset)
            val dark = lastSystemDark ?: ThemeResolver.isSystemDark(this)
            view.resetSlot(if (dark) ThemeSlot.DARK else ThemeSlot.LIGHT)
            refreshThemePanel(force = true)
        }
        if (target != Panel.STICKER) {
            setStickerPanelExpanded(false, animate = false)
        }
        // INVISIBLE chứ không GONE: bàn phím giữ chiều cao cho thân, bảng MATCH_PARENT cao đúng bằng nó.
        keyboard.visibility = if (target == Panel.KEYBOARD) View.VISIBLE else View.INVISIBLE
        emojiPanel?.visibility = visibleIf(target == Panel.EMOJI)
        clipboardPanel?.visibility = visibleIf(target == Panel.CLIPBOARD)
        stickerPanel?.visibility = visibleIf(target == Panel.STICKER)
        themePanel?.visibility = visibleIf(target == Panel.THEME)
        watchClipboard()
        watchStickers()
        updateTopBar()
    }

    override fun onExpandedChanged(expanded: Boolean) {
        setStickerPanelExpanded(expanded, animate = ValueAnimator.areAnimatorsEnabled())
    }

    @VisibleForTesting
    internal fun computeStickerExtraHeightPx(baseHeight: Int): Int {
        if (baseHeight <= 0) return 0
        val dm = resources.displayMetrics
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val extraDp = if (isLandscape) STICKER_EXPAND_EXTRA_LANDSCAPE_DP else STICKER_EXPAND_EXTRA_PORTRAIT_DP
        val desiredExtra = (extraDp * dm.density).roundToInt()
        val maxBodyHeight = (dm.heightPixels * STICKER_EXPAND_MAX_SCREEN_RATIO).roundToInt()
        val allowedExtra = (maxBodyHeight - baseHeight).coerceAtLeast(0)
        return minOf(desiredExtra, allowedExtra)
    }

    @VisibleForTesting
    internal fun setStickerPanelExpanded(expanded: Boolean, animate: Boolean = true) {
        val baseHeight = keyboardView?.measuredHeight ?: 0
        val targetExtra = if (expanded && panel == Panel.STICKER) {
            computeStickerExtraHeightPx(baseHeight)
        } else {
            0
        }
        stickerHeightAnimator?.cancel()
        stickerHeightAnimator = null
        stickerPanel?.setExpanded(expanded && targetExtra > 0, notify = false)
        if (stickerExtraHeightPx == targetExtra) return
        if (!animate) {
            stickerExtraHeightPx = targetExtra
            body?.requestLayout()
            return
        }
        stickerHeightAnimator = ValueAnimator.ofInt(stickerExtraHeightPx, targetExtra).apply {
            duration = STICKER_EXPAND_ANIM_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val value = anim.animatedValue as Int
                if (value != stickerExtraHeightPx) {
                    stickerExtraHeightPx = value
                    body?.requestLayout()
                }
            }
            start()
        }
    }

    private fun syncPanelInsets() {
        val inset = keyboardView?.navigationInset ?: 0
        emojiPanel?.setPadding(0, 0, 0, inset)
        clipboardPanel?.setPadding(0, 0, 0, inset)
        stickerPanel?.setPadding(0, 0, 0, inset)
        themePanel?.setPadding(0, 0, 0, inset)
    }

    private fun ensureEmojiCatalog() {
        if (catalog != null || catalogJob?.isActive == true) return
        catalogJob = scope.launch {
            val loaded = try {
                withContext(Dispatchers.Default) {
                    val text = assets.open(EMOJI_DATA).bufferedReader().use { it.readText() }
                    // Máy cũ thiếu emoji mới trong font: ẩn đi, khỏi hiện ô vuông.
                    val paint = Paint()
                    EmojiCatalog.parse(text) { paint.hasGlyph(it) }
                }
            } catch (e: IOException) {
                Log.e(TAG, "Không đọc được dữ liệu emoji", e)
                return@launch
            }
            catalog = loaded
            emojiPanel?.setCatalog(loaded)
            if (searching) updateSearchResults()
        }
    }

    private fun updateSearchResults() {
        val bar = searchBar ?: return
        val query = bar.query
        searchResults = if (query.isBlank()) {
            recentEmoji
        } else {
            catalog?.search(query)?.map { emojiTones[it.base] ?: it.base }.orEmpty()
        }
        bar.setResults(searchResults)
    }

    private fun insertEmoji(text: String) {
        runSafely("chèn emoji") { controller.insertText(text) }
        // Ô ẩn danh/mật khẩu không để lại dấu vết, kể cả emoji vừa dùng. Mặt chữ không vào danh sách gần đây
        // vì ô lưới emoji quá hẹp cho chúng.
        if (isPrivateField() || text in Kaomoji.ALL) return
        val data = userData ?: return
        scope.launch { data.emoji.recordUse(text) }
    }

    private fun observeEmoji(data: UserData) {
        scope.launch {
            data.emoji.recent
                .catch { e -> Log.w(TAG, "Không đọc được emoji gần đây", e) }
                .collect {
                    recentEmoji = it
                    emojiPanel?.setRecent(it)
                    if (searching) updateSearchResults()
                }
        }
        scope.launch {
            data.emoji.tones
                .catch { e -> Log.w(TAG, "Không đọc được màu da đã chọn", e) }
                .collect {
                    emojiTones = it
                    emojiPanel?.setTones(it)
                }
        }
    }

    /** Chỉ theo dõi CSDL bộ nhớ tạm khi bảng đang mở; mở bảng là lúc dọn mục hết hạn. */
    private fun watchClipboard() {
        clipboardJob?.cancel()
        clipboardJob = null
        val view = clipboardPanel ?: return
        if (panel != Panel.CLIPBOARD) return
        val data = userData
        when {
            !settings.clipboardEnabled -> view.showMessage("Bộ nhớ tạm đang tắt. Bật lại trong ứng dụng ProjectB, mục Bộ nhớ tạm.")
            data == null -> view.showMessage(
                if (UserManagerCompat.isUserUnlocked(this)) "Đang mở bộ nhớ tạm…" else "Mở khoá máy để xem bộ nhớ tạm.",
            )
            else -> {
                val policy = ClipboardPolicy.from(settings)
                clipboardJob = scope.launch {
                    data.clipboard.prune(policy)
                    data.clipboard.items(policy)
                        .catch { e -> Log.w(TAG, "Không đọc được bộ nhớ tạm", e) }
                        .collect { items ->
                            view.setItems(items)
                            view.showMessage(if (items.isEmpty()) "Chữ bạn chép sẽ hiện ở đây. Chạm để dán." else null)
                        }
                }
            }
        }
    }

    /** Chỉ theo dõi kho khi bảng đang mở, như bộ nhớ tạm. */
    private fun watchStickers() {
        stickerJob?.cancel()
        stickerJob = null
        packListJob?.cancel()
        packListJob = null
        remoteGifJob?.cancel()
        remoteGifJob = null
        val view = stickerPanel ?: return
        if (panel != Panel.STICKER) return
        val data = userData
        if (data == null) {
            view.showMessage(if (UserManagerCompat.isUserUnlocked(this)) "Đang mở kho sticker…" else "Mở khoá máy để dùng sticker")
            return
        }
        // Chỉ cấp previewCache sau khi máy đã mở khoá để không tạo OkHttp/chạm cacheDir CE lúc Direct Boot.
        view.setPreviewCache(requirePreviewCache())
        // Chỉ dọn cache gửi ảnh cũ sau khi máy đã mở khoá để tránh chạm vào bộ nhớ CE lúc Direct Boot.
        scope.launch(Dispatchers.IO) { mediaSender.cleanSendCache() }

        packListJob = scope.launch {
            data.packs.packs
                .catch { e -> Log.w(TAG, "Không đọc được danh sách bộ sticker", e) }
                .collect { packs ->
                    cachedPacks = packs
                    view.setPacks(packs)
                    val tab = activeStickerTab
                    if (tab is StickerTab.Pack && packs.none { it.id == tab.id }) {
                        activeStickerTab = StickerTab.Recent
                        view.selectTab(StickerTab.Recent)
                        observeActiveStickerTab(data, view)
                    }
                }
        }
        observeActiveStickerTab(data, view)
    }

    private fun observeActiveStickerTab(data: UserData, view: StickerPanelView) {
        stickerJob?.cancel()
        stickerJob = null
        remoteGifJob?.cancel()
        remoteGifJob = null
        view.selectTab(activeStickerTab)

        if (activeStickerTab == StickerTab.SearchGif) {
            loadRemoteGifs(view, activeGifSearchQuery)
            return
        }
        if (mediaSearching && activeVaultSearchQuery.isNotBlank()) {
            val q = activeVaultSearchQuery
            stickerJob = scope.launch {
                data.media.search(q)
                    .catch { e -> Log.w(TAG, "Không tìm được trong kho sticker", e) }
                    .collect { items ->
                        mediaSearchBar?.setStatus("${items.size} kết quả")
                        view.showItems(items, emptyText = "Không tìm thấy sticker phù hợp", offerImport = false)
                    }
            }
            return
        }
        val flow = when (val tab = activeStickerTab) {
            StickerTab.Recent -> data.media.items
            StickerTab.Favorites -> data.media.favorites
            is StickerTab.Pack -> data.packs.observePackItems(tab.id)
            StickerTab.SearchGif -> return
        }
        stickerJob = scope.launch {
            flow
                .catch { e -> Log.w(TAG, "Không đọc được kho sticker", e) }
                .collect { view.showItems(it) }
        }
    }

    private fun loadRemoteGifs(view: StickerPanelView, query: String) {
        remoteGifJob?.cancel()
        view.showMessage("Đang tải GIF…")
        val baseUrl = settings.serverBaseUrl
        val client = requireApiClient()
        remoteGifJob = scope.launch {
            val result = if (query.isBlank()) {
                client.trendingGifs(baseUrl)
            } else {
                client.searchGifs(baseUrl, query)
            }
            if (panel != Panel.STICKER || activeStickerTab != StickerTab.SearchGif) return@launch
            when (result) {
                is CatalogResult.Fresh -> {
                    val data = result.data
                    val attribution = data.attribution.text.ifBlank { "Powered by ${data.provider.uppercase(Locale.ROOT)}" }
                    val empty = if (query.isBlank()) "Chưa có GIF nổi bật" else "Không tìm thấy GIF nào"
                    view.showRemoteGifs(data.items, data.provider, attribution, emptyText = empty)
                }
                is CatalogResult.CachedOffline -> {
                    val data = result.data
                    val attribution = data.attribution.text.ifBlank { "Powered by ${data.provider.uppercase(Locale.ROOT)}" }
                    view.showRemoteGifs(data.items, data.provider, attribution)
                }
                is CatalogResult.Error -> {
                    view.showRemoteGifs(emptyList(), provider = "", attributionText = null, emptyText = result.message)
                }
            }
        }
    }

    override fun onSelectTab(tab: StickerTab) {
        activeStickerTab = tab
        if (tab == StickerTab.SearchGif) {
            activeVaultSearchQuery = ""
            if (mediaSearching) mediaSearchBar?.setMode(MediaSearchMode.GIF)
        } else {
            activeGifSearchQuery = ""
            activeVaultSearchQuery = ""
            if (mediaSearching) {
                clearMediaSearchState()
                updateTopBar()
            }
        }
        val data = userData ?: return
        val view = stickerPanel ?: return
        observeActiveStickerTab(data, view)
    }

    override fun onOpenSearch(gifMode: Boolean) {
        // Máy chưa mở khoá thì chưa có kho dữ liệu cục bộ và không được mở tìm kiếm.
        if (userData == null) return
        setStickerPanelExpanded(false, animate = false)
        searching = false
        mediaSearching = true
        val mode = if (gifMode) MediaSearchMode.GIF else MediaSearchMode.VAULT
        mediaSearchBar?.let { bar ->
            bar.setMode(mode)
            bar.clear()
            bar.setStatus(null)
        }
        showPanel(Panel.KEYBOARD, keepMediaSearch = true)
        page = Page.ALPHABET
        render()
    }

    override fun onToggleFavorite(item: MediaItem) {
        val data = userData ?: return
        scope.launch { data.media.setFavorite(item.id, !item.isFavorite) }
    }

    override fun onDownloadMedia(item: MediaItem) {
        // Chỉ mục nguồn SERVER được phép tải về máy; nguồn GIPHY/KLIPY chỉ giữ đánh dấu online theo điều khoản API.
        if (!item.canDownloadOffline) return
        requireDownloadScheduler().enqueueMediaItem(item.id, settings.serverBaseUrl, settings.wifiOnlyDownload)
        Toast.makeText(this, "Đã xếp hàng tải về máy", Toast.LENGTH_SHORT).show()
    }

    override fun onRemoveLocalFile(item: MediaItem) {
        val data = userData ?: return
        scope.launch {
            if (data.media.removeLocalFileKeepBookmark(item)) {
                Toast.makeText(this@ProjectBImeService, "Đã xoá file, giữ đánh dấu", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDeleteMedia(item: MediaItem) {
        val data = userData ?: return
        scope.launch {
            data.media.delete(item)
            Toast.makeText(this@ProjectBImeService, "Đã xoá khỏi kho", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onAddItemToPack(item: MediaItem, packId: Long) {
        val data = userData ?: return
        scope.launch {
            data.packs.addItemsToPack(packId, listOf(item.id))
            Toast.makeText(this@ProjectBImeService, "Đã thêm vào bộ", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onEditTagsInApp(item: MediaItem) = onOpenStickerSettings()

    override fun onSendMedia(item: MediaItem) {
        val data = userData ?: return
        val info = currentInputEditorInfo ?: return
        val session = fieldSession
        val accepted = EditorInfoCompat.getContentMimeTypes(info).toList()
        mediaSendJob?.cancel()
        if (item.isDownloaded) {
            val file = data.media.fileOf(item)
            mediaSendJob = scope.launch {
                val prepared = mediaSender.prepare(item, file, accepted)
                finishSendPrepared(prepared, session, info) {
                    // Ô ẩn danh/mật khẩu không được ghi nhận lịch sử sử dụng sticker.
                    if (!isPrivateField()) data.media.markUsed(item.id)
                }
            }
        } else {
            Toast.makeText(this, "Đang tải…", Toast.LENGTH_SHORT).show()
            val baseUrl = settings.serverBaseUrl
            val client = requireApiClient()
            mediaSendJob = scope.launch {
                val prepared = mediaSender.prepareOnline(item, baseUrl, client, accepted)
                finishSendPrepared(prepared, session, info) {
                    if (!isPrivateField()) data.media.markUsed(item.id)
                }
            }
        }
    }

    override fun onSendRemoteGif(gif: RemoteGifItem) {
        val info = currentInputEditorInfo ?: return
        val session = fieldSession
        val accepted = EditorInfoCompat.getContentMimeTypes(info).toList()
        val baseUrl = settings.serverBaseUrl
        val client = requireApiClient()
        Toast.makeText(this, "Đang tải…", Toast.LENGTH_SHORT).show()
        mediaSendJob?.cancel()
        mediaSendJob = scope.launch {
            val prepared = mediaSender.prepareRemoteGif(gif, baseUrl, client, accepted)
            finishSendPrepared(prepared, session, info) {}
        }
    }

    override fun onBookmarkRemoteGif(gif: RemoteGifItem, provider: String) {
        val data = userData ?: return
        val source = if (provider.equals("klipy", ignoreCase = true)) MediaSource.KLIPY else MediaSource.GIPHY
        scope.launch {
            val id = data.media.upsertOnlineBookmark(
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
                Toast.makeText(this@ProjectBImeService, "Đã lưu đánh dấu vào kho", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private suspend fun finishSendPrepared(
        prepared: MediaSender.Prepared,
        session: Int,
        info: EditorInfo,
        onCommitted: suspend () -> Unit,
    ) {
        if (session != fieldSession) return
        // Ô nhập đã tách kết nối trong lúc chuẩn bị: bỏ qua để không bật nhầm bảng chia sẻ.
        val connection = currentInputConnection ?: return
        when (prepared) {
            MediaSender.Prepared.Missing ->
                Toast.makeText(this@ProjectBImeService, "Không gửi được ảnh này", Toast.LENGTH_SHORT).show()
            is MediaSender.Prepared.Share -> shareMedia(prepared, info)
            is MediaSender.Prepared.Commit ->
                if (mediaSender.commit(prepared, connection, info)) {
                    onCommitted()
                } else {
                    shareMedia(prepared.fallbackShare, info)
                }
        }
    }

    // Không đánh dấu đã dùng: không biết người dùng có gửi thật trong bảng chia sẻ hay không.
    private fun shareMedia(prepared: MediaSender.Prepared.Share, info: EditorInfo) {
        try {
            mediaSender.share(prepared, info.packageName, this)
            Toast.makeText(this, "Ô này không nhận ảnh trực tiếp, đã mở chia sẻ", Toast.LENGTH_SHORT).show()
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Không mở được bảng chia sẻ", e)
            Toast.makeText(this, "Không gửi được ảnh này", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onMissingMedia(item: MediaItem) {
        val data = userData ?: return
        if (item.canDownloadOffline) {
            // Mục từ máy chủ còn fullUrl: chỉ xoá localPath để giữ nguyên yêu thích, bộ và tag thay vì xoá cả bản ghi.
            scope.launch { data.media.clearLocalPath(item.id) }
            Toast.makeText(this, "Tệp ngoại tuyến bị thiếu, đã chuyển về đánh dấu trực tuyến", Toast.LENGTH_SHORT).show()
        } else {
            scope.launch { data.media.delete(item) }
            Toast.makeText(this, "Ảnh không còn, đã xoá khỏi kho", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onOpenStickerSettings() = openAppRoute(
        route = MediaLinks.STICKERS_ROUTE,
        what = "màn hình sticker",
        // Giữ CLEAR_TASK để luồng mở màn hình sticker từ bàn phím luôn bắt đầu trên task sạch của ứng dụng.
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK,
    )

    override fun onSelectTheme(themeId: String, targetSlot: ThemeSlot?) {
        saveSettings("chủ đề bàn phím") { it.withThemeSelection(themeId, targetSlot) }
    }

    override fun onOpenThemesApp() = openAppRoute(MediaLinks.THEMES_ROUTE, "màn hình chủ đề")

    private fun openAppRoute(
        route: String,
        what: String,
        flags: Int = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
    ) {
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return
        intent.putExtra(MediaLinks.EXTRA_ROUTE, route)
        intent.addFlags(flags)
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Không mở được $what", e)
        }
    }

    private fun onClipboardText(text: String, sensitive: Boolean) {
        // Bàn phím mới khởi động (chưa mở ô nhập nào) vẫn phải nạp kho dữ liệu nếu máy đã mở khoá để không sót chữ chép từ app khác.
        ensureUserData()
        val data = userData
        val info = currentInputEditorInfo
        val allowed = ClipboardCapture.allowed(
            enabled = settings.clipboardEnabled,
            unlocked = data != null,
            inputType = info?.inputType ?: InputType.TYPE_NULL,
            imeOptions = info?.imeOptions ?: 0,
            sensitive = sensitive,
        )
        if (!allowed || data == null) return
        val policy = ClipboardPolicy.from(settings)
        scope.launch { data.clipboard.add(text, policy) }
    }

    private fun openSettings() {
        // App cài đặt và bàn phím chung một APK nên màn hình chính của gói này là màn hình cài đặt.
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Không mở được cài đặt", e)
        }
    }

    private fun capsAllCharacters(): Boolean =
        ((currentInputEditorInfo?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS) != 0

    // Locale.ROOT: tránh lỗi 'i' thành 'İ' khi máy đặt ngôn ngữ Thổ Nhĩ Kỳ
    private fun withShift(label: String): String =
        if (page == Page.ALPHABET && shift.isUpper) label.uppercase(Locale.ROOT) else label

    private fun applySettings(newSettings: KeyboardSettings) {
        settings = newSettings
        // Đặt trước updateConfig: đổi kiểu dấu thì updateConfig tính lại gợi ý, phải theo kiểu mới.
        val toneStyleChanged = suggester.newToneStyle != newSettings.newToneStyle
        suggester.newToneStyle = newSettings.newToneStyle
        controller.vietnameseEnabled = newSettings.vietnameseEnabled
        controller.updateConfig(newSettings.toEngineConfig())
        applyFlags(currentInputEditorInfo)
        if (toneStyleChanged) controller.refreshSuggestions()
        applyViewSettings()
        applyTheme()
        // Đổi số mục, hạn dùng hay tắt bộ nhớ tạm trong lúc bảng đang mở.
        watchClipboard()
        render()
    }

    private fun applyTheme(isSystemDarkOverride: Boolean? = null) {
        val dark = isSystemDarkOverride ?: lastSystemDark ?: ThemeResolver.isSystemDark(this).also { lastSystemDark = it }
        val activeId = settings.activeThemeId(dark)
        val repo = userData?.themes
        if (activeId.startsWith(ThemeRepository.CUSTOM_PREFIX) && repo != null) {
            val settingsSnapshot = settings
            val entitiesSnapshot = customThemes
            themeResolveJob?.cancel()
            val gen = ++themeResolveGen
            themeResolveJob = scope.launch {
                val resolved = withContext(Dispatchers.IO) {
                    ThemeResolver.resolve(this@ProjectBImeService, settingsSnapshot, dark, repo, entitiesSnapshot)
                }
                if (gen == themeResolveGen) pushTheme(resolved)
            }
        } else {
            // Giữ builtin:* và Direct Boot đồng bộ để đổi Dark Mode hoặc lúc chưa mở khoá có hiệu lực tức thì.
            themeResolveJob?.cancel()
            themeResolveJob = null
            ++themeResolveGen
            pushTheme(ThemeResolver.resolve(this, settings, dark, repo, customThemes))
        }
        if (panel == Panel.THEME) refreshThemePanel(force = false)
    }

    private fun pushTheme(resolved: ResolvedKeyboardTheme) {
        if (resolved == currentTheme) return
        currentTheme = resolved
        themeBackground?.setTheme(resolved)
        keyboardView?.setTheme(resolved)
        stripView?.setTheme(resolved)
        toolbarView?.setTheme(resolved)
        toggleView?.setTheme(resolved)
        searchBar?.setTheme(resolved)
        mediaSearchBar?.setTheme(resolved)
        overlay?.setTheme(resolved)
        effectOverlay?.setTheme(resolved)
        emojiPanel?.setTheme(resolved)
        clipboardPanel?.setTheme(resolved)
        stickerPanel?.setTheme(resolved)
        themePanel?.setTheme(resolved)
        syncFeedbackWithTheme(resolved)
        syncSystemNavBarAppearance(resolved)
    }

    private fun syncSystemNavBarAppearance(theme: ResolvedKeyboardTheme? = currentTheme) {
        val win = window?.window ?: return
        val resolved = theme ?: return
        try {
            // Đổi màu icon thanh điều hướng hệ thống (⌄ ẩn bàn phím, 🌐 đổi bộ gõ, vạch cử chỉ) tương phản với nền theme.
            WindowInsetsControllerCompat(win, win.decorView).isAppearanceLightNavigationBars = !resolved.isDark
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                win.isNavigationBarContrastEnforced = false
            }
        } catch (_: RuntimeException) {
            // Bỏ qua trên môi trường cửa sổ chưa gắn hẳn (vd. Robolectric).
        }
    }

    private fun refreshThemePanel(force: Boolean = false) {
        val view = themePanel ?: return
        val dark = lastSystemDark ?: ThemeResolver.isSystemDark(this)
        val settingsSnapshot = settings
        val repo = userData?.themes
        val customSnapshot = customThemes
        val snapshot = ThemePanelSnapshot(
            dark = dark,
            themeId = settingsSnapshot.themeId,
            lightThemeId = settingsSnapshot.lightThemeId,
            darkThemeId = settingsSnapshot.darkThemeId,
            pairEnabled = settingsSnapshot.themePairEnabled,
            unlocked = repo != null,
            customThemes = customSnapshot,
        )
        if (!force && snapshot == lastThemePanelSnapshot) return
        lastThemePanelSnapshot = snapshot

        val builtInEntries = BuiltInThemes.all(Build.VERSION.SDK_INT).map { entry ->
            ThemePanelEntry(entry.id, entry.name, ThemeResolver.resolveById(this, entry.id, dark, null), isCustom = false)
        }
        if (repo == null) {
            themePanelJob?.cancel()
            themePanelJob = null
            ++themePanelGen
            view.setData(
                entries = builtInEntries,
                singleSelectedId = settingsSnapshot.themeId,
                lightSelectedId = settingsSnapshot.lightThemeId,
                darkSelectedId = settingsSnapshot.darkThemeId,
                pairEnabled = settingsSnapshot.themePairEnabled,
                unlocked = false,
            )
            return
        }
        themePanelJob?.cancel()
        val gen = ++themePanelGen
        themePanelJob = scope.launch {
            val customEntries = withContext(Dispatchers.IO) {
                customSnapshot.mapNotNull { entity ->
                    val spec = repo.loadSpecFromDir(entity.dirName) ?: return@mapNotNull null
                    val bg = repo.backgroundFileFor(entity.dirName, spec.background.imageFile)
                    ThemePanelEntry(
                        entity.id,
                        entity.name,
                        ResolvedKeyboardTheme.fromSpec(entity.id, spec, bg, entity.updatedAt),
                        isCustom = true,
                    )
                }
            }
            if (gen != themePanelGen) return@launch
            val currentView = themePanel ?: return@launch
            if (currentView !== view) return@launch
            currentView.setData(
                entries = customEntries + builtInEntries,
                singleSelectedId = settingsSnapshot.themeId,
                lightSelectedId = settingsSnapshot.lightThemeId,
                darkSelectedId = settingsSnapshot.darkThemeId,
                pairEnabled = settingsSnapshot.themePairEnabled,
                unlocked = true,
            )
        }
    }

    private fun applyViewSettings() {
        keyboardView?.let {
            it.longPressMs = settings.longPressMs.toLong()
            it.haptics.enabled = settings.hapticsEnabled
            it.keyPreviewEnabled = settings.keyPopupEnabled
            it.setAppearance(KeyboardView.Appearance.from(settings))
        }
        stripView?.haptics?.enabled = settings.hapticsEnabled
        toolbarView?.haptics?.enabled = settings.hapticsEnabled
        syncFeedbackWithTheme(currentTheme)
    }

    private fun syncFeedbackWithTheme(theme: ResolvedKeyboardTheme?) {
        val themeEffect = theme?.effect ?: KeyEffectType.NONE
        val themeSoundPack = theme?.soundPack ?: SoundPack.SYSTEM.id
        effectOverlay?.setEffect(settings.effectiveKeyEffect(themeEffect))
        if (settings.soundEnabled) {
            soundPlayer?.preload(settings.effectiveSoundPack(themeSoundPack))
        }
    }

    private fun playKeySound(kind: KeySoundKind) {
        val pack = settings.effectiveSoundPack(currentTheme?.soundPack ?: SoundPack.SYSTEM.id)
        soundPlayer?.play(pack, kind, settings.soundVolume, settings.soundEnabled)
    }

    private fun soundKindFor(code: KeyCode): KeySoundKind = when (code) {
        KeyCode.SPACE -> KeySoundKind.SPACE
        KeyCode.BACKSPACE -> KeySoundKind.DELETE
        KeyCode.ENTER -> KeySoundKind.ENTER
        else -> KeySoundKind.STANDARD
    }

    private fun applyFlags(info: EditorInfo?) {
        val inputType = info?.inputType ?: InputType.TYPE_NULL
        val imeOptions = info?.imeOptions ?: 0
        val learningReady = userData?.userStore?.isLoaded == true
        controller.flags = SuggestionFlags(
            suggestions = settings.suggestionsEnabled && FieldPolicy.allowsSuggestions(inputType),
            // Trước khi mở khoá, tự sửa chạy với dữ liệu học rỗng (có thể sửa từ người dùng đã học): chấp nhận.
            autocorrect = settings.autocorrectEnabled && FieldPolicy.allowsAutocorrect(inputType),
            shortcuts = settings.shortcutsEnabled && FieldPolicy.allowsSuggestions(inputType),
            learning = settings.learningEnabled && learningReady && FieldPolicy.allowsLearning(inputType, imeOptions),
        )
    }

    private fun ensureDictionaries() {
        if (dictionaryJob?.isActive == true) return
        if (suggester.vietnamese != null && suggester.english != null) return
        val cache = DictionaryCache.shared(this)
        dictionaryJob = scope.launch {
            // Lấy cả hai trước khi chờ để hai file nạp song song; file đã nạp xong (service trước) thì trả ngay.
            val vietnamese = cache.get(VI_DICT)
            val english = cache.get(EN_DICT)
            suggester.vietnamese = vietnamese.await()
            suggester.english = english.await()
            controller.refreshSuggestions()
        }
    }

    /**
     * Nạp dữ liệu học và gõ tắt. CSDL nằm ở vùng chỉ mở được sau khi mở khoá máy: lúc Direct Boot thì gõ không học,
     * gõ tắt dùng danh sách mặc định, và chờ ACTION_USER_UNLOCKED để nạp. Nạp lỗi thì thử lại ở ô nhập sau, nhưng
     * không quá một lần mỗi [LEARNING_RETRY_MS]: mỗi lần thử là cắt bớt và đọc lại toàn bộ CSDL.
     */
    private fun ensureUserData() {
        if (userData != null || userDataJob?.isActive == true) return
        if (!UserManagerCompat.isUserUnlocked(this)) {
            awaitUnlock()
            // Máy có thể vừa mở khoá giữa lúc kiểm tra và lúc đăng ký nhận tin.
            if (!UserManagerCompat.isUserUnlocked(this)) return
        }
        stopAwaitingUnlock()
        if (!learningRetry.allows()) return
        val data = try {
            UserData.get(this)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Không mở được dữ liệu học, tắt học từ", e)
            learningRetry.onFailure()
            return
        }
        userDataJob = scope.launch {
            if (!data.userStore.load()) {
                Log.i(TAG, "nạp dữ liệu học lỗi, sẽ thử lại")
                learningRetry.onFailure()
                return@launch
            }
            Log.i(TAG, "nạp dữ liệu học xong")
            userData = data
            suggester.user = data.userStore
            applyFlags(currentInputEditorInfo)
            controller.refreshSuggestions()
            observeEmoji(data)
            watchClipboard()
            watchStickers()
            themeJob?.cancel()
            themeJob = scope.launch {
                data.themes.themes
                    .catch { e -> Log.w(TAG, "Không đọc được danh sách chủ đề", e) }
                    .collect { list ->
                        customThemes = list
                        applyTheme()
                    }
            }
            // syncShortcuts thu thập Flow vô hạn từ Room: chạy coroutine riêng để không chặn observeEmoji và watchClipboard.
            scope.launch {
                syncShortcuts(data.shortcuts.shortcuts, shortcutExpander::update) { message, e -> Log.w(TAG, message, e) }
            }
        }
    }

    private fun awaitUnlock() {
        if (unlockReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                learningRetry.open()
                ensureUserData()
            }
        }
        // ACTION_USER_UNLOCKED là tin hệ thống được bảo vệ, chỉ hệ thống gửi được nên EXPORTED không mở thêm gì.
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(Intent.ACTION_USER_UNLOCKED),
            ContextCompat.RECEIVER_EXPORTED,
        )
        unlockReceiver = receiver
    }

    private fun stopAwaitingUnlock() {
        val receiver = unlockReceiver ?: return
        unlockReceiver = null
        try {
            unregisterReceiver(receiver)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Bộ nhận tin mở khoá đã bị gỡ", e)
        }
    }

    /** Trả về true nếu trạng thái shift đổi. */
    private fun updateAutoCaps(): Boolean {
        val before = shift.mode
        val info = currentInputEditorInfo
        // Ô viết hoa toàn bộ thì luôn viết hoa, kể cả giữa từ đang soạn; còn lại getCursorCapsMode xét đầu từ/đầu câu.
        val wantsCaps = info != null && (
            capsAllCharacters() ||
                (info.inputType and CAP_FLAGS) != 0 &&
                (currentInputConnection?.getCursorCapsMode(info.inputType) ?: 0) != 0
            )
        shift.setAutoCaps(wantsCaps)
        return shift.mode != before
    }

    private fun render() {
        updateTopBar()
        val view = keyboardView ?: return
        // Độc lập với maskCharacters (tai nghe): luôn tắt bong bóng phóng to ký tự ở ô mật khẩu để tránh lộ chữ trên màn hình.
        view.isPasswordField = FieldPolicy.isPassword(fieldInputType)
        try {
            val layout = currentLayout()
            val info = currentInputEditorInfo
            view.setState(
                KeyboardView.State(
                    layout = layout,
                    uppercase = page == Page.ALPHABET && shift.isUpper,
                    shiftMode = shift.mode,
                    spaceLabel = spaceLabel(),
                    enterLabel = FieldPolicy.enterLabel(info?.imeOptions ?: fieldImeOptions, info?.inputType ?: fieldInputType),
                    showHints = settings.showKeyHints,
                    selecting = selecting,
                    maskCharacters = maskCharacters(),
                ),
            )
        } catch (e: IOException) {
            Log.e(TAG, "Không đọc được bố cục phím", e)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Không dựng được bàn phím", e)
        }
    }

    private fun currentLayout(): LayoutSpec {
        val layout = layouts.get(LayoutChooser.layoutName(page, settings.numberRowShown))
        return if (page == Page.NUMBER) NumberPad.adapt(layout, fieldInputType) else layout
    }

    // Phím cách của bàn phím điện thoại chỉ rộng một ô: tên kiểu gõ không vừa và cũng chẳng có tác dụng ở đó.
    private fun spaceLabel(): String = when {
        page == Page.PHONE -> "␣"
        controller.isVietnameseActive -> "Tiếng Việt · ${methodName()}"
        else -> "English"
    }

    // Ô mật khẩu: TalkBack chỉ đọc "dấu chấm" cho phím ký tự, trừ khi đang đeo tai nghe.
    private fun maskCharacters(): Boolean = FieldPolicy.isPassword(fieldInputType) && !headphones.connected

    private fun methodName(): String = when (settings.inputMethod) {
        InputMethod.TELEX -> "Telex"
        InputMethod.VNI -> "VNI"
        InputMethod.VIQR -> "VIQR"
    }

    private inner class ImeEditor : EditorPort {
        override fun setComposing(text: String) {
            val ic = currentInputConnection ?: return
            ic.setComposingText(text, 1)
            cursor.onSetComposing(text)
        }

        override fun finishComposing() {
            val ic = currentInputConnection ?: return
            ic.finishComposingText()
            cursor.onFinishComposing()
        }

        override fun commit(text: String) {
            val ic = currentInputConnection ?: return
            ic.commitText(text, 1)
            cursor.onCommit(text)
        }

        // Tự xoá thay vì gửi phím DEL để biết trước con trỏ về đâu: DEL có thể bỏ cả cụm emoji. Riêng khi trước
        // con trỏ không còn gì thì vẫn gửi DEL, vì nhiều app dựa vào đó (ô OTP lùi về ô trước, chip bị xoá).
        override fun deleteBackward(before: String?) {
            val ic = currentInputConnection ?: return
            // Ô TYPE_NULL (vd. terminal) chỉ hiểu phím thật.
            if ((currentInputEditorInfo?.inputType ?: InputType.TYPE_NULL) == InputType.TYPE_NULL) return deleteByKey()
            if (!ic.getSelectedText(0).isNullOrEmpty()) {
                ic.commitText("", 1)
                cursor.onCommit("")
                return
            }
            val text = before ?: ic.getTextBeforeCursor(EditorPort.DELETE_LOOKBACK, 0)?.toString() ?: return deleteByKey()
            val length = Graphemes.lastLength(text)
            if (length == 0) return deleteByKey()
            ic.deleteSurroundingText(length, 0)
            cursor.onDeleteBackward(length)
        }

        private fun deleteByKey() {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            cursor.onUnknownEdit()
        }

        override fun performEnter() {
            val info = currentInputEditorInfo
            if (info != null && FieldPolicy.enterPerformsAction(info.imeOptions, info.inputType)) {
                currentInputConnection?.performEditorAction(info.imeOptions and EditorInfo.IME_MASK_ACTION)
            } else {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
            }
            cursor.onUnknownEdit()
        }

        override fun pressCursorKey(key: CursorKey, select: Boolean) {
            val ic = currentInputConnection ?: return
            val code = when (key) {
                CursorKey.LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
                CursorKey.RIGHT -> KeyEvent.KEYCODE_DPAD_RIGHT
                CursorKey.UP -> KeyEvent.KEYCODE_DPAD_UP
                CursorKey.DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
                CursorKey.HOME -> KeyEvent.KEYCODE_MOVE_HOME
                CursorKey.END -> KeyEvent.KEYCODE_MOVE_END
            }
            val meta = if (select) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0
            val now = SystemClock.uptimeMillis()
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, meta))
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0, meta))
            // Con trỏ đi bao xa do ô nhập quyết (theo cụm chữ, theo dòng): chờ onUpdateSelection báo lại.
            cursor.onUnknownEdit()
        }

        override fun performEdit(action: EditAction) {
            val ic = currentInputConnection ?: return
            val id = when (action) {
                EditAction.SELECT_ALL -> android.R.id.selectAll
                EditAction.COPY -> android.R.id.copy
                EditAction.CUT -> android.R.id.cut
                EditAction.PASTE -> android.R.id.paste
            }
            ic.performContextMenuAction(id)
            cursor.onUnknownEdit()
        }

        override fun textBeforeCursor(n: Int): String? =
            currentInputConnection?.getTextBeforeCursor(n, 0)?.toString()

        override fun textAfterCursor(n: Int): String? =
            currentInputConnection?.getTextAfterCursor(n, 0)?.toString()

        override fun cursorPosition(): Int? = cursor.position()

        // Con trỏ và vùng soạn không đổi nên ô nhập không báo gì, tracker cũng không cần ghi.
        override fun deleteAfterCursor(length: Int) {
            currentInputConnection?.deleteSurroundingText(0, length)
        }

        // Xoá rồi soạn lại đúng chữ đó, tính từ con trỏ thật, thay cho setComposingRegion theo vị trí tracker đoán.
        // Tracker vẫn ghi vị trí dự đoán: thường là đúng, còn nếu có lần chạm chưa báo thì bản báo của lần chạm sẽ
        // bị coi là dời con trỏ từ bên ngoài và từ được chốt nguyên trạng, chữ trong ô nhập vẫn đúng.
        // Chữ được ghi lại nên mất định dạng app gắn trên từ đó (link, nhắc tên, gạch chân chính tả): chấp nhận được.
        override fun recomposeBeforeCursor(length: Int, text: String): Boolean {
            val ic = currentInputConnection ?: return false
            ic.beginBatchEdit()
            try {
                if (!ic.deleteSurroundingText(length, 0)) return false
                cursor.onDeleteBackward(length)
                if (!ic.setComposingText(text, 1)) return false
                cursor.onSetComposing(text)
                return true
            } finally {
                ic.endBatchEdit()
            }
        }

        // Gộp thành một lần sửa để ô nhập chỉ báo vị trí cuối; tracker vẫn ghi cả bước giữa phòng khi ô nhập không gộp.
        // Người gọi phải finishComposing trước (xem EditorPort): còn vùng soạn thì commitText thay vùng soạn.
        override fun replaceBeforeCursor(length: Int, text: String) {
            val ic = currentInputConnection ?: return
            ic.beginBatchEdit()
            ic.deleteSurroundingText(length, 0)
            cursor.onDeleteBackward(length)
            if (text.isNotEmpty()) {
                ic.commitText(text, 1)
                cursor.onCommit(text)
            }
            ic.endBatchEdit()
        }

        override fun batchEdit(block: () -> Unit) {
            val ic = currentInputConnection ?: return block()
            ic.beginBatchEdit()
            try {
                block()
            } finally {
                ic.endBatchEdit()
            }
        }
    }

    private companion object {
        const val TAG = "ProjectBIme"
        const val VI_DICT = "dict/vi.dict"
        const val EN_DICT = "dict/en.dict"
        const val EMOJI_DATA = "emoji/emoji.tsv"
        const val LEARNING_RETRY_MS = 30_000L
        const val STICKER_EXPAND_EXTRA_PORTRAIT_DP = 180f
        const val STICKER_EXPAND_EXTRA_LANDSCAPE_DP = 72f
        const val STICKER_EXPAND_MAX_SCREEN_RATIO = 0.56f
        const val STICKER_EXPAND_ANIM_MS = 180L

        const val CAP_FLAGS = InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
            InputType.TYPE_TEXT_FLAG_CAP_WORDS or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
    }
}
