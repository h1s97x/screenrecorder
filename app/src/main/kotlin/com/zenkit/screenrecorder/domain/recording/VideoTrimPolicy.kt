package com.zenkit.screenrecorder.domain.recording

/** 裁剪区间（毫秒，左闭右开）。 */
data class TrimRange(
    val startMs: Long,
    val endMs: Long,
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

/** 裁剪区间校验结果。 */
enum class TrimValidation { OK, INVALID_DURATION, OUT_OF_RANGE, TOO_SHORT }

/** 录屏首尾裁剪规则：区间校验、边界收敛与副本命名。 */
object VideoTrimPolicy {
    const val MIN_DURATION_MS = 1_000L
    const val TRIMMED_SUFFIX = "_裁剪"

    fun validate(durationMs: Long, startMs: Long, endMs: Long): TrimValidation {
        if (durationMs <= 0L) return TrimValidation.INVALID_DURATION
        if (startMs < 0L || endMs > durationMs || startMs >= endMs) return TrimValidation.OUT_OF_RANGE
        if (endMs - startMs < MIN_DURATION_MS) return TrimValidation.TOO_SHORT
        return TrimValidation.OK
    }

    /** 把任意起止时间收敛到合法的裁剪区间（至少保留 [MIN_DURATION_MS]）。 */
    fun clamp(durationMs: Long, startMs: Long, endMs: Long): TrimRange {
        if (durationMs <= 0L) return TrimRange(0L, 0L)
        val maxStart = (durationMs - MIN_DURATION_MS).coerceAtLeast(0L)
        val start = startMs.coerceIn(0L, maxStart)
        val minEnd = (start + MIN_DURATION_MS).coerceAtMost(durationMs)
        val end = endMs.coerceIn(minEnd, durationMs)
        return TrimRange(start, end)
    }

    /** 裁剪副本文件名：`<原文件名去扩展名>_裁剪.mp4`。 */
    fun outputFileName(sourceFileName: String): String {
        val base = if (sourceFileName.endsWith(RecordingNaming.EXTENSION, ignoreCase = true)) {
            sourceFileName.dropLast(RecordingNaming.EXTENSION.length)
        } else {
            sourceFileName
        }
        return base + TRIMMED_SUFFIX + RecordingNaming.EXTENSION
    }
}

/** 一次裁剪操作的结果：成功时给出副本文件名；failed 为 true 表示失败。 */
data class LibraryTrimResult(
    val fileName: String? = null,
    val failed: Boolean = false,
)
