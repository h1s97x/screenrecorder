package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AudioInterruptionPolicyTest {

    @Test
    fun micSilencedPausesWhenEnabledRecordingAndUsingMicrophone() {
        assertTrue(
            AudioInterruptionPolicy.shouldPause(
                reason = AudioInterruptionReason.MICROPHONE_SILENCED,
                enabled = true,
                recording = true,
                alreadyPaused = false,
                hasAudio = true,
                microphone = true,
            ),
        )
    }

    @Test
    fun micSilencedIgnoredWhenSettingOffOrAlreadyPaused() {
        assertFalse(
            AudioInterruptionPolicy.shouldPause(
                reason = AudioInterruptionReason.MICROPHONE_SILENCED,
                enabled = false,
                recording = true,
                alreadyPaused = false,
                hasAudio = true,
                microphone = true,
            ),
        )
        assertFalse(
            AudioInterruptionPolicy.shouldPause(
                reason = AudioInterruptionReason.MICROPHONE_SILENCED,
                enabled = true,
                recording = true,
                alreadyPaused = true,
                hasAudio = true,
                microphone = true,
            ),
        )
        assertFalse(
            AudioInterruptionPolicy.shouldPause(
                reason = AudioInterruptionReason.MICROPHONE_SILENCED,
                enabled = true,
                recording = false,
                alreadyPaused = false,
                hasAudio = true,
                microphone = true,
            ),
        )
    }

    @Test
    fun micSilencedRequiresMicrophoneEnabled() {
        assertFalse(
            AudioInterruptionPolicy.shouldPause(
                reason = AudioInterruptionReason.MICROPHONE_SILENCED,
                enabled = true,
                recording = true,
                alreadyPaused = false,
                hasAudio = true,
                microphone = false,
            ),
        )
    }

    @Test
    fun becomingNoisyPausesOnlyWhenAudioIsRecorded() {
        assertTrue(
            AudioInterruptionPolicy.shouldPause(
                reason = AudioInterruptionReason.AUDIO_BECOMING_NOISY,
                enabled = true,
                recording = true,
                alreadyPaused = false,
                hasAudio = true,
                microphone = false,
            ),
        )
        assertFalse(
            AudioInterruptionPolicy.shouldPause(
                reason = AudioInterruptionReason.AUDIO_BECOMING_NOISY,
                enabled = true,
                recording = true,
                alreadyPaused = false,
                hasAudio = false,
                microphone = false,
            ),
        )
        assertFalse(
            AudioInterruptionPolicy.shouldPause(
                reason = AudioInterruptionReason.AUDIO_BECOMING_NOISY,
                enabled = false,
                recording = true,
                alreadyPaused = false,
                hasAudio = true,
                microphone = true,
            ),
        )
    }

    @Test
    fun micUnsilencedResumesOnlyMicSilencedAutoPause() {
        assertTrue(
            AudioInterruptionPolicy.shouldResumeOnMicUnsilenced(
                enabled = true,
                paused = true,
                pausedBy = AudioInterruptionReason.MICROPHONE_SILENCED,
            ),
        )
        assertFalse(
            AudioInterruptionPolicy.shouldResumeOnMicUnsilenced(
                enabled = false,
                paused = true,
                pausedBy = AudioInterruptionReason.MICROPHONE_SILENCED,
            ),
        )
        assertFalse(
            AudioInterruptionPolicy.shouldResumeOnMicUnsilenced(
                enabled = true,
                paused = false,
                pausedBy = AudioInterruptionReason.MICROPHONE_SILENCED,
            ),
        )
        assertFalse(
            AudioInterruptionPolicy.shouldResumeOnMicUnsilenced(
                enabled = true,
                paused = true,
                pausedBy = AudioInterruptionReason.AUDIO_BECOMING_NOISY,
            ),
        )
        assertFalse(
            AudioInterruptionPolicy.shouldResumeOnMicUnsilenced(
                enabled = true,
                paused = true,
                pausedBy = null,
            ),
        )
    }
}
