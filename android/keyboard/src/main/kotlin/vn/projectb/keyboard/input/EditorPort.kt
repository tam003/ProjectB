package vn.projectb.keyboard.input

/** Phần của ô nhập mà bộ soạn từ cần. Tách khỏi `InputConnection` để test được trên JVM. */
interface EditorPort {
    fun setComposing(text: String)
    fun finishComposing()
    fun commit(text: String)
    fun deleteBackward()
    fun performEnter()
}
