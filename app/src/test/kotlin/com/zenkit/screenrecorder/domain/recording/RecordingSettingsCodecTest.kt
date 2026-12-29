package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecordingSettingsCodecTest {

    @Test
    fun encodeThenDecodeRoundTrips() {
        val settings = RecordingSettings(
            resolution = ResolutionPreset.P480,
            frameRate = FrameRatePreset.F60,
            bitrate = BitratePreset.HIGH,
            audioMode = AudioSourceMode.MICROPHONE,
            countdown = CountdownPreset.FIVE,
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
            RecordingSettingsCodec.KEY_COUNTDOWN to "7",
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
    fun countdownPresetPersistsAndFallsBack() {
        assertEquals(CountdownPreset.THREE, RecordingSettings().countdown)
        listOf(
            CountdownPreset.THREE to "3",
            CountdownPreset.FIVE to "5",
            CountdownPreset.TEN to "10",
        ).forEach { (preset, key) ->
            assertEquals(preset, CountdownPreset.fromKey(key))
            val stored = mapOf(RecordingSettingsCodec.KEY_COUNTDOWN to key)
            assertEquals(preset, RecordingSettingsCodec.decode { stored[it] }.countdown)
            assertEquals(preset.seconds * 1_000L, preset.durationMs)
        }
        assertNull(CountdownPreset.fromKey(null))
        assertNull(CountdownPreset.fromKey("0"))
    }

    @Test
    fun guideDismissedFlagIsStrictBoolean() {
        val storedTrue = mapOf(RecordingSettingsCodec.KEY_PROJECTION_GUIDE_DISMISSED to "true")
        val storedUpper = mapOf(RecordingSettingsCodec.KEY_PROJECTION_GUIDE_DISMISSED to "TRUE")
        assertEquals(true, RecordingSettingsCodec.decode { storedTrue[it] }.projectionGuideDismissed)
        assertEquals(false, RecordingSettingsCodec.decode { storedUpper[it] }.projectionGuideDismissed)
    }
}
