package vn.projectb.vietnamese

internal object Nucleus {
    /**
     * Khoảng chỉ số của cụm nguyên âm đầu tiên trong từ.
     * `u` sau `q` và `i` của `gi` khi theo sau là nguyên âm khác thuộc về phụ âm đầu (qua, gia), không thuộc cụm.
     */
    fun find(letters: List<Letter>): IntRange? {
        var start = letters.indexOfFirst { it.isVowel }
        if (start < 0) return null
        val previous = letters.getOrNull(start - 1)?.base
        val current = letters[start]
        if (previous == 'q' && current.base == 'u' && current.mark == Mark.NONE) {
            start++
        } else if (previous == 'g' && current.base == 'i' && letters.getOrNull(start + 1)?.isVowel == true) {
            start++
        }
        if (start >= letters.size || !letters[start].isVowel) return null
        var end = start
        while (end + 1 < letters.size && letters[end + 1].isVowel) end++
        return start..end
    }
}
