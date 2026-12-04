package vn.projectb.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

/** Hàm chặn (không suspend): RoomUserStore gọi tuần tự trên một luồng IO để giữ đúng thứ tự ghi. */
@Dao
abstract class LearningDao {
    @Query("SELECT * FROM learned_unigram")
    abstract fun unigrams(): List<LearnedUnigram>

    @Query("SELECT * FROM learned_bigram")
    abstract fun bigrams(): List<LearnedBigram>

    @Query("SELECT * FROM personal_word")
    abstract fun personalWords(): List<PersonalWord>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract fun insertUnigram(row: LearnedUnigram)

    @Query("UPDATE learned_unigram SET uses = uses + 1 WHERE word = :word")
    abstract fun bumpUnigram(word: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract fun insertBigram(row: LearnedBigram)

    @Query("UPDATE learned_bigram SET uses = uses + 1 WHERE prev = :prev AND word = :word")
    abstract fun bumpBigram(prev: String, word: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun putPersonal(row: PersonalWord)

    @Query("DELETE FROM learned_unigram WHERE word = :word")
    abstract fun deleteUnigram(word: String)

    @Query("DELETE FROM learned_bigram WHERE prev = :word OR word = :word")
    abstract fun deleteBigramsWith(word: String)

    @Query("DELETE FROM learned_unigram")
    abstract fun deleteAllUnigrams()

    @Query("DELETE FROM learned_bigram")
    abstract fun deleteAllBigrams()

    @Query("DELETE FROM personal_word")
    abstract fun deleteAllPersonal()

    // Giữ N dòng đếm nhiều nhất (hoà thì dòng thêm sau, rowid lớn hơn, được giữ: không có cột thời gian). Từ cá nhân và
    // các dòng chứa chúng không bao giờ bị cắt.
    @Query(
        "DELETE FROM learned_unigram WHERE word NOT IN " +
            "(SELECT word FROM learned_unigram ORDER BY uses DESC, rowid DESC LIMIT :keep) " +
            "AND word NOT IN (SELECT word FROM personal_word)",
    )
    abstract fun pruneUnigrams(keep: Int)

    @Query(
        "DELETE FROM learned_bigram WHERE rowid NOT IN " +
            "(SELECT rowid FROM learned_bigram ORDER BY uses DESC, rowid DESC LIMIT :keep) " +
            "AND prev NOT IN (SELECT word FROM personal_word) AND word NOT IN (SELECT word FROM personal_word)",
    )
    abstract fun pruneBigrams(keep: Int)

    @Query("SELECT COUNT(*) FROM learned_unigram")
    abstract fun unigramCount(): Int

    @Query("SELECT COUNT(*) FROM learned_bigram")
    abstract fun bigramCount(): Int

    // Lệnh xoá phải sắp xếp cả bảng (ORDER BY ... LIMIT) mỗi lần mở bàn phím: đếm trước, chưa vượt trần thì bỏ qua.
    @Transaction
    open fun prune(maxUnigrams: Int, maxBigrams: Int) {
        if (unigramCount() > maxUnigrams) pruneUnigrams(maxUnigrams)
        if (bigramCount() > maxBigrams) pruneBigrams(maxBigrams)
    }

    // minSdk 26 có SQLite 3.18, chưa có UPSERT (3.24): chèn bỏ qua nếu đã có rồi tăng đếm, gói trong một transaction.
    @Transaction
    open fun record(prev: String?, word: String) {
        insertUnigram(LearnedUnigram(word, 0))
        bumpUnigram(word)
        if (prev != null) {
            insertBigram(LearnedBigram(prev, word, 0))
            bumpBigram(prev, word)
        }
    }

    @Transaction
    open fun removeWord(word: String) {
        deleteUnigram(word)
        deleteBigramsWith(word)
        putPersonal(PersonalWord(word, blocked = true))
    }

    @Transaction
    open fun clearLearned() {
        deleteAllUnigrams()
        deleteAllBigrams()
        deleteAllPersonal()
    }
}
