package vn.projectb.suggest

import java.io.ByteArrayOutputStream

internal fun dictOf(unigrams: Map<String, Long>, bigrams: Map<Pair<String, String>, Long> = emptyMap()): Dictionary {
    val out = ByteArrayOutputStream()
    DictionaryWriter.write(unigrams, bigrams, out)
    return Dictionary.load(out.toByteArray())
}
