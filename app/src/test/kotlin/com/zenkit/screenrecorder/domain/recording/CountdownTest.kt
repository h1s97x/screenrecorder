package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CountdownTest {

    @Test
    fun countsDownFromThreeSeconds() {
        val countdown = Countdown.start(1_000L)
        assertEquals(3_000L, countdown.durationMs)
        assertEquals(3_000L, countdown.remainingMs(1_000L))
        assertEquals(0f, countdown.progress(1_000L))
        assertEquals(3, countdown.remainingSeconds(1_000L))
        assertFalse(countdown.isFinished(1_000L))

        assertEquals(2_000L, countdown.remainingMs(2_000L))
        assertEquals(1f / 3f, countdown.progress(2_000L), 0.0001f)
        assertEquals(2, countdown.remainingSeconds(2_000L))

        assertEquals(1_000L, countdown.remainingMs(3_000L))
        assertEquals(1, countdown.remainingSeconds(3_000L))
        assertEquals(2f / 3f, countdown.progress(3_000L), 0.0001f)

        assertEquals(1L, countdown.remainingMs(3_999L))
        assertEquals(1, countdown.remainingSeconds(3_999L))
        assertFalse(countdown.isFinished(3_999L))

        assertEquals(0L, countdown.remainingMs(4_000L))
        assertEquals(0, countdown.remainingSeconds(4_000L))
        assertEquals(1f, countdown.progress(4_000L))
        assertTrue(countdown.isFinished(4_000L))
    }

    @Test
    fun clampsBeforeStartAndAfterEnd() {
        val countdown = Countdown.start(1_000L)
        assertEquals(0L, countdown.elapsedMs(0L))
        assertEquals(3_000L, countdown.remainingMs(0L))
        assertEquals(3, countdown.remainingSeconds(0L))

        assertEquals(3_000L, countdown.elapsedMs(99_000L))
        assertEquals(0L, countdown.remainingMs(99_000L))
        assertEquals(1f, countdown.progress(99_000L))
        assertTrue(countdown.isFinished(99_000L))
    }

    @Test
    fun supportsCustomDuration() {
        val countdown = Countdown.start(0L, durationMs = 1_000L)
        assertEquals(1, countdown.remainingSeconds(1L))
        assertEquals(1, countdown.remainingSeconds(500L))
        assertEquals(0, countdown.remainingSeconds(1_000L))
        assertTrue(countdown.isFinished(1_000L))
    }

    @Test
    fun rejectsNonPositiveDuration() {
        assertFailsWith<IllegalArgumentException> { Countdown.start(0L, 0L) }
        assertFailsWith<IllegalArgumentException> { Countdown.start(0L, -100L) }
    }
}
