package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class EncoderSpecsTest {

    private fun config(
        width: Int = 1080,
        height: Int = 2400,
        frameRate: Int = 30,
        bitrateBps: Int = 8_000_000,
        systemAudio: Boolean = true,
        microphone: Boolean = false,
    ) = RecordingConfig(
        width = width,
        height = height,
        frameRate = frameRate,
        bitrateBps = bitrateBps,
        systemAudio = systemAudio,
        microphone = microphone,
        densityDpi = 420,
    )

    @Test
    fun videoSpecCopiesSizeFrameRateAndBitrate() {
        val spec = EncoderSpecs.video(config(width = 720, height = 1600, frameRate = 60, bitrateBps = 16_000_000))
        assertEquals(
            VideoEncoderSpec(
                width = 720,
                height = 1600,
                frameRate = 60,
                bitrateBps = 16_000_000,
                iFrameIntervalSeconds = 1,
            ),
            spec,
        )
    }

    @Test
    fun everyResolutionFrameRateBitratePresetReachesEncoderSpec() {
        val settingsList = listOf(
            RecordingSettings(
                resolution = ResolutionPreset.NATIVE,
                frameRate = FrameRatePreset.F24,
                bitrate = BitratePreset.LOW,
                systemAudio = false,
                microphone = false,
            ),
            RecordingSettings(
                resolution = ResolutionPreset.P1080,
                frameRate = FrameRatePreset.F30,
                bitrate = BitratePreset.STANDARD,
                systemAudio = true,
                microphone = false,
            ),
            RecordingSettings(
                resolution = ResolutionPreset.P720,
                frameRate = FrameRatePreset.F60,
                bitrate = BitratePreset.HIGH,
                systemAudio = false,
                microphone = true,
            ),
            RecordingSettings(
                resolution = ResolutionPreset.P480,
                frameRate = FrameRatePreset.F24,
                bitrate = BitratePreset.LOW,
                systemAudio = true,
                microphone = true,
            ),
        )
        settingsList.forEach { settings ->
            val resolved = RecordingConfigResolver.resolve(settings, 1080, 2400, 420, sdkInt = 34)
            val spec = EncoderSpecs.video(resolved)
            assertEquals(resolved.width, spec.width)
            assertEquals(resolved.height, spec.height)
            assertEquals(settings.frameRate.fps, spec.frameRate)
            assertEquals(settings.bitrate.bps, spec.bitrateBps)
            assertEquals(0, spec.width % 2)
            assertEquals(0, spec.height % 2)
        }
    }

    @Test
    fun audioSpecIsSingleStereoAacForAllSourceCombinations() {
        val expected = AudioEncoderSpec(
            sampleRate = 48_000,
            channels = 2,
            bitrateBps = RecordingFormatter.AUDIO_BITRATE_BPS,
            maxInputSizeBytes = EncoderSpecs.PCM_CHUNK_BYTES,
        )
        assertEquals(expected, EncoderSpecs.audio(systemAudio = true, microphone = false))
        assertEquals(expected, EncoderSpecs.audio(systemAudio = false, microphone = true))
        assertEquals(expected, EncoderSpecs.audio(systemAudio = true, microphone = true))
        assertNull(EncoderSpecs.audio(systemAudio = false, microphone = false))
    }

    @Test
    fun videoSpecRejectsOddDimensions() {
        assertFailsWith<IllegalArgumentException> { EncoderSpecs.video(config(width = 1081, height = 2400)) }
        assertFailsWith<IllegalArgumentException> { EncoderSpecs.video(config(width = 1080, height = 2399)) }
    }

    @Test
    fun videoSpecRejectsNonPositiveValues() {
        assertFailsWith<IllegalArgumentException> { EncoderSpecs.video(config(width = 0, height = 2400)) }
        assertFailsWith<IllegalArgumentException> { EncoderSpecs.video(config(width = 1080, height = -2)) }
        assertFailsWith<IllegalArgumentException> { EncoderSpecs.video(config(frameRate = 0)) }
        assertFailsWith<IllegalArgumentException> { EncoderSpecs.video(config(bitrateBps = -1)) }
    }

    @Test
    fun rotatedConfigKeepsEncoderSpecValid() {
        val portrait = config(width = 1080, height = 2400, frameRate = 60, bitrateBps = 16_000_000)
        val rotated = RecordingRotation.rotate(portrait)
        val spec = EncoderSpecs.video(rotated)
        assertEquals(2400, spec.width)
        assertEquals(1080, spec.height)
        assertEquals(60, spec.frameRate)
        assertEquals(16_000_000, spec.bitrateBps)
    }
}
