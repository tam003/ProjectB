package vn.projectb.keyboard.layout

import android.content.res.AssetManager

/** Chỉ dùng trên luồng chính: cache không khoá. */
class LayoutRepository(private val assets: AssetManager) {
    private val cache = HashMap<String, LayoutSpec>()

    fun get(name: String): LayoutSpec = cache.getOrPut(name) { load(name) }

    private fun load(name: String): LayoutSpec =
        LayoutParser.parse(assets.open("layouts/$name.json").bufferedReader().use { it.readText() })
}
