package vn.projectb.data

/** 10 chủ đề có sẵn (ID tiền tố `builtin:`), dùng được cả lúc Direct Boot mà không cần mở CSDL. */
object BuiltInThemes {
    const val PREFIX = "builtin:"
    const val ID_SYSTEM = "builtin:system"
    const val ID_MATERIAL_YOU = "builtin:material_you"
    const val ID_LIGHT = "builtin:light"
    const val ID_DARK = "builtin:dark"
    const val ID_AMOLED = "builtin:amoled"
    const val ID_OCEAN = "builtin:ocean"
    const val ID_SAKURA = "builtin:sakura"
    const val ID_FOREST = "builtin:forest"
    const val ID_SUNSET = "builtin:sunset"
    const val ID_RETRO_MONO = "builtin:retro_mono"

    data class Entry(
        val id: String,
        val name: String,
        val adaptive: Boolean = false,
        val minSdk: Int = 26,
    )

    val LIGHT_SPEC = ThemeSpec(
        name = "Sáng",
        isDark = false,
        background = ThemeBackgroundSpec(type = ThemeBackgroundType.SOLID, color = "#FFF1F2F5"),
        key = ThemeKeySpec(
            fillColor = "#FFFFFFFF",
            functionFillColor = "#FFE4E7EC",
            pressedColor = "#FFD3D8E0",
            accentColor = "#FF0B7A64",
            opacity = 100,
            cornerRadiusDp = 6,
            borderEnabled = true,
            borderColor = "#FFD8DCE3",
            borderWidthDp = 1.0f,
            shadowEnabled = false,
        ),
        colors = ThemeColorsSpec(
            text = "#FF111318",
            functionText = "#FF111318",
            hint = "#FF68707E",
            divider = "#FFC5CBD4",
            popupBg = "#FFFFFFFF",
            popupText = "#FF111318",
            popupAccent = "#FF0B7A64",
            topBarBg = "#FFF8F9FA",
            topBarText = "#FF111318",
        ),
    )

    val DARK_SPEC = ThemeSpec(
        name = "Tối",
        isDark = true,
        background = ThemeBackgroundSpec(type = ThemeBackgroundType.SOLID, color = "#FF0C0D10"),
        key = ThemeKeySpec(
            fillColor = "#FF191C23",
            functionFillColor = "#FF13151B",
            pressedColor = "#FF2B303B",
            accentColor = "#FF2DD4A8",
            opacity = 100,
            cornerRadiusDp = 6,
            borderEnabled = true,
            borderColor = "#FF262B35",
            borderWidthDp = 1.0f,
            shadowEnabled = false,
        ),
        colors = ThemeColorsSpec(
            text = "#FFF3F4F6",
            functionText = "#FFE2E5EB",
            hint = "#FF8B92A0",
            divider = "#FF2E3440",
            popupBg = "#FF1F232C",
            popupText = "#FFF3F4F6",
            popupAccent = "#FF2DD4A8",
            topBarBg = "#FF101216",
            topBarText = "#FFF3F4F6",
        ),
    )

    private val AMOLED_SPEC = ThemeSpec(
        name = "Đen tuyền",
        isDark = true,
        background = ThemeBackgroundSpec(type = ThemeBackgroundType.SOLID, color = "#FF000000"),
        key = ThemeKeySpec(
            fillColor = "#FF121212",
            functionFillColor = "#FF0A0A0A",
            pressedColor = "#FF2C2C2C",
            accentColor = "#FF3B82F6",
            opacity = 100,
            cornerRadiusDp = 6,
            borderEnabled = true,
            borderColor = "#FF2C2C2C",
            borderWidthDp = 1.0f,
            shadowEnabled = false,
        ),
        colors = ThemeColorsSpec(
            text = "#FFF1F5F9",
            functionText = "#FFCBD5E1",
            hint = "#FF94A3B8",
            divider = "#FF262626",
            popupBg = "#FF18181B",
            popupText = "#FFF1F5F9",
            popupAccent = "#FF3B82F6",
            topBarBg = "#FF000000",
            topBarText = "#FFF1F5F9",
        ),
    )

    private val OCEAN_SPEC = ThemeSpec(
        name = "Biển xanh",
        isDark = true,
        background = ThemeBackgroundSpec(
            type = ThemeBackgroundType.GRADIENT,
            color = "#FF0B3C5D",
            gradientEnd = "#FF155E8A",
            gradientAngle = 135,
        ),
        key = ThemeKeySpec(
            fillColor = "#FF06253A",
            functionFillColor = "#FF082C44",
            pressedColor = "#FF38BDF8",
            accentColor = "#FF0284C7",
            opacity = 38,
            cornerRadiusDp = 8,
            borderEnabled = true,
            borderColor = "#40FFFFFF",
            borderWidthDp = 0.75f,
            shadowEnabled = false,
        ),
        colors = ThemeColorsSpec(
            text = "#FFFFFFFF",
            functionText = "#FFE0F2FE",
            hint = "#FFBAE6FD",
            divider = "#4DFFFFFF",
            popupBg = "#FF0C4A6E",
            popupText = "#FFFFFFFF",
            popupAccent = "#FF0284C7",
            topBarBg = "#33082C44",
            topBarText = "#FFFFFFFF",
        ),
    )

    private val SAKURA_SPEC = ThemeSpec(
        name = "Hoa anh đào",
        isDark = false,
        background = ThemeBackgroundSpec(type = ThemeBackgroundType.SOLID, color = "#FFFCE4EC"),
        key = ThemeKeySpec(
            fillColor = "#FFFFFFFF",
            functionFillColor = "#FFF8BBD0",
            pressedColor = "#FFF48FB1",
            accentColor = "#FFEC407A",
            opacity = 100,
            cornerRadiusDp = 10,
            borderEnabled = false,
            borderColor = "#33AD1457",
            shadowEnabled = true,
        ),
        colors = ThemeColorsSpec(
            text = "#FF4A1530",
            functionText = "#FF6A1B4D",
            hint = "#FF8E3A63",
            divider = "#FFF48FB1",
            popupBg = "#FFFFFFFF",
            popupText = "#FF4A1530",
            popupAccent = "#FFF48FB1",
            topBarBg = "#FFFCE4EC",
            topBarText = "#FF4A1530",
        ),
    )

    private val FOREST_SPEC = ThemeSpec(
        name = "Rừng chiều",
        isDark = true,
        background = ThemeBackgroundSpec(type = ThemeBackgroundType.SOLID, color = "#FF14261C"),
        key = ThemeKeySpec(
            fillColor = "#FF223D2E",
            functionFillColor = "#FF193024",
            pressedColor = "#FF335B45",
            accentColor = "#FF2E7D32",
            opacity = 100,
            cornerRadiusDp = 6,
            borderEnabled = false,
            borderColor = "#33A5D6A7",
            shadowEnabled = false,
        ),
        colors = ThemeColorsSpec(
            text = "#FFECF5EE",
            functionText = "#FFC8E6C9",
            hint = "#FF9CCC9C",
            divider = "#FF2F523E",
            popupBg = "#FF223D2E",
            popupText = "#FFECF5EE",
            popupAccent = "#FF2E7D32",
            topBarBg = "#FF14261C",
            topBarText = "#FFECF5EE",
        ),
    )

    private val SUNSET_SPEC = ThemeSpec(
        name = "Hoàng hôn",
        isDark = true,
        background = ThemeBackgroundSpec(
            type = ThemeBackgroundType.GRADIENT,
            color = "#FF7C2D12",
            gradientEnd = "#FF4C1D95",
            gradientAngle = 45,
        ),
        key = ThemeKeySpec(
            fillColor = "#FF1F1028",
            functionFillColor = "#FF14091B",
            pressedColor = "#FF9A3412",
            accentColor = "#FFEA580C",
            opacity = 45,
            cornerRadiusDp = 8,
            borderEnabled = true,
            borderColor = "#33FDBA74",
            borderWidthDp = 0.75f,
            shadowEnabled = false,
        ),
        colors = ThemeColorsSpec(
            text = "#FFFFF7ED",
            functionText = "#FFFED7AA",
            hint = "#FFFDBA74",
            divider = "#4DFDBA74",
            popupBg = "#FF3B1246",
            popupText = "#FFFFF7ED",
            popupAccent = "#FFEA580C",
            topBarBg = "#4014091B",
            topBarText = "#FFFFF7ED",
        ),
    )

    private val RETRO_MONO_SPEC = ThemeSpec(
        name = "Cổ điển",
        isDark = false,
        background = ThemeBackgroundSpec(type = ThemeBackgroundType.SOLID, color = "#FFF3EBD8"),
        key = ThemeKeySpec(
            fillColor = "#FFFFFAF0",
            functionFillColor = "#FFE3D5B8",
            pressedColor = "#FFD2BE96",
            accentColor = "#FFC27D38",
            opacity = 100,
            cornerRadiusDp = 4,
            borderEnabled = true,
            borderColor = "#FFB8A482",
            borderWidthDp = 1.0f,
            shadowEnabled = true,
        ),
        colors = ThemeColorsSpec(
            text = "#FF2B2118",
            functionText = "#FF3D2E20",
            hint = "#FF6E5A46",
            divider = "#FFCBB896",
            popupBg = "#FFFFFAF0",
            popupText = "#FF2B2118",
            popupAccent = "#FFE0A868",
            topBarBg = "#FFF3EBD8",
            topBarText = "#FF2B2118",
        ),
        font = ThemeFont.JETBRAINS_MONO.id,
    )

    private val ENTRIES = listOf(
        Entry(ID_SYSTEM, "Mặc định (theo máy)", adaptive = true),
        Entry(ID_MATERIAL_YOU, "Material You", adaptive = true, minSdk = 31),
        Entry(ID_LIGHT, "Sáng"),
        Entry(ID_DARK, "Tối"),
        Entry(ID_AMOLED, "Đen tuyền"),
        Entry(ID_OCEAN, "Biển xanh"),
        Entry(ID_SAKURA, "Hoa anh đào"),
        Entry(ID_FOREST, "Rừng chiều"),
        Entry(ID_SUNSET, "Hoàng hôn"),
        Entry(ID_RETRO_MONO, "Cổ điển"),
    )

    fun all(sdkInt: Int): List<Entry> = ENTRIES.filter { sdkInt >= it.minSdk }

    fun isBuiltIn(id: String): Boolean = id.startsWith(PREFIX)

    fun find(id: String): Entry? = ENTRIES.firstOrNull { it.id == id }

    /** Trả mẫu tĩnh cho mọi chủ đề có sẵn (riêng `ID_MATERIAL_YOU` trên Android 12+ được `MaterialYouColors` thay bảng màu động). */
    fun specFor(id: String, isSystemDark: Boolean): ThemeSpec = when (id) {
        ID_LIGHT -> LIGHT_SPEC
        ID_DARK -> DARK_SPEC
        ID_AMOLED -> AMOLED_SPEC
        ID_OCEAN -> OCEAN_SPEC
        ID_SAKURA -> SAKURA_SPEC
        ID_FOREST -> FOREST_SPEC
        ID_SUNSET -> SUNSET_SPEC
        ID_RETRO_MONO -> RETRO_MONO_SPEC
        else -> if (isSystemDark) DARK_SPEC else LIGHT_SPEC
    }
}
