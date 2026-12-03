package vn.projectb.data

import android.content.Context
import android.util.Log
import androidx.room.Room
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob

/**
 * Dữ liệu riêng của người dùng: từ đã học và gõ tắt. Một instance cho cả tiến trình (IME và app cài đặt chạy chung).
 * CSDL nằm ở vùng credential-protected mặc định: chỉ gọi [get] khi `UserManager.isUserUnlocked`, lúc Direct Boot
 * file chưa mở được.
 */
class UserData private constructor(val userStore: RoomUserStore, val shortcuts: ShortcutRepository) {
    companion object {
        private const val TAG = "UserData"

        @Volatile
        private var instance: UserData? = null

        fun get(context: Context): UserData = instance ?: synchronized(this) {
            instance ?: create(context.applicationContext).also { instance = it }
        }

        @OptIn(ExperimentalCoroutinesApi::class)
        private fun create(context: Context): UserData {
            val db = Room.databaseBuilder(context, KeyboardDatabase::class.java, "keyboard_user.db")
                .addCallback(KeyboardDatabase.seedDefaults)
                .build()
            // Lỗi ghi (đầy bộ nhớ...) chỉ được ghi log: để lọt ra là sập bàn phím.
            val scope = CoroutineScope(
                SupervisorJob() + CoroutineExceptionHandler { _, e -> Log.e(TAG, "Không ghi được dữ liệu học", e) },
            )
            val writer = Dispatchers.IO.limitedParallelism(1)
            return UserData(RoomUserStore(db.learning(), scope, writer), ShortcutRepository(db.shortcuts()))
        }
    }
}
