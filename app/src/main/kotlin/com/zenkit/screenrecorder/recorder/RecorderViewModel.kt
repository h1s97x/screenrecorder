package com.zenkit.screenrecorder.recorder

import android.content.IntentSender
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zenkit.screenrecorder.data.RecordingLibraryAdmin
import com.zenkit.screenrecorder.domain.recording.AudioSourcePolicy
import com.zenkit.screenrecorder.domain.recording.BitratePreset
import com.zenkit.screenrecorder.domain.recording.CountdownPreset
import com.zenkit.screenrecorder.domain.recording.FrameRatePreset
import com.zenkit.screenrecorder.domain.recording.LibraryDeleteResult
import com.zenkit.screenrecorder.domain.recording.LibraryLoadError
import com.zenkit.screenrecorder.domain.recording.LibraryLoadResult
import com.zenkit.screenrecorder.domain.recording.LibraryQuery
import com.zenkit.screenrecorder.domain.recording.LibraryRecording
import com.zenkit.screenrecorder.domain.recording.LibraryRenameResult
import com.zenkit.screenrecorder.domain.recording.LibrarySortOrder
import com.zenkit.screenrecorder.domain.recording.LibraryTrimResult
import com.zenkit.screenrecorder.domain.recording.RecordingLibrary
import com.zenkit.screenrecorder.domain.recording.RecordingNaming
import com.zenkit.screenrecorder.domain.recording.RecordingRename
import com.zenkit.screenrecorder.domain.recording.RecordingSettings
import com.zenkit.screenrecorder.domain.recording.RecordingSettingsRepository
import com.zenkit.screenrecorder.domain.recording.RenameValidation
import com.zenkit.screenrecorder.domain.recording.ResolutionPreset
import com.zenkit.screenrecorder.domain.recording.TrimValidation
import com.zenkit.screenrecorder.domain.recording.VideoTrimPolicy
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
    val queryKeyword: String = "",
    val sortOrder: LibrarySortOrder = LibrarySortOrder.NEWEST,
) {
    val query: LibraryQuery get() = LibraryQuery(keyword = queryKeyword, sort = sortOrder)
}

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
        // 低版本系统上把不可用的「系统声音」开关落到关闭，麦克风开关保持原样
        settingsRepository.save(_settings.value)
    }

    /** 重新读取相册中的录屏列表；页面打开、点击刷新或保存新录屏后调用。 */
    fun refreshLibrary() {
        libraryJob?.cancel()
        _library.value = _library.value.copy(loading = true, error = null)
        libraryJob = viewModelScope.launch {
            val result = runLibraryTask(onError = { LibraryLoadResult(error = LibraryLoadError.QUERY_FAILED) }) {
                recordingLibrary.load()
            }
            _library.value = _library.value.copy(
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
            val result = runLibraryTask(onError = { LibraryDeleteResult(failed = true) }) {
                (recordingLibrary as? RecordingLibraryAdmin)?.delete(records)
            } ?: LibraryDeleteResult(failed = true)
            refreshLibrary()
            onResult(result)
        }
    }

    /** 重命名指定录屏：校验并补全 `.mp4`，同名时自动追加 ` (2)` 等后缀；结果通过 [onResult] 回到调用方。 */
    fun renameRecording(
        record: LibraryRecording,
        input: String,
        onResult: (LibraryRenameResult) -> Unit,
    ) {
        if (RecordingRename.validate(input) != RenameValidation.OK) {
            onResult(LibraryRenameResult(failed = true))
            return
        }
        val desired = RecordingRename.fileNameFor(input)
        if (desired == record.fileName) {
            onResult(LibraryRenameResult(fileName = desired))
            return
        }
        viewModelScope.launch {
            val taken = _library.value.items.filter { it.id != record.id }.map { it.fileName }.toSet()
            val unique = RecordingNaming.uniqueName(desired) { it in taken }
            val ok = runLibraryTask(onError = { false }) {
                (recordingLibrary as? RecordingLibraryAdmin)?.rename(record, unique)
            } ?: false
            if (ok) refreshLibrary()
            onResult(if (ok) LibraryRenameResult(fileName = unique) else LibraryRenameResult(failed = true))
        }
    }

    /** 裁剪录屏 [startMs]–[endMs] 区间并另存副本（原录屏不变）；校验通过后异步执行并刷新列表。 */
    fun trimRecording(
        record: LibraryRecording,
        startMs: Long,
        endMs: Long,
        onResult: (LibraryTrimResult) -> Unit,
    ) {
        if (VideoTrimPolicy.validate(record.durationMs, startMs, endMs) != TrimValidation.OK) {
            onResult(LibraryTrimResult(failed = true))
            return
        }
        viewModelScope.launch {
            val desired = VideoTrimPolicy.outputFileName(record.fileName)
            val taken = _library.value.items.map { it.fileName }.toSet()
            val unique = RecordingNaming.uniqueName(desired) { it in taken }
            val savedName = runLibraryTask(onError = { null }) {
                (recordingLibrary as? RecordingLibraryAdmin)?.trim(record, startMs, endMs, unique)
            }
            if (savedName != null) refreshLibrary()
            onResult(
                if (savedName != null) {
                    LibraryTrimResult(fileName = savedName)
                } else {
                    LibraryTrimResult(failed = true)
                },
            )
        }
    }

    /** 更新「我的录屏」搜索关键字（仅前端过滤，不重新读取相册）。 */
    fun setLibraryKeyword(keyword: String) {
        _library.value = _library.value.copy(queryKeyword = keyword)
    }

    /** 更新「我的录屏」排序方式（仅前端排序，不重新读取相册）。 */
    fun setLibrarySort(sort: LibrarySortOrder) {
        _library.value = _library.value.copy(sortOrder = sort)
    }

    fun setResolution(preset: ResolutionPreset) = update { it.copy(resolution = preset) }

    fun setFrameRate(preset: FrameRatePreset) = update { it.copy(frameRate = preset) }

    fun setBitrate(preset: BitratePreset) = update { it.copy(bitrate = preset) }

    fun setSystemAudio(enabled: Boolean) = update { it.copy(systemAudio = enabled) }

    fun setMicrophone(enabled: Boolean) = update { it.copy(microphone = enabled) }

    fun setScreenOffPause(enabled: Boolean) = update { it.copy(screenOffPause = enabled) }

    fun setFloatingControls(enabled: Boolean) = update { it.copy(floatingControls = enabled) }

    fun setMicNoiseSuppression(enabled: Boolean) = update { it.copy(micNoiseSuppression = enabled) }

    fun setInterruptionPause(enabled: Boolean) = update { it.copy(interruptionPause = enabled) }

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
        if (settings.systemAudio && !AudioSourcePolicy.isSystemSupported(sdkInt)) {
            settings.copy(systemAudio = false)
        } else {
            settings
        }
}
