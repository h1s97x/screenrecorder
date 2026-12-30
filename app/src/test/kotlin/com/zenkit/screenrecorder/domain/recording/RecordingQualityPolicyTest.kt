package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class RecordingQualityPolicyTest {

    private val base = RecordingConfig(
        width = 720,
        height = 1600,
        frameRate = 30,
        bitrateBps = 8_000_000,
        systemAudio = true,
        microphone = false,
        densityDpi = 420,
        micNoiseSuppression = true,
    )

    @Test
    fun unchangedSelectionReturnsNull() {
        val next = RecordingQualityPolicy.targetConfig(
            current = base,
            selection = RecordingQuality(ResolutionPreset.P720, 30, 8_000_000),
            sourceWidth = 1080,
            sourceHeight = 2400,
        )
        assertNull(next)
    }

    @Test
    fun resolutionChangeRescalesFromSourceDimensions() {
        val next = assertNotNull(
            RecordingQualityPolicy.targetConfig(
                current = base,
                selection = RecordingQuality(ResolutionPreset.P480, 30, 8_000_000),
                sourceWidth = 1080,
                sourceHeight = 2400,
            ),
        )
        assertEquals(480, next.width)
        assertEquals(1068, next.height)
        assertEquals(30, next.frameRate)
        assertEquals(8_000_000, next.bitrateBps)
        assertEquals(true, next.systemAudio)
        assertEquals(false, next.microphone)
        assertEquals(420, next.densityDpi)
        assertEquals(true, next.micNoiseSuppression)
    }

    @Test
    fun resolutionChangeUsesSourceSoItCanScaleBackUp() {
        val low = base.copy(width = 480, height = 1068)
        val next = assertNotNull(
            RecordingQualityPolicy.targetConfig(
                current = low,
                selection = RecordingQuality(ResolutionPreset.P1080, 30, 8_000_000),
                sourceWidth = 1080,
                sourceHeight = 2400,
            ),
        )
        assertEquals(1080, next.width)
        assertEquals(2400, next.height)
    }

    @Test
    fun frameRateOnlyChangeKeepsSizeAndBitrate() {
        val next = assertNotNull(
            RecordingQualityPolicy.targetConfig(
                current = base,
                selection = RecordingQuality(ResolutionPreset.P720, 60, 8_000_000),
                sourceWidth = 1080,
                sourceHeight = 2400,
            ),
        )
        assertEquals(720, next.width)
        assertEquals(1600, next.height)
        assertEquals(60, next.frameRate)
        assertEquals(8_000_000, next.bitrateBps)
    }

    @Test
    fun bitrateOnlyChangeKeepsSizeAndFrameRate() {
        val next = assertNotNull(
            RecordingQualityPolicy.targetConfig(
                current = base,
                selection = RecordingQuality(ResolutionPreset.P720, 30, 16_000_000),
                sourceWidth = 1080,
                sourceHeight = 2400,
            ),
        )
        assertEquals(720, next.width)
        assertEquals(1600, next.height)
        assertEquals(30, next.frameRate)
        assertEquals(16_000_000, next.bitrateBps)
    }

    @Test
    fun combinedChangesApplyTogether() {
        val next = assertNotNull(
            RecordingQualityPolicy.targetConfig(
                current = base,
                selection = RecordingQuality(ResolutionPreset.P1080, 24, 4_000_000),
                sourceWidth = 1080,
                sourceHeight = 2400,
            ),
        )
        assertEquals(1080, next.width)
        assertEquals(2400, next.height)
        assertEquals(24, next.frameRate)
        assertEquals(4_000_000, next.bitrateBps)
    }

    @Test
    fun rebuildingOrStoppingReturnsNull() {
        assertNull(
            RecordingQualityPolicy.targetConfig(
                current = base,
                selection = RecordingQuality(ResolutionPreset.P480, 24, 4_000_000),
                sourceWidth = 1080,
                sourceHeight = 2400,
                rebuilding = true,
            ),
        )
        assertNull(
            RecordingQualityPolicy.targetConfig(
                current = base,
                selection = RecordingQuality(ResolutionPreset.P480, 24, 4_000_000),
                sourceWidth = 1080,
                sourceHeight = 2400,
                stopping = true,
            ),
        )
    }

    @Test
    fun invalidFrameRateOrBitrateReturnsNull() {
        assertNull(
            RecordingQualityPolicy.targetConfig(
                current = base,
                selection = RecordingQuality(ResolutionPreset.P720, 0, 8_000_000),
                sourceWidth = 1080,
                sourceHeight = 2400,
            ),
        )
        assertNull(
            RecordingQualityPolicy.targetConfig(
                current = base,
                selection = RecordingQuality(ResolutionPreset.P720, 30, -1),
                sourceWidth = 1080,
                sourceHeight = 2400,
            ),
        )
    }

    @Test
    fun invalidSourceFallsBackToCurrentSize() {
        val next = assertNotNull(
            RecordingQualityPolicy.targetConfig(
                current = base,
                selection = RecordingQuality(ResolutionPreset.P480, 30, 16_000_000),
                sourceWidth = 0,
                sourceHeight = 0,
            ),
        )
        assertEquals(720, next.width)
        assertEquals(1600, next.height)
        assertEquals(16_000_000, next.bitrateBps)
    }

    @Test
    fun sameValuesWithInvalidSourceReturnNull() {
        val next = RecordingQualityPolicy.targetConfig(
            current = base,
            selection = RecordingQuality(ResolutionPreset.P480, 30, 8_000_000),
            sourceWidth = 0,
            sourceHeight = 0,
        )
        assertNull(next)
    }
}
