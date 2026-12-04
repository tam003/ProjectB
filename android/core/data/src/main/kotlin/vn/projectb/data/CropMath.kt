package vn.projectb.data

import kotlin.math.max

/** Trạng thái phóng/dịch trong hộp cắt ảnh nền; [scale] = 1 là vừa khít (centerCrop), [offsetX]/[offsetY] tính theo px khung nhìn. */
data class CropState(
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
)

/** Vùng cắt chuẩn hoá trong [0f, 1f] trên ảnh nguồn. */
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

object CropMath {
    const val MAX_SCALE = 5f

    /** Kẹp tỉ lệ và độ dịch sao cho ảnh luôn phủ kín toàn bộ khung nhìn (không bao giờ hở viền trống). */
    fun clamp(
        state: CropState,
        imageW: Float,
        imageH: Float,
        viewportW: Float,
        viewportH: Float,
    ): CropState {
        if (imageW <= 0f || imageH <= 0f || viewportW <= 0f || viewportH <= 0f) return CropState()
        val scale = state.scale.coerceIn(1f, MAX_SCALE)
        val baseScale = max(viewportW / imageW, viewportH / imageH)
        val drawnW = imageW * baseScale * scale
        val drawnH = imageH * baseScale * scale
        val maxX = max(0f, (drawnW - viewportW) / 2f)
        val maxY = max(0f, (drawnH - viewportH) / 2f)
        return CropState(
            scale = scale,
            offsetX = state.offsetX.coerceIn(-maxX, maxX),
            offsetY = state.offsetY.coerceIn(-maxY, maxY),
        )
    }

    /** Đổi trạng thái khung nhìn thành vùng cắt [0..1] trên ảnh gốc. */
    fun toNormalizedRect(
        state: CropState,
        imageW: Float,
        imageH: Float,
        viewportW: Float,
        viewportH: Float,
    ): NormalizedRect {
        if (imageW <= 0f || imageH <= 0f || viewportW <= 0f || viewportH <= 0f) {
            return NormalizedRect(0f, 0f, 1f, 1f)
        }
        val clamped = clamp(state, imageW, imageH, viewportW, viewportH)
        val baseScale = max(viewportW / imageW, viewportH / imageH)
        val drawnW = imageW * baseScale * clamped.scale
        val drawnH = imageH * baseScale * clamped.scale
        // Tâm khung nhìn nằm ở (drawnW/2 - offsetX, drawnH/2 - offsetY) trên ảnh đã vẽ.
        val leftPx = (drawnW - viewportW) / 2f - clamped.offsetX
        val topPx = (drawnH - viewportH) / 2f - clamped.offsetY
        val left = (leftPx / drawnW).coerceIn(0f, 1f)
        val top = (topPx / drawnH).coerceIn(0f, 1f)
        val right = ((leftPx + viewportW) / drawnW).coerceIn(left, 1f)
        val bottom = ((topPx + viewportH) / drawnH).coerceIn(top, 1f)
        return NormalizedRect(left, top, right, bottom)
    }
}
