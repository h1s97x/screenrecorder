package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PauseTimelineTest {

    @Test
    fun withoutPauseTimestampsPassThrough() {
        val timeline = PauseTimeline()
        assertFalse(timeline.isPaused)
        assertEquals(0L, timeline.completedPauseNs)
        assertEquals(0L, timeline.mapFrameTs(0L))
        assertEquals(123_456L, timeline.mapFrameTs(123_456L))
    }

    @Test
    fun framesDuringPauseAreDropped() {
        val timeline = PauseTimeline()
        timeline.pause(1_000L)
        assertTrue(timeline.isPaused)
        assertEquals(999L, timeline.mapFrameTs(999L))
        assertNull(timeline.mapFrameTs(1_000L))
        assertNull(timeline.mapFrameTs(1_500L))
    }

    @Test
    fun framesAfterResumeShiftByPausedDuration() {
        val timeline = PauseTimeline()
        timeline.pause(1_000L)
        timeline.resume(3_000L)
        assertFalse(timeline.isPaused)
        assertEquals(2_000L, timeline.completedPauseNs)
        assertEquals(3_000L, timeline.mapFrameTs(5_000L))
        assertEquals(3_100L, timeline.mapFrameTs(5_100L))
    }

    @Test
    fun framesCapturedBeforePauseKeepOriginalTimestamp() {
        val timeline = PauseTimeline()
        timeline.pause(1_000L)
        timeline.resume(4_000L)
        assertEquals(900L, timeline.mapFrameTs(900L))
        assertEquals(999L, timeline.mapFrameTs(999L))
    }

    @Test
    fun boundaryTimestampsAreDroppedAtStartAndShiftedAtEnd() {
        val timeline = PauseTimeline()
        timeline.pause(1_000L)
        timeline.resume(3_000L)
        assertNull(timeline.mapFrameTs(1_000L))
        assertNull(timeline.mapFrameTs(2_999L))
        assertEquals(1_000L, timeline.mapFrameTs(3_000L))
    }

    @Test
    fun multiplePausesAccumulate() {
        val timeline = PauseTimeline()
        timeline.pause(1_000L)
        timeline.resume(1_500L)
        timeline.pause(2_000L)
        timeline.resume(3_500L)
        assertEquals(2_000L, timeline.completedPauseNs)
        assertEquals(1_100L, timeline.mapFrameTs(1_600L))
        assertNull(timeline.mapFrameTs(2_200L))
        assertEquals(2_000L, timeline.mapFrameTs(4_000L))
        assertEquals(2_100L, timeline.mapFrameTs(4_100L))
    }

    @Test
    fun duplicatePauseAndResumeAreIgnored() {
        val timeline = PauseTimeline()
        timeline.pause(1_000L)
        timeline.pause(2_000L)
        timeline.resume(3_000L)
        timeline.resume(9_000L)
        assertEquals(2_000L, timeline.completedPauseNs)
        assertEquals(2_000L, timeline.mapFrameTs(4_000L))
    }

    @Test
    fun resumeWithoutPauseOrWithReversedTimeDoesNotShift() {
        val timeline = PauseTimeline()
        timeline.resume(500L)
        assertEquals(0L, timeline.completedPauseNs)
        assertEquals(800L, timeline.mapFrameTs(800L))

        timeline.pause(1_000L)
        timeline.resume(900L)
        assertEquals(0L, timeline.completedPauseNs)
        assertEquals(1_200L, timeline.mapFrameTs(1_200L))
    }

    @Test
    fun zeroLengthPauseDoesNotDropFrames() {
        val timeline = PauseTimeline()
        timeline.pause(1_000L)
        timeline.resume(1_000L)
        assertFalse(timeline.isPaused)
        assertEquals(0L, timeline.completedPauseNs)
        assertEquals(1_000L, timeline.mapFrameTs(1_000L))
    }
}
