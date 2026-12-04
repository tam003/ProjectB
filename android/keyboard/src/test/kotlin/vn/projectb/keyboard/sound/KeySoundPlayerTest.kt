package vn.projectb.keyboard.sound

import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.IBinder
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import java.lang.ref.WeakReference
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import vn.projectb.data.SoundPack
import vn.projectb.keyboard.R
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeySoundPlayerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val audioManager: AudioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Before
    fun resetRingerMode() {
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
    }

    @Test
    fun disabledOrZeroVolumeIsNoOp() {
        val player = KeySoundPlayer(context)
        val systemCalls = mutableListOf<Pair<Int, Float>>()
        player.systemEffectPlayer = { fx, vol -> systemCalls += fx to vol }

        player.play(SoundPack.SYSTEM, KeySoundKind.STANDARD, volumePercent = 70, enabled = false)
        player.play(SoundPack.SYSTEM, KeySoundKind.STANDARD, volumePercent = 0, enabled = true)
        player.play(SoundPack.SYSTEM, KeySoundKind.STANDARD, volumePercent = -5, enabled = true)
        assertTrue(systemCalls.isEmpty())

        player.play(SoundPack.MECHANICAL, KeySoundKind.STANDARD, volumePercent = 70, enabled = false)
        player.play(SoundPack.MECHANICAL, KeySoundKind.STANDARD, volumePercent = 0, enabled = true)
        assertNull(player.currentSoundPool)
    }

    @Test
    fun silentAndVibrateRingerModesSuppressSound() {
        val player = KeySoundPlayer(context)
        val systemCalls = mutableListOf<Pair<Int, Float>>()
        player.systemEffectPlayer = { fx, vol -> systemCalls += fx to vol }

        audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
        player.play(SoundPack.SYSTEM, KeySoundKind.STANDARD, volumePercent = 80, enabled = true)
        player.play(SoundPack.MECHANICAL, KeySoundKind.STANDARD, volumePercent = 80, enabled = true)
        assertTrue(systemCalls.isEmpty())
        assertNull(player.currentSoundPool)

        audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        player.play(SoundPack.SYSTEM, KeySoundKind.SPACE, volumePercent = 80, enabled = true)
        player.play(SoundPack.SOFT_POP, KeySoundKind.SPACE, volumePercent = 80, enabled = true)
        assertTrue(systemCalls.isEmpty())
        assertNull(player.currentSoundPool)

        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        player.play(SoundPack.SYSTEM, KeySoundKind.STANDARD, volumePercent = 80, enabled = true)
        assertEquals(1, systemCalls.size)
    }

    @Test
    fun systemPackDispatchesAllEffectsAndNeverAllocatesSoundPool() {
        val player = KeySoundPlayer(context)
        val systemCalls = mutableListOf<Pair<Int, Float>>()
        player.systemEffectPlayer = { fx, vol -> systemCalls += fx to vol }

        player.preload(SoundPack.SYSTEM)
        assertNull(player.currentSoundPool)

        player.play(SoundPack.SYSTEM, KeySoundKind.STANDARD, volumePercent = 70, enabled = true)
        player.play(SoundPack.SYSTEM, KeySoundKind.SPACE, volumePercent = 50, enabled = true)
        player.play(SoundPack.SYSTEM, KeySoundKind.DELETE, volumePercent = 100, enabled = true)
        player.play(SoundPack.SYSTEM, KeySoundKind.ENTER, volumePercent = 150, enabled = true)

        assertEquals(
            listOf(
                AudioManager.FX_KEYPRESS_STANDARD to 0.7f,
                AudioManager.FX_KEYPRESS_SPACEBAR to 0.5f,
                AudioManager.FX_KEYPRESS_DELETE to 1.0f,
                AudioManager.FX_KEYPRESS_RETURN to 1.0f,
            ),
            systemCalls,
        )
        assertNull(player.currentSoundPool)

        // Đường mặc định gọi AudioManager.playSoundEffect cũng phải an toàn trên Robolectric.
        KeySoundPlayer(context).play(SoundPack.SYSTEM, KeySoundKind.STANDARD, volumePercent = 75, enabled = true)
    }

    @Test
    fun bundledPackLoadsOnlyRequestedPackAndPlaysFirstTapWhenLoaded() {
        val player = KeySoundPlayer(context)
        player.play(SoundPack.MECHANICAL, KeySoundKind.STANDARD, volumePercent = 80, enabled = true)

        val pool = assertNotNull(player.currentSoundPool)
        val shadowPool = shadowOf(pool)

        // Chỉ nạp 3 mẫu của gói MECHANICAL, không nạp các gói khác.
        assertFailsWith<IllegalArgumentException> {
            shadowPool.notifyResourceLoaded(R.raw.snd_type_key, true)
        }

        // Lần bấm đầu tiên được xếp hàng và phát ngay khi nạp xong.
        shadowPool.notifyResourceLoaded(R.raw.snd_mech_key, true)
        assertTrue(shadowPool.wasResourcePlayed(R.raw.snd_mech_key))
        assertEquals(0.8f, shadowPool.getResourcePlaybacks(R.raw.snd_mech_key).single().leftVolume)

        // Lần bấm tiếp theo phát ngay không cần chờ.
        player.play(SoundPack.MECHANICAL, KeySoundKind.STANDARD, volumePercent = 40, enabled = true)
        val playbacks = shadowPool.getResourcePlaybacks(R.raw.snd_mech_key)
        assertEquals(2, playbacks.size)
        assertEquals(0.4f, playbacks[1].leftVolume)

        player.release()
    }

    @Test
    fun ringerModeTurningSilentBeforeLoadCompleteSuppressesPendingPlayback() {
        val player = KeySoundPlayer(context)
        player.play(SoundPack.MECHANICAL, KeySoundKind.STANDARD, volumePercent = 80, enabled = true)

        // Người dùng chuyển máy sang Im lặng trước khi SoundPool giải mã xong mẫu âm.
        audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
        val pool = assertNotNull(player.currentSoundPool)
        val shadowPool = shadowOf(pool)
        shadowPool.notifyResourceLoaded(R.raw.snd_mech_key, true)

        assertFalse(shadowPool.wasResourcePlayed(R.raw.snd_mech_key))

        // Khi bật lại chuông Bình thường, mẫu đã đánh dấu nạp xong nên phát ngay ở lần bấm kế tiếp.
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        player.play(SoundPack.MECHANICAL, KeySoundKind.STANDARD, volumePercent = 70, enabled = true)
        assertEquals(1, shadowPool.getResourcePlaybacks(R.raw.snd_mech_key).size)

        player.release()
    }

    @Test
    fun allBundledPacksPreloadAndPlayEveryKindSafely() {
        val expectedRawByPack = mapOf(
            SoundPack.MECHANICAL to listOf(R.raw.snd_mech_key, R.raw.snd_mech_space, R.raw.snd_mech_del),
            SoundPack.TYPEWRITER to listOf(R.raw.snd_type_key, R.raw.snd_type_space, R.raw.snd_type_del),
            SoundPack.SOFT_POP to listOf(R.raw.snd_pop_key, R.raw.snd_pop_space, R.raw.snd_pop_del),
            SoundPack.WATER_DROP to listOf(R.raw.snd_drop_key, R.raw.snd_drop_space, R.raw.snd_drop_del),
        )

        val player = KeySoundPlayer(context)
        for ((pack, resIds) in expectedRawByPack) {
            player.preload(pack)
            player.preload(pack) // gọi lại nhiều lần vẫn an toàn
            val shadowPool = shadowOf(assertNotNull(player.currentSoundPool))
            resIds.forEach { shadowPool.notifyResourceLoaded(it, true) }

            for (kind in KeySoundKind.entries) {
                player.play(pack, kind, volumePercent = 65, enabled = true)
            }
            resIds.forEach { resId ->
                assertTrue(shadowPool.wasResourcePlayed(resId), "Thiếu phát $resId cho $pack")
            }
        }
        player.release()
    }

    @Test
    fun releaseIsSafeAndIdempotentAndAllowsReload() {
        val player = KeySoundPlayer(context)
        player.release()
        assertNull(player.currentSoundPool)

        player.preload(SoundPack.WATER_DROP)
        assertNotNull(player.currentSoundPool)

        player.release()
        player.release()
        assertNull(player.currentSoundPool)

        player.play(SoundPack.WATER_DROP, KeySoundKind.ENTER, volumePercent = 90, enabled = true)
        val recreatedPool = assertNotNull(player.currentSoundPool)
        shadowOf(recreatedPool).notifyResourceLoaded(R.raw.snd_drop_del, true)
        shadowOf(recreatedPool).notifyResourceLoaded(R.raw.snd_drop_space, true)
        assertTrue(
            shadowOf(recreatedPool).wasResourcePlayed(R.raw.snd_drop_del) ||
                shadowOf(recreatedPool).wasResourcePlayed(R.raw.snd_drop_space),
        )
        player.release()
    }

    @Test
    fun doesNotRetainServiceContext() {
        lateinit var player: KeySoundPlayer
        fun createWithService(): WeakReference<Service> {
            val controller = Robolectric.buildService(DummyService::class.java).create()
            val service = controller.get()
            player = KeySoundPlayer(service)
            player.preload(SoundPack.MECHANICAL)
            controller.destroy()
            shadowOf(Looper.getMainLooper()).idle()
            return WeakReference(service)
        }

        val serviceRef = createWithService()
        repeat(40) {
            if (serviceRef.get() == null) return@repeat
            shadowOf(Looper.getMainLooper()).idle()
            System.gc()
            Thread.sleep(10)
        }
        assertNull(serviceRef.get(), "KeySoundPlayer vẫn giữ tham chiếu tới Service")
        player.release()
    }

    private class DummyService : Service() {
        override fun onBind(intent: Intent?): IBinder? = null
    }
}
