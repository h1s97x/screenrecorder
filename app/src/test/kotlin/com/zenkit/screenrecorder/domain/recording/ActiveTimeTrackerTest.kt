package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ActiveTimeTrackerTest {

    @Test
    fun elapsedIsZeroBeforeStart() {
        val tracker = ActiveTimeTracker()
        assertFalse(tracker.isStarted)
        assertEquals(0L, tracker.elapsedMs(5_000L))
    }

    @Test
    fun elapsedGrowsAfterStart() {
        val tracker = ActiveTimeTracker()
        tracker.start(1_000L)
        assertTrue(tracker.isStarted)
        assertFalse(tracker.isPaused)
        assertEquals(0L, tracker.elapsedMs(1_000L))
        assertEquals(2_500L, tracker.elapsedMs(3_500L))
    }

    @Test
    fun pauseFreezesElapsed() {
        val tracker = ActiveTimeTracker()
        tracker.start(1_000L)
        tracker.pause(3_000L)
        assertTrue(tracker.isPaused)
        assertEquals(2_000L, tracker.elapsedMs(3_000L))
        assertEquals(2_000L, tracker.elapsedMs(10_000L))
    }

    @Test
    fun resumeContinuesFromFrozenValue() {
        val tracker = ActiveTimeTracker()
        tracker.start(0L)
        tracker.pause(2_000L)
        tracker.resume(7_000L)
        assertFalse(tracker.isPaused)
        assertEquals(2_000L, tracker.elapsedMs(7_000L))
        assertEquals(2_500L, tracker.elapsedMs(7_500L))
    }

    @Test
    fun multiplePausesAllGetDeducted() {
        val tracker = ActiveTimeTracker()
        tracker.start(0L)
        tracker.pause(1_000L)
        tracker.resume(2_000L)
        tracker.pause(4_000L)
        tracker.resume(7_000L)
        assertEquals(6_000L, tracker.elapsedMs(10_000L))
    }

    @Test
    fun elapsedWhilePausedDoesNotCountOngoingPause() {
        val tracker = ActiveTimeTracker()
        tracker.start(1_000L)
        tracker.pause(2_000L)
        tracker.resume(5_000L)
        tracker.pause(6_000L)
        assertEquals(2_000L, tracker.elapsedMs(10_000L))
    }

    @Test
    fun duplicatePauseAndResumeAreIgnored() {
        val tracker = ActiveTimeTracker()
        tracker.start(0L)
        tracker.pause(1_000L)
        tracker.pause(3_000L)
        tracker.resume(4_000L)
        tracker.resume(9_000L)
        assertEquals(2_000L, tracker.elapsedMs(5_000L))
    }

    @Test
    fun pauseBeforeStartOrReversedClockIsIgnored() {
        val tracker = ActiveTimeTracker()
        tracker.pause(100L)
        assertFalse(tracker.isPaused)

        tracker.start(1_000L)
        tracker.resume(500L)
        assertEquals(500L, tracker.elapsedMs(1_500L))

        tracker.pause(2_000L)
        tracker.resume(1_500L)
        assertEquals(1_000L, tracker.elapsedMs(2_000L))
    }

    @Test
    fun resetClearsStateAndStartResetsPauses() {
        val tracker = ActiveTimeTracker()
        tracker.start(0L)
        tracker.pause(1_000L)
        tracker.reset()
        assertFalse(tracker.isStarted)
        assertFalse(tracker.isPaused)
        assertEquals(0L, tracker.elapsedMs(5_000L))

        tracker.start(0L)
        tracker.pause(1_000L)
        tracker.resume(2_000L)
        tracker.start(10_000L)
        assertEquals(1_000L, tracker.elapsedMs(11_000L))
    }
}
