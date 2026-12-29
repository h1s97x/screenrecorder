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

    @Test
    fun defaultNameRollsOverYearBoundary() {
        assertEquals(
            "录屏_20261231_235959.mp4",
            RecordingNaming.defaultName(Instant.parse("2026-12-31T23:59:59Z").toEpochMilli(), ZoneId.of("UTC")),
        )
        assertEquals(
            "录屏_20270101_000000.mp4",
            RecordingNaming.defaultName(Instant.parse("2027-01-01T00:00:00Z").toEpochMilli(), ZoneId.of("UTC")),
        )
    }

    @Test
    fun withSuffixLeavesNameForNonPositiveOrFirstIndex() {
        val base = "录屏_20261228_120506.mp4"
        assertEquals(base, RecordingNaming.withSuffix(base, 0))
        assertEquals(base, RecordingNaming.withSuffix(base, -3))
        assertEquals("clip", RecordingNaming.withSuffix("clip", 0))
    }

    @Test
    fun withSuffixHandlesMultipleDotsAndTrailingDot() {
        assertEquals("v1.2 (2).mp4", RecordingNaming.withSuffix("v1.2.mp4", 2))
        assertEquals("a.b.c (10).mp4", RecordingNaming.withSuffix("a.b.c.mp4", 10))
        assertEquals("clip (2).", RecordingNaming.withSuffix("clip.", 2))
    }

    @Test
    fun uniqueNamePicksFirstFreeSuffixEvenWhenGapsExist() {
        val base = "录屏_20261228_120506.mp4"
        val existing = setOf(base, "录屏_20261228_120506 (3).mp4")
        assertEquals("录屏_20261228_120506 (2).mp4", RecordingNaming.uniqueName(base) { it in existing })
    }

    @Test
    fun uniqueNameWorksWithoutExtension() {
        val existing = setOf("clip", "clip (2)")
        assertEquals("clip (3)", RecordingNaming.uniqueName("clip") { it in existing })
    }

    @Test
    fun namingConstantsAreStable() {
        assertEquals("录屏_", RecordingNaming.FILE_PREFIX)
        assertEquals(".mp4", RecordingNaming.EXTENSION)
    }
}
