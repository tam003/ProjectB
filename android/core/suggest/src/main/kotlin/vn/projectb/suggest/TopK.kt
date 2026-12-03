package vn.projectb.suggest

/** Giữ [k] phần tử điểm cao nhất, cùng điểm thì giữ thứ tự đưa vào. k chỉ vài chục nên chèn tuyến tính nhanh hơn heap. */
internal class TopK(private val k: Int) {
    private val topIds = IntArray(k)
    private val topScores = IntArray(k)
    private var size = 0

    fun offer(id: Int, score: Int) {
        if (k == 0 || (size == k && score <= topScores[size - 1])) return
        var i = if (size < k) size++ else k - 1
        while (i > 0 && topScores[i - 1] < score) {
            topIds[i] = topIds[i - 1]
            topScores[i] = topScores[i - 1]
            i--
        }
        topIds[i] = id
        topScores[i] = score
    }

    fun ids(): List<Int> = List(size) { topIds[it] }

    fun entries(): List<Pair<Int, Int>> = List(size) { topIds[it] to topScores[it] }
}
