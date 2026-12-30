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

    @Test
    fun fractionalMillisecondsRoundRemainingSecondsUp() {
        val countdown = Countdown.start(0L)
        assertEquals(0L, countdown.elapsedMs(0L))
        assertEquals(3, countdown.remainingSeconds(1L))
        assertEquals(2_999L, countdown.remainingMs(1L))
        assertEquals(1, countdown.remainingSeconds(2_001L))
        assertEquals(1, countdown.remainingSeconds(2_999L))
        assertEquals(0.5f, countdown.progress(1_500L), 0.0001f)
        assertFalse(countdown.isFinished(2_999L))
        assertTrue(countdown.isFinished(3_000L))
    }

    @Test
    fun tenSecondCountdownMidpointAndEnd() {
        val countdown = Countdown.start(500L, durationMs = 10_000L)
        assertEquals(10_000L, countdown.durationMs)
        assertEquals(10, countdown.remainingSeconds(500L))
        assertEquals(0f, countdown.progress(500L))
        assertEquals(5_000L, countdown.remainingMs(5_500L))
        assertEquals(5, countdown.remainingSeconds(5_500L))
        assertEquals(0.5f, countdown.progress(5_500L), 0.0001f)
        assertEquals(1, countdown.remainingSeconds(10_499L))
        assertEquals(0, countdown.remainingSeconds(10_500L))
        assertEquals(1f, countdown.progress(10_500L))
        assertTrue(countdown.isFinished(10_500L))
    }

    @Test
    fun timeBeforeStartClampsToFullDuration() {
        val countdown = Countdown.start(10_000L)
        assertEquals(0L, countdown.elapsedMs(0L))
        assertEquals(3_000L, countdown.remainingMs(0L))
        assertEquals(0f, countdown.progress(0L))
        assertEquals(3, countdown.remainingSeconds(0L))
        assertFalse(countdown.isFinished(0L))
    }

    @Test
    fun durationMatchesPresetMilliseconds() {
        assertEquals(3_000L, Countdown.DEFAULT_DURATION_MS)
        assertEquals(0L, CountdownPreset.OFF.durationMs)
        assertEquals(3_000L, CountdownPreset.THREE.durationMs)
        assertEquals(5_000L, CountdownPreset.FIVE.durationMs)
        assertEquals(10_000L, CountdownPreset.TEN.durationMs)
        assertEquals(CountdownPreset.THREE.durationMs, Countdown.start(0L).durationMs)
        assertEquals(CountdownPreset.TEN.durationMs, Countdown.start(0L, CountdownPreset.TEN.durationMs).durationMs)
    }

    @Test
    fun zeroSecondPresetSkipsCountdownOverlay() {
        assertEquals("0", CountdownPreset.OFF.key)
        assertEquals(0, CountdownPreset.OFF.seconds)
        assertFalse(CountdownPreset.OFF.usesCountdown)
        assertEquals(
            listOf(CountdownPreset.OFF, CountdownPreset.THREE, CountdownPreset.FIVE, CountdownPreset.TEN),
            CountdownPreset.entries,
        )
        CountdownPreset.entries.filter { it != CountdownPreset.OFF }.forEach { preset ->
            assertTrue(preset.usesCountdown, "preset=$preset")
            assertTrue(preset.seconds > 0, "preset=$preset")
        }
        assertEquals(CountdownPreset.OFF, CountdownPreset.fromKey("0"))
        assertEquals(CountdownPreset.THREE, CountdownPreset.fromKey("3"))
    }
}
