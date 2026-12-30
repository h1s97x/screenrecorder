package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecordingSettingsCodecTest {

    @Test
    fun encodeThenDecodeRoundTrips() {
        val settings = RecordingSettings(
            resolution = ResolutionPreset.P480,
            frameRate = FrameRatePreset.F60,
            bitrate = BitratePreset.HIGH,
            systemAudio = false,
            microphone = true,
            countdown = CountdownPreset.FIVE,
            projectionGuideDismissed = true,
            screenOffPause = false,
            floatingControls = false,
            micNoiseSuppression = false,
            interruptionPause = false,
        )
        val stored = RecordingSettingsCodec.encode(settings)
        val decoded = RecordingSettingsCodec.decode { stored[it] }
        assertEquals(settings, decoded)
    }

    @Test
    fun bothAudioSwitchesRoundTripTogether() {
        val settings = RecordingSettings(systemAudio = true, microphone = true)
        val stored = RecordingSettingsCodec.encode(settings)
        val decoded = RecordingSettingsCodec.decode { stored[it] }
        assertTrue(decoded.systemAudio)
        assertTrue(decoded.microphone)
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
            RecordingSettingsCodec.KEY_SYSTEM_AUDIO to "maybe",
            RecordingSettingsCodec.KEY_MICROPHONE to "1",
            RecordingSettingsCodec.KEY_AUDIO_MODE to "bluetooth",
            RecordingSettingsCodec.KEY_COUNTDOWN to "7",
            RecordingSettingsCodec.KEY_PROJECTION_GUIDE_DISMISSED to "maybe",
            RecordingSettingsCodec.KEY_SCREEN_OFF_PAUSE to "enabled",
            RecordingSettingsCodec.KEY_FLOATING_CONTROLS to "off",
            RecordingSettingsCodec.KEY_MIC_NOISE_SUPPRESSION to "maybe",
            RecordingSettingsCodec.KEY_INTERRUPTION_PAUSE to "on",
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
        assertFalse(decoded.systemAudio)
        assertFalse(decoded.microphone)
    }

    @Test
    fun legacyAudioModeMigratesWhenNewKeysAbsent() {
        val system = RecordingSettingsCodec.decode { mapOf(RecordingSettingsCodec.KEY_AUDIO_MODE to "system")[it] }
        assertTrue(system.systemAudio)
        assertFalse(system.microphone)

        val mic = RecordingSettingsCodec.decode { mapOf(RecordingSettingsCodec.KEY_AUDIO_MODE to "microphone")[it] }
        assertFalse(mic.systemAudio)
        assertTrue(mic.microphone)

        val none = RecordingSettingsCodec.decode { mapOf(RecordingSettingsCodec.KEY_AUDIO_MODE to "none")[it] }
        assertFalse(none.systemAudio)
        assertFalse(none.microphone)
    }

    @Test
    fun newKeysOverrideLegacyAudioMode() {
        val stored = mapOf(
            RecordingSettingsCodec.KEY_SYSTEM_AUDIO to "false",
            RecordingSettingsCodec.KEY_MICROPHONE to "true",
            RecordingSettingsCodec.KEY_AUDIO_MODE to "system",
        )
        val decoded = RecordingSettingsCodec.decode { stored[it] }
        assertFalse(decoded.systemAudio)
        assertTrue(decoded.microphone)
    }

    @Test
    fun countdownPresetPersistsAndFallsBack() {
        assertEquals(CountdownPreset.THREE, RecordingSettings().countdown)
        listOf(
            CountdownPreset.OFF to "0",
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
        assertNull(CountdownPreset.fromKey("2"))
        assertNull(CountdownPreset.fromKey("-1"))
    }

    @Test
    fun guideDismissedFlagIsStrictBoolean() {
        val storedTrue = mapOf(RecordingSettingsCodec.KEY_PROJECTION_GUIDE_DISMISSED to "true")
        val storedUpper = mapOf(RecordingSettingsCodec.KEY_PROJECTION_GUIDE_DISMISSED to "TRUE")
        assertEquals(true, RecordingSettingsCodec.decode { storedTrue[it] }.projectionGuideDismissed)
        assertEquals(false, RecordingSettingsCodec.decode { storedUpper[it] }.projectionGuideDismissed)
    }

    @Test
    fun toggleFlagsAreStrictBooleanAndPersist() {
        val stored = mapOf(
            RecordingSettingsCodec.KEY_SCREEN_OFF_PAUSE to "false",
            RecordingSettingsCodec.KEY_FLOATING_CONTROLS to "true",
        )
        val decoded = RecordingSettingsCodec.decode { stored[it] }
        assertFalse(decoded.screenOffPause)
        assertTrue(decoded.floatingControls)
        assertEquals(true, RecordingSettings().screenOffPause)
        assertEquals(true, RecordingSettings().floatingControls)
    }

    @Test
    fun encodeUsesStableKeysAndValues() {
        assertEquals(
            mapOf(
                "resolution" to "1080p",
                "frame_rate" to "30",
                "bitrate" to "standard",
                "system_audio" to "true",
                "microphone_audio" to "false",
                "countdown_seconds" to "3",
                "projection_guide_dismissed" to "false",
                "screen_off_pause" to "true",
                "floating_controls" to "true",
                "mic_noise_suppression" to "true",
                "interruption_pause" to "true",
            ),
            RecordingSettingsCodec.encode(RecordingSettings()),
        )
        assertEquals(
            mapOf(
                "resolution" to "native",
                "frame_rate" to "60",
                "bitrate" to "high",
                "system_audio" to "false",
                "microphone_audio" to "true",
                "countdown_seconds" to "10",
                "projection_guide_dismissed" to "true",
                "screen_off_pause" to "false",
                "floating_controls" to "false",
                "mic_noise_suppression" to "false",
                "interruption_pause" to "false",
            ),
            RecordingSettingsCodec.encode(
                RecordingSettings(
                    resolution = ResolutionPreset.NATIVE,
                    frameRate = FrameRatePreset.F60,
                    bitrate = BitratePreset.HIGH,
                    systemAudio = false,
                    microphone = true,
                    countdown = CountdownPreset.TEN,
                    projectionGuideDismissed = true,
                    screenOffPause = false,
                    floatingControls = false,
                    micNoiseSuppression = false,
                    interruptionPause = false,
                ),
            ),
        )
    }

    @Test
    fun emptyStringsFallBackToDefaults() {
        assertEquals(RecordingSettings(), RecordingSettingsCodec.decode { "" })
    }

    @Test
    fun eachPresetRoundTripsThroughCodec() {
        ResolutionPreset.entries.forEach { preset ->
            val stored = RecordingSettingsCodec.encode(RecordingSettings(resolution = preset))
            assertEquals(preset, RecordingSettingsCodec.decode { stored[it] }.resolution)
        }
        FrameRatePreset.entries.forEach { preset ->
            val stored = RecordingSettingsCodec.encode(RecordingSettings(frameRate = preset))
            assertEquals(preset, RecordingSettingsCodec.decode { stored[it] }.frameRate)
        }
        BitratePreset.entries.forEach { preset ->
            val stored = RecordingSettingsCodec.encode(RecordingSettings(bitrate = preset))
            assertEquals(preset, RecordingSettingsCodec.decode { stored[it] }.bitrate)
        }
        CountdownPreset.entries.forEach { preset ->
            val stored = RecordingSettingsCodec.encode(RecordingSettings(countdown = preset))
            assertEquals(preset, RecordingSettingsCodec.decode { stored[it] }.countdown)
        }
    }

    @Test
    fun decodeOnlyReadsKnownKeys() {
        val asked = mutableSetOf<String>()
        RecordingSettingsCodec.decode { key ->
            asked += key
            null
        }
        assertEquals(
            setOf(
                RecordingSettingsCodec.KEY_RESOLUTION,
                RecordingSettingsCodec.KEY_FRAME_RATE,
                RecordingSettingsCodec.KEY_BITRATE,
                RecordingSettingsCodec.KEY_AUDIO_MODE,
                RecordingSettingsCodec.KEY_SYSTEM_AUDIO,
                RecordingSettingsCodec.KEY_MICROPHONE,
                RecordingSettingsCodec.KEY_COUNTDOWN,
                RecordingSettingsCodec.KEY_PROJECTION_GUIDE_DISMISSED,
                RecordingSettingsCodec.KEY_SCREEN_OFF_PAUSE,
                RecordingSettingsCodec.KEY_FLOATING_CONTROLS,
                RecordingSettingsCodec.KEY_MIC_NOISE_SUPPRESSION,
                RecordingSettingsCodec.KEY_INTERRUPTION_PAUSE,
            ),
            asked,
        )
    }

    @Test
    fun interruptionPauseDefaultsOnAndPersistsOff() {
        assertTrue(RecordingSettings().interruptionPause)
        val stored = mapOf(RecordingSettingsCodec.KEY_INTERRUPTION_PAUSE to "false")
        assertFalse(RecordingSettingsCodec.decode { stored[it] }.interruptionPause)
        val invalid = mapOf(RecordingSettingsCodec.KEY_INTERRUPTION_PAUSE to "on")
        assertTrue(RecordingSettingsCodec.decode { invalid[it] }.interruptionPause)
    }

    @Test
    fun micNoiseSuppressionDefaultsOnAndPersistsOff() {
        assertTrue(RecordingSettings().micNoiseSuppression)
        val stored = mapOf(RecordingSettingsCodec.KEY_MIC_NOISE_SUPPRESSION to "false")
        assertFalse(RecordingSettingsCodec.decode { stored[it] }.micNoiseSuppression)
        val invalid = mapOf(RecordingSettingsCodec.KEY_MIC_NOISE_SUPPRESSION to "off")
        assertTrue(RecordingSettingsCodec.decode { invalid[it] }.micNoiseSuppression)
    }
}
