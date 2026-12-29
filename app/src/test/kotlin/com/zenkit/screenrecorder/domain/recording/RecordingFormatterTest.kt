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
    fun roundsSizeUpIntoNextUnit() {
        assertEquals("1023.0 KB", RecordingFormatter.formatSize(1_047_552))
        assertEquals("1.0 MB", RecordingFormatter.formatSize(1_048_575))
        assertEquals("1.0 MB", RecordingFormatter.formatSize(1_048_577))
        assertEquals("1.0 GB", RecordingFormatter.formatSize(1_073_741_823))
        assertEquals("1.0 GB", RecordingFormatter.formatSize(1_073_741_825))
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

    @Test
    fun formatsDurationSecondBoundaries() {
        assertEquals("00:00", RecordingFormatter.formatDuration(999))
        assertEquals("00:01", RecordingFormatter.formatDuration(1_000))
        assertEquals("1:00:00", RecordingFormatter.formatDuration(3_600_001))
        assertEquals("9:59:59", RecordingFormatter.formatDuration(35_999_999))
        assertEquals("10:00:00", RecordingFormatter.formatDuration(36_000_000))
        assertEquals("99:59:59", RecordingFormatter.formatDuration(359_999_999))
        assertEquals("00:00", RecordingFormatter.formatDuration(Long.MIN_VALUE))
    }

    @Test
    fun formatsSizeUnitBoundaries() {
        assertEquals("2.0 KB", RecordingFormatter.formatSize(2_048))
        assertEquals("1.5 MB", RecordingFormatter.formatSize(1_572_864))
        assertEquals("10.0 MB", RecordingFormatter.formatSize(10_485_760))
        assertEquals("1.0 GB", RecordingFormatter.formatSize(1_073_741_824))
        assertEquals("1024.0 GB", RecordingFormatter.formatSize(1_099_511_627_776))
        assertEquals("0 B", RecordingFormatter.formatSize(Long.MIN_VALUE))
    }

    @Test
    fun formatsBitrateBoundaries() {
        assertEquals("0 kbps", RecordingFormatter.formatBitrate(-1))
        assertEquals("0 kbps", RecordingFormatter.formatBitrate(999))
        assertEquals("1 kbps", RecordingFormatter.formatBitrate(1_000))
        assertEquals("999 kbps", RecordingFormatter.formatBitrate(999_999))
        assertEquals("1 Mbps", RecordingFormatter.formatBitrate(1_000_000))
        assertEquals("2.5 Mbps", RecordingFormatter.formatBitrate(2_500_000))
        assertEquals("3 Mbps", RecordingFormatter.formatBitrate(3_000_000))
    }

    @Test
    fun estimatesBytesPerMinuteHandlesZeroAndNegativeBitrate() {
        assertEquals(128_000, RecordingFormatter.AUDIO_BITRATE_BPS)
        assertEquals(0L, RecordingFormatter.estimateBytesPerMinute(0, AudioSourceMode.NONE))
        assertEquals(960_000L, RecordingFormatter.estimateBytesPerMinute(0, AudioSourceMode.MICROPHONE))
        assertEquals(0L, RecordingFormatter.estimateBytesPerMinute(-100, AudioSourceMode.NONE))
        assertEquals(960_000L, RecordingFormatter.estimateBytesPerMinute(-100, AudioSourceMode.SYSTEM))
    }

    @Test
    fun formatsYearBoundaryDates() {
        val zone = ZoneId.of("Asia/Shanghai")
        val newYear = at(2026, 1, 1, 0, 10, zone)
        assertEquals("昨天 23:59", RecordingFormatter.formatDate(at(2025, 12, 31, 23, 59, zone), newYear, zone))
        assertEquals("今天 00:10", RecordingFormatter.formatDate(newYear, newYear, zone))
        assertEquals("今天 00:00", RecordingFormatter.formatDate(at(2026, 1, 1, 0, 0, zone), newYear, zone))
        assertEquals("2025年12月30日 00:00", RecordingFormatter.formatDate(at(2025, 12, 30, 0, 0, zone), newYear, zone))
        assertEquals("2025年1月1日 00:00", RecordingFormatter.formatDate(at(2025, 1, 1, 0, 0, zone), newYear, zone))
        assertEquals("1月2日 08:30", RecordingFormatter.formatDate(at(2026, 1, 2, 8, 30, zone), newYear, zone))
    }

    @Test
    fun sameMonthDayInDifferentYearKeepsYear() {
        val zone = ZoneId.of("Asia/Shanghai")
        val now = at(2026, 12, 28, 10, 0, zone)
        assertEquals("12月20日 09:00", RecordingFormatter.formatDate(at(2026, 12, 20, 9, 0, zone), now, zone))
        assertEquals("2024年12月20日 09:00", RecordingFormatter.formatDate(at(2024, 12, 20, 9, 0, zone), now, zone))
    }
}
