package com.zenkit.screenrecorder.domain.recording

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 录屏界面用到的中文格式化。 */
object RecordingFormatter {
    const val AUDIO_BITRATE_BPS = 128_000

    private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    private val MONTH_DAY_TIME = DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.CHINA)
    private val FULL_DATE_TIME = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm", Locale.CHINA)

    /** `mm:ss`，满一小时改为 `h:mm:ss`。按整秒向下取整。 */
    fun formatDuration(millis: Long): String {
        val totalSeconds = millis.coerceAtLeast(0L) / 1000L
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
        }
    }

    private val SIZE_UNITS = listOf("KB", "MB", "GB")

    /** 二进制单位，保留一位小数：`512 B`、`12.3 KB`、`3.4 MB`、`1.2 GB`；四舍五入到 1024.0 时自动进位到下一单位。 */
    fun formatSize(bytes: Long): String {
        val value = bytes.coerceAtLeast(0L)
        if (value < 1024L) return "$value B"
        var scaled = value / 1024.0
        var unit = 0
        while (true) {
            val text = oneDecimal(scaled)
            if (unit < SIZE_UNITS.lastIndex && text.toDouble() >= 1024.0) {
                scaled /= 1024.0
                unit++
                continue
            }
            return "$text ${SIZE_UNITS[unit]}"
        }
    }

    /** `8 Mbps` / `1.5 Mbps` / `800 kbps`。 */
    fun formatBitrate(bps: Int): String {
        val value = bps.coerceAtLeast(0)
        return if (value >= 1_000_000) {
            val mbps = value / 1_000_000.0
            val text = if (mbps % 1.0 == 0.0) mbps.toInt().toString() else oneDecimal(mbps)
            "$text Mbps"
        } else {
            "${value / 1000} kbps"
        }
    }

    /** 预计每分钟文件大小：视频码率 + 128 kbps AAC 音频（有声音时）。 */
    fun estimateBytesPerMinute(videoBitrateBps: Int, audioMode: AudioSourceMode): Long {
        val audio = if (audioMode == AudioSourceMode.NONE) 0 else AUDIO_BITRATE_BPS
        return (videoBitrateBps.coerceAtLeast(0).toLong() + audio) * 60L / 8L
    }

    /** `今天 16:30` / `昨天 16:30` / `12月27日 16:30` / `2025年12月27日 16:30`。 */
    fun formatDate(timestampMillis: Long, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val dateTime = Instant.ofEpochMilli(timestampMillis).atZone(zone)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val time = TIME_FORMAT.format(dateTime)
        return when (dateTime.toLocalDate()) {
            today -> "今天 $time"
            today.minusDays(1) -> "昨天 $time"
            else -> if (dateTime.year == today.year) {
                MONTH_DAY_TIME.format(dateTime)
            } else {
                FULL_DATE_TIME.format(dateTime)
            }
        }
    }

    private fun oneDecimal(value: Double): String = String.format(Locale.ROOT, "%.1f", value)
}
