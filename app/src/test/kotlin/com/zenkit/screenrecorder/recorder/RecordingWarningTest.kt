package com.zenkit.screenrecorder.recorder

import com.zenkit.screenrecorder.data.AudioCaptureOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun earlyEndProducesAudioWarning() {
        assertEquals(RecordingWarning.AUDIO_FAILED, audioWarningFor(AudioCaptureOutcome.ENDED_EARLY))
    }

    @Test
    fun missingOutcomeProducesNoWarning() {
        assertNull(audioWarningFor(null))
    }

    @Test
    fun savedRecordingDefaultsToNoWarning() {
        val saved = SavedRecording("a.mp4", "content://x", 1L, 2L, 3L)
        assertNull(saved.warning)
    }
}
