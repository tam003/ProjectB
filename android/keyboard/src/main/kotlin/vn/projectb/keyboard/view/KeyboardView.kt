package vn.projectb.keyboard.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.annotation.VisibleForTesting
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.util.Locale
import kotlin.math.roundToInt
import vn.projectb.keyboard.R
import vn.projectb.keyboard.input.KeyRepeat
import vn.projectb.keyboard.input.KeyTouchHandler
import vn.projectb.keyboard.input.KeyTouchHandler.Action
import vn.projectb.keyboard.input.KeyTouchHandler.LongPress
import vn.projectb.keyboard.input.ShiftState
import vn.projectb.keyboard.layout.KeyCode
import vn.projectb.keyboard.layout.KeySpec
import vn.projectb.keyboard.layout.KeyboardGeometry
import vn.projectb.keyboard.layout.LayoutSpec
import vn.projectb.keyboard.layout.PlacedKey
import vn.projectb.keyboard.layout.PopupLayout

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
    )

    var listener: Listener? = null

    /** Lớp phủ vẽ bảng nhấn giữ; null thì nhấn giữ phím có bảng được hỏi listener như phím thường. */
    var popupOverlay: PopupOverlayView? = null

    var longPressMs: Long = DEFAULT_LONG_PRESS_MS

    var onNavigationInsetChanged: ((Int) -> Unit)? = null

    private var state: State? = null
    private var geometry: KeyboardGeometry? = null
    private var labels: Map<KeySpec, String> = emptyMap()

    private val density = resources.displayMetrics.density
    private val rowHeight = resources.getDimension(R.dimen.key_row_height)
    private val popupCellHeight = resources.getDimension(R.dimen.popup_cell_height)
    private val gap = 3f * density
    private val radius = 6f * density
    private val hintInset = 5f * density
    private val palette = KeyboardPalette.of(context)
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val hintTextSize = 10f * density
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        textSize = hintTextSize
        color = palette.hint
    }
    private val rect = RectF()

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

    init {
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            updateNavInset(insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom)
            insets
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ViewCompat.requestApplyInsets(this)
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
        if (bottom == navInset) return
        navInset = bottom
        onNavigationInsetChanged?.invoke(bottom)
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
            geometry = null
            requestLayout()
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val rows = state?.layout?.rows?.size ?: 4
        // Lấy insets hiện tại của cửa sổ mỗi lần đo, không chỉ tin bản gửi gần nhất: bản gửi có thể bị lỡ.
        currentNavInset()?.let {
            if (it != navInset) {
                navInset = it
                onNavigationInsetChanged?.invoke(it)
            }
        }
        val height = (rows * rowHeight).roundToInt() + navInset
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        geometry = null
    }

    private fun currentGeometry(): KeyboardGeometry? {
        val layout = state?.layout ?: return null
        if (width == 0) return null
        return geometry ?: KeyboardGeometry(layout, width.toFloat(), rowHeight).also { geometry = it }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(palette.background)
        val s = state ?: return
        val g = currentGeometry() ?: return
        val pressed = touch.pressed
        for (key in g.keys) {
            val b = key.bounds
            rect.set(b.left + gap, b.top + gap, b.right - gap, b.bottom - gap)
            keyPaint.color = fillFor(key, key == pressed, s)
            canvas.drawRoundRect(rect, radius, radius, keyPaint)
            drawLabel(canvas, labels[key.spec].orEmpty(), key.spec)
            if (s.showHints) {
                key.spec.hint?.let { canvas.drawText(it, rect.right - hintInset, rect.top + hintInset + hintTextSize, hintPaint) }
            }
            if (key.spec.code == KeyCode.SHIFT && s.shiftMode == ShiftState.Mode.LOCKED) drawLockBar(canvas)
        }
    }

    private fun fillFor(key: PlacedKey, pressed: Boolean, s: State): Int = when {
        pressed -> palette.pressed
        key.spec.code == KeyCode.SHIFT && s.shiftMode != ShiftState.Mode.OFF -> palette.accent
        key.spec.code == KeyCode.SELECT && s.selecting -> palette.accent
        key.spec.code == KeyCode.CHAR || key.spec.code == KeyCode.SPACE -> palette.key
        else -> palette.functionKey
    }

    private fun drawLabel(canvas: Canvas, label: String, spec: KeySpec) {
        textPaint.color = palette.text
        val big = spec.code == KeyCode.CHAR && label.length == 1
        textPaint.textSize = (if (big) 22f else 15f) * density
        val baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2
        canvas.drawText(label, rect.centerX(), baseline, textPaint)
    }

    // Ký hiệu ⇪ khó phân biệt với ⇧ ở cỡ chữ nhỏ, nên Caps Lock thêm một gạch dưới để nhìn là biết.
    private fun drawLockBar(canvas: Canvas) {
        val halfWidth = 8f * density
        val top = rect.centerY() + 11f * density
        keyPaint.color = palette.text
        canvas.drawRoundRect(rect.centerX() - halfWidth, top, rect.centerX() + halfWidth, top + 2f * density, density, density, keyPaint)
    }

    private fun labelFor(spec: KeySpec, s: State): String = when (spec.code) {
        KeyCode.CHAR -> spec.label.orEmpty().let { if (s.uppercase) it.uppercase(Locale.ROOT) else it }
        KeyCode.SHIFT -> if (s.shiftMode == ShiftState.Mode.LOCKED) "⇪" else "⇧"
        KeyCode.BACKSPACE -> "⌫"
        KeyCode.ENTER -> s.enterLabel
        KeyCode.SPACE -> s.spaceLabel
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

    // Quyết định gõ/lặp/nhấn giữ/vuốt nằm ở KeyTouchHandler; view chỉ chuyển sự kiện chạm, hẹn giờ và làm theo kết quả.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                // Ngón thứ hai chạm xuống thì phím của ngón trước được gõ luôn, để gõ nhanh hai ngón không mất chữ.
                if (touch.isActive) dispatch(touch.up())
                val index = event.actionIndex
                val x = event.getX(index)
                val key = currentGeometry()?.keyAt(x, event.getY(index)) ?: return true
                pointerId = event.getPointerId(index)
                dispatch(touch.down(key, x))
                restartLongPress()
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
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
                if (event.getPointerId(event.actionIndex) == pointerId) dispatch(touch.up())
            }
            MotionEvent.ACTION_CANCEL -> dispatch(touch.cancel())
        }
        return true
    }

    private fun dispatch(actions: List<Action>) {
        for (action in actions) {
            when (action) {
                is Action.Fire -> listener?.onKey(action.key.spec)
                is Action.Slide -> restartLongPress()
                is Action.StartRepeat -> startRepeat(action.key)
                Action.StopRepeat -> stopRepeat()
                is Action.MoveCursor -> {
                    listener?.onCursorSwipe(action.steps)
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                Action.DeleteWord -> {
                    listener?.onDeleteWordSwipe()
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                is Action.OpenPopup -> openPopup(action.key)
                is Action.PopupMove -> movePopup(action.x, action.y)
                Action.PopupCommit -> commitPopup()
                Action.PopupDismiss -> closePopup()
            }
        }
        if (!touch.awaitingLongPress) mainHandler.removeCallbacks(longPress)
        if (!touch.isActive) pointerId = -1
        invalidate()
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
        super.onDetachedFromWindow()
    }

    private companion object {
        const val DEFAULT_LONG_PRESS_MS = 400L

        // Một ký tự mỗi 12dp: vuốt hết bề ngang phím cách (khoảng 140dp) dời được hơn chục ký tự.
        const val CURSOR_STEP_DP = 12f

        // Xoá không hoàn tác được nên mỗi từ cần vuốt thêm một đoạn rõ ràng.
        const val DELETE_STEP_DP = 40f
    }
}
