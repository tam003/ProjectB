package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.annotation.VisibleForTesting
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.io.File
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import vn.projectb.data.KeyShape
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.OneHanded
import vn.projectb.data.OrnamentPlacement
import vn.projectb.data.ThemeBackgroundType
import vn.projectb.keyboard.R
import vn.projectb.keyboard.input.KeyRepeat
import vn.projectb.keyboard.input.KeyTouchHandler
import vn.projectb.keyboard.input.KeyTouchHandler.Action
import vn.projectb.keyboard.input.KeyTouchHandler.LongPress
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.KeyboardGeometry
import vn.projectb.keyboard.layout.KeyboardSizing
import vn.projectb.keyboard.layout.LayoutSpec
import vn.projectb.keyboard.layout.PlacedKey
import vn.projectb.keyboard.layout.PopupLayout
import vn.projectb.keyboard.theme.BackgroundBitmapCache
import vn.projectb.keyboard.theme.FontCatalog
import vn.projectb.keyboard.theme.KeyShapeDrawer
import vn.projectb.keyboard.theme.KeyboardBackgroundDrawable
import vn.projectb.keyboard.theme.ResolvedKeyboardTheme

class KeyboardView(context: Context) : View(context) {
    interface Listener {
        fun onKey(key: KeySpec)

        /** Trả về true nếu đã xử lý nhấn giữ; khi đó thả tay sẽ không gõ phím nữa. */
        fun onKeyLongPress(key: KeySpec): Boolean

        /** Chọn [text] trong bảng nhấn giữ của [key]; đã viết hoa nếu bàn phím đang viết hoa. */
        fun onPopupCharacter(key: KeySpec, text: String)

        /** Vuốt trên phím cách: dời con trỏ [steps] bước, âm là sang trái. */
        fun onCursorSwipe(steps: Int)

        /** Vuốt trái từ phím xoá thêm một nấc: xoá thêm một từ. */
        fun onDeleteWordSwipe()
    }

    data class State(
        val layout: LayoutSpec,
        val uppercase: Boolean,
        val shiftMode: ShiftState.Mode,
        val spaceLabel: String,
        val enterLabel: String,
        val showHints: Boolean = false,
        /** Trang sửa văn bản đang ở chế độ chọn: phím mũi tên mở rộng vùng chọn. */
        val selecting: Boolean = false,
        /** Ô mật khẩu khi không đeo tai nghe: TalkBack đọc phím ký tự là "dấu chấm". */
        val maskCharacters: Boolean = false,
    )

    /** Hình dáng bàn phím theo cài đặt; đổi lúc nào cũng được, kể cả khi bàn phím đang mở. */
    data class Appearance(
        val heightPercent: Int = KeyboardSettings.DEFAULT_HEIGHT_PERCENT,
        val textPercent: Int = KeyboardSettings.DEFAULT_TEXT_PERCENT,
        val keyGapDp: Int = KeyboardSettings.DEFAULT_KEY_GAP_DP,
        val oneHanded: OneHanded = OneHanded.OFF,
    ) {
        companion object {
            fun from(settings: KeyboardSettings) = Appearance(
                heightPercent = settings.keyboardHeightPercent,
                textPercent = settings.keyTextPercent,
                keyGapDp = settings.keyGapDp,
                oneHanded = settings.oneHanded,
            )
        }
    }

    var listener: Listener? = null

    /** Lớp phủ vẽ bảng nhấn giữ; null thì nhấn giữ phím có bảng được hỏi listener như phím thường. */
    var popupOverlay: PopupOverlayView? = null

    /** Lớp phủ vẽ hiệu ứng gõ phím và bong bóng phóng to ký tự; null nếu không gắn lớp phủ. */
    var effectOverlay: EffectOverlayView? = null
        set(value) {
            if (field === value) return
            field?.hideKeyPreview()
            field?.clearEffects()
            field = value
        }

    /** Bật/tắt bong bóng phóng to ký tự khi chạm phím chữ. */
    var keyPreviewEnabled: Boolean = true
        set(value) {
            field = value
            if (!value) effectOverlay?.hideKeyPreview()
        }

    /** Ô mật khẩu luôn ẩn bong bóng phóng to ngay cả khi đang đeo tai nghe (maskCharacters = false). */
    var isPasswordField: Boolean = false
        set(value) {
            field = value
            if (value) effectOverlay?.hideKeyPreview()
        }

    var longPressMs: Long = DEFAULT_LONG_PRESS_MS

    val haptics = KeyHaptics(this)

    var onNavigationInsetChanged: ((Int) -> Unit)? = null

    /** false: không chừa chỗ cho thanh điều hướng — khung xem trước trong app cài đặt không nằm sát đáy màn hình. */
    var reserveNavigationInset: Boolean = true
        set(value) {
            field = value
            if (!value) navInset = 0
            requestLayout()
        }

    /** false khi gắn trong IME (lớp cha vẽ nền liền mạch phủ cả thanh trên cùng); true ở khung xem trước. */
    var drawOwnBackground: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    @get:VisibleForTesting
    internal val currentTypeface: Typeface get() = textPaint.typeface ?: Typeface.DEFAULT

    private var state: State? = null
    private var geometry: KeyboardGeometry? = null
    private var labels: Map<KeySpec, String> = emptyMap()

    private val density = resources.displayMetrics.density
    private val baseRowHeight = resources.getDimension(R.dimen.key_row_height)
    private val topBarHeight = resources.getDimension(R.dimen.suggestion_strip_height)
    private var appearance = Appearance()
    private var rowHeight = baseRowHeight
    private var textScale = 1f
    private val popupCellHeight = resources.getDimension(R.dimen.popup_cell_height)
    private var gapX = KeyboardSettings.DEFAULT_KEY_GAP_DP * density
    private var gapY = KeyboardSettings.DEFAULT_KEY_GAP_DP * density
    private var hasPreviewAnimated = false
    private var theme = ResolvedKeyboardTheme.default(context)
    private var attachedCache: BackgroundBitmapCache? = null
    private var ownBackground = KeyboardBackgroundDrawable(assets = context.assets).apply {
        callback = this@KeyboardView
        setTheme(theme)
    }
    private var radius = theme.cornerRadiusDp * density
    private val hintInset = 5f * density
    private val keyDrawer = KeyShapeDrawer()
    private val keyGradPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val innerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val ornamentPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val strokeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val shadowTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        style = Paint.Style.FILL
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        textSize = HINT_TEXT_DP * density
        color = theme.hint
    }
    private val rect = RectF()
    private val auxRect = RectF()
    private val unitRect = RectF(0f, 0f, 1f, 1f)
    private val shaderMatrix = Matrix()
    private val ornamentMatrix = Matrix()
    private var charGradShader: LinearGradient? = null
    private var fnGradShader: LinearGradient? = null
    private var ornamentPathKey: String? = null
    private var ornamentUpdatedAt: Long = -1L
    private var ornamentBitmap: Bitmap? = null

    private val touch = KeyTouchHandler(
        touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat(),
        cursorStep = CURSOR_STEP_DP * density,
        deleteStep = DELETE_STEP_DP * density,
    )
    private var pointerId = -1
    private var popup: PopupLayout? = null
    private var popupKey: KeySpec? = null
    private var popupSelected = 0

    /** Inset thanh điều hướng hiện tại (xem [NavigationBarInset]), null nếu chưa biết; khi đó dùng bản insets gửi tới view. */
    @VisibleForTesting
    internal var currentNavInset: () -> Int? = { NavigationBarInset.current(this) }

    // Dùng Handler looper chính thay cho View.postDelayed: trên API 24+, View chưa gắn cửa sổ giữ runnable trong HandlerActionQueue nên không chạy theo đồng hồ looper.
    private val mainHandler = Handler(Looper.getMainLooper())
    private val longPress = Runnable { dispatch(touch.longPressTimeout(::resolveLongPress)) }
    private var repeatingKey: PlacedKey? = null
    private var repeatStartedAt = 0L
    private val repeat = object : Runnable {
        override fun run() {
            val key = repeatingKey ?: return
            listener?.onKey(key.spec)
            mainHandler.postDelayed(this, KeyRepeat.intervalMs(SystemClock.uptimeMillis() - repeatStartedAt))
        }
    }

    // Cửa sổ IME vẽ cả dưới thanh điều hướng (nút ẩn/đổi bàn phím nằm đè lên hàng dưới cùng), nên chừa phần inset đó
    // dưới hàng phím; nền vẫn tô kín vì onDraw tô cả vùng đó.
    private var navInset = 0

    /** Khoảng chừa cho thanh điều hướng dưới hàng phím; các bảng thay chỗ bàn phím (emoji, bộ nhớ tạm) chừa đúng chừng ấy. */
    val navigationInset: Int get() = navInset

    @VisibleForTesting
    internal val accessibility = CellAccessibility(this, ::accessibilityCells) { index ->
        currentGeometry()?.keys?.getOrNull(index)?.let { listener?.onKey(it.spec) }
    }

    private var onAccentInk: Int = VectorIcons.contrastOn(theme.accent)
    private var iconShiftOff: Drawable? = null
    private var iconShiftOnce: Drawable? = null
    private var iconShiftOncePressed: Drawable? = null
    private var iconCapsLock: Drawable? = null
    private var iconCapsLockPressed: Drawable? = null
    private var iconBackspace: Drawable? = null
    private var iconEnter: Drawable? = null
    private var iconEnterPressed: Drawable? = null
    private var iconLanguage: Drawable? = null
    private var iconLeft: Drawable? = null
    private var iconRight: Drawable? = null
    private var iconUp: Drawable? = null
    private var iconDown: Drawable? = null
    private var iconLineStart: Drawable? = null
    private var iconLineEnd: Drawable? = null
    private var iconSwapHoriz: Drawable? = null
    private var iconExpand: Drawable? = null

    init {
        ViewCompat.setAccessibilityDelegate(this, accessibility)
        rebuildKeyIcons(theme)
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val bottom = currentNavInset() ?: insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            updateNavInset(bottom)
            insets
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (hasPreviewAnimated) ownBackground.setAnimatedRunning(isShown)
        ViewCompat.requestApplyInsets(this)
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (hasPreviewAnimated) ownBackground.setAnimatedRunning(isVisible)
    }

    /**
     * Đọc lại inset thanh điều hướng và xin cửa sổ gửi lại insets. Gọi mỗi khi bàn phím hiện ra: insets có thể đã đổi
     * lúc bàn phím ẩn (mở khoá máy, xoay, đổi kiểu điều hướng) mà bản gửi tới view bị lỡ.
     */
    fun refreshInsets() {
        currentNavInset()?.let(::updateNavInset)
        ViewCompat.requestApplyInsets(this)
    }

    private fun updateNavInset(bottom: Int) {
        val inset = if (reserveNavigationInset) bottom else 0
        if (inset == navInset) return
        navInset = inset
        onNavigationInsetChanged?.invoke(inset)
        requestLayout()
    }

    fun setState(newState: State) {
        val layoutChanged = state?.layout != newState.layout
        state = newState
        // Tính nhãn một lần mỗi khi state đổi để onDraw không phải cấp phát chuỗi mới ở mỗi khung hình.
        labels = (newState.layout.rows.flatMap { it.keys } + KeyboardGeometry.SWITCH_KEY + KeyboardGeometry.EXIT_KEY)
            .associateWith { labelFor(it, newState) }
        if (layoutChanged) {
            // Bố cục đổi giữa lúc giữ phím (vd. bấm ?123 bằng ngón thứ hai): phím đang giữ không còn nữa.
            dispatch(touch.cancel())
            effectOverlay?.hideKeyPreview()
            geometry = null
            requestLayout()
        } else if (newState.maskCharacters) {
            // Tai nghe vừa rút ở ô mật khẩu: ẩn ngay bong bóng nếu đang chạm phím.
            effectOverlay?.hideKeyPreview()
        }
        invalidate()
        // Nút ảo của TalkBack đổi theo bố cục, chữ hoa, một tay: báo để TalkBack hỏi lại.
        accessibility.invalidateRoot()
    }

    override fun verifyDrawable(who: Drawable): Boolean =
        who === ownBackground || super.verifyDrawable(who)

    fun setTheme(
        newTheme: ResolvedKeyboardTheme,
        backgroundCache: BackgroundBitmapCache? = null,
        previewBitmap: Bitmap? = null,
        previewAnimatedDrawable: Drawable? = null,
    ) {
        val heightChanged = theme.keyHeightPercent != newTheme.keyHeightPercent
        val spaceLabelChanged = theme.spaceLabel != newTheme.spaceLabel
        theme = newTheme
        radius = newTheme.cornerRadiusDp * density
        val tf = FontCatalog.typeface(context, newTheme.fontId)
        val skew = if (newTheme.textItalic) ITALIC_SKEW_X else 0f
        textPaint.typeface = tf
        textPaint.textSkewX = skew
        strokeTextPaint.typeface = tf
        strokeTextPaint.textSkewX = skew
        shadowTextPaint.typeface = tf
        shadowTextPaint.textSkewX = skew
        hintPaint.typeface = tf
        hintPaint.color = newTheme.hint
        charGradShader = newTheme.effectiveKeyGradientEnd?.let { endColor ->
            LinearGradient(0f, 0f, 0f, 1f, intArrayOf(endColor and 0x00FFFFFF, endColor), floatArrayOf(0.08f, 1f), Shader.TileMode.CLAMP)
        }
        fnGradShader = newTheme.effectiveFunctionKeyGradientEnd?.let { endColor ->
            LinearGradient(0f, 0f, 0f, 1f, intArrayOf(endColor and 0x00FFFFFF, endColor), floatArrayOf(0.08f, 1f), Shader.TileMode.CLAMP)
        }
        ornamentPaint.alpha = (newTheme.ornamentAlpha.coerceIn(10, 100) * 255) / 100
        syncOrnamentBitmap(newTheme.ornamentFile, newTheme.background.updatedAt)
        if (spaceLabelChanged) {
            state?.let { current ->
                labels = (current.layout.rows.flatMap { it.keys } + KeyboardGeometry.SWITCH_KEY + KeyboardGeometry.EXIT_KEY)
                    .associateWith { labelFor(it, current) }
            }
        }
        syncSizeMetrics()
        rebuildKeyIcons(newTheme)
        if (backgroundCache != null && backgroundCache !== attachedCache) {
            attachedCache = backgroundCache
            // Gỡ callback khỏi drawable cũ trước khi thay thế để tránh job nền cũ gọi invalidate lên view.
            ownBackground.callback = null
            ownBackground = KeyboardBackgroundDrawable(backgroundCache, assets = context.assets).apply {
                callback = this@KeyboardView
                setBounds(0, 0, width, height)
            }
        }
        ownBackground.setTheme(newTheme)
        when {
            newTheme.background.type != ThemeBackgroundType.IMAGE -> {
                hasPreviewAnimated = false
                ownBackground.setAnimatedRunning(false)
                ownBackground.setPreviewBitmap(null)
            }
            newTheme.background.imageFile == null && newTheme.background.assetPath == null -> {
                if (previewAnimatedDrawable != null) {
                    hasPreviewAnimated = true
                    ownBackground.setPreviewAnimatedDrawable(previewAnimatedDrawable)
                    ownBackground.setAnimatedRunning(isAttachedToWindow && isShown)
                } else {
                    hasPreviewAnimated = false
                    ownBackground.setAnimatedRunning(false)
                    ownBackground.setPreviewBitmap(previewBitmap)
                }
            }
            else -> hasPreviewAnimated = false
        }
        if (heightChanged) {
            geometry = null
            requestLayout()
            accessibility.invalidateRoot()
        }
        invalidate()
    }

    fun setAppearance(value: Appearance) {
        if (value == appearance) return
        appearance = value
        syncSizeMetrics()
        geometry = null
        requestLayout()
        invalidate()
        // Nút ảo của TalkBack đổi theo bố cục, chữ hoa, một tay: báo để TalkBack hỏi lại.
        accessibility.invalidateRoot()
    }

    private fun syncSizeMetrics() {
        gapX = (theme.keyGapHorizontalDp ?: appearance.keyGapDp) * density
        gapY = (theme.keyGapVerticalDp ?: appearance.keyGapDp) * density
        textScale = (appearance.textPercent / 100f) * (theme.keyTextPercent / 100f)
        hintPaint.textSize = HINT_TEXT_DP * density * textScale
    }

    private fun safeInsetX(cellWidth: Float): Float =
        gapX.coerceAtMost(((cellWidth - 4f * density).coerceAtLeast(0f)) * 0.5f)

    private fun safeInsetY(cellHeight: Float): Float =
        gapY.coerceAtMost(((cellHeight - 4f * density).coerceAtLeast(0f)) * 0.5f)

    // Số hàng đổi theo trang (có hàng số thì 5) nên chiều cao hàng tính lại mỗi lần đo, theo cùng hàm với app cài đặt.
    private fun rowHeightFor(rows: Int): Float {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val minRow = (if (landscape) KeyboardSizing.MIN_ROW_DP_LANDSCAPE else KeyboardSizing.MIN_ROW_DP_PORTRAIT) * density
        val combinedHeight = (appearance.heightPercent * theme.keyHeightPercent / 100f)
            .roundToInt()
            .coerceIn(70, 145)
        return KeyboardSizing.rowHeight(
            baseRow = baseRowHeight,
            heightPercent = combinedHeight,
            rows = rows,
            windowHeight = resources.displayMetrics.heightPixels.toFloat(),
            topBar = topBarHeight,
            minRow = minRow,
        )
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val rows = state?.layout?.rows?.size ?: 4
        // Lấy insets hiện tại của cửa sổ mỗi lần đo, không chỉ tin bản gửi gần nhất: bản gửi có thể bị lỡ.
        currentNavInset()?.let {
            val inset = if (reserveNavigationInset) it else 0
            if (inset != navInset) {
                navInset = inset
                onNavigationInsetChanged?.invoke(inset)
            }
        }
        val newRowHeight = rowHeightFor(rows)
        if (newRowHeight != rowHeight) {
            rowHeight = newRowHeight
            geometry = null
        }
        val height = (rows * rowHeight).roundToInt() + navInset
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        geometry = null
        ownBackground.setBounds(0, 0, w, h)
    }

    private fun currentGeometry(): KeyboardGeometry? {
        val layout = state?.layout ?: return null
        if (width == 0) return null
        return geometry ?: KeyboardGeometry(layout, width.toFloat(), rowHeight, appearance.oneHanded).also { geometry = it }
    }

    override fun onDraw(canvas: Canvas) {
        if (drawOwnBackground) {
            ownBackground.draw(canvas)
        }
        val s = state ?: return
        val g = currentGeometry() ?: return
        val pressed = touch.pressed
        val borderWidthPx = theme.borderWidthDp * density
        val fallbackStroke = (0x73 shl 24) or (theme.text and 0x00FFFFFF)
        for (key in g.keys) {
            val b = key.bounds
            val ix = safeInsetX(b.right - b.left)
            val iy = safeInsetY(b.bottom - b.top)
            rect.set(b.left + ix, b.top + iy, b.right - ix, b.bottom - iy)
            val isPressed = key == pressed
            val isAccentFill = isAccented(key.spec, isPressed, s)
            val labelDy = keyDrawer.drawKey(
                canvas = canvas,
                bounds = rect,
                shape = theme.keyShape,
                cornerRadiusPx = radius,
                fillColor = fillFor(key, isPressed, s),
                borderEnabled = theme.borderEnabled,
                borderColor = theme.borderColor,
                borderWidthPx = borderWidthPx,
                shadowEnabled = theme.shadowEnabled,
                keyOpacity = theme.keyOpacity,
                isPressed = isPressed,
                isAccentFill = isAccentFill,
                isDarkTheme = theme.isDark,
                fallbackStrokeColor = fallbackStroke,
                density = density,
            )
            if (labelDy != 0f) rect.offset(0f, labelDy)
            drawArtisanKeyOverlays(canvas, rect, key.spec, isPressed, isAccentFill, borderWidthPx)
            drawLabel(canvas, labels[key.spec].orEmpty(), key.spec, isPressed, s)
            if (s.showHints) {
                key.spec.hint?.let { canvas.drawText(it, rect.right - hintInset, rect.top + hintInset + hintPaint.textSize, hintPaint) }
            }
        }
    }

    private fun rebuildKeyIcons(t: ResolvedKeyboardTheme) {
        onAccentInk = VectorIcons.contrastOn(t.accent)
        val fn = t.functionText
        iconShiftOff = VectorIcons.loadTinted(context, R.drawable.ic_kb_shift, fn)
        iconShiftOnce = VectorIcons.loadTinted(context, R.drawable.ic_kb_shift_filled, onAccentInk)
        iconShiftOncePressed = VectorIcons.loadTinted(context, R.drawable.ic_kb_shift_filled, fn)
        iconCapsLock = VectorIcons.loadTinted(context, R.drawable.ic_kb_caps_lock, onAccentInk)
        iconCapsLockPressed = VectorIcons.loadTinted(context, R.drawable.ic_kb_caps_lock, fn)
        iconBackspace = VectorIcons.loadTinted(context, R.drawable.ic_kb_backspace, fn)
        iconEnter = VectorIcons.loadTinted(context, R.drawable.ic_kb_enter, onAccentInk)
        iconEnterPressed = VectorIcons.loadTinted(context, R.drawable.ic_kb_enter, fn)
        iconLanguage = VectorIcons.loadTinted(context, R.drawable.ic_kb_globe, fn)
        iconLeft = VectorIcons.loadTinted(context, R.drawable.ic_kb_arrow_left, fn)
        iconRight = VectorIcons.loadTinted(context, R.drawable.ic_kb_arrow_right, fn)
        iconUp = VectorIcons.loadTinted(context, R.drawable.ic_kb_arrow_up, fn)
        iconDown = VectorIcons.loadTinted(context, R.drawable.ic_kb_arrow_down, fn)
        iconLineStart = VectorIcons.loadTinted(context, R.drawable.ic_kb_line_start, fn)
        iconLineEnd = VectorIcons.loadTinted(context, R.drawable.ic_kb_line_end, fn)
        iconSwapHoriz = VectorIcons.loadTinted(context, R.drawable.ic_kb_swap_horiz, fn)
        iconExpand = VectorIcons.loadTinted(context, R.drawable.ic_kb_expand, fn)
    }

    private fun isAccented(spec: KeySpec, pressed: Boolean, s: State): Boolean = !pressed && when (spec.code) {
        KeyCode.ENTER -> true
        KeyCode.SHIFT -> s.shiftMode != ShiftState.Mode.OFF
        KeyCode.SELECT -> s.selecting
        else -> false
    }

    private fun fillFor(key: PlacedKey, pressed: Boolean, s: State): Int = when {
        pressed -> theme.pressed
        key.spec.code == KeyCode.ENTER -> theme.accent
        key.spec.code == KeyCode.SHIFT && s.shiftMode != ShiftState.Mode.OFF -> theme.accent
        key.spec.code == KeyCode.SELECT && s.selecting -> theme.accent
        key.spec.code == KeyCode.SPACE -> theme.effectiveSpaceKeyFill
        key.spec.code == KeyCode.CHAR -> theme.effectiveKeyFill
        else -> theme.effectiveFunctionKeyFill
    }

    private fun drawArtisanKeyOverlays(
        canvas: Canvas,
        keyBounds: RectF,
        spec: KeySpec,
        isPressed: Boolean,
        isAccentFill: Boolean,
        borderWidthPx: Float,
    ) {
        val openShape = theme.keyShape == KeyShape.OUTLINE || theme.keyShape == KeyShape.UNDERLINE || theme.keyShape == KeyShape.GHOST
        val clampedR = min(radius, min(keyBounds.width(), keyBounds.height()) * 0.5f)
        if (!isPressed && !isAccentFill && !openShape && theme.keyOpacity > 0) {
            val isChar = spec.code == KeyCode.CHAR
            val grad = if (isChar) charGradShader else if (spec.code != KeyCode.SPACE) fnGradShader else null
            if (grad != null && isRoundedOverlayCompatible(theme.keyShape)) {
                shaderMatrix.setRectToRect(unitRect, keyBounds, Matrix.ScaleToFit.FILL)
                grad.setLocalMatrix(shaderMatrix)
                keyGradPaint.shader = grad
                canvas.drawRoundRect(keyBounds, clampedR, clampedR, keyGradPaint)
            }
        }
        val innerColor = theme.innerBorderColor
        if (innerColor != null && !isPressed && !openShape && isRoundedOverlayCompatible(theme.keyShape)) {
            val inset = borderWidthPx + 1.5f * density
            if (keyBounds.width() > inset * 2.5f && keyBounds.height() > inset * 2.5f) {
                auxRect.set(keyBounds.left + inset, keyBounds.top + inset, keyBounds.right - inset, keyBounds.bottom - inset)
                val innerR = (clampedR - inset * 0.7f).coerceAtLeast(1f * density)
                innerBorderPaint.color = innerColor
                innerBorderPaint.strokeWidth = 0.75f * density
                canvas.drawRoundRect(auxRect, innerR, innerR, innerBorderPaint)
            }
        }
        val orn = ornamentBitmap ?: return
        if (orn.isRecycled || orn.width <= 0 || orn.height <= 0) return
        val baseScale = if (spec.code == KeyCode.SPACE) theme.ornamentScale * 1.15f else theme.ornamentScale
        val targetSize = (keyBounds.height() * baseScale).coerceIn(8f * density, keyBounds.height() * 0.92f)
        val overflow = theme.ornamentOverflowDp * density
        val sx = targetSize / orn.width.toFloat()
        val sy = targetSize / orn.height.toFloat()
        val canPairHorizontal = spec.code == KeyCode.SPACE || keyBounds.width() >= targetSize * 1.15f

        when (theme.ornamentPlacement) {
            OrnamentPlacement.BOTTOM_CORNERS -> {
                drawCornerOrnament(canvas, orn, keyBounds.left - overflow, keyBounds.bottom + overflow - targetSize, sx, sy, flipX = false, flipY = false)
                if (canPairHorizontal) {
                    drawCornerOrnament(canvas, orn, keyBounds.right + overflow - targetSize, keyBounds.bottom + overflow - targetSize, sx, sy, flipX = true, flipY = false)
                }
            }
            OrnamentPlacement.BOTTOM_LEFT -> {
                drawCornerOrnament(canvas, orn, keyBounds.left - overflow, keyBounds.bottom + overflow - targetSize, sx, sy, flipX = false, flipY = false)
                if (spec.code == KeyCode.SPACE) {
                    drawCornerOrnament(canvas, orn, keyBounds.right + overflow - targetSize, keyBounds.bottom + overflow - targetSize, sx, sy, flipX = true, flipY = false)
                }
            }
            OrnamentPlacement.TOP_CORNERS -> {
                drawCornerOrnament(canvas, orn, keyBounds.left - overflow, keyBounds.top - overflow, sx, sy, flipX = false, flipY = true)
                if (canPairHorizontal) {
                    drawCornerOrnament(canvas, orn, keyBounds.right + overflow - targetSize, keyBounds.top - overflow, sx, sy, flipX = true, flipY = true)
                }
            }
            OrnamentPlacement.DIAGONAL -> {
                drawCornerOrnament(canvas, orn, keyBounds.left - overflow, keyBounds.bottom + overflow - targetSize, sx, sy, flipX = false, flipY = false)
                drawCornerOrnament(canvas, orn, keyBounds.right + overflow - targetSize, keyBounds.top - overflow, sx, sy, flipX = true, flipY = true)
            }
            OrnamentPlacement.ALL_CORNERS -> {
                drawCornerOrnament(canvas, orn, keyBounds.left - overflow, keyBounds.bottom + overflow - targetSize, sx, sy, flipX = false, flipY = false)
                drawCornerOrnament(canvas, orn, keyBounds.left - overflow, keyBounds.top - overflow, sx, sy, flipX = false, flipY = true)
                if (canPairHorizontal) {
                    drawCornerOrnament(canvas, orn, keyBounds.right + overflow - targetSize, keyBounds.bottom + overflow - targetSize, sx, sy, flipX = true, flipY = false)
                    drawCornerOrnament(canvas, orn, keyBounds.right + overflow - targetSize, keyBounds.top - overflow, sx, sy, flipX = true, flipY = true)
                }
            }
        }
    }

    private fun drawCornerOrnament(
        canvas: Canvas,
        bmp: Bitmap,
        left: Float,
        top: Float,
        sx: Float,
        sy: Float,
        flipX: Boolean,
        flipY: Boolean,
    ) {
        ornamentMatrix.reset()
        ornamentMatrix.postScale(if (flipX) -sx else sx, if (flipY) -sy else sy)
        ornamentMatrix.postTranslate(
            if (flipX) left + bmp.width * sx else left,
            if (flipY) top + bmp.height * sy else top,
        )
        canvas.drawBitmap(bmp, ornamentMatrix, ornamentPaint)
    }

    private fun isRoundedOverlayCompatible(shape: KeyShape): Boolean = when (shape) {
        KeyShape.ROUNDED,
        KeyShape.GLASS,
        KeyShape.GRADIENT_DEPTH,
        KeyShape.SMOKE,
        KeyShape.GLOSSY_GLASS,
        KeyShape.BEVEL_RIM,
        KeyShape.SQUIRCLE,
        KeyShape.KEYCAP_3D,
        KeyShape.DOUBLE_BORDER,
        KeyShape.NEON,
        KeyShape.PILL,
        -> true
        else -> false
    }

    private fun syncOrnamentBitmap(file: File?, updatedAt: Long) {
        val nextKey = file?.path
        if (nextKey == ornamentPathKey && updatedAt == ornamentUpdatedAt) return
        val previous = ornamentBitmap
        ornamentBitmap = null
        ornamentPathKey = nextKey
        ornamentUpdatedAt = updatedAt
        if (previous != null && !previous.isRecycled) {
            previous.recycle()
        }
        if (file == null || !file.isFile) return
        ornamentBitmap = decodeOrnamentBounded(file)
    }

    private fun decodeOrnamentBounded(file: File): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val longest = max(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) {
            null
        } else {
            var sample = 1
            while (longest / (sample * 2) >= MAX_ORNAMENT_DECODE_PX) sample *= 2
            BitmapFactory.decodeFile(
                file.path,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            )
        }
    } catch (_: Throwable) {
        null
    }

    private fun drawLabel(canvas: Canvas, label: String, spec: KeySpec, pressed: Boolean, s: State) {
        val iconSize = (20f * density * textScale).coerceAtMost(minOf(rect.width(), rect.height()) * 0.62f)
        val icon: Drawable? = when (spec.code) {
            KeyCode.SHIFT -> when (s.shiftMode) {
                ShiftState.Mode.OFF -> iconShiftOff
                ShiftState.Mode.ONCE -> if (pressed) iconShiftOncePressed else iconShiftOnce
                ShiftState.Mode.LOCKED -> if (pressed) iconCapsLockPressed else iconCapsLock
            }
            KeyCode.BACKSPACE -> iconBackspace
            KeyCode.ENTER -> if (label == "↵") (if (pressed) iconEnterPressed else iconEnter) else null
            KeyCode.LANGUAGE -> iconLanguage
            KeyCode.LEFT -> iconLeft
            KeyCode.RIGHT -> iconRight
            KeyCode.UP -> iconUp
            KeyCode.DOWN -> iconDown
            KeyCode.ONE_HANDED_SWITCH -> iconSwapHoriz
            KeyCode.ONE_HANDED_EXIT -> iconExpand
            else -> null
        }
        if (icon != null) {
            VectorIcons.drawCentered(canvas, icon, rect.centerX(), rect.centerY(), iconSize)
            return
        }
        if (spec.code == KeyCode.HOME || spec.code == KeyCode.END) {
            drawIconWithText(
                canvas = canvas,
                icon = if (spec.code == KeyCode.HOME) iconLineStart else iconLineEnd,
                text = if (spec.code == KeyCode.HOME) "Đầu dòng" else "Cuối dòng",
                iconFirst = spec.code == KeyCode.HOME,
            )
            return
        }
        val isCharOrSpace = spec.code == KeyCode.CHAR || spec.code == KeyCode.SPACE
        textPaint.color = when {
            isAccented(spec, pressed, s) -> onAccentInk
            spec.code == KeyCode.SPACE -> theme.hint
            isCharOrSpace -> theme.text
            else -> theme.functionText
        }
        val big = spec.code == KeyCode.CHAR && label.length == 1
        val baseSize = when {
            big -> 22f
            spec.code == KeyCode.SPACE -> 13f
            else -> 14.5f
        }
        val sizePx = baseSize * density * textScale
        textPaint.textSize = sizePx
        val baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2
        val cx = rect.centerX()
        val accented = isAccented(spec, pressed, s)
        val shadowColor = theme.textShadowColor
        if (shadowColor != null && !accented) {
            shadowTextPaint.textSize = sizePx
            shadowTextPaint.color = shadowColor
            val offset = if (big) 1.1f * density else 0.75f * density
            canvas.drawText(label, cx, baseline + offset, shadowTextPaint)
        }
        val strokeColor = theme.textStrokeColor
        if (strokeColor != null && theme.textStrokeWidthDp > 0f && !accented) {
            strokeTextPaint.textSize = sizePx
            strokeTextPaint.color = strokeColor
            strokeTextPaint.strokeWidth = theme.textStrokeWidthDp * density * (if (big) 1f else 0.72f)
            canvas.drawText(label, cx, baseline, strokeTextPaint)
        }
        canvas.drawText(label, cx, baseline, textPaint)
    }

    private fun drawIconWithText(canvas: Canvas, icon: Drawable?, text: String, iconFirst: Boolean) {
        textPaint.color = theme.functionText
        textPaint.textSize = 13.5f * density * textScale
        val baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2
        if (icon == null) {
            canvas.drawText(text, rect.centerX(), baseline, textPaint)
            return
        }
        val size = 15f * density * textScale
        val gapPx = 4f * density
        val textW = textPaint.measureText(text)
        val total = size + gapPx + textW
        val startX = rect.centerX() - total / 2f
        if (iconFirst) {
            VectorIcons.drawCentered(canvas, icon, startX + size / 2f, rect.centerY(), size)
            canvas.drawText(text, startX + size + gapPx + textW / 2f, baseline, textPaint)
        } else {
            canvas.drawText(text, startX + textW / 2f, baseline, textPaint)
            VectorIcons.drawCentered(canvas, icon, startX + textW + gapPx + size / 2f, rect.centerY(), size)
        }
    }

    private fun labelFor(spec: KeySpec, s: State): String = when (spec.code) {
        KeyCode.CHAR -> spec.label.orEmpty().let { if (s.uppercase) it.uppercase(Locale.ROOT) else it }
        KeyCode.SHIFT -> if (s.shiftMode == ShiftState.Mode.LOCKED) "⇪" else "⇧"
        KeyCode.BACKSPACE -> "⌫"
        KeyCode.ENTER -> s.enterLabel
        KeyCode.SPACE -> theme.spaceLabel ?: s.spaceLabel
        KeyCode.SYMBOLS -> "?123"
        KeyCode.SYMBOLS_SHIFT -> "=\\<"
        KeyCode.ALPHABET -> "ABC"
        KeyCode.LANGUAGE -> "🌐"
        KeyCode.LEFT -> "←"
        KeyCode.RIGHT -> "→"
        KeyCode.UP -> "↑"
        KeyCode.DOWN -> "↓"
        KeyCode.HOME -> "⇤ Đầu dòng"
        KeyCode.END -> "Cuối dòng ⇥"
        KeyCode.SELECT -> if (s.selecting) "Đang chọn" else "Chọn"
        KeyCode.SELECT_ALL -> "Chọn hết"
        KeyCode.COPY -> "Chép"
        KeyCode.CUT -> "Cắt"
        KeyCode.PASTE -> "Dán"
        KeyCode.ONE_HANDED_SWITCH -> "⇆"
        KeyCode.ONE_HANDED_EXIT -> "⤢"
    }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        accessibility.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    private fun accessibilityCells(): List<CellAccessibility.Cell> {
        val s = state ?: return emptyList()
        val g = currentGeometry() ?: return emptyList()
        return g.keys.mapIndexed { i, key ->
            val b = key.bounds
            CellAccessibility.Cell(
                id = i,
                bounds = Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt()),
                description = KeyDescriptions.describe(key.spec.code, labels[key.spec].orEmpty(), s.shiftMode, appearance.oneHanded, s.maskCharacters),
            )
        }
    }

    // Quyết định gõ/lặp/nhấn giữ/vuốt nằm ở KeyTouchHandler; view chỉ chuyển sự kiện chạm, hẹn giờ và làm theo kết quả.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                // Ngón thứ hai chạm xuống thì phím của ngón trước được gõ luôn, để gõ nhanh hai ngón không mất chữ.
                if (touch.isActive) dispatch(touch.up())
                val index = event.actionIndex
                val x = event.getX(index)
                val y = event.getY(index)
                val g = currentGeometry() ?: return true
                // Không bắt nhầm thao tác chạm trong dải đệm thanh điều hướng hệ thống (nút ⌄ / 🌐 / vạch cử chỉ).
                if (navInset > 0 && y >= g.height) {
                    return event.actionMasked != MotionEvent.ACTION_DOWN
                }
                val key = g.keyAt(x, y) ?: return true
                pointerId = event.getPointerId(index)
                dispatch(touch.down(key, x))
                restartLongPress()
                haptics.tap()
                notifyEffectPress(key, x, y)
            }
            MotionEvent.ACTION_MOVE -> {
                val index = event.findPointerIndex(pointerId)
                if (index >= 0) {
                    val x = event.getX(index)
                    val y = event.getY(index)
                    val inside = x >= 0f && y >= 0f && x < width && y < height
                    dispatch(touch.move(x, y, inside) { px, py -> currentGeometry()?.keyAt(px, py) })
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) == pointerId) {
                    dispatch(touch.up())
                    effectOverlay?.hideKeyPreview()
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                dispatch(touch.cancel())
                effectOverlay?.hideKeyPreview()
            }
        }
        return true
    }

    private fun dispatch(actions: List<Action>) {
        for (action in actions) {
            when (action) {
                is Action.Fire -> listener?.onKey(action.key.spec)
                is Action.Slide -> {
                    restartLongPress()
                    updateKeyPreviewForSlide(action.key)
                }
                is Action.StartRepeat -> startRepeat(action.key)
                Action.StopRepeat -> stopRepeat()
                is Action.MoveCursor -> {
                    effectOverlay?.hideKeyPreview()
                    listener?.onCursorSwipe(action.steps)
                    haptics.tick()
                }
                Action.DeleteWord -> {
                    effectOverlay?.hideKeyPreview()
                    listener?.onDeleteWordSwipe()
                    haptics.tick()
                }
                is Action.OpenPopup -> {
                    // Ẩn bong bóng phóng to ngay khi mở bảng nhấn giữ để không che các ô chọn phụ.
                    effectOverlay?.hideKeyPreview()
                    openPopup(action.key)
                }
                is Action.PopupMove -> movePopup(action.x, action.y)
                Action.PopupCommit -> commitPopup()
                Action.PopupDismiss -> closePopup()
            }
        }
        if (!touch.awaitingLongPress) mainHandler.removeCallbacks(longPress)
        if (!touch.isActive) {
            pointerId = -1
            effectOverlay?.hideKeyPreview()
        }
        invalidate()
    }

    private inline fun withOverlayKeyBounds(
        key: PlacedKey,
        block: (overlay: EffectOverlayView, offset: PointF, left: Float, top: Float, right: Float, bottom: Float) -> Unit,
    ) {
        val overlay = effectOverlay ?: return
        val offset = overlay.offsetOf(this)
        val b = key.bounds
        val ix = safeInsetX(b.right - b.left)
        val iy = safeInsetY(b.bottom - b.top)
        val left = offset.x + b.left + ix
        val top = offset.y + b.top + iy
        val right = (offset.x + b.right - ix).coerceAtLeast(left + 1f)
        val bottom = (offset.y + b.bottom - iy).coerceAtLeast(top + 1f)
        block(overlay, offset, left, top, right, bottom)
    }

    private fun notifyEffectPress(key: PlacedKey, x: Float, y: Float) {
        withOverlayKeyBounds(key) { overlay, offset, left, top, right, bottom ->
            val cx = (offset.x + x).coerceIn(left, right)
            val cy = (offset.y + y).coerceIn(top, bottom)
            overlay.triggerKeyEffect(cx, cy, left, top, right, bottom)
            updateKeyPreview(overlay, key, left, top, right, bottom)
        }
    }

    private fun updateKeyPreviewForSlide(key: PlacedKey) {
        withOverlayKeyBounds(key) { overlay, _, left, top, right, bottom ->
            updateKeyPreview(overlay, key, left, top, right, bottom)
        }
    }

    private fun updateKeyPreview(
        overlay: EffectOverlayView,
        key: PlacedKey,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) {
        val label = labels[key.spec].orEmpty()
        val canPreview = keyPreviewEnabled &&
            !isPasswordField &&
            !(state?.maskCharacters ?: false) &&
            key.spec.code == KeyCode.CHAR &&
            label.isNotEmpty()
        if (canPreview) {
            overlay.showKeyPreview(label, left, top, right, bottom)
        } else {
            overlay.hideKeyPreview()
        }
    }

    private fun restartLongPress() {
        mainHandler.removeCallbacks(longPress)
        if (touch.awaitingLongPress) mainHandler.postDelayed(longPress, longPressMs)
    }

    private fun resolveLongPress(key: PlacedKey): LongPress = when {
        key.spec.popup.isNotEmpty() && popupOverlay != null -> LongPress.POPUP
        listener?.onKeyLongPress(key.spec) == true -> LongPress.CONSUMED
        else -> LongPress.NONE
    }

    private fun startRepeat(key: PlacedKey) {
        if (!touch.isActive) return
        repeatingKey = key
        repeatStartedAt = SystemClock.uptimeMillis()
        mainHandler.removeCallbacks(repeat)
        mainHandler.postDelayed(repeat, KeyRepeat.intervalMs(0))
    }

    private fun stopRepeat() {
        repeatingKey = null
        mainHandler.removeCallbacks(repeat)
    }

    private fun openPopup(key: PlacedKey) {
        val overlay = popupOverlay ?: return
        val s = state ?: return
        val labels = key.spec.popup.map { if (s.uppercase) it.uppercase(Locale.ROOT) else it }
        val offset = overlay.offsetOf(this)
        val unit = (key.bounds.right - key.bounds.left) / key.spec.width
        // minTop: mép trên của lớp phủ tính theo toạ độ bàn phím; cửa sổ IME không vẽ được cao hơn.
        val layout = PopupLayout(labels, key.bounds, unit, popupCellHeight, width.toFloat(), minTop = -offset.y)
        popup = layout
        popupKey = key.spec
        popupSelected = 0
        overlay.show(layout, offset.x, offset.y, popupSelected)
    }

    private fun movePopup(x: Float, y: Float) {
        val layout = popup ?: return
        val index = layout.indexAt(x, y)
        if (index == popupSelected) return
        popupSelected = index
        popupOverlay?.select(index)
    }

    private fun commitPopup() {
        val layout = popup
        val key = popupKey
        val index = popupSelected
        closePopup()
        if (layout != null && key != null) listener?.onPopupCharacter(key, layout.labels[index])
    }

    private fun closePopup() {
        popup = null
        popupKey = null
        popupSelected = 0
        popupOverlay?.hide()
    }

    override fun onDetachedFromWindow() {
        // IME ẩn giữa lúc đang giữ phím thì runnable lặp xoá/nhấn giữ không được chạy tiếp, bảng nhấn giữ phải đóng.
        dispatch(touch.cancel())
        mainHandler.removeCallbacks(longPress)
        stopRepeat()
        closePopup()
        effectOverlay?.hideKeyPreview()
        effectOverlay?.clearEffects()
        if (hasPreviewAnimated) ownBackground.setAnimatedRunning(false)
        super.onDetachedFromWindow()
    }

    private companion object {
        const val DEFAULT_LONG_PRESS_MS = 400L
        const val HINT_TEXT_DP = 10f
        const val ITALIC_SKEW_X = -0.18f
        const val MAX_ORNAMENT_DECODE_PX = 192

        // Một ký tự mỗi 12dp: vuốt hết bề ngang phím cách (khoảng 140dp) dời được hơn chục ký tự.
        const val CURSOR_STEP_DP = 12f

        // Xoá không hoàn tác được nên mỗi từ cần vuốt thêm một đoạn rõ ràng.
        const val DELETE_STEP_DP = 40f
    }
}
