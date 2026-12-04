package vn.projectb.keyboard.ime

import android.media.AudioDeviceInfo
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HeadphonesTest {
    @Test
    fun onlyPersonalOutputsCount() {
        assertFalse(Headphones.isPrivateOutput(emptyList()))
        assertFalse(Headphones.isPrivateOutput(listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE)))
        assertTrue(Headphones.isPrivateOutput(listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_WIRED_HEADPHONES)))
        assertTrue(Headphones.isPrivateOutput(listOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)))
        assertTrue(Headphones.isPrivateOutput(listOf(AudioDeviceInfo.TYPE_USB_HEADSET)))
    }
}
