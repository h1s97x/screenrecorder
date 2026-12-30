package com.zenkit.screenrecorder.domain.recording

/** 息屏暂停 / 亮屏恢复与息屏超时自动结束的纯逻辑规则。 */
object ScreenOffPolicy {
    /** 息屏持续超过该时长后自动结束并保存录制。 */
    const val AUTO_STOP_AFTER_MS = 6 * 60 * 1000L

    /** 息屏时是否需要自动暂停：仅当设置开启、正在录制且当前未处于暂停状态。 */
    fun shouldPauseOnScreenOff(enabled: Boolean, recording: Boolean, alreadyPaused: Boolean): Boolean =
        enabled && recording && !alreadyPaused

    /** 亮屏时是否需要自动恢复：只恢复由息屏触发的暂停，不影响手动暂停。 */
    fun shouldResumeOnScreenOn(screenOffPaused: Boolean): Boolean = screenOffPaused

    /** 息屏暂停持续超过 6 分钟时自动结束录制。 */
    fun shouldAutoStop(screenOffPaused: Boolean, screenOffSinceMs: Long, nowMs: Long): Boolean {
        if (!screenOffPaused || screenOffSinceMs <= 0L) return false
        return nowMs - screenOffSinceMs >= AUTO_STOP_AFTER_MS
    }
}
