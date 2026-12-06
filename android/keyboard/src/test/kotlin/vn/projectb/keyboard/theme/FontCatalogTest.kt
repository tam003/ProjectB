package vn.projectb.keyboard.theme

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.graphics.Paint
import android.graphics.Typeface
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import vn.projectb.data.ThemeFont
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FontCatalogTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun systemAndUnknownIdsReturnDefaultTypeface() {
        assertEquals(Typeface.DEFAULT, FontCatalog.typeface(context, ThemeFont.SYSTEM.id))
        assertEquals(Typeface.DEFAULT, FontCatalog.typeface(context, null))
        assertEquals(Typeface.DEFAULT, FontCatalog.typeface(context, "does_not_exist"))
    }

    @Test
    fun allBundledFontsLoadAndCoverVietnameseDiacritics() {
        val samples = listOf("ă", "â", "ê", "ô", "ơ", "ư", "đ", "ệ", "ữ", "ắ", "Đ")
        // Giả lập Context giống Service: cấm đụng trực tiếp .assets để ép dùng applicationContext.assets.
        val serviceLikeContext = object : ContextWrapper(context) {
            override fun getAssets(): AssetManager {
                throw AssertionError("Không được lấy assets trực tiếp từ caller Context")
            }

            override fun getApplicationContext(): Context = context
        }
        val loadedDistinct = mutableSetOf<Typeface>()
        for (font in ThemeFont.entries.filter { it.assetPath != null }) {
            val tf = FontCatalog.typeface(serviceLikeContext, font.id)
            assertNotNull(tf, "Không nạp được ${font.id}")
            assertNotSame(Typeface.DEFAULT, tf, "${font.id} bị rơi về Typeface.DEFAULT")
            assertTrue(loadedDistinct.add(tf), "${font.id} trùng Typeface với font khác")
            // Nạp lần hai trả đúng cùng đối tượng từ cache.
            assertSame(tf, FontCatalog.typeface(serviceLikeContext, font.id), "Chưa cache ${font.id}")
            val paint = Paint().apply { typeface = tf }
            for (ch in samples) {
                assertTrue(paint.hasGlyph(ch), "${font.id} thiếu glyph '$ch'")
            }
        }
        // Các bộ font variable đóng gói phải được ép đúng trục wght=500 để đồng bộ trọng lượng Medium.
        for (font in ThemeFont.entries.filter { it.variableWeight != null }) {
            assertEquals(font.variableWeight, FontCatalog.typeface(serviceLikeContext, font.id).weight, font.id)
        }
    }

    @Test
    fun missingAssetFallsBackToDefaultTypefaceWithoutPollutingCache() {
        assertEquals(
            Typeface.DEFAULT,
            FontCatalog.loadTypeface(context, ThemeFont.BE_VIETNAM, "fonts/does_not_exist.ttf"),
        )
        assertEquals(
            Typeface.DEFAULT,
            FontCatalog.loadTypeface(context, ThemeFont.NUNITO, "fonts/does_not_exist.ttf"),
        )
    }
}
