package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScreenOffPolicyTest {

    @Test
    fun autoStopThresholdIsSixMinutes() {
        assertEquals(6 * 60 * 1000L, ScreenOffPolicy.AUTO_STOP_AFTER_MS)
    }

    @Test
    fun pausesOnlyWhenEnabledRecordingAndNotAlreadyPaused() {
        assertTrue(ScreenOffPolicy.shouldPauseOnScreenOff(enabled = true, recording = true, alreadyPaused = false))
        assertFalse(ScreenOffPolicy.shouldPauseOnScreenOff(enabled = false, recording = true, alreadyPaused = false))
        assertFalse(ScreenOffPolicy.shouldPauseOnScreenOff(enabled = true, recording = false, alreadyPaused = false))
        assertFalse(ScreenOffPolicy.shouldPauseOnScreenOff(enabled = true, recording = true, alreadyPaused = true))
    }

    @Test
    fun resumesOnlyFromScreenOffPause() {
        assertTrue(ScreenOffPolicy.shouldResumeOnScreenOn(screenOffPaused = true))
        assertFalse(ScreenOffPolicy.shouldResumeOnScreenOn(screenOffPaused = false))
    }

    @Test
    fun autoStopsAfterSixMinutesOfScreenOffPause() {
        val since = 1_000_000L
        assertFalse(ScreenOffPolicy.shouldAutoStop(true, since, since + ScreenOffPolicy.AUTO_STOP_AFTER_MS - 1))
        assertTrue(ScreenOffPolicy.shouldAutoStop(true, since, since + ScreenOffPolicy.AUTO_STOP_AFTER_MS))
        assertTrue(ScreenOffPolicy.shouldAutoStop(true, since, since + ScreenOffPolicy.AUTO_STOP_AFTER_MS + 5_000))
    }

    @Test
    fun doesNotAutoStopWhenNotScreenOffPausedOrTimestampMissing() {
        val since = 1_000_000L
        assertFalse(ScreenOffPolicy.shouldAutoStop(false, since, since + ScreenOffPolicy.AUTO_STOP_AFTER_MS))
        assertFalse(ScreenOffPolicy.shouldAutoStop(true, 0L, since + ScreenOffPolicy.AUTO_STOP_AFTER_MS))
        assertFalse(ScreenOffPolicy.shouldAutoStop(true, -1L, since + ScreenOffPolicy.AUTO_STOP_AFTER_MS))
    }
}
