package vn.projectb.keyboard.layout

import android.content.res.AssetManager

class LayoutRepository(private val assets: AssetManager) {
    val qwerty: LayoutSpec by lazy { load("qwerty") }
    val qwertyNumberRow: LayoutSpec by lazy { load("qwerty_number_row") }
    val symbols: LayoutSpec by lazy { load("symbols") }
    val symbolsShift: LayoutSpec by lazy { load("symbols_shift") }
    val edit: LayoutSpec by lazy { load("edit") }

    private fun load(name: String): LayoutSpec =
        LayoutParser.parse(assets.open("layouts/$name.json").bufferedReader().use { it.readText() })
}
