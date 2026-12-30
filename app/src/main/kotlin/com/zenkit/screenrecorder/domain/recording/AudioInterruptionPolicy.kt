package com.zenkit.screenrecorder.domain.recording

/** 录制中会触发自动暂停的外部音频打断类型。 */
enum class AudioInterruptionReason {
    /** 麦克风被系统静音（来电、其他应用占用麦克风或系统隐私静音）。 */
    MICROPHONE_SILENCED,

    /** 耳机被拔出（ACTION_AUDIO_BECOMING_NOISY）。 */
    AUDIO_BECOMING_NOISY,
}

/**
 * 音频打断自动暂停规则：设置开启、正在录制且未暂停时，麦克风被系统静音或耳机拔出触发自动暂停；
 * 麦克风解除静音后只自动恢复由麦克风静音触发的暂停，不替用户恢复手动 / 息屏 / 耳机拔出暂停。
 */
object AudioInterruptionPolicy {

    fun shouldPause(
        reason: AudioInterruptionReason,
        enabled: Boolean,
        recording: Boolean,
        alreadyPaused: Boolean,
        hasAudio: Boolean,
        microphone: Boolean,
    ): Boolean {
        if (!enabled || !recording || alreadyPaused || !hasAudio) return false
        return when (reason) {
            AudioInterruptionReason.MICROPHONE_SILENCED -> microphone
            AudioInterruptionReason.AUDIO_BECOMING_NOISY -> true
        }
    }

    /** 麦克风解除静音时是否自动继续：只恢复由麦克风静音触发的自动暂停。 */
    fun shouldResumeOnMicUnsilenced(
        enabled: Boolean,
        paused: Boolean,
        pausedBy: AudioInterruptionReason?,
    ): Boolean = enabled && paused && pausedBy == AudioInterruptionReason.MICROPHONE_SILENCED
}
