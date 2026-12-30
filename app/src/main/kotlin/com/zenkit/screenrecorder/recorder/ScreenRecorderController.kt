package com.zenkit.screenrecorder.recorder

import com.zenkit.screenrecorder.data.AudioCaptureOutcome
import com.zenkit.screenrecorder.domain.recording.VideoAdjustment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class RecordingStatus { IDLE, RECORDING, PAUSED, SAVING }

enum class RecordingError { START_FAILED, TOO_SHORT, SAVE_FAILED, RESTART_FAILED, INTERRUPTED }

/** 保存成功但需要提醒用户的问题：音轨未能采集 / 缺少录音权限 / 音轨中途中断、画质被编码器自动降档。 */
enum class RecordingWarning { AUDIO_FAILED, AUDIO_PERMISSION, AUDIO_ENDED_EARLY, VIDEO_ADJUSTED }

/** 已保存到相册的一条录屏。 */
data class SavedRecording(
    val fileName: String,
    val uri: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val savedAtMs: Long,
    val warnings: List<RecordingWarning> = emptyList(),
) {
    fun hasWarning(warning: RecordingWarning): Boolean = warning in warnings
}

/** 由音轨采集结果推导保存后的提醒；未请求声音或采集正常时为 null。 */
fun audioWarningFor(outcome: AudioCaptureOutcome?): RecordingWarning? = when (outcome) {
    AudioCaptureOutcome.FAILED_PERMISSION -> RecordingWarning.AUDIO_PERMISSION
    AudioCaptureOutcome.FAILED_START -> RecordingWarning.AUDIO_FAILED
    AudioCaptureOutcome.ENDED_EARLY -> RecordingWarning.AUDIO_ENDED_EARLY
    AudioCaptureOutcome.DISABLED, AudioCaptureOutcome.OK, null -> null
}

/** 汇总一次保存需要展示的全部提醒（音频降级 + 画质自动降档），顺序固定、去重。 */
fun savedWarningsFor(outcome: AudioCaptureOutcome?, adjustments: Set<VideoAdjustment>?): List<RecordingWarning> = buildList {
    audioWarningFor(outcome)?.let(::add)
    if (!adjustments.isNullOrEmpty()) add(RecordingWarning.VIDEO_ADJUSTED)
}

data class ScreenRecorderUiState(
    val status: RecordingStatus = RecordingStatus.IDLE,
    val elapsedMs: Long = 0L,
    val saved: SavedRecording? = null,
    val error: RecordingError? = null,
    val micMuted: Boolean = false,
    val systemAudioMuted: Boolean = false,
    val systemAudioAvailable: Boolean = false,
    val microphoneAvailable: Boolean = false,
)

/** 外部入口（桌面快捷方式 / 桌面小组件 / 快捷设置磁贴）是否应自动进入录屏流程：仅空闲且没有进行中的倒计时。 */
fun shouldAutoStartRecording(status: RecordingStatus, countdownActive: Boolean): Boolean =
    status == RecordingStatus.IDLE && !countdownActive

/** 是否有进行中的录制（录制中或已暂停）：外部入口的「停止」按钮与通知状态据此判断。 */
fun isActiveRecording(status: RecordingStatus): Boolean =
    status == RecordingStatus.RECORDING || status == RecordingStatus.PAUSED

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
