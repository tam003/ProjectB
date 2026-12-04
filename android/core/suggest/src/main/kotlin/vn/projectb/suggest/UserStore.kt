package vn.projectb.suggest

import java.text.Normalizer
import java.util.Locale
import vn.projectb.vietnamese.VietnameseText

/** Dữ liệu học từ người dùng. Từ được đưa về dạng [normalize] trước khi lưu và tra. Chỉ gọi từ luồng chính của IME. */
interface UserStore {
    fun unigramCount(word: String): Int

    fun bigramCount(prev: String, word: String): Int

    /** Từ người dùng đã gõ sau [prev] ít nhất [LEARNED_MIN] lần, nhiều trước. */
    fun nextWords(prev: String, limit: Int): List<String>

    /** Từ cá nhân và từ đã gõ ít nhất [LEARNED_MIN] lần, bắt đầu bằng [prefix], nhiều trước. */
    fun completions(prefix: String, limit: Int): List<String>

    /** Từ cá nhân hoặc đã gõ ít nhất [LEARNED_MIN] lần: không bao giờ bị tự sửa. */
    fun isKnown(word: String): Boolean

    fun isBlocked(word: String): Boolean

    /**
     * Như [unigramCount] nhưng [word] đã ở dạng [normalize] (từ trong từ điển): bỏ bước chuẩn hoá, vì mỗi phím gợi ý
     * tra hàng trăm từ. Kho tự chuẩn hoá khi lưu nên ghi đè được để tra thẳng.
     */
    fun unigramCountNormalized(word: String): Int = unigramCount(word)

    /** Như [isBlocked] với [word] đã ở dạng [normalize]. */
    fun isBlockedNormalized(word: String): Boolean = isBlocked(word)

    /**
     * Số lần gõ mỗi từ sau [prev] (cả hai đã ở dạng [normalize], chưa lọc [LEARNED_MIN]), để gợi ý tra một hàng thay vì
     * mỗi ứng viên một lần. Chỉ đọc, chỉ dùng trong lần gọi hiện tại. Null nếu kho không trả được cả hàng: khi đó dùng
     * [bigramCount].
     */
    fun bigramRowNormalized(prev: String): Map<String, Int>? = null

    /**
     * Tăng mỗi lần dữ liệu học đổi (ghi, xoá, chặn, nạp). Gợi ý dựa vào đây để biết kết quả đã tính còn đúng không;
     * null nếu kho không đếm được, khi đó không dùng lại kết quả nào.
     */
    val revision: Long? get() = null

    fun record(prev: String?, word: String)

    fun addPersonal(word: String)

    /** Bỏ từ khỏi dữ liệu học và không gợi ý nó nữa. */
    fun removeWord(word: String)

    /** Xoá mọi thứ đã học: đếm từ, cặp từ, từ cá nhân, từ bị chặn. Gõ tắt không thuộc dữ liệu học. */
    fun clearLearned()

    companion object {
        // Gõ một lần có thể là lỗi gõ; từ lần thứ hai mới coi là từ của người dùng.
        const val LEARNED_MIN = 2

        /**
         * NFC, chữ thường, dấu nháy thẳng, dấu đặt kiểu cũ như từ điển (hoà → hòa): chữ dán vào ở dạng tách dấu (NFD) hay gõ theo kiểu
         * đặt dấu khác vẫn là cùng một từ, nên đổi cài đặt kiểu dấu không làm mất từ đã học.
         */
        fun normalize(word: String): String = VietnameseText.withToneStyle(normalizePrefix(word), newStyle = false)

        /** Như [normalize] nhưng giữ chỗ đặt dấu: phần đầu "hoà" (kiểu mới) của "hoàn" không được thành "hòa". */
        fun normalizePrefix(prefix: String): String =
            Apostrophes.normalize(Normalizer.normalize(prefix, Normalizer.Form.NFC)).lowercase(Locale.ROOT)
    }
}

data class UserSnapshot(
    val unigrams: Map<String, Int> = emptyMap(),
    val bigrams: Map<Pair<String, String>, Int> = emptyMap(),
    val personal: Set<String> = emptySet(),
    val blocked: Set<String> = emptySet(),
)
