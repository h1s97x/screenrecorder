package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecordingRotationTest {

    private val config = RecordingConfig(
        width = 1080,
        height = 2400,
        frameRate = 30,
        bitrateBps = 8_000_000,
        systemAudio = true,
        microphone = true,
        densityDpi = 420,
    )

    @Test
    fun portraitRecordingOnLandscapeScreenIsFlip() {
        assertTrue(RecordingRotation.isOrientationFlip(1080, 2400, 2400, 1080))
    }

    @Test
    fun landscapeRecordingOnPortraitScreenIsFlip() {
        assertTrue(RecordingRotation.isOrientationFlip(2400, 1080, 1080, 2400))
    }

    @Test
    fun sameOrientationIsNotFlip() {
        assertFalse(RecordingRotation.isOrientationFlip(1080, 2400, 1080, 2400))
        assertFalse(RecordingRotation.isOrientationFlip(2400, 1080, 2400, 1080))
    }

    @Test
    fun scaledResolutionStillDetectsFlip() {
        assertFalse(RecordingRotation.isOrientationFlip(720, 1600, 1080, 2400))
        assertTrue(RecordingRotation.isOrientationFlip(720, 1600, 2400, 1080))
    }

    @Test
    fun squareRecordingOrScreenIsIgnored() {
        assertFalse(RecordingRotation.isOrientationFlip(1080, 1080, 2400, 1080))
        assertFalse(RecordingRotation.isOrientationFlip(1080, 2400, 1080, 1080))
    }

    @Test
    fun nonPositiveSizesAreIgnored() {
        assertFalse(RecordingRotation.isOrientationFlip(0, 2400, 1080, 2400))
        assertFalse(RecordingRotation.isOrientationFlip(1080, -1, 1080, 2400))
        assertFalse(RecordingRotation.isOrientationFlip(1080, 2400, 0, 2400))
        assertFalse(RecordingRotation.isOrientationFlip(1080, 2400, 1080, 0))
    }

    @Test
    fun rotateSwapsWidthAndHeightAndKeepsOtherFields() {
        val rotated = RecordingRotation.rotate(config)
        assertEquals(config.height, rotated.width)
        assertEquals(config.width, rotated.height)
        assertEquals(config.frameRate, rotated.frameRate)
        assertEquals(config.bitrateBps, rotated.bitrateBps)
        assertEquals(config.systemAudio, rotated.systemAudio)
        assertEquals(config.microphone, rotated.microphone)
        assertEquals(config.densityDpi, rotated.densityDpi)
    }

    @Test
    fun rotateTwiceIsIdentityAndClearsFlip() {
        val rotated = RecordingRotation.rotate(config)
        assertFalse(RecordingRotation.isOrientationFlip(rotated.width, rotated.height, 2400, 1080))
        assertEquals(config, RecordingRotation.rotate(rotated))
    }
}
