package com.zenkit.screenrecorder.recorder

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ScreenRecorderControllerTest {

    @Before
    fun setUp() {
        ScreenRecorderController.reset()
    }

    @After
    fun tearDown() {
        ScreenRecorderController.reset()
    }

    @Test
    fun defaultStateIsIdleWithoutResults() {
        val state = ScreenRecorderController.state.value
        assertEquals(RecordingStatus.IDLE, state.status)
        assertEquals(0L, state.elapsedMs)
        assertNull(state.saved)
        assertNull(state.error)
        assertFalse(state.micMuted)
    }

    @Test
    fun updatePublishesStatusElapsedAndError() {
        ScreenRecorderController.update {
            it.copy(status = RecordingStatus.RECORDING, elapsedMs = 12_345L, error = RecordingError.START_FAILED)
        }
        val state = ScreenRecorderController.state.value
        assertEquals(RecordingStatus.RECORDING, state.status)
        assertEquals(12_345L, state.elapsedMs)
        assertEquals(RecordingError.START_FAILED, state.error)
    }

    @Test
    fun consumeSavedClearsOnlySaved() {
        val saved = SavedRecording(
            fileName = "录屏_20260101_120000.mp4",
            uri = "content://media/1",
            sizeBytes = 1024L,
            durationMs = 5_000L,
            savedAtMs = 1_700_000_000_000L,
        )
        ScreenRecorderController.update {
            it.copy(status = RecordingStatus.IDLE, error = RecordingError.TOO_SHORT, saved = saved)
        }

        ScreenRecorderController.consumeSaved()

        val state = ScreenRecorderController.state.value
        assertNull(state.saved)
        assertEquals(RecordingError.TOO_SHORT, state.error)
        assertEquals(RecordingStatus.IDLE, state.status)
    }

    @Test
    fun consumeErrorClearsOnlyError() {
        val saved = SavedRecording(
            fileName = "录屏_20260101_120000.mp4",
            uri = "content://media/1",
            sizeBytes = 1024L,
            durationMs = 5_000L,
            savedAtMs = 1_700_000_000_000L,
            warnings = listOf(RecordingWarning.AUDIO_FAILED),
        )
        ScreenRecorderController.update {
            it.copy(status = RecordingStatus.SAVING, elapsedMs = 300L, saved = saved, error = RecordingError.SAVE_FAILED)
        }

        ScreenRecorderController.consumeError()

        val state = ScreenRecorderController.state.value
        assertNull(state.error)
        assertEquals(saved, state.saved)
        assertEquals(RecordingStatus.SAVING, state.status)
        assertEquals(300L, state.elapsedMs)
    }

    @Test
    fun consumingAbsentResultsIsNoOp() {
        ScreenRecorderController.update { it.copy(elapsedMs = 42L) }
        val before = ScreenRecorderController.state.value

        ScreenRecorderController.consumeSaved()
        ScreenRecorderController.consumeError()

        assertSame(before, ScreenRecorderController.state.value)
    }

    @Test
    fun resetRestoresDefaultState() {
        ScreenRecorderController.update {
            it.copy(status = RecordingStatus.SAVING, elapsedMs = 99L, error = RecordingError.SAVE_FAILED)
        }
        ScreenRecorderController.reset()

        assertEquals(ScreenRecorderUiState(), ScreenRecorderController.state.value)
    }

    @Test
    fun autoStartAllowedOnlyWhenIdleWithoutCountdown() {
        assertTrue(shouldAutoStartRecording(RecordingStatus.IDLE, countdownActive = false))
        assertFalse(shouldAutoStartRecording(RecordingStatus.IDLE, countdownActive = true))
        assertFalse(shouldAutoStartRecording(RecordingStatus.RECORDING, countdownActive = false))
        assertFalse(shouldAutoStartRecording(RecordingStatus.RECORDING, countdownActive = true))
        assertFalse(shouldAutoStartRecording(RecordingStatus.PAUSED, countdownActive = false))
        assertFalse(shouldAutoStartRecording(RecordingStatus.PAUSED, countdownActive = true))
        assertFalse(shouldAutoStartRecording(RecordingStatus.SAVING, countdownActive = false))
        assertFalse(shouldAutoStartRecording(RecordingStatus.SAVING, countdownActive = true))
    }

    @Test
    fun activeRecordingCoversRecordingAndPausedOnly() {
        assertFalse(isActiveRecording(RecordingStatus.IDLE))
        assertTrue(isActiveRecording(RecordingStatus.RECORDING))
        assertTrue(isActiveRecording(RecordingStatus.PAUSED))
        assertFalse(isActiveRecording(RecordingStatus.SAVING))
    }

    @Test
    fun pausedStatusKeepsElapsedAndConsumesErrorIndependently() {
        val paused = SavedRecording(
            fileName = "录屏_20260101_120000.mp4",
            uri = "content://media/1",
            sizeBytes = 10L,
            durationMs = 20L,
            savedAtMs = 30L,
        )
        ScreenRecorderController.update {
            it.copy(
                status = RecordingStatus.PAUSED,
                elapsedMs = 4_200L,
                saved = paused,
                error = RecordingError.SAVE_FAILED,
            )
        }

        val state = ScreenRecorderController.state.value
        assertEquals(RecordingStatus.PAUSED, state.status)
        assertEquals(4_200L, state.elapsedMs)
        assertEquals(paused, state.saved)
        assertEquals(RecordingError.SAVE_FAILED, state.error)
    }

    @Test
    fun micMutedTracksToggleAndIsIndependentOfPause() {
        ScreenRecorderController.update {
            it.copy(status = RecordingStatus.RECORDING, elapsedMs = 1_500L, micMuted = true)
        }
        val muted = ScreenRecorderController.state.value
        assertEquals(RecordingStatus.RECORDING, muted.status)
        assertEquals(1_500L, muted.elapsedMs)
        assertTrue(muted.micMuted)

        ScreenRecorderController.update {
            it.copy(status = RecordingStatus.PAUSED, micMuted = false)
        }
        val restored = ScreenRecorderController.state.value
        assertEquals(RecordingStatus.PAUSED, restored.status)
        assertFalse(restored.micMuted)
    }

    @Test
    fun savedRecordingWarningDefaultsToEmpty() {
        val saved = SavedRecording(
            fileName = "录屏_20260101_120000.mp4",
            uri = "content://media/1",
            sizeBytes = 0L,
            durationMs = 0L,
            savedAtMs = 0L,
        )
        assertTrue(saved.warnings.isEmpty())
        assertFalse(saved.hasWarning(RecordingWarning.VIDEO_ADJUSTED))
    }
}
