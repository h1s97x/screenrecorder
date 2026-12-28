package com.zenkit.screenrecorder.domain.recording

import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class RecordingNamingTest {

    @Test
    fun defaultNameUsesLocalTimestamp() {
        val stamp = Instant.parse("2026-12-28T04:05:06Z").toEpochMilli()
        assertEquals(
            "录屏_20261228_040506.mp4",
            RecordingNaming.defaultName(stamp, ZoneId.of("UTC")),
        )
        assertEquals(
            "录屏_20261228_120506.mp4",
            RecordingNaming.defaultName(stamp, ZoneId.of("Asia/Shanghai")),
        )
    }

    @Test
    fun withSuffixInsertsIndexBeforeExtension() {
        assertEquals("录屏_20261228_120506.mp4", RecordingNaming.withSuffix("录屏_20261228_120506.mp4", 1))
        assertEquals("录屏_20261228_120506 (2).mp4", RecordingNaming.withSuffix("录屏_20261228_120506.mp4", 2))
        assertEquals("录屏_20261228_120506 (12).mp4", RecordingNaming.withSuffix("录屏_20261228_120506.mp4", 12))
    }

    @Test
    fun withSuffixHandlesMissingExtension() {
        assertEquals("clip", RecordingNaming.withSuffix("clip", 1))
        assertEquals("clip (3)", RecordingNaming.withSuffix("clip", 3))
        assertEquals(".hidden (2)", RecordingNaming.withSuffix(".hidden", 2))
    }

    @Test
    fun uniqueNameSkipsExistingFiles() {
        val base = "录屏_20261228_120506.mp4"
        assertEquals(base, RecordingNaming.uniqueName(base) { false })
        assertEquals("录屏_20261228_120506 (2).mp4", RecordingNaming.uniqueName(base) { it == base })
    }

    @Test
    fun uniqueNameAdvancesPastTakenSuffixes() {
        val base = "录屏_20261228_120506.mp4"
        val existing = setOf(base, "录屏_20261228_120506 (2).mp4", "录屏_20261228_120506 (3).mp4")
        assertEquals("录屏_20261228_120506 (4).mp4", RecordingNaming.uniqueName(base) { it in existing })
    }
}
