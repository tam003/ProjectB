package vn.projectb.keyboard.theme

import android.content.Context
import android.content.res.Resources
import android.os.Build
import androidx.annotation.RequiresApi
import vn.projectb.data.BuiltInThemes
import vn.projectb.data.ThemeBackgroundSpec
import vn.projectb.data.ThemeBackgroundType
import vn.projectb.data.ThemeColor
import vn.projectb.data.ThemeColorsSpec
import vn.projectb.data.ThemeKeySpec
import vn.projectb.data.ThemeSpec

/** Đọc bảng màu động hệ thống (Android 12+ / API 31+) từ hình nền để dựng `ThemeSpec` cho Material You. */
object MaterialYouColors {
    fun resolveSpec(context: Context, isSystemDark: Boolean, sdkInt: Int = Build.VERSION.SDK_INT): ThemeSpec {
        // Kiểm tra cả Build.VERSION.SDK_INT thật lẫn tham số sdkInt để vừa an toàn cho Lint vừa hỗ trợ kiểm thử các mức API.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || sdkInt < Build.VERSION_CODES.S) {
            return BuiltInThemes.specFor(BuiltInThemes.ID_SYSTEM, isSystemDark)
        }
        return try {
            resolveApi31(context, isSystemDark)
        } catch (_: Resources.NotFoundException) {
            // Một số ROM tuỳ biến hoặc môi trường thiếu tài nguyên system_* sẽ lùi êm về giao diện hệ thống chuẩn.
            BuiltInThemes.specFor(BuiltInThemes.ID_SYSTEM, isSystemDark)
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun resolveApi31(context: Context, dark: Boolean): ThemeSpec {
        fun hex(resId: Int): String = ThemeColor.formatArgb(context.getColor(resId))
        return if (dark) {
            ThemeSpec(
                name = "Material You",
                isDark = true,
                background = ThemeBackgroundSpec(type = ThemeBackgroundType.SOLID, color = hex(android.R.color.system_neutral1_900)),
                key = ThemeKeySpec(
                    fillColor = hex(android.R.color.system_neutral1_800),
                    functionFillColor = hex(android.R.color.system_neutral2_800),
                    pressedColor = hex(android.R.color.system_neutral1_700),
                    // Dùng tông đậm 600 để chữ sáng system_neutral1_100 trên phím nhấn đạt tương phản cao.
                    accentColor = hex(android.R.color.system_accent1_600),
                    opacity = 100,
                    cornerRadiusDp = 8,
                    shadowEnabled = false,
                ),
                colors = ThemeColorsSpec(
                    text = hex(android.R.color.system_neutral1_50),
                    functionText = hex(android.R.color.system_neutral1_100),
                    hint = hex(android.R.color.system_neutral2_300),
                    divider = hex(android.R.color.system_neutral2_700),
                    popupBg = hex(android.R.color.system_neutral1_800),
                    popupText = hex(android.R.color.system_neutral1_50),
                    popupAccent = hex(android.R.color.system_accent1_600),
                    topBarBg = hex(android.R.color.system_neutral1_900),
                    topBarText = hex(android.R.color.system_neutral1_100),
                ),
            )
        } else {
            ThemeSpec(
                name = "Material You",
                isDark = false,
                background = ThemeBackgroundSpec(type = ThemeBackgroundType.SOLID, color = hex(android.R.color.system_neutral2_100)),
                key = ThemeKeySpec(
                    fillColor = hex(android.R.color.system_neutral1_10),
                    functionFillColor = hex(android.R.color.system_accent2_100),
                    pressedColor = hex(android.R.color.system_accent1_100),
                    accentColor = hex(android.R.color.system_accent1_200),
                    opacity = 100,
                    cornerRadiusDp = 8,
                    shadowEnabled = true,
                ),
                colors = ThemeColorsSpec(
                    text = hex(android.R.color.system_neutral1_900),
                    functionText = hex(android.R.color.system_neutral1_900),
                    hint = hex(android.R.color.system_neutral2_600),
                    divider = hex(android.R.color.system_neutral2_200),
                    popupBg = hex(android.R.color.system_neutral1_10),
                    popupText = hex(android.R.color.system_neutral1_900),
                    popupAccent = hex(android.R.color.system_accent1_200),
                    topBarBg = hex(android.R.color.system_neutral2_100),
                    topBarText = hex(android.R.color.system_neutral1_900),
                ),
            )
        }
    }
}
