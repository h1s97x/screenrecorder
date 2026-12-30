package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals

class VideoTrimPolicyTest {

    @Test
    fun validateAcceptsFullAndInnerRanges() {
        assertEquals(TrimValidation.OK, VideoTrimPolicy.validate(10_000L, 0L, 10_000L))
        assertEquals(TrimValidation.OK, VideoTrimPolicy.validate(10_000L, 2_000L, 5_000L))
        assertEquals(TrimValidation.OK, VideoTrimPolicy.validate(10_000L, 8_000L, 9_000L))
    }

    @Test
    fun validateRejectsUnknownDuration() {
        assertEquals(TrimValidation.INVALID_DURATION, VideoTrimPolicy.validate(0L, 0L, 1_000L))
        assertEquals(TrimValidation.INVALID_DURATION, VideoTrimPolicy.validate(-5L, 0L, 1_000L))
    }

    @Test
    fun validateRejectsOutOfRangeAndEmptyRange() {
        assertEquals(TrimValidation.OUT_OF_RANGE, VideoTrimPolicy.validate(10_000L, -1L, 5_000L))
        assertEquals(TrimValidation.OUT_OF_RANGE, VideoTrimPolicy.validate(10_000L, 0L, 10_001L))
        assertEquals(TrimValidation.OUT_OF_RANGE, VideoTrimPolicy.validate(10_000L, 5_000L, 5_000L))
        assertEquals(TrimValidation.OUT_OF_RANGE, VideoTrimPolicy.validate(10_000L, 6_000L, 5_000L))
    }

    @Test
    fun validateRejectsRangeShorterThanOneSecond() {
        assertEquals(TrimValidation.TOO_SHORT, VideoTrimPolicy.validate(10_000L, 1_000L, 1_999L))
        assertEquals(TrimValidation.OK, VideoTrimPolicy.validate(10_000L, 1_000L, 2_000L))
    }

    @Test
    fun clampKeepsValidRangeUnchanged() {
        assertEquals(TrimRange(2_000L, 7_000L), VideoTrimPolicy.clamp(10_000L, 2_000L, 7_000L))
    }

    @Test
    fun clampFixesReversedAndTinyRanges() {
        assertEquals(TrimRange(9_000L, 10_000L), VideoTrimPolicy.clamp(10_000L, 12_000L, 20_000L))
        assertEquals(TrimRange(1_000L, 2_000L), VideoTrimPolicy.clamp(10_000L, 1_000L, 1_000L))
        assertEquals(TrimRange(0L, 10_000L), VideoTrimPolicy.clamp(10_000L, -500L, 99_000L))
        assertEquals(TrimRange(0L, 0L), VideoTrimPolicy.clamp(0L, 0L, 0L))
    }

    @Test
    fun trimRangeReportsDuration() {
        assertEquals(3_500L, TrimRange(1_500L, 5_000L).durationMs)
        assertEquals(0L, TrimRange(5_000L, 1_000L).durationMs)
    }

    @Test
    fun outputFileNameAppendsTrimmedSuffix() {
        assertEquals("录屏_20261231_120000_裁剪.mp4", VideoTrimPolicy.outputFileName("录屏_20261231_120000.mp4"))
        assertEquals("demo_裁剪.mp4", VideoTrimPolicy.outputFileName("demo.MP4"))
        assertEquals("demo_裁剪.mp4", VideoTrimPolicy.outputFileName("demo"))
    }
}
