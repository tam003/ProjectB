package vn.projectb.data

import android.content.Context
import android.os.Looper
import android.util.Log
import androidx.room.Room
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob

/**
 * Dữ liệu riêng của người dùng: từ đã học, gõ tắt, emoji gần đây, bộ nhớ tạm, sticker/GIF, bộ và tag.
 * Một instance cho cả tiến trình (IME và app cài đặt chạy chung). CSDL nằm ở vùng credential-protected mặc định:
 * chỉ gọi [get] khi `UserManager.isUserUnlocked`, lúc Direct Boot file chưa mở được.
 */
class UserData private constructor(
    private val db: KeyboardDatabase,
    val userStore: RoomUserStore,
    val shortcuts: ShortcutRepository,
    val clipboard: ClipboardRepository,
    val emoji: EmojiRepository,
    val media: MediaRepository,
    val themes: ThemeRepository,
    val packs: PackRepository,
    val tags: TagRepository,
    val storage: StorageStatsRepository,
) {
    companion object {
        private const val TAG = "UserData"

        @Volatile
        private var instance: UserData? = null

        fun get(context: Context): UserData = instance ?: synchronized(this) {
            instance ?: create(context.applicationContext).also { instance = it }
        }

        internal fun resetForTest() = synchronized(this) {
            instance?.db?.close()
            instance = null
        }

        @OptIn(ExperimentalCoroutinesApi::class)
        private fun create(context: Context): UserData {
            val db = Room.databaseBuilder(context, KeyboardDatabase::class.java, "keyboard_user.db")
                .addMigrations(KeyboardDatabase.MIGRATION_4_5)
                .addCallback(KeyboardDatabase.seedDefaults)
                .build()
            // Lỗi ghi (đầy bộ nhớ...) chỉ được ghi log: để lọt ra là sập bàn phím.
            val scope = CoroutineScope(
                SupervisorJob() + CoroutineExceptionHandler { _, e -> Log.e(TAG, "Không ghi được dữ liệu học", e) },
            )
            val writer = Dispatchers.IO.limitedParallelism(1)
            // load() nạp ảnh chụp vào bộ nhớ đệm không khoá: gọi từ luồng khác thì ném lỗi, load() trả false, không nạp.
            val store = RoomUserStore(db.learning(), scope, writer) {
                check(Looper.myLooper() == Looper.getMainLooper()) { "RoomUserStore.load() phải gọi từ luồng chính" }
            }
            val media = MediaRepository(db.media(), MediaStorage.dir(context), tagDao = db.tags())
            val themes = ThemeRepository(db.themes(), ThemeStorage.dir(context))
            val packs = PackRepository(db.packs())
            val tags = TagRepository(db.tags())
            val storage = StorageStatsRepository(context, media, packs)
            return UserData(
                db = db,
                userStore = store,
                shortcuts = ShortcutRepository(db.shortcuts()),
                clipboard = ClipboardRepository(db.clipboard()),
                emoji = EmojiRepository(db.emoji()),
                media = media,
                themes = themes,
                packs = packs,
                tags = tags,
                storage = storage,
            )
        }
    }
}
