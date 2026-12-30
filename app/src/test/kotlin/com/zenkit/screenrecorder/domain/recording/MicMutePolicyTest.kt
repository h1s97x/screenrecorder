package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MicMutePolicyTest {

    @Test
    fun supportsOnlyWhenMicrophoneEnabled() {
        assertTrue(MicMutePolicy.supports(microphoneEnabled = true))
        assertFalse(MicMutePolicy.supports(microphoneEnabled = false))
    }

    @Test
    fun toggleFlipsOnlyWhenMicrophoneEnabled() {
        assertTrue(MicMutePolicy.toggled(current = false, microphoneEnabled = true))
        assertFalse(MicMutePolicy.toggled(current = true, microphoneEnabled = true))
        assertFalse(MicMutePolicy.toggled(current = false, microphoneEnabled = false))
        assertFalse(MicMutePolicy.toggled(current = true, microphoneEnabled = false))
    }

    @Test
    fun effectiveIsNeverMutedWhenMicrophoneDisabled() {
        assertTrue(MicMutePolicy.effective(muted = true, microphoneEnabled = true))
        assertFalse(MicMutePolicy.effective(muted = false, microphoneEnabled = true))
        assertFalse(MicMutePolicy.effective(muted = true, microphoneEnabled = false))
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

    @Test
    fun systemAudioToggleIsIndependentFromMicrophone() {
        assertTrue(SystemAudioTogglePolicy.supports(systemAudioEnabled = true))
        assertFalse(SystemAudioTogglePolicy.supports(systemAudioEnabled = false))
        assertTrue(SystemAudioTogglePolicy.toggled(currentMuted = false, systemAudioEnabled = true))
        assertFalse(SystemAudioTogglePolicy.toggled(currentMuted = true, systemAudioEnabled = true))
        assertFalse(SystemAudioTogglePolicy.toggled(currentMuted = false, systemAudioEnabled = false))
        assertTrue(SystemAudioTogglePolicy.effective(muted = true, systemAudioEnabled = true))
        assertFalse(SystemAudioTogglePolicy.effective(muted = false, systemAudioEnabled = true))
        assertFalse(SystemAudioTogglePolicy.effective(muted = true, systemAudioEnabled = false))
    }

    @Test
    fun notificationAudioTogglePrefersSystemAudioThenMicrophone() {
        assertEquals(
            NotificationAudioToggle.SYSTEM,
            NotificationAudioTogglePolicy.select(systemAudioEnabled = true, microphoneEnabled = true),
        )
        assertEquals(
            NotificationAudioToggle.SYSTEM,
            NotificationAudioTogglePolicy.select(systemAudioEnabled = true, microphoneEnabled = false),
        )
        assertEquals(
            NotificationAudioToggle.MICROPHONE,
            NotificationAudioTogglePolicy.select(systemAudioEnabled = false, microphoneEnabled = true),
        )
        assertEquals(
            NotificationAudioToggle.NONE,
            NotificationAudioTogglePolicy.select(systemAudioEnabled = false, microphoneEnabled = false),
        )
    }
}
