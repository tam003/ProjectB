package vn.projectb.dictbuilder

import java.io.File
import kotlin.system.exitProcess
import vn.projectb.suggest.DictionaryWriter
import vn.projectb.suggest.Language

fun main(args: Array<String>) {
    if (args.size !in 3..4) {
        System.err.println("Cách dùng: dictbuilder <vi|en> <file -sentences.txt> <file .dict đầu ra> [file cặp từ tự soạn .tsv]")
        exitProcess(2)
    }
    val language = when (args[0]) {
        "vi" -> Language.VI
        "en" -> Language.EN
        else -> {
            System.err.println("Ngôn ngữ phải là vi hoặc en")
            exitProcess(2)
        }
    }
    val input = File(args[1])
    val output = File(args[2])
    val seed = args.getOrNull(3)?.let { SeedBigrams.read(File(it)) }.orEmpty()
    val tokenizer = Tokenizer(language)
    val counter = CorpusCounter()
    var lines = 0
    input.bufferedReader(Charsets.UTF_8).useLines { sequence ->
        sequence.forEach { line ->
            // Mỗi dòng của Leipzig là "<số thứ tự>\t<câu>".
            tokenizer.runs(line.substringAfter('\t')).forEach(counter::add)
            lines++
        }
    }
    val limits = Limits.forLanguage(language)
    val merged = SeedBigrams.merge(counter.prune(limits), seed, limits)
    val counts = if (language == Language.EN) ApostropheForms.dropBareForms(merged) else merged
    val dropped = merged.unigrams.keys - counts.unigrams.keys
    if (dropped.isNotEmpty()) println("Bỏ ${dropped.size} chữ thiếu dấu nháy: ${dropped.sorted().joinToString(" ")}")
    output.absoluteFile.parentFile?.mkdirs()
    output.outputStream().use { DictionaryWriter.write(counts.unigrams, counts.bigrams, it) }
    println("Đã đọc $lines câu, ${seed.size} cặp tự soạn: ${counts.unigrams.size} từ, ${counts.bigrams.size} bigram, ${output.length()} byte -> ${output.path}")
}
