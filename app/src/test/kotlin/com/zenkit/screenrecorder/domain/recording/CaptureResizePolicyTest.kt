package com.zenkit.screenrecorder.domain.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CaptureResizePolicyTest {

    private val baseConfig = RecordingConfig(
        width = 1080,
        height = 2400,
        frameRate = 30,
        bitrateBps = 8_000_000,
        systemAudio = true,
        microphone = false,
        densityDpi = 420,
    )

    @Test
    fun rebuildingReturnsNull() {
        val result = CaptureResizePolicy.targetConfig(
            current = baseConfig,
            contentWidth = 720,
            contentHeight = 1280,
            resolution = ResolutionPreset.NATIVE,
            rebuilding = true,
        )
        assertNull(result)
    }

    @Test
    fun stoppingReturnsNull() {
        val result = CaptureResizePolicy.targetConfig(
            current = baseConfig,
            contentWidth = 720,
            contentHeight = 1280,
            resolution = ResolutionPreset.NATIVE,
            stopping = true,
        )
        assertNull(result)
    }

    @Test
    fun invalidContentSizeReturnsNull() {
        assertNull(CaptureResizePolicy.targetConfig(baseConfig, 0, 1280, ResolutionPreset.NATIVE))
        assertNull(CaptureResizePolicy.targetConfig(baseConfig, 720, -1, ResolutionPreset.NATIVE))
    }

    @Test
    fun unchangedOutputSizeReturnsNull() {
        // P720 短边 720：1080x2400 -> 720x1600，与当前一致
        val current = baseConfig.copy(width = 720, height = 1600)
        val result = CaptureResizePolicy.targetConfig(current, 1080, 2400, ResolutionPreset.P720)
        assertNull(result)
    }

    @Test
    fun nativePresetFollowsNewContentSizeIncludingPortraitContentOnLandscapeConfig() {
        val landscape = baseConfig.copy(width = 2400, height = 1080)
        val result = CaptureResizePolicy.targetConfig(landscape, 1080, 2400, ResolutionPreset.NATIVE)
        assertEquals(landscape.copy(width = 1080, height = 2400), result)
    }

    @Test
    fun scaledPresetAppliesShortEdgeToNewContentSize() {
        // 800x600 短边 600 > 480：scale = 480/600 = 0.8 -> 640x480
        val result = CaptureResizePolicy.targetConfig(baseConfig, 800, 600, ResolutionPreset.P480)
        assertEquals(baseConfig.copy(width = 640, height = 480), result)
    }

    @Test
    fun nonNativePresetDoesNotUpscaleSmallContent() {
        val result = CaptureResizePolicy.targetConfig(baseConfig, 360, 640, ResolutionPreset.P1080)
        assertEquals(baseConfig.copy(width = 360, height = 640), result)
    }

    @Test
    fun preservesFrameRateBitrateAudioAndDensity() {
        val result = CaptureResizePolicy.targetConfig(
            current = baseConfig.copy(frameRate = 60, bitrateBps = 16_000_000, microphone = true),
            contentWidth = 1080,
            contentHeight = 1920,
            resolution = ResolutionPreset.P1080,
        )
        val expected = baseConfig.copy(
            width = 1080,
            height = 1920,
            frameRate = 60,
            bitrateBps = 16_000_000,
            microphone = true,
        )
        assertEquals(expected, result)
    }
}
