package vn.projectb.keyboard.theme

import android.content.Context
import android.graphics.Typeface
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import vn.projectb.data.ThemeFont

/** Bộ đệm Typeface theo mã font ở cấp tiến trình; chỉ dùng `applicationContext.assets` để không giữ Service. */
object FontCatalog {
    private const val TAG = "FontCatalog"
    private val cache = ConcurrentHashMap<String, Typeface>()

    fun typeface(context: Context, fontId: String?): Typeface {
        val font = ThemeFont.fromId(fontId)
        val path = font.assetPath ?: return Typeface.DEFAULT
        // Lấy ApplicationContext trước khi đụng AssetManager để tránh giữ tham chiếu tới InputMethodService.
        val appContext = context.applicationContext ?: context
        return cache.computeIfAbsent(font.id) {
            loadTypeface(appContext, font, path)
        }
    }

    internal fun loadTypeface(
        appContext: Context,
        font: ThemeFont,
        path: String,
    ): Typeface = try {
        if (font == ThemeFont.NUNITO) {
            // Nunito trên Google Fonts hiện chỉ phát hành dạng variable font (mặc định wght 400),
            // nên cần ép trục 'wght' = 500 để đồng bộ độ đậm Medium với 3 bộ font tĩnh còn lại.
            Typeface.Builder(appContext.assets, path)
                .setFontVariationSettings("'wght' 500")
                .build()
                ?: Typeface.createFromAsset(appContext.assets, path)
        } else {
            Typeface.createFromAsset(appContext.assets, path)
        }
    } catch (e: RuntimeException) {
        Log.w(TAG, "Không nạp được font $path, dùng font hệ thống", e)
        Typeface.DEFAULT
    }
}
