package vn.projectb.keyboard.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import vn.projectb.data.ThemeColor
import kotlin.math.roundToInt

/** Tiện ích nạp, tô màu và vẽ icon vector SVG (`res/drawable/ic_kb_*.xml`) cho các view bàn phím. */
internal object VectorIcons {
    private const val ON_DARK_ACCENT = Color.WHITE
    private const val ON_LIGHT_ACCENT = 0xFF0B0C0E.toInt()
    const val CORNER_DP = 6f

    /** Tạo nền chữ nhật bo góc nhẹ (`6dp`) đồng bộ ngôn ngữ thiết kế. */
    fun roundedBg(
        @ColorInt fillColor: Int,
        radiusPx: Float,
        @ColorInt strokeColor: Int = Color.TRANSPARENT,
        strokeWidthPx: Int = 0,
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusPx
        setColor(fillColor)
        if (strokeWidthPx > 0 && strokeColor != Color.TRANSPARENT) {
            setStroke(strokeWidthPx, strokeColor)
        }
    }

    /** Trả màu chữ/icon tương phản rõ trên nền màu nhấn [bgColor]. */
    @ColorInt
    fun contrastOn(@ColorInt bgColor: Int): Int =
        if (ThemeColor.isDark(bgColor)) ON_DARK_ACCENT else ON_LIGHT_ACCENT

    /** Nạp bản sao riêng (`mutate()`) đã gắn `tint` để không ảnh hưởng view khác dùng chung resource. */
    fun loadTinted(
        context: Context,
        @DrawableRes resId: Int,
        @ColorInt color: Int,
        alpha: Int = 255,
    ): Drawable? {
        val raw = ContextCompat.getDrawable(context, resId) ?: return null
        val wrapped = DrawableCompat.wrap(raw.mutate())
        DrawableCompat.setTint(wrapped, color)
        wrapped.alpha = alpha.coerceIn(0, 255)
        return wrapped
    }

    /** Vẽ [drawable] căn giữa quanh ([centerX], [centerY]) với cạnh vuông [sizePx]; không cấp phát mới. */
    fun drawCentered(canvas: Canvas, drawable: Drawable, centerX: Float, centerY: Float, sizePx: Float) {
        val half = sizePx / 2f
        drawable.setBounds(
            (centerX - half).roundToInt(),
            (centerY - half).roundToInt(),
            (centerX + half).roundToInt(),
            (centerY + half).roundToInt(),
        )
        drawable.draw(canvas)
    }

    /** Gắn icon SVG ở đầu `TextView` (vd. nút tìm kiếm, ô tìm kiếm, mục ghim). */
    fun setStartIcon(
        view: TextView,
        @DrawableRes resId: Int?,
        sizePx: Int,
        @ColorInt color: Int,
        paddingPx: Int = 0,
    ) {
        val drawable = resId?.let { id ->
            loadTinted(view.context, id, color)?.apply { setBounds(0, 0, sizePx, sizePx) }
        }
        view.compoundDrawablePadding = if (drawable != null) paddingPx else 0
        view.setCompoundDrawablesRelative(drawable, null, null, null)
    }

    /** Gắn icon SVG vào `ImageView` kèm màu tint. */
    fun applyTo(
        view: ImageView,
        @DrawableRes resId: Int,
        @ColorInt color: Int,
        alpha: Int = 255,
    ) {
        view.setImageDrawable(loadTinted(view.context, resId, color, alpha))
    }
}
