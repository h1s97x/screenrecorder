package com.zenkit.screenrecorder.recorder

import com.zenkit.screenrecorder.data.AudioCaptureOutcome
import com.zenkit.screenrecorder.domain.recording.VideoAdjustment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingWarningTest {

    @Test
    fun normalCaptureProducesNoWarning() {
        assertNull(audioWarningFor(AudioCaptureOutcome.OK))
    }

    @Test
    fun disabledAudioProducesNoWarning() {
        assertNull(audioWarningFor(AudioCaptureOutcome.DISABLED))
    }

    @Test
    fun startFailureProducesAudioWarning() {
        assertEquals(RecordingWarning.AUDIO_FAILED, audioWarningFor(AudioCaptureOutcome.FAILED_START))
    }

    @Test
    fun permissionFailureProducesPermissionWarning() {
        assertEquals(RecordingWarning.AUDIO_PERMISSION, audioWarningFor(AudioCaptureOutcome.FAILED_PERMISSION))
    }

    @Test
    fun earlyEndProducesEndedWarning() {
        assertEquals(RecordingWarning.AUDIO_ENDED_EARLY, audioWarningFor(AudioCaptureOutcome.ENDED_EARLY))
    }

    @Test
    fun missingOutcomeProducesNoWarning() {
        assertNull(audioWarningFor(null))
    }

    @Test
    fun savedRecordingDefaultsToNoWarning() {
        val saved = SavedRecording("a.mp4", "content://x", 1L, 2L, 3L)
        assertTrue(saved.warnings.isEmpty())
        assertEquals(false, saved.hasWarning(RecordingWarning.AUDIO_FAILED))
    }

    @Test
    fun savedWarningsIsEmptyWhenAudioOkAndNoAdjustments() {
        assertTrue(savedWarningsFor(AudioCaptureOutcome.OK, emptySet()).isEmpty())
        assertTrue(savedWarningsFor(AudioCaptureOutcome.DISABLED, null).isEmpty())
    }

    @Test
    fun savedWarningsIncludeVideoAdjustmentAlone() {
        val warnings = savedWarningsFor(AudioCaptureOutcome.OK, setOf(VideoAdjustment.SIZE))
        assertEquals(listOf(RecordingWarning.VIDEO_ADJUSTED), warnings)
    }

    @Test
    fun savedWarningsCombineAudioFailureAndVideoAdjustmentInOrder() {
        val warnings = savedWarningsFor(
            AudioCaptureOutcome.ENDED_EARLY,
            setOf(VideoAdjustment.SIZE, VideoAdjustment.FRAME_RATE),
        )
        assertEquals(listOf(RecordingWarning.AUDIO_ENDED_EARLY, RecordingWarning.VIDEO_ADJUSTED), warnings)
    }

    @Test
    fun savedWarningsUsePermissionWarningWhenPermissionMissing() {
        val warnings = savedWarningsFor(AudioCaptureOutcome.FAILED_PERMISSION, emptySet())
        assertEquals(listOf(RecordingWarning.AUDIO_PERMISSION), warnings)
    }
}
