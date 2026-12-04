package vn.projectb.keyboard.ime

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/** Có đeo tai nghe hay không, để TalkBack chỉ đọc phím ô mật khẩu khi người bên cạnh không nghe được. */
internal class Headphones(context: Context, private val onChange: () -> Unit) {
    private val audio: AudioManager? = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    var connected: Boolean = false
        private set

    // Hỏi lại khi thiết bị ra đổi chứ không hỏi mỗi lần vẽ: getDevices là lời gọi sang hệ thống, còn vẽ lại xảy ra mỗi phím.
    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refresh()

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refresh()
    }

    fun start() {
        audio?.registerAudioDeviceCallback(callback, handler)
        refresh()
    }

    fun stop() {
        audio?.unregisterAudioDeviceCallback(callback)
    }

    private fun refresh() {
        val now = isPrivateOutput(audio?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.map { it.type }.orEmpty())
        if (now == connected) return
        connected = now
        onChange()
    }

    companion object {
        // Hằng số được chép vào lúc biên dịch; máy dưới API 31 chỉ đơn giản không bao giờ báo TYPE_BLE_HEADSET.
        @SuppressLint("InlinedApi")
        private val PRIVATE_OUTPUTS = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
        )

        fun isPrivateOutput(types: List<Int>): Boolean = types.any { it in PRIVATE_OUTPUTS }
    }
}
