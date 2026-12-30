package com.zenkit.screenrecorder.domain.recording

/** 录制中麦克风静音开关的纯逻辑规则：仅麦克风声源可静音，静音时将 PCM 置零保持时间线连续。 */
object MicMutePolicy {
    fun supports(audioMode: AudioSourceMode): Boolean = audioMode == AudioSourceMode.MICROPHONE

    /** 切换到相反的静音状态；不支持的声音来源始终返回 false。 */
    fun toggled(current: Boolean, audioMode: AudioSourceMode): Boolean =
        if (supports(audioMode)) !current else false

    fun effective(muted: Boolean, audioMode: AudioSourceMode): Boolean = supports(audioMode) && muted

    /** 静音时把这段 PCM 原地置零（写入编码器的静音数据，保持音频时间戳不中断）。 */
    fun silencePcm(buffer: ByteArray, length: Int, muted: Boolean) {
        if (!muted) return
        val safeLength = length.coerceIn(0, buffer.size)
        buffer.fill(0, 0, safeLength)
    }
}
