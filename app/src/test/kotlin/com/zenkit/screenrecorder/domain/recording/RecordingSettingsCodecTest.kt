package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals

class RecordingSettingsCodecTest {

    @Test
    fun encodeThenDecodeRoundTrips() {
        val settings = RecordingSettings(
            resolution = ResolutionPreset.P480,
            frameRate = FrameRatePreset.F60,
            bitrate = BitratePreset.HIGH,
            audioMode = AudioSourceMode.MICROPHONE,
            projectionGuideDismissed = true,
        )
        val stored = RecordingSettingsCodec.encode(settings)
        val decoded = RecordingSettingsCodec.decode { stored[it] }
        assertEquals(settings, decoded)
    }

    @Test
    fun missingValuesFallBackToDefaults() {
        val decoded = RecordingSettingsCodec.decode { null }
        assertEquals(RecordingSettings(), decoded)
    }

    @Test
    fun invalidValuesFallBackToDefaultsPerField() {
        val bad = mapOf(
            RecordingSettingsCodec.KEY_RESOLUTION to "8k",
            RecordingSettingsCodec.KEY_FRAME_RATE to "120",
            RecordingSettingsCodec.KEY_BITRATE to "ultra",
            RecordingSettingsCodec.KEY_AUDIO_MODE to "bluetooth",
            RecordingSettingsCodec.KEY_PROJECTION_GUIDE_DISMISSED to "maybe",
        )
        val decoded = RecordingSettingsCodec.decode { bad[it] }
        assertEquals(RecordingSettings(), decoded)
    }

    @Test
    fun partiallyValidValuesKeepValidFields() {
        val stored = mapOf(
            RecordingSettingsCodec.KEY_RESOLUTION to "720p",
            RecordingSettingsCodec.KEY_FRAME_RATE to "nope",
            RecordingSettingsCodec.KEY_AUDIO_MODE to "none",
        )
        val decoded = RecordingSettingsCodec.decode { stored[it] }
        assertEquals(ResolutionPreset.P720, decoded.resolution)
        assertEquals(FrameRatePreset.F30, decoded.frameRate)
        assertEquals(BitratePreset.STANDARD, decoded.bitrate)
        assertEquals(AudioSourceMode.NONE, decoded.audioMode)
    }

    @Test
    fun guideDismissedFlagIsStrictBoolean() {
        val storedTrue = mapOf(RecordingSettingsCodec.KEY_PROJECTION_GUIDE_DISMISSED to "true")
        val storedUpper = mapOf(RecordingSettingsCodec.KEY_PROJECTION_GUIDE_DISMISSED to "TRUE")
        assertEquals(true, RecordingSettingsCodec.decode { storedTrue[it] }.projectionGuideDismissed)
        assertEquals(false, RecordingSettingsCodec.decode { storedUpper[it] }.projectionGuideDismissed)
    }
}
