package vn.projectb.data

import android.content.Context
import java.io.File

/** Nơi để file sticker/GIF; cùng vùng credential-protected với CSDL nên chỉ đọc được sau khi máy mở khoá. */
object MediaStorage {
    fun dir(context: Context): File = File(context.filesDir, "media")
}
