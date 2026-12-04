package vn.projectb.data

import android.content.Context
import java.io.File

/** Thư mục chứa các chủ đề tự tạo/nhập (cùng vùng credential-protected với CSDL để giữ riêng tư ảnh nền lúc Direct Boot). */
object ThemeStorage {
    fun dir(context: Context): File = File(context.filesDir, "themes")
}
