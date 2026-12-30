package com.zenkit.screenrecorder.domain.recording

/**
 * 录制有效时长计算：暂停期间计时冻结，多次暂停依次扣除。
 * 时间基准由调用方传入（服务里用 `SystemClock.elapsedRealtime()`，单测用任意毫秒时间戳）。
 */
class ActiveTimeTracker {
    private var startedAtMs: Long? = null
    private var pausedAtMs: Long? = null
    private var pausedTotalMs = 0L

    val isPaused: Boolean get() = pausedAtMs != null

    val isStarted: Boolean get() = startedAtMs != null

    /** 开始一次新的计时；重复调用会重置此前的暂停累计。 */
    fun start(atMs: Long) {
        startedAtMs = atMs
        pausedAtMs = null
        pausedTotalMs = 0L
    }

    /** 暂停计时；未开始或已在暂停中时忽略。 */
    fun pause(atMs: Long) {
        if (startedAtMs == null || pausedAtMs != null) return
        pausedAtMs = atMs
    }

    /** 恢复计时；未在暂停中时忽略，恢复时间早于暂停时间按 0 暂停时长处理。 */
    fun resume(atMs: Long) {
        val paused = pausedAtMs ?: return
        pausedTotalMs += (atMs - paused).coerceAtLeast(0L)
        pausedAtMs = null
    }

    /** 截至 [nowMs] 的有效录制时长（毫秒）：总经过时间扣除已结束与进行中的暂停时段。 */
    fun elapsedMs(nowMs: Long): Long {
        val start = startedAtMs ?: return 0L
        val wall = (nowMs - start).coerceAtLeast(0L)
        val ongoing = pausedAtMs?.let { (nowMs - it).coerceAtLeast(0L) } ?: 0L
        return (wall - pausedTotalMs - ongoing).coerceAtLeast(0L)
    }

    fun reset() {
        startedAtMs = null
        pausedAtMs = null
        pausedTotalMs = 0L
    }
}
