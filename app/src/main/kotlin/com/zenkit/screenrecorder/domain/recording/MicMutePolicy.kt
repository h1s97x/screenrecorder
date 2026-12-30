package com.zenkit.screenrecorder.domain.recording

/** 录制中麦克风开关的纯逻辑规则：仅在麦克风已启用时可静音 / 恢复，静音时置零保持时间线连续。 */
object MicMutePolicy {
    fun supports(microphoneEnabled: Boolean): Boolean = microphoneEnabled

    /** 切换到相反的静音状态；未启用麦克风时始终返回 false。 */
    fun toggled(current: Boolean, microphoneEnabled: Boolean): Boolean =
        if (supports(microphoneEnabled)) !current else false

    fun effective(muted: Boolean, microphoneEnabled: Boolean): Boolean = supports(microphoneEnabled) && muted

    /** 静音时把这段 PCM 原地置零（写入编码器的静音数据，保持音频时间戳不中断）。 */
    fun silencePcm(buffer: ByteArray, length: Int, muted: Boolean) {
        if (!muted) return
        val safeLength = length.coerceIn(0, buffer.size)
        buffer.fill(0, 0, safeLength)
    }
}

/** 录制中系统声音开关：与麦克风开关相互独立，只影响系统内录的那一路 PCM。 */
object SystemAudioTogglePolicy {
    fun supports(systemAudioEnabled: Boolean): Boolean = systemAudioEnabled

    fun toggled(currentMuted: Boolean, systemAudioEnabled: Boolean): Boolean =
        if (supports(systemAudioEnabled)) !currentMuted else false

    fun effective(muted: Boolean, systemAudioEnabled: Boolean): Boolean =
        supports(systemAudioEnabled) && muted
}

/** 常驻通知里的声音静音按钮指向哪一路音源。 */
enum class NotificationAudioToggle { NONE, SYSTEM, MICROPHONE }

/**
 * 通知操作区最多放 3 个按钮（暂停/继续、声音静音、停止），因此声音按钮只放一个：
 * 优先系统声音，未启用系统声音时回退麦克风；两路都开时仍可在 App 内浮窗或首页分别切换。
 */
object NotificationAudioTogglePolicy {
    fun select(systemAudioEnabled: Boolean, microphoneEnabled: Boolean): NotificationAudioToggle = when {
        systemAudioEnabled -> NotificationAudioToggle.SYSTEM
        microphoneEnabled -> NotificationAudioToggle.MICROPHONE
        else -> NotificationAudioToggle.NONE
    }
}
