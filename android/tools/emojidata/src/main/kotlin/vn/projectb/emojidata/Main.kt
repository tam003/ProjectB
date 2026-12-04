package vn.projectb.emojidata

import java.io.File

/**
 * Dựng emoji.tsv. Tham số: thư mục nguồn (mặc định `source`) và file kết quả (mặc định asset của bàn phím).
 * Thư mục nguồn cần: emoji-test.txt, annotations-vi.json, annotationsDerived-vi.json, annotations-en.json,
 * annotationsDerived-en.json (xem Task 12 của kế hoạch M2b).
 */
fun main(args: Array<String>) {
    val source = File(args.getOrElse(0) { "source" })
    val output = File(args.getOrElse(1) { "../../keyboard/src/main/assets/emoji/emoji.tsv" })
    val testFile = File(source, "emoji-test.txt")
    val items = SkinTones.group(testFile.useLines { EmojiTestParser.parse(it) })
    fun annotations(language: String) = Annotations.merge(
        Annotations.parse(File(source, "annotations-$language.json").readText()),
        Annotations.parse(File(source, "annotationsDerived-$language.json").readText()),
    )
    val vi = annotations("vi")
    val en = annotations("en")
    val version = testFile.useLines { lines -> lines.firstOrNull { it.startsWith("# Version:") } }
        ?.substringAfter(':')?.trim() ?: "?"
    output.absoluteFile.parentFile?.mkdirs()
    output.writeText(EmojiTsv.write(items, vi, en, "Unicode emoji-test.txt $version; CLDR annotations vi, en (cldr-json)"))
    val missingVi = items.count { vi[it.emoji.replace("\uFE0F", "")].isNullOrEmpty() }
    println("Đã ghi ${items.size} emoji (${items.sumOf { it.tones.size }} bản màu da) vào ${output.path}")
    println("Thiếu từ khoá tiếng Việt: $missingVi")
}
