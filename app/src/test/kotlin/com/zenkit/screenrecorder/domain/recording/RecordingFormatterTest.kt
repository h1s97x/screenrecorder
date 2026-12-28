package com.zenkit.screenrecorder.domain.recording

import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class RecordingFormatterTest {

    @Test
    fun formatsDuration() {
        assertEquals("00:00", RecordingFormatter.formatDuration(0))
        assertEquals("00:00", RecordingFormatter.formatDuration(-500))
        assertEquals("00:59", RecordingFormatter.formatDuration(59_999))
        assertEquals("01:00", RecordingFormatter.formatDuration(60_000))
        assertEquals("09:05", RecordingFormatter.formatDuration(545_000))
        assertEquals("59:59", RecordingFormatter.formatDuration(3_599_000))
        assertEquals("1:00:00", RecordingFormatter.formatDuration(3_600_000))
        assertEquals("1:01:01", RecordingFormatter.formatDuration(3_661_000))
        assertEquals("12:00:00", RecordingFormatter.formatDuration(43_200_000))
    }

    @Test
    fun formatsSizeInBinaryUnits() {
        assertEquals("0 B", RecordingFormatter.formatSize(0))
        assertEquals("0 B", RecordingFormatter.formatSize(-1))
        assertEquals("1023 B", RecordingFormatter.formatSize(1023))
        assertEquals("1.0 KB", RecordingFormatter.formatSize(1024))
        assertEquals("1.5 KB", RecordingFormatter.formatSize(1536))
        assertEquals("1.0 MB", RecordingFormatter.formatSize(1_048_576))
        assertEquals("1.1 MB", RecordingFormatter.formatSize(1100L * 1024))
        assertEquals("1.5 GB", RecordingFormatter.formatSize(1536L * 1024 * 1024))
    }

    @Test
    fun formatsBitrate() {
        assertEquals("0 kbps", RecordingFormatter.formatBitrate(0))
        assertEquals("800 kbps", RecordingFormatter.formatBitrate(800_000))
        assertEquals("4 Mbps", RecordingFormatter.formatBitrate(4_000_000))
        assertEquals("8 Mbps", RecordingFormatter.formatBitrate(8_000_000))
        assertEquals("1.5 Mbps", RecordingFormatter.formatBitrate(1_500_000))
        assertEquals("16 Mbps", RecordingFormatter.formatBitrate(16_000_000))
    }

    @Test
    fun estimatesBytesPerMinuteIncludingAudioBitrate() {
        assertEquals(60_960_000L, RecordingFormatter.estimateBytesPerMinute(8_000_000, AudioSourceMode.SYSTEM))
        assertEquals(60_960_000L, RecordingFormatter.estimateBytesPerMinute(8_000_000, AudioSourceMode.MICROPHONE))
        assertEquals(60_000_000L, RecordingFormatter.estimateBytesPerMinute(8_000_000, AudioSourceMode.NONE))
        assertEquals(30_960_000L, RecordingFormatter.estimateBytesPerMinute(4_000_000, AudioSourceMode.SYSTEM))
        assertEquals(120_000_000L, RecordingFormatter.estimateBytesPerMinute(16_000_000, AudioSourceMode.NONE))
    }

    @Test
    fun formatsRelativeDate() {
        val zone = ZoneId.of("Asia/Shanghai")
        val now = at(2026, 12, 28, 10, 0, zone)
        assertEquals("今天 09:05", RecordingFormatter.formatDate(at(2026, 12, 28, 9, 5, zone), now, zone))
        assertEquals("昨天 23:59", RecordingFormatter.formatDate(at(2026, 12, 27, 23, 59, zone), now, zone))
        assertEquals("12月20日 08:05", RecordingFormatter.formatDate(at(2026, 12, 20, 8, 5, zone), now, zone))
        assertEquals("2025年12月27日 16:30", RecordingFormatter.formatDate(at(2025, 12, 27, 16, 30, zone), now, zone))
    }

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int, zone: ZoneId): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()
}
