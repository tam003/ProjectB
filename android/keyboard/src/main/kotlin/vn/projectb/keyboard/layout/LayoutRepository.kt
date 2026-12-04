package vn.projectb.keyboard.layout

import android.content.res.AssetManager

/** Chỉ dùng trên luồng chính: cache không khoá. */
class LayoutRepository(private val assets: AssetManager) {
    private val cache = HashMap<String, LayoutSpec>()

    fun get(name: String): LayoutSpec = cache.getOrPut(name) { load(name) }

    val qwerty: LayoutSpec get() = get("qwerty")
    val qwertyNumberRow: LayoutSpec get() = get("qwerty_number_row")
    val symbols: LayoutSpec get() = get("symbols")
    val symbolsShift: LayoutSpec get() = get("symbols_shift")
    val edit: LayoutSpec get() = get("edit")

    private fun load(name: String): LayoutSpec =
        LayoutParser.parse(assets.open("layouts/$name.json").bufferedReader().use { it.readText() })
}
