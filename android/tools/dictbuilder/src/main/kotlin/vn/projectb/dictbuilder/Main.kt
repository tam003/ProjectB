package vn.projectb.dictbuilder

import java.io.File
import kotlin.system.exitProcess
import vn.projectb.suggest.DictionaryWriter
import vn.projectb.suggest.Language

fun main(args: Array<String>) {
    if (args.size != 3) {
        System.err.println("Cách dùng: dictbuilder <vi|en> <file -sentences.txt> <file .dict đầu ra>")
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
    val counts = counter.prune(Limits.forLanguage(language))
    output.absoluteFile.parentFile?.mkdirs()
    output.outputStream().use { DictionaryWriter.write(counts.unigrams, counts.bigrams, it) }
    println("Đã đọc $lines câu: ${counts.unigrams.size} từ, ${counts.bigrams.size} bigram, ${output.length()} byte -> ${output.path}")
}
