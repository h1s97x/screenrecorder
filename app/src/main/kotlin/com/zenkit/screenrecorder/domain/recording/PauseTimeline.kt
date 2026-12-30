package com.zenkit.screenrecorder.domain.recording

/**
 * 录制暂停时间线：把编码器输出的原始帧时间戳（纳秒，单调时钟基准）映射到去掉暂停时段后的成片时间轴。
 * - 暂停期间产生的帧返回 null，调用方应丢弃；
 * - 暂停结束后恢复的帧扣除已累计的暂停时长；
 * - 多次暂停依次累计；未暂停时原样返回。
 */
class PauseTimeline {
    private data class PausedRange(val startNs: Long, val endNs: Long)

    private val ranges = mutableListOf<PausedRange>()
    private var pauseStartedNs: Long? = null

    val isPaused: Boolean get() = pauseStartedNs != null

    /** 已结束的暂停累计时长（纳秒），用于核对与单测。 */
    val completedPauseNs: Long get() = ranges.sumOf { it.endNs - it.startNs }

    /** 开始暂停；已在暂停中时忽略。 */
    fun pause(atNs: Long) {
        if (pauseStartedNs != null) return
        pauseStartedNs = atNs
    }

    /** 结束暂停；未在暂停中时忽略，结束时间早于开始时按 0 时长处理。 */
    fun resume(atNs: Long) {
        val started = pauseStartedNs ?: return
        pauseStartedNs = null
        val end = atNs.coerceAtLeast(started)
        if (end > started) ranges += PausedRange(started, end)
    }

    /** 返回该帧在成片时间轴上的时间戳（纳秒）；帧落在暂停区间内时返回 null 表示应丢弃。 */
    fun mapFrameTs(rawTsNs: Long): Long? {
        var shift = 0L
        for (range in ranges) {
            if (rawTsNs >= range.startNs && rawTsNs < range.endNs) return null
            if (rawTsNs >= range.endNs) shift += range.endNs - range.startNs
        }
        val activePause = pauseStartedNs
        if (activePause != null && rawTsNs >= activePause) return null
        return rawTsNs - shift
    }
}
