package vn.projectb.keyboard.input

import java.io.ByteArrayOutputStream
import vn.projectb.suggest.Dictionary
import vn.projectb.suggest.DictionaryWriter

internal fun dict(unigrams: Map<String, Long>, bigrams: Map<Pair<String, String>, Long> = emptyMap()): Dictionary {
    val out = ByteArrayOutputStream()
    DictionaryWriter.write(unigrams, bigrams, out)
    return Dictionary.load(out.toByteArray())
}
