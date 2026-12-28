package com.zenkit.screenrecorder.recorder

import android.os.Build
import androidx.lifecycle.ViewModel
import com.zenkit.screenrecorder.domain.recording.AudioSourceMode
import com.zenkit.screenrecorder.domain.recording.AudioModePolicy
import com.zenkit.screenrecorder.domain.recording.BitratePreset
import com.zenkit.screenrecorder.domain.recording.FrameRatePreset
import com.zenkit.screenrecorder.domain.recording.RecordingSettings
import com.zenkit.screenrecorder.domain.recording.RecordingSettingsRepository
import com.zenkit.screenrecorder.domain.recording.ResolutionPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 主界面 ViewModel：读取服务状态，维护并持久化录制参数档位。 */
class RecorderViewModel(
    private val settingsRepository: RecordingSettingsRepository,
    sdkInt: Int = Build.VERSION.SDK_INT,
) : ViewModel() {

    val state: StateFlow<ScreenRecorderUiState> = ScreenRecorderController.state

    private val _settings = MutableStateFlow(
        normalize(settingsRepository.load(), sdkInt),
    )
    val settings: StateFlow<RecordingSettings> = _settings.asStateFlow()

    init {
        // 低版本系统上把不可用的「系统内录」落到「静音」
        settingsRepository.save(_settings.value)
    }

    fun setResolution(preset: ResolutionPreset) = update { it.copy(resolution = preset) }

    fun setFrameRate(preset: FrameRatePreset) = update { it.copy(frameRate = preset) }

    fun setBitrate(preset: BitratePreset) = update { it.copy(bitrate = preset) }

    fun setAudioMode(mode: AudioSourceMode) = update { it.copy(audioMode = mode) }

    fun dismissProjectionGuide() = update { it.copy(projectionGuideDismissed = true) }

    fun consumeSaved() = ScreenRecorderController.consumeSaved()

    fun consumeError() = ScreenRecorderController.consumeError()

    private fun update(transform: (RecordingSettings) -> RecordingSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        settingsRepository.save(next)
    }

    private fun normalize(settings: RecordingSettings, sdkInt: Int): RecordingSettings =
        if (!AudioModePolicy.isSupported(settings.audioMode, sdkInt)) {
            settings.copy(audioMode = AudioSourceMode.NONE)
        } else {
            settings
        }
}
