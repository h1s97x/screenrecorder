package com.zenkit.screenrecorder.domain.recording

import kotlin.math.ceil

/** 开始录屏前的倒计时（默认 3-2-1，可配置时长），纯时间计算，便于 UI 驱动动画与单测。 */
class Countdown private constructor(
    private val startedAtMs: Long,
    val durationMs: Long,
) {
    fun elapsedMs(nowMs: Long): Long = (nowMs - startedAtMs).coerceIn(0L, durationMs)

    fun remainingMs(nowMs: Long): Long = (durationMs - elapsedMs(nowMs)).coerceAtLeast(0L)

    /** 0f → 1f 的线性进度，用于圆环动画。 */
    fun progress(nowMs: Long): Float = elapsedMs(nowMs).toFloat() / durationMs.toFloat()

    /** 剩余整秒数（向上取整）：3、2、1、0。 */
    fun remainingSeconds(nowMs: Long): Int {
        val remaining = remainingMs(nowMs)
        return if (remaining <= 0L) 0 else ceil(remaining / 1000.0).toInt()
    }

    fun isFinished(nowMs: Long): Boolean = remainingMs(nowMs) <= 0L

    companion object {
        const val DEFAULT_DURATION_MS = 3_000L

        fun start(nowMs: Long, durationMs: Long = DEFAULT_DURATION_MS): Countdown {
            require(durationMs > 0L) { "durationMs must be positive" }
            return Countdown(nowMs, durationMs)
        }
    }
}
