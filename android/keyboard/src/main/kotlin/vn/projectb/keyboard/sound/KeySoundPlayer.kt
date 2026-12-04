package vn.projectb.keyboard.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import androidx.annotation.RawRes
import androidx.annotation.VisibleForTesting
import vn.projectb.data.SoundPack
import vn.projectb.keyboard.R

/** Phân loại phím để chọn hiệu ứng âm tương ứng (chữ, cách, xóa, Enter). */
enum class KeySoundKind {
    STANDARD,
    SPACE,
    DELETE,
    ENTER,
}

/**
 * Phát âm thanh khi gõ phím bằng [AudioManager] (gói hệ thống) hoặc [SoundPool] (4 gói WAV đóng gói).
 * Chỉ giữ `applicationContext` để tránh rò rỉ `Service`/`Activity` khi IME bị thu hồi.
 */
class KeySoundPlayer(context: Context) {
    // Luôn tách lấy applicationContext ngay khi khởi tạo để không bao giờ giữ tham chiếu Service.
    private val appContext: Context = context.applicationContext
    private val audioManager: AudioManager? =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    @VisibleForTesting
    internal var systemEffectPlayer: (Int, Float) -> Unit = { effectType, volume ->
        audioManager?.playSoundEffect(effectType, volume)
    }

    private val lock = Any()
    private var soundPool: SoundPool? = null
    private val loadedPacks = mutableSetOf<SoundPack>()
    private val sampleIds = mutableMapOf<Int, Int>()
    private val loadedSampleIds = mutableSetOf<Int>()
    private var pendingSampleId: Int = 0
    private var pendingVolume: Float = 0f

    @VisibleForTesting
    internal val currentSoundPool: SoundPool?
        get() = synchronized(lock) { soundPool }

    fun play(pack: SoundPack, kind: KeySoundKind, volumePercent: Int, enabled: Boolean) {
        if (!enabled || volumePercent <= 0) return
        // Tôn trọng chế độ Im lặng/Rung của hệ thống: chỉ phát khi chuông đang ở chế độ Bình thường.
        if (!isRingerNormal()) return

        val volume = volumePercent.coerceIn(0, 100) / 100f
        if (pack == SoundPack.SYSTEM) {
            val effect = when (kind) {
                KeySoundKind.STANDARD -> AudioManager.FX_KEYPRESS_STANDARD
                KeySoundKind.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                KeySoundKind.DELETE -> AudioManager.FX_KEYPRESS_DELETE
                KeySoundKind.ENTER -> AudioManager.FX_KEYPRESS_RETURN
            }
            systemEffectPlayer(effect, volume)
            return
        }

        val resId = rawResFor(pack, kind) ?: return
        var readyPool: SoundPool? = null
        var readySampleId = 0

        synchronized(lock) {
            val pool = ensureSoundPoolLocked()
            ensurePackLoadedLocked(pool, pack)
            val sampleId = sampleIds[resId] ?: 0
            if (sampleId == 0) return

            if (sampleId in loadedSampleIds) {
                readyPool = pool
                readySampleId = sampleId
            } else {
                // Ghi nhớ lần chạm đầu tiên để phát ngay khi SoundPool giải mã xong mẫu WAV.
                pendingSampleId = sampleId
                pendingVolume = volume
            }
        }

        readyPool?.play(readySampleId, volume, volume, 1, 0, 1f)
    }

    fun preload(pack: SoundPack) {
        if (pack == SoundPack.SYSTEM) return
        synchronized(lock) {
            val pool = ensureSoundPoolLocked()
            ensurePackLoadedLocked(pool, pack)
        }
    }

    fun release() {
        val poolToRelease: SoundPool?
        synchronized(lock) {
            poolToRelease = soundPool
            soundPool = null
            loadedPacks.clear()
            sampleIds.clear()
            loadedSampleIds.clear()
            pendingSampleId = 0
            pendingVolume = 0f
        }
        // Gỡ listener trước khi release để cắt đứt callback trễ từ native SoundPool.
        poolToRelease?.setOnLoadCompleteListener(null)
        poolToRelease?.release()
    }

    private fun isRingerNormal(): Boolean =
        audioManager?.ringerMode == AudioManager.RINGER_MODE_NORMAL

    private fun ensureSoundPoolLocked(): SoundPool {
        soundPool?.let { return it }
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        return SoundPool.Builder()
            .setMaxStreams(MAX_STREAMS)
            .setAudioAttributes(attrs)
            .build()
            .also { pool ->
                pool.setOnLoadCompleteListener { sp, sampleId, status ->
                    handleLoadComplete(sp, sampleId, status)
                }
                soundPool = pool
            }
    }

    private fun ensurePackLoadedLocked(pool: SoundPool, pack: SoundPack) {
        if (pack in loadedPacks) return
        val samples = samplesFor(pack) ?: return
        for (resId in listOf(samples.key, samples.space, samples.del)) {
            if (resId !in sampleIds) {
                val sampleId = pool.load(appContext, resId, 1)
                if (sampleId != 0) {
                    sampleIds[resId] = sampleId
                }
            }
        }
        loadedPacks.add(pack)
    }

    private fun handleLoadComplete(sp: SoundPool, sampleId: Int, status: Int) {
        var volumeToPlay = 0f
        synchronized(lock) {
            // Bỏ qua callback nếu SoundPool cũ đã bị giải phóng hoặc thay thế.
            if (sp !== soundPool) return
            if (status == 0) {
                loadedSampleIds.add(sampleId)
                if (pendingSampleId == sampleId) {
                    volumeToPlay = pendingVolume
                    pendingSampleId = 0
                    pendingVolume = 0f
                }
            } else if (pendingSampleId == sampleId) {
                pendingSampleId = 0
                pendingVolume = 0f
            }
        }
        // Kiểm tra lại chế độ chuông phòng trường hợp người dùng chuyển sang Im lặng/Rung lúc mẫu WAV đang nạp.
        if (volumeToPlay > 0f && isRingerNormal()) {
            sp.play(sampleId, volumeToPlay, volumeToPlay, 1, 0, 1f)
        }
    }

    @RawRes
    private fun rawResFor(pack: SoundPack, kind: KeySoundKind): Int? {
        val samples = samplesFor(pack) ?: return null
        return when (kind) {
            KeySoundKind.STANDARD -> samples.key
            KeySoundKind.SPACE -> samples.space
            KeySoundKind.DELETE -> samples.del
            KeySoundKind.ENTER -> samples.enter
        }
    }

    private fun samplesFor(pack: SoundPack): PackSamples? = when (pack) {
        SoundPack.SYSTEM -> null
        SoundPack.MECHANICAL -> PackSamples(
            key = R.raw.snd_mech_key,
            space = R.raw.snd_mech_space,
            del = R.raw.snd_mech_del,
            enter = R.raw.snd_mech_space,
        )
        SoundPack.TYPEWRITER -> PackSamples(
            key = R.raw.snd_type_key,
            space = R.raw.snd_type_space,
            del = R.raw.snd_type_del,
            enter = R.raw.snd_type_del,
        )
        SoundPack.SOFT_POP -> PackSamples(
            key = R.raw.snd_pop_key,
            space = R.raw.snd_pop_space,
            del = R.raw.snd_pop_del,
            enter = R.raw.snd_pop_space,
        )
        SoundPack.WATER_DROP -> PackSamples(
            key = R.raw.snd_drop_key,
            space = R.raw.snd_drop_space,
            del = R.raw.snd_drop_del,
            enter = R.raw.snd_drop_del,
        )
    }

    private data class PackSamples(
        @RawRes val key: Int,
        @RawRes val space: Int,
        @RawRes val del: Int,
        @RawRes val enter: Int,
    )

    private companion object {
        const val MAX_STREAMS = 4
    }
}
