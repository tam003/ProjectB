package vn.projectb.data

/** 16 chủ đề có sẵn (ID tiền tố `builtin:`, gồm 6 chủ đề ảnh nền 4 mùa / không gian / thiên nhiên đóng gói trong assets), dùng được cả lúc Direct Boot. */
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
    const val ID_SPRING_SAKURA = "builtin:spring_sakura"
    const val ID_SUMMER_COAST = "builtin:summer_coast"
    const val ID_AUTUMN_MAPLE = "builtin:autumn_maple"
    const val ID_WINTER_SNOW = "builtin:winter_snow"
    const val ID_SPACE_NEBULA = "builtin:space_nebula"
    const val ID_NATURE_MIST = "builtin:nature_mist"

    const val CATEGORY_DEFAULT = "Có sẵn"
    const val CATEGORY_SEASONS = "4 mùa"
    const val CATEGORY_SCENIC = "Không gian & Thiên nhiên"

    data class Entry(
        val id: String,
        val name: String,
        val adaptive: Boolean = false,
        val minSdk: Int = 26,
        val category: String = CATEGORY_DEFAULT,
        /** Đường dẫn tệp WebP trong `assets/` (nếu là chủ đề ảnh tích hợp sẵn). */
        val assetPath: String? = null,
    )

    val LIGHT_SPEC = ThemeSpec(
        name = "Sáng",
        isDark = false,
        background = ThemeBackgroundSpec(type = ThemeBackgroundType.SOLID, color = "#FFF1F2F5"),
        key = ThemeKeySpec(
            fillColor = "#FFFFFFFF",
            functionFillColor = "#FFE4E7EC",
            pressedColor = "#FFD3D8E0",
            accentColor = "#FF0F62FE",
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
            popupAccent = "#FF0F62FE",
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
            accentColor = "#FF4D94FF",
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
            popupAccent = "#FF4D94FF",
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

    private val SPRING_SAKURA_SPEC = ThemeSpec(
        name = "Xuân · Hoa đào",
        isDark = false,
        background = ThemeBackgroundSpec(
            type = ThemeBackgroundType.IMAGE,
            color = "#FFF8EAEF",
            imageFile = "background.webp",
            dimAlpha = 0,
        ),
        key = ThemeKeySpec(
            fillColor = "#FFFFFFFF",
            functionFillColor = "#FFFBE4EC",
            pressedColor = "#FFF8BBD0",
            accentColor = "#FFE11D62",
            opacity = 72,
            cornerRadiusDp = 8,
            borderEnabled = true,
            borderColor = "#8CF48FB1",
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            shape = KeyShape.GLASS,
        ),
        colors = ThemeColorsSpec(
            text = "#FF3B1226",
            functionText = "#FF5B1B3A",
            hint = "#FF8B4C6A",
            divider = "#FFCE98AE",
            popupBg = "#FFFFF5F8",
            popupText = "#FF3B1226",
            popupAccent = "#FFE11D62",
            topBarBg = "#CCFDF2F6",
            topBarText = "#FF3B1226",
        ),
        font = ThemeFont.NUNITO.id,
        effect = KeyEffectType.SAKURA,
        soundPack = SoundPack.SOFT_POP.id,
    )

    private val SUMMER_COAST_SPEC = ThemeSpec(
        name = "Hạ · Biển nắng",
        isDark = false,
        background = ThemeBackgroundSpec(
            type = ThemeBackgroundType.IMAGE,
            color = "#FF4FAEC4",
            imageFile = "background.webp",
            dimAlpha = 0,
        ),
        key = ThemeKeySpec(
            fillColor = "#FFFFFFFF",
            functionFillColor = "#FFE0F2FE",
            pressedColor = "#FFBAE6FD",
            accentColor = "#FF0284C7",
            opacity = 74,
            cornerRadiusDp = 8,
            borderEnabled = true,
            borderColor = "#A6FFFFFF",
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            shape = KeyShape.GLASS,
        ),
        colors = ThemeColorsSpec(
            text = "#FF082F49",
            functionText = "#FF0C4A6E",
            hint = "#FF1E607A",
            divider = "#FF0E7490",
            popupBg = "#FFF0F9FF",
            popupText = "#FF082F49",
            popupAccent = "#FF0284C7",
            topBarBg = "#CCE6F6FA",
            topBarText = "#FF082F49",
        ),
        font = ThemeFont.BE_VIETNAM.id,
        effect = KeyEffectType.BUBBLE,
        soundPack = SoundPack.WATER_DROP.id,
    )

    private val AUTUMN_MAPLE_SPEC = ThemeSpec(
        name = "Thu · Lá phong",
        isDark = true,
        background = ThemeBackgroundSpec(
            type = ThemeBackgroundType.IMAGE,
            color = "#FF221108",
            imageFile = "background.webp",
            dimAlpha = 22,
        ),
        key = ThemeKeySpec(
            fillColor = "#FF1C0D06",
            functionFillColor = "#FF2C150A",
            pressedColor = "#FFEA580C",
            accentColor = "#FFEA580C",
            opacity = 52,
            cornerRadiusDp = 8,
            borderEnabled = true,
            borderColor = "#66FB923C",
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            shape = KeyShape.GLASS,
        ),
        colors = ThemeColorsSpec(
            text = "#FFFFF7ED",
            functionText = "#FFFED7AA",
            hint = "#FFFDBA74",
            divider = "#FF8A421D",
            popupBg = "#FF2B1308",
            popupText = "#FFFFF7ED",
            popupAccent = "#FFEA580C",
            topBarBg = "#B81B0D06",
            topBarText = "#FFFFF7ED",
        ),
        font = ThemeFont.LORA.id,
        effect = KeyEffectType.MAPLE_LEAF,
        soundPack = SoundPack.TYPEWRITER.id,
    )

    private val WINTER_SNOW_SPEC = ThemeSpec(
        name = "Đông · Tuyết đêm",
        isDark = true,
        background = ThemeBackgroundSpec(
            type = ThemeBackgroundType.IMAGE,
            color = "#FF0C1829",
            imageFile = "background.webp",
            dimAlpha = 14,
        ),
        key = ThemeKeySpec(
            fillColor = "#FF091424",
            functionFillColor = "#FF102038",
            pressedColor = "#FF38BDF8",
            accentColor = "#FF38BDF8",
            opacity = 50,
            cornerRadiusDp = 8,
            borderEnabled = true,
            borderColor = "#667DD3FC",
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            shape = KeyShape.GLASS,
        ),
        colors = ThemeColorsSpec(
            text = "#FFF0F9FF",
            functionText = "#FFBAE6FD",
            hint = "#FF7DD3FC",
            divider = "#FF35597D",
            popupBg = "#FF0F2038",
            popupText = "#FFF0F9FF",
            popupAccent = "#FF38BDF8",
            topBarBg = "#B80A1526",
            topBarText = "#FFF0F9FF",
        ),
        font = ThemeFont.BE_VIETNAM.id,
        effect = KeyEffectType.SNOW,
        soundPack = SoundPack.SOFT_POP.id,
    )

    private val SPACE_NEBULA_SPEC = ThemeSpec(
        name = "Tinh vân sâu",
        isDark = true,
        background = ThemeBackgroundSpec(
            type = ThemeBackgroundType.IMAGE,
            color = "#FF070B1A",
            imageFile = "background.webp",
            dimAlpha = 10,
        ),
        key = ThemeKeySpec(
            fillColor = "#FF0B1026",
            functionFillColor = "#FF131936",
            pressedColor = "#FF60A5FA",
            accentColor = "#FF60A5FA",
            opacity = 48,
            cornerRadiusDp = 8,
            borderEnabled = true,
            borderColor = "#66818CF8",
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            shape = KeyShape.GLASS,
        ),
        colors = ThemeColorsSpec(
            text = "#FFF3F4F6",
            functionText = "#FFC7D2FE",
            hint = "#FF93C5FD",
            divider = "#FF3B4378",
            popupBg = "#FF121836",
            popupText = "#FFF3F4F6",
            popupAccent = "#FF60A5FA",
            topBarBg = "#B8070B1A",
            topBarText = "#FFF3F4F6",
        ),
        font = ThemeFont.BE_VIETNAM.id,
        effect = KeyEffectType.SPARKLE,
        soundPack = SoundPack.MECHANICAL.id,
    )

    private val NATURE_MIST_SPEC = ThemeSpec(
        name = "Rừng sương sớm",
        isDark = true,
        background = ThemeBackgroundSpec(
            type = ThemeBackgroundType.IMAGE,
            color = "#FF102421",
            imageFile = "background.webp",
            dimAlpha = 34,
        ),
        key = ThemeKeySpec(
            fillColor = "#FF0A1D1A",
            functionFillColor = "#FF112C27",
            pressedColor = "#FF34D399",
            accentColor = "#FF34D399",
            opacity = 56,
            cornerRadiusDp = 8,
            borderEnabled = true,
            borderColor = "#596EE7B7",
            borderWidthDp = 0.75f,
            shadowEnabled = false,
            shape = KeyShape.GLASS,
        ),
        colors = ThemeColorsSpec(
            text = "#FFECFDF5",
            functionText = "#FFA7F3D0",
            hint = "#FF6EE7B7",
            divider = "#FF2F665B",
            popupBg = "#FF0E2622",
            popupText = "#FFECFDF5",
            popupAccent = "#FF34D399",
            topBarBg = "#C20C1E1B",
            topBarText = "#FFECFDF5",
        ),
        font = ThemeFont.BE_VIETNAM.id,
        effect = KeyEffectType.FIREFLY,
        soundPack = SoundPack.WATER_DROP.id,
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
        Entry(ID_SPRING_SAKURA, "Xuân · Hoa đào", category = CATEGORY_SEASONS, assetPath = "themes/spring_sakura.webp"),
        Entry(ID_SUMMER_COAST, "Hạ · Biển nắng", category = CATEGORY_SEASONS, assetPath = "themes/summer_coast.webp"),
        Entry(ID_AUTUMN_MAPLE, "Thu · Lá phong", category = CATEGORY_SEASONS, assetPath = "themes/autumn_maple.webp"),
        Entry(ID_WINTER_SNOW, "Đông · Tuyết đêm", category = CATEGORY_SEASONS, assetPath = "themes/winter_snow.webp"),
        Entry(ID_SPACE_NEBULA, "Tinh vân sâu", category = CATEGORY_SCENIC, assetPath = "themes/space_nebula.webp"),
        Entry(ID_NATURE_MIST, "Rừng sương sớm", category = CATEGORY_SCENIC, assetPath = "themes/nature_mist.webp"),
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
        ID_SPRING_SAKURA -> SPRING_SAKURA_SPEC
        ID_SUMMER_COAST -> SUMMER_COAST_SPEC
        ID_AUTUMN_MAPLE -> AUTUMN_MAPLE_SPEC
        ID_WINTER_SNOW -> WINTER_SNOW_SPEC
        ID_SPACE_NEBULA -> SPACE_NEBULA_SPEC
        ID_NATURE_MIST -> NATURE_MIST_SPEC
        else -> if (isSystemDark) DARK_SPEC else LIGHT_SPEC
    }
}
