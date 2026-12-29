package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecordingConfigResolverTest {

    @Test
    fun resolvesAllFieldsFromSettings() {
        val settings = RecordingSettings(
            resolution = ResolutionPreset.P720,
            frameRate = FrameRatePreset.F60,
            bitrate = BitratePreset.LOW,
            audioMode = AudioSourceMode.SYSTEM,
        )
        val config = RecordingConfigResolver.resolve(
            settings = settings,
            screenWidth = 1080,
            screenHeight = 2400,
            densityDpi = 420,
            sdkInt = 33,
        )
        assertEquals(
            RecordingConfig(
                width = 720,
                height = 1600,
                frameRate = 60,
                bitrateBps = 4_000_000,
                audioMode = AudioSourceMode.SYSTEM,
                densityDpi = 420,
            ),
            config,
        )
    }

    @Test
    fun systemAudioFallsBackToNoneBelowAndroid10() {
        val settings = RecordingSettings(resolution = ResolutionPreset.NATIVE, audioMode = AudioSourceMode.SYSTEM)
        val config = RecordingConfigResolver.resolve(settings, 1080, 2400, 420, sdkInt = 28)
        assertEquals(AudioSourceMode.NONE, config.audioMode)
    }

    @Test
    fun microphoneStaysOnOldSystems() {
        val settings = RecordingSettings(resolution = ResolutionPreset.NATIVE, audioMode = AudioSourceMode.MICROPHONE)
        val config = RecordingConfigResolver.resolve(settings, 1080, 2400, 420, sdkInt = 26)
        assertEquals(AudioSourceMode.MICROPHONE, config.audioMode)
    }

    @Test
    fun audioModePolicySupportsSystemOnlyFromApi29() {
        assertFalse(AudioModePolicy.isSupported(AudioSourceMode.SYSTEM, 28))
        assertTrue(AudioModePolicy.isSupported(AudioSourceMode.SYSTEM, 29))
        assertTrue(AudioModePolicy.isSupported(AudioSourceMode.MICROPHONE, 26))
        assertTrue(AudioModePolicy.isSupported(AudioSourceMode.NONE, 26))
    }

    @Test
    fun audioModePolicyEffectiveFallsBackToNone() {
        assertEquals(AudioSourceMode.NONE, AudioModePolicy.effective(AudioSourceMode.SYSTEM, 28))
        assertEquals(AudioSourceMode.SYSTEM, AudioModePolicy.effective(AudioSourceMode.SYSTEM, 34))
        assertEquals(AudioSourceMode.NONE, AudioModePolicy.effective(AudioSourceMode.NONE, 34))
    }

    @Test
    fun audioPermissionNeededOnlyForEffectiveAudioModes() {
        assertFalse(AudioModePolicy.needsAudioPermission(AudioSourceMode.SYSTEM, 28))
        assertTrue(AudioModePolicy.needsAudioPermission(AudioSourceMode.SYSTEM, 29))
        assertTrue(AudioModePolicy.needsAudioPermission(AudioSourceMode.MICROPHONE, 26))
        assertFalse(AudioModePolicy.needsAudioPermission(AudioSourceMode.NONE, 34))
    }

    @Test
    fun presetKeysRoundTrip() {
        ResolutionPreset.entries.forEach { assertEquals(it, ResolutionPreset.fromKey(it.key)) }
        FrameRatePreset.entries.forEach { assertEquals(it, FrameRatePreset.fromKey(it.key)) }
        BitratePreset.entries.forEach { assertEquals(it, BitratePreset.fromKey(it.key)) }
        AudioSourceMode.entries.forEach { assertEquals(it, AudioSourceMode.fromKey(it.key)) }
        assertEquals(null, ResolutionPreset.fromKey("8k"))
        assertEquals(null, FrameRatePreset.fromKey("120"))
        assertEquals(null, BitratePreset.fromKey("ultra"))
        assertEquals(null, AudioSourceMode.fromKey("bluetooth"))
    }

    @Test
    fun defaultSettingsResolveToExpectedConfig() {
        val config = RecordingConfigResolver.resolve(RecordingSettings(), 1080, 2400, 420, sdkInt = 34)
        assertEquals(
            RecordingConfig(
                width = 1080,
                height = 2400,
                frameRate = 30,
                bitrateBps = 8_000_000,
                audioMode = AudioSourceMode.SYSTEM,
                densityDpi = 420,
            ),
            config,
        )
    }

    @Test
    fun otherPresetCombinationsMapToConfig() {
        val low = RecordingConfigResolver.resolve(
            RecordingSettings(
                resolution = ResolutionPreset.P480,
                frameRate = FrameRatePreset.F24,
                bitrate = BitratePreset.LOW,
                audioMode = AudioSourceMode.NONE,
            ),
            1080, 2400, 440, sdkInt = 29,
        )
        assertEquals(RecordingConfig(480, 1068, 24, 4_000_000, AudioSourceMode.NONE, 440), low)

        val high = RecordingConfigResolver.resolve(
            RecordingSettings(
                resolution = ResolutionPreset.P720,
                frameRate = FrameRatePreset.F60,
                bitrate = BitratePreset.HIGH,
                audioMode = AudioSourceMode.MICROPHONE,
            ),
            2400, 1080, 320, sdkInt = 26,
        )
        assertEquals(RecordingConfig(1600, 720, 60, 16_000_000, AudioSourceMode.MICROPHONE, 320), high)
    }

    @Test
    fun systemAudioPolicySwitchesBetweenApi28And29() {
        assertFalse(AudioModePolicy.isSupported(AudioSourceMode.SYSTEM, 27))
        assertFalse(AudioModePolicy.isSupported(AudioSourceMode.SYSTEM, 28))
        assertTrue(AudioModePolicy.isSupported(AudioSourceMode.SYSTEM, 29))
        assertTrue(AudioModePolicy.isSupported(AudioSourceMode.SYSTEM, 30))
        assertFalse(AudioModePolicy.needsAudioPermission(AudioSourceMode.SYSTEM, 28))
        assertTrue(AudioModePolicy.needsAudioPermission(AudioSourceMode.SYSTEM, 29))
    }

    @Test
    fun noneAndMicrophoneNeverFallBack() {
        AudioSourceMode.entries.filter { it != AudioSourceMode.SYSTEM }.forEach { mode ->
            listOf(26, 28, 29, 34).forEach { sdk ->
                assertEquals(mode, AudioModePolicy.effective(mode, sdk), "mode=$mode sdk=$sdk")
            }
        }
    }

    @Test
    fun countdownAndGuideFlagsDoNotAffectConfig() {
        val base = RecordingConfigResolver.resolve(RecordingSettings(), 1080, 2400, 420, 34)
        val tweaked = RecordingConfigResolver.resolve(
            RecordingSettings(countdown = CountdownPreset.TEN, projectionGuideDismissed = true),
            1080, 2400, 420, 34,
        )
        assertEquals(base, tweaked)
    }

    @Test
    fun presetLookupIsExactAndCaseSensitive() {
        assertEquals(null, ResolutionPreset.fromKey("1080P"))
        assertEquals(null, ResolutionPreset.fromKey(""))
        assertEquals(null, FrameRatePreset.fromKey(" 30"))
        assertEquals(null, BitratePreset.fromKey("Standard"))
        assertEquals(null, AudioSourceMode.fromKey("SYSTEM"))
        assertEquals(null, AudioSourceMode.fromKey(null))
    }
}
