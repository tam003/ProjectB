package vn.projectb.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import vn.projectb.data.KeyEffectType
import vn.projectb.data.KeyboardSettings
import vn.projectb.data.SoundPack
import vn.projectb.keyboard.sound.KeySoundKind
import vn.projectb.keyboard.sound.KeySoundPlayer

private const val SOUND_VOLUME_STEP = 5

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedbackScreen(settings: KeyboardSettings, editor: SettingsEditor, onBack: () -> Unit) {
    val appContext = LocalContext.current.applicationContext
    val soundPlayer = remember(appContext) { KeySoundPlayer(appContext) }
    // Giải phóng SoundPool khi rời màn hình để tránh rò rỉ tài nguyên âm thanh.
    DisposableEffect(soundPlayer) {
        onDispose { soundPlayer.release() }
    }

    var volumeDraft by remember(settings.soundVolume) { mutableFloatStateOf(settings.soundVolume.toFloat()) }
    val volumePercent = snapSoundVolume(volumeDraft)

    SubScreen("Âm thanh và rung", onBack) {
        SectionHeader("Âm thanh")
        SettingsGroup {
            SettingSwitch(
                label = "Âm thanh khi gõ",
                checked = settings.soundEnabled,
                note = "Không phát âm thanh khi máy ở chế độ Im lặng hoặc Rung.",
            ) { v -> editor.update { it.copy(soundEnabled = v) } }

            SliderRow(
                label = "Âm lượng âm gõ phím",
                valueText = "${volumePercent}%",
                value = volumeDraft,
                range = KeyboardSettings.MIN_SOUND_VOLUME.toFloat()..KeyboardSettings.MAX_SOUND_VOLUME.toFloat(),
                // 0..100 bước 5% có 20 khoảng, tức 19 nấc ở giữa.
                steps = (KeyboardSettings.MAX_SOUND_VOLUME - KeyboardSettings.MIN_SOUND_VOLUME) / SOUND_VOLUME_STEP - 1,
                onChange = { volumeDraft = it },
                onDone = {
                    val snapped = snapSoundVolume(volumeDraft)
                    editor.update(onFailure = { volumeDraft = settings.soundVolume.toFloat() }) {
                        it.copy(soundVolume = snapped)
                    }
                    if (snapped > 0) {
                        soundPlayer.play(
                            pack = previewPackFor(settings.soundPack),
                            kind = KeySoundKind.STANDARD,
                            volumePercent = snapped,
                            enabled = true,
                        )
                    }
                },
            )
        }

        SectionHeader("Bộ âm thanh")
        SettingsGroup {
            val soundOptions = listOf(KeyboardSettings.THEME_FOLLOW to "Theo chủ đề") +
                SoundPack.entries.map { it.id to it.displayName }
            soundOptions.forEach { (packId, label) ->
                val selected = settings.soundPack == packId
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = {
                                editor.update { it.copy(soundPack = packId) }
                                val currentVol = snapSoundVolume(volumeDraft)
                                if (currentVol > 0) {
                                    // Phát thử ngay khi chọn để người dùng phân biệt các bộ âm mà không cần mở bàn phím.
                                    soundPlayer.play(
                                        pack = previewPackFor(packId),
                                        kind = KeySoundKind.STANDARD,
                                        volumePercent = currentVol,
                                        enabled = true,
                                    )
                                }
                            },
                        )
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProjectBRadioDot(selected = selected)
                    Spacer(Modifier.width(14.dp))
                    Text(label, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        SectionHeader("Hiệu ứng")
        SettingsGroup {
            SettingSwitch(
                label = "Phóng to phím khi chạm",
                checked = settings.keyPopupEnabled,
                note = "Tự động ẩn ở ô mật khẩu để đảm bảo riêng tư.",
            ) { v -> editor.update { it.copy(keyPopupEnabled = v) } }
        }

        Text(
            text = "Hiệu ứng khi gõ",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 6.dp),
        )
        val effectOptions = listOf(KeyboardSettings.THEME_FOLLOW to "Theo chủ đề") +
            KeyEffectType.entries.map { it.name to it.displayName }
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            effectOptions.forEach { (value, label) ->
                CleanChip(
                    label = label,
                    selected = settings.keyEffect == value,
                    onClick = { editor.update { it.copy(keyEffect = value) } },
                )
            }
        }

        SectionHeader("Rung")
        SettingsGroup {
            SettingSwitch(
                label = "Rung khi gõ",
                checked = settings.hapticsEnabled,
                note = "Dùng kiểu rung của hệ thống. Nếu tắt rung khi chạm trong Cài đặt của máy thì bàn phím cũng không rung.",
            ) { v -> editor.update { it.copy(hapticsEnabled = v) } }
        }
    }
}

private fun snapSoundVolume(value: Float): Int =
    snapToStep(value, SOUND_VOLUME_STEP, KeyboardSettings.MIN_SOUND_VOLUME, KeyboardSettings.MAX_SOUND_VOLUME)

private fun previewPackFor(packId: String): SoundPack =
    // Với "Theo chủ đề", dùng Phím cơ làm mẫu thử rõ ràng thay cho âm hệ thống có thể bị tắt trên máy.
    if (packId == KeyboardSettings.THEME_FOLLOW) SoundPack.MECHANICAL else SoundPack.fromId(packId)
