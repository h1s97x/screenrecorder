package com.zenkit.screenrecorder.domain.recording

/** 麦克风音效启用计划：是否尝试启用回声消除与噪声抑制。 */
data class MicrophoneEffectPlan(
    val echoCanceler: Boolean,
    val noiseSuppressor: Boolean,
)

/**
 * 麦克风降噪策略：仅在设置开启、录音会话有效且设备声明支持对应音效（AudioEffect 可用）时启用；
 * 音效创建或启用失败由调用方静默忽略，不影响麦克风采集本身。
 */
object MicrophoneEffectPolicy {
    fun plan(
        enabled: Boolean,
        sessionValid: Boolean,
        echoCancelerAvailable: Boolean,
        noiseSuppressorAvailable: Boolean,
    ): MicrophoneEffectPlan {
        if (!enabled || !sessionValid) return MicrophoneEffectPlan(echoCanceler = false, noiseSuppressor = false)
        return MicrophoneEffectPlan(
            echoCanceler = echoCancelerAvailable,
            noiseSuppressor = noiseSuppressorAvailable,
        )
    }
}
