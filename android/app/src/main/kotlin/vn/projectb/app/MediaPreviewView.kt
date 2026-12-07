package vn.projectb.app

import android.content.Context
import android.content.res.Resources
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.projectb.keyboard.media.MediaThumbnails
import vn.projectb.keyboard.media.OnlinePreviewCache

private sealed interface PreviewLoadState {
    data object Loading : PreviewLoadState
    data class Ready(val drawable: Drawable) : PreviewLoadState
    data object Missing : PreviewLoadState
}

private class LifecycleAwareImageView(context: Context) : ImageView(context) {
    // Mặc định đang hiển thị để ảnh động khởi chạy ngay khi gắn vào giao diện; hệ thống sẽ gọi onVisibilityAggregated(false) nếu ẩn/xuống nền.
    private var visibleToUser = true
    var animationEnabled: Boolean = true

    // Dừng AnimatedImageDrawable khi view bị ẩn hoặc ứng dụng xuống nền để tránh tốn CPU/pin.
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        visibleToUser = isVisible
        syncAnimation()
    }

    fun syncAnimation() {
        val anim = drawable as? Animatable ?: return
        if (visibleToUser && animationEnabled) {
            if (!anim.isRunning) anim.start()
        } else if (anim.isRunning) {
            anim.stop()
        }
    }
}

// Dùng ImageView thay vì Image của Compose để AnimatedImageDrawable (GIF/WebP động) tự phát mượt và dừng khi ẩn hoặc rời khung nhìn.
@Composable
internal fun MediaDrawableImage(
    drawable: Drawable,
    modifier: Modifier = Modifier,
    scaleType: ImageView.ScaleType = ImageView.ScaleType.FIT_CENTER,
    animate: Boolean = true,
) {
    AndroidView(
        factory = { ctx ->
            LifecycleAwareImageView(ctx).apply {
                this.scaleType = scaleType
                this.animationEnabled = animate
                // Nhường toàn bộ cử chỉ chạm và nhấn giữ cho thành phần Compose bao ngoài.
                isClickable = false
                isLongClickable = false
                isFocusable = false
            }
        },
        update = { view ->
            if (view.scaleType != scaleType) view.scaleType = scaleType
            view.animationEnabled = animate
            val previous = view.drawable
            if (previous !== drawable) {
                (previous as? Animatable)?.stop()
                view.setImageDrawable(drawable)
            }
            view.syncAnimation()
        },
        onRelease = { view ->
            (view.drawable as? Animatable)?.stop()
            view.setImageDrawable(null)
        },
        modifier = modifier,
    )
}

private fun safeDecodeThumbnail(resources: Resources, file: File, sizePx: Int): Drawable? = try {
    MediaThumbnails.decode(resources, file, sizePx)
} catch (_: RuntimeException) {
    // Một số bản ImageDecoder (hoặc môi trường Robolectric) ném RuntimeException khi gặp tệp hỏng thay vì IOException.
    null
}

/** Hiển thị ảnh xem trước tải từ URL qua [OnlinePreviewCache], luôn giải mã ngoài luồng chính. */
@Composable
internal fun RemotePreviewImage(
    baseUrl: String,
    rawUrl: String?,
    previewCache: OnlinePreviewCache,
    sizeDp: Dp,
    modifier: Modifier = Modifier,
    scaleType: ImageView.ScaleType = ImageView.ScaleType.FIT_CENTER,
    animate: Boolean = true,
) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { sizeDp.roundToPx() }
    val state by produceState<PreviewLoadState>(PreviewLoadState.Loading, baseUrl, rawUrl, previewCache, sizePx) {
        if (rawUrl.isNullOrBlank()) {
            value = PreviewLoadState.Missing
            return@produceState
        }
        val file = previewCache.getOrFetch(baseUrl, rawUrl)
        val decoded = if (file != null) {
            withContext(Dispatchers.IO) { safeDecodeThumbnail(context.resources, file, sizePx) }
        } else {
            null
        }
        value = if (decoded != null) PreviewLoadState.Ready(decoded) else PreviewLoadState.Missing
    }
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center,
    ) {
        when (val current = state) {
            PreviewLoadState.Loading -> Unit
            PreviewLoadState.Missing -> Unit
            is PreviewLoadState.Ready -> MediaDrawableImage(current.drawable, Modifier.fillMaxSize(), scaleType, animate)
        }
    }
}

/** Hiển thị ảnh cục bộ (nếu đã tải) hoặc ảnh xem trước online; hiện biểu tượng cảnh báo khi không giải mã được. */
@Composable
internal fun LocalOrOnlineMediaPreview(
    localFile: File?,
    baseUrl: String,
    remoteUrl: String?,
    previewCache: OnlinePreviewCache,
    sizeDp: Dp,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { sizeDp.roundToPx() }
    val state by produceState<PreviewLoadState>(
        PreviewLoadState.Loading,
        localFile?.path,
        baseUrl,
        remoteUrl,
        previewCache,
        sizePx,
    ) {
        val decoded = withContext(Dispatchers.IO) {
            when {
                localFile != null -> safeDecodeThumbnail(context.resources, localFile, sizePx)
                !remoteUrl.isNullOrBlank() -> {
                    val cached = previewCache.getOrFetch(baseUrl, remoteUrl)
                    cached?.let { safeDecodeThumbnail(context.resources, it, sizePx) }
                }
                else -> null
            }
        }
        value = if (decoded != null) PreviewLoadState.Ready(decoded) else PreviewLoadState.Missing
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        when (val current = state) {
            PreviewLoadState.Loading -> Unit
            PreviewLoadState.Missing -> Icon(
                painter = AppIcons.warning,
                contentDescription = "Không tải được ảnh",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            is PreviewLoadState.Ready -> MediaDrawableImage(current.drawable, Modifier.fillMaxSize(), animate = animate)
        }
    }
}
