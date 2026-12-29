package com.zenkit.screenrecorder.recorder

import android.content.IntentSender
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zenkit.screenrecorder.domain.recording.AudioSourceMode
import com.zenkit.screenrecorder.domain.recording.AudioModePolicy
import com.zenkit.screenrecorder.domain.recording.BitratePreset
import com.zenkit.screenrecorder.domain.recording.CountdownPreset
import com.zenkit.screenrecorder.domain.recording.FrameRatePreset
import com.zenkit.screenrecorder.data.RecordingLibraryAdmin
import com.zenkit.screenrecorder.domain.recording.LibraryDeleteResult
import com.zenkit.screenrecorder.domain.recording.LibraryLoadError
import com.zenkit.screenrecorder.domain.recording.LibraryLoadResult
import com.zenkit.screenrecorder.domain.recording.LibraryRecording
import com.zenkit.screenrecorder.domain.recording.RecordingLibrary
import com.zenkit.screenrecorder.domain.recording.RecordingSettings
import com.zenkit.screenrecorder.domain.recording.RecordingSettingsRepository
import com.zenkit.screenrecorder.domain.recording.ResolutionPreset
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 「我的录屏」页面状态。 */
data class LibraryUiState(
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val items: List<LibraryRecording> = emptyList(),
    val error: LibraryLoadError? = null,
)

/** 主界面与录屏库 ViewModel：读取服务状态，维护并持久化录制参数档位，按需刷新录屏列表。 */
class RecorderViewModel(
    private val settingsRepository: RecordingSettingsRepository,
    private val recordingLibrary: RecordingLibrary,
    sdkInt: Int = Build.VERSION.SDK_INT,
) : ViewModel() {

    val state: StateFlow<ScreenRecorderUiState> = ScreenRecorderController.state

    private val _settings = MutableStateFlow(
        normalize(settingsRepository.load(), sdkInt),
    )
    val settings: StateFlow<RecordingSettings> = _settings.asStateFlow()

    private val _library = MutableStateFlow(LibraryUiState())
    val library: StateFlow<LibraryUiState> = _library.asStateFlow()

    private var libraryJob: Job? = null

    init {
        // 低版本系统上把不可用的「系统内录」落到「静音」
        settingsRepository.save(_settings.value)
    }

    /** 重新读取相册中的录屏列表；页面打开、点击刷新或保存新录屏后调用。 */
    fun refreshLibrary() {
        libraryJob?.cancel()
        _library.value = _library.value.copy(loading = true, error = null)
        libraryJob = viewModelScope.launch {
            val result = runCatching { recordingLibrary.load() }
                .getOrElse { LibraryLoadResult(error = LibraryLoadError.QUERY_FAILED) }
            _library.value = LibraryUiState(
                loading = false,
                loaded = true,
                items = result.items,
                error = result.error,
            )
        }
    }

    /** Android 11+ 删除相册录屏需要系统确认弹窗时返回令牌；否则返回 null。 */
    fun deleteConfirmation(records: List<LibraryRecording>): IntentSender? =
        (recordingLibrary as? RecordingLibraryAdmin)?.deleteConfirmation(records)

    /** 删除指定录屏并在完成后刷新列表；结果通过 [onResult] 回到调用方。 */
    fun deleteRecordings(
        records: List<LibraryRecording>,
        onResult: (LibraryDeleteResult) -> Unit,
    ) {
        if (records.isEmpty()) return
        viewModelScope.launch {
            val result = runCatching {
                (recordingLibrary as? RecordingLibraryAdmin)?.delete(records)
            }.getOrNull() ?: LibraryDeleteResult(failed = true)
            refreshLibrary()
            onResult(result)
        }
    }

    fun setResolution(preset: ResolutionPreset) = update { it.copy(resolution = preset) }

    fun setFrameRate(preset: FrameRatePreset) = update { it.copy(frameRate = preset) }

    fun setBitrate(preset: BitratePreset) = update { it.copy(bitrate = preset) }

    fun setAudioMode(mode: AudioSourceMode) = update { it.copy(audioMode = mode) }

    fun setCountdown(preset: CountdownPreset) = update { it.copy(countdown = preset) }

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
