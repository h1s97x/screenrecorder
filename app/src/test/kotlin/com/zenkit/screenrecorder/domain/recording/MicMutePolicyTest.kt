package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MicMutePolicyTest {

    @Test
    fun onlyMicrophoneModeSupportsMuting() {
        assertTrue(MicMutePolicy.supports(AudioSourceMode.MICROPHONE))
        assertFalse(MicMutePolicy.supports(AudioSourceMode.SYSTEM))
        assertFalse(MicMutePolicy.supports(AudioSourceMode.NONE))
    }

    @Test
    fun toggleFlipsOnlyForMicrophone() {
        assertTrue(MicMutePolicy.toggled(current = false, audioMode = AudioSourceMode.MICROPHONE))
        assertFalse(MicMutePolicy.toggled(current = true, audioMode = AudioSourceMode.MICROPHONE))
        assertFalse(MicMutePolicy.toggled(current = false, audioMode = AudioSourceMode.SYSTEM))
        assertFalse(MicMutePolicy.toggled(current = true, audioMode = AudioSourceMode.SYSTEM))
        assertFalse(MicMutePolicy.toggled(current = true, audioMode = AudioSourceMode.NONE))
    }

    @Test
    fun effectiveIsNeverMutedOutsideMicrophoneMode() {
        assertTrue(MicMutePolicy.effective(muted = true, audioMode = AudioSourceMode.MICROPHONE))
        assertFalse(MicMutePolicy.effective(muted = false, audioMode = AudioSourceMode.MICROPHONE))
        assertFalse(MicMutePolicy.effective(muted = true, audioMode = AudioSourceMode.SYSTEM))
        assertFalse(MicMutePolicy.effective(muted = true, audioMode = AudioSourceMode.NONE))
    }

    @Test
    fun silencePcmZeroesOnlyRequestedRange() {
        val pcm = ByteArray(8) { (it + 1).toByte() }
        MicMutePolicy.silencePcm(pcm, 4, muted = true)
        assertContentEquals(byteArrayOf(0, 0, 0, 0, 5, 6, 7, 8), pcm)
    }

    @Test
    fun silencePcmIsNoOpWhenNotMuted() {
        val pcm = byteArrayOf(1, 2, 3, 4)
        MicMutePolicy.silencePcm(pcm, 4, muted = false)
        assertContentEquals(byteArrayOf(1, 2, 3, 4), pcm)
    }

    @Test
    fun silencePcmClampsLengthToBufferBounds() {
        val pcm = ByteArray(4) { 7 }
        MicMutePolicy.silencePcm(pcm, 99, muted = true)
        assertContentEquals(byteArrayOf(0, 0, 0, 0), pcm)

        val untouched = ByteArray(4) { 7 }
        MicMutePolicy.silencePcm(untouched, 0, muted = true)
        MicMutePolicy.silencePcm(untouched, -3, muted = true)
        assertContentEquals(byteArrayOf(7, 7, 7, 7), untouched)
        assertEquals(4, untouched.size)
    }
}
