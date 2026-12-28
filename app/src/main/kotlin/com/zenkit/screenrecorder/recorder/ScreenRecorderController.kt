package com.zenkit.screenrecorder.recorder

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class RecordingStatus { IDLE, RECORDING, SAVING }

enum class RecordingError { START_FAILED, TOO_SHORT, SAVE_FAILED }

/** 已保存到相册的一条录屏。 */
data class SavedRecording(
    val fileName: String,
    val uri: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val savedAtMs: Long,
)

data class ScreenRecorderUiState(
    val status: RecordingStatus = RecordingStatus.IDLE,
    val elapsedMs: Long = 0L,
    val saved: SavedRecording? = null,
    val error: RecordingError? = null,
)

/**
 * 进程内状态桥：前台服务是录屏状态的唯一来源，界面只读 [state]。
 * 服务与界面始终位于同一进程。
 */
object ScreenRecorderController {
    private val _state = MutableStateFlow(ScreenRecorderUiState())
    val state: StateFlow<ScreenRecorderUiState> = _state.asStateFlow()

    internal fun update(transform: (ScreenRecorderUiState) -> ScreenRecorderUiState) {
        _state.update(transform)
    }

    internal fun reset() {
        _state.value = ScreenRecorderUiState()
    }

    fun consumeSaved() {
        _state.update { if (it.saved != null) it.copy(saved = null) else it }
    }

    fun consumeError() {
        _state.update { if (it.error != null) it.copy(error = null) else it }
    }
}
