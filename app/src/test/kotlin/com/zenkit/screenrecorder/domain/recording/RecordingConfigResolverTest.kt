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
            systemAudio = true,
            microphone = false,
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
                systemAudio = true,
                microphone = false,
                densityDpi = 420,
            ),
            config,
        )
    }

    @Test
    fun micNoiseSuppressionSettingPropagatesToConfig() {
        val enabled = RecordingConfigResolver.resolve(
            RecordingSettings(microphone = true, micNoiseSuppression = true),
            1080, 2400, 420, sdkInt = 34,
        )
        assertTrue(enabled.micNoiseSuppression)
        val disabled = RecordingConfigResolver.resolve(
            RecordingSettings(microphone = true, micNoiseSuppression = false),
            1080, 2400, 420, sdkInt = 34,
        )
        assertFalse(disabled.micNoiseSuppression)
    }

    @Test
    fun systemAudioFallsBackToOffBelowAndroid10() {
        val settings = RecordingSettings(
            resolution = ResolutionPreset.NATIVE,
            systemAudio = true,
            microphone = false,
        )
        val config = RecordingConfigResolver.resolve(settings, 1080, 2400, 420, sdkInt = 28)
        assertFalse(config.systemAudio)
        assertFalse(config.microphone)
        assertFalse(config.hasAudio)
    }

    @Test
    fun microphoneStaysOnWhileSystemDropsBelowAndroid10() {
        val settings = RecordingSettings(
            resolution = ResolutionPreset.NATIVE,
            systemAudio = true,
            microphone = true,
        )
        val config = RecordingConfigResolver.resolve(settings, 1080, 2400, 420, sdkInt = 28)
        assertFalse(config.systemAudio)
        assertTrue(config.microphone)
        assertTrue(config.hasAudio)
    }

    @Test
    fun bothSwitchesCanBeOnAtTheSameTime() {
        val config = RecordingConfigResolver.resolve(
            RecordingSettings(systemAudio = true, microphone = true),
            1080, 2400, 420, sdkInt = 34,
        )
        assertTrue(config.systemAudio)
        assertTrue(config.microphone)
    }

    @Test
    fun audioSourcePolicySupportsSystemOnlyFromApi29() {
        assertFalse(AudioSourcePolicy.isSystemSupported(26))
        assertFalse(AudioSourcePolicy.isSystemSupported(28))
        assertTrue(AudioSourcePolicy.isSystemSupported(29))
        assertTrue(AudioSourcePolicy.isSystemSupported(34))
    }

    @Test
    fun audioSourcePolicyEffectiveKeepsIndependentSwitches() {
        assertEquals(AudioSelection(false, false), AudioSourcePolicy.effective(true, false, 28))
        assertEquals(AudioSelection(false, true), AudioSourcePolicy.effective(true, true, 28))
        assertEquals(AudioSelection(true, false), AudioSourcePolicy.effective(true, false, 29))
        assertEquals(AudioSelection(true, true), AudioSourcePolicy.effective(true, true, 34))
        assertEquals(AudioSelection(false, true), AudioSourcePolicy.effective(false, true, 34))
        assertEquals(AudioSelection(false, false), AudioSourcePolicy.effective(false, false, 34))
    }

    @Test
    fun audioPermissionNeededOnlyForEffectiveAudioSources() {
        assertFalse(AudioSourcePolicy.needsAudioPermission(system = true, microphone = false, sdkInt = 28))
        assertTrue(AudioSourcePolicy.needsAudioPermission(system = true, microphone = false, sdkInt = 29))
        assertTrue(AudioSourcePolicy.needsAudioPermission(system = false, microphone = true, sdkInt = 26))
        assertFalse(AudioSourcePolicy.needsAudioPermission(system = false, microphone = false, sdkInt = 34))
    }

    @Test
    fun legacyAudioModeMigratesToIndependentSwitches() {
        assertEquals(AudioSelection(true, false), AudioSourcePolicy.fromLegacy(AudioSourceMode.SYSTEM))
        assertEquals(AudioSelection(false, true), AudioSourcePolicy.fromLegacy(AudioSourceMode.MICROPHONE))
        assertEquals(AudioSelection(false, false), AudioSourcePolicy.fromLegacy(AudioSourceMode.NONE))
        assertEquals(AudioSelection(false, false), AudioSourcePolicy.fromLegacy(null))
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
                systemAudio = true,
                microphone = false,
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
                systemAudio = false,
                microphone = false,
            ),
            1080, 2400, 440, sdkInt = 29,
        )
        assertEquals(RecordingConfig(480, 1068, 24, 4_000_000, false, false, 440), low)

        val high = RecordingConfigResolver.resolve(
            RecordingSettings(
                resolution = ResolutionPreset.P720,
                frameRate = FrameRatePreset.F60,
                bitrate = BitratePreset.HIGH,
                systemAudio = true,
                microphone = true,
            ),
            2400, 1080, 320, sdkInt = 26,
        )
        assertEquals(RecordingConfig(1600, 720, 60, 16_000_000, false, true, 320), high)
    }

    @Test
    fun toggleFlagsDoNotAffectConfig() {
        val base = RecordingConfigResolver.resolve(RecordingSettings(), 1080, 2400, 420, 34)
        val tweaked = RecordingConfigResolver.resolve(
            RecordingSettings(
                countdown = CountdownPreset.TEN,
                projectionGuideDismissed = true,
                screenOffPause = false,
                floatingControls = false,
            ),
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
