package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals

class MicrophoneEffectPolicyTest {

    @Test
    fun disabledSettingEnablesNothing() {
        assertEquals(
            MicrophoneEffectPlan(echoCanceler = false, noiseSuppressor = false),
            MicrophoneEffectPolicy.plan(
                enabled = false,
                sessionValid = true,
                echoCancelerAvailable = true,
                noiseSuppressorAvailable = true,
            ),
        )
    }

    @Test
    fun invalidSessionEnablesNothing() {
        assertEquals(
            MicrophoneEffectPlan(echoCanceler = false, noiseSuppressor = false),
            MicrophoneEffectPolicy.plan(
                enabled = true,
                sessionValid = false,
                echoCancelerAvailable = true,
                noiseSuppressorAvailable = true,
            ),
        )
    }

    @Test
    fun bothEffectsEnabledWhenBothAvailable() {
        assertEquals(
            MicrophoneEffectPlan(echoCanceler = true, noiseSuppressor = true),
            MicrophoneEffectPolicy.plan(
                enabled = true,
                sessionValid = true,
                echoCancelerAvailable = true,
                noiseSuppressorAvailable = true,
            ),
        )
    }

    @Test
    fun onlyAvailableEffectIsEnabled() {
        assertEquals(
            MicrophoneEffectPlan(echoCanceler = false, noiseSuppressor = true),
            MicrophoneEffectPolicy.plan(
                enabled = true,
                sessionValid = true,
                echoCancelerAvailable = false,
                noiseSuppressorAvailable = true,
            ),
        )
        assertEquals(
            MicrophoneEffectPlan(echoCanceler = true, noiseSuppressor = false),
            MicrophoneEffectPolicy.plan(
                enabled = true,
                sessionValid = true,
                echoCancelerAvailable = true,
                noiseSuppressorAvailable = false,
            ),
        )
    }

    @Test
    fun noAvailableEffectEnablesNothing() {
        assertEquals(
            MicrophoneEffectPlan(echoCanceler = false, noiseSuppressor = false),
            MicrophoneEffectPolicy.plan(
                enabled = true,
                sessionValid = true,
                echoCancelerAvailable = false,
                noiseSuppressorAvailable = false,
            ),
        )
    }
}
