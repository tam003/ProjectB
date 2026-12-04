package vn.projectb.emojidata

import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Đọc `annotations.json`/`annotationsDerived` của kho unicode-org/cldr-json. Khoá là emoji đã bỏ U+FE0F. */
object Annotations {
    fun parse(json: String): Map<String, List<String>> {
        val root = Json.parseToJsonElement(json).jsonObject
        val section = (root["annotations"] ?: root["annotationsDerived"])?.jsonObject
            ?: error("Không phải file annotations của cldr-json")
        val annotations = section["annotations"]?.jsonObject ?: error("Thiếu mục annotations")
        val out = LinkedHashMap<String, List<String>>()
        for ((emoji, value) in annotations) {
            val obj = value.jsonObject
            // tts là tên đầy đủ (mặt cười toe toét) nên đứng trước các từ khoá ngắn.
            val words = (strings(obj, "tts") + strings(obj, "default"))
                .map { it.trim().lowercase(Locale.ROOT) }
                .filter { it.isNotEmpty() }
                .distinct()
            out[emoji.replace("\uFE0F", "")] = words
        }
        return out
    }

    fun merge(vararg maps: Map<String, List<String>>): Map<String, List<String>> {
        val out = LinkedHashMap<String, List<String>>()
        for (map in maps) {
            for ((emoji, words) in map) out[emoji] = (out[emoji].orEmpty() + words).distinct()
        }
        return out
    }

    private fun strings(obj: JsonObject, key: String): List<String> =
        (obj[key] as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()
}
