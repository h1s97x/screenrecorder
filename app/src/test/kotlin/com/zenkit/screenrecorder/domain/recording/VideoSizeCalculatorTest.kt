package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class VideoSizeCalculatorTest {

    @Test
    fun nativeKeepsScreenSize() {
        assertEquals(VideoSize(1080, 2400), VideoSizeCalculator.resolve(1080, 2400, ResolutionPreset.NATIVE))
    }

    @Test
    fun portrait1080pKeepsFullResolution() {
        assertEquals(VideoSize(1080, 2400), VideoSizeCalculator.resolve(1080, 2400, ResolutionPreset.P1080))
    }

    @Test
    fun landscape720pScalesByShortEdge() {
        assertEquals(VideoSize(1600, 720), VideoSizeCalculator.resolve(2400, 1080, ResolutionPreset.P720))
    }

    @Test
    fun portrait480pScalesByShortEdgeAndAlignsEven() {
        // 2400 * 480 / 1080 = 1066.67 → 1067 → 向上对齐偶数 1068
        assertEquals(VideoSize(480, 1068), VideoSizeCalculator.resolve(1080, 2400, ResolutionPreset.P480))
    }

    @Test
    fun doesNotUpscaleSmallScreens() {
        assertEquals(VideoSize(720, 1600), VideoSizeCalculator.resolve(720, 1600, ResolutionPreset.P1080))
        assertEquals(VideoSize(480, 1000), VideoSizeCalculator.resolve(480, 1000, ResolutionPreset.P480))
    }

    @Test
    fun oddScaledEdgeIsAlignedToEven() {
        // 1777 * 720 / 1000 = 1279.44 → 1279 → 1280
        assertEquals(VideoSize(720, 1280), VideoSizeCalculator.resolve(1000, 1777, ResolutionPreset.P720))
    }

    @Test
    fun rejectsNonPositiveScreenSize() {
        assertFailsWith<IllegalArgumentException> {
            VideoSizeCalculator.resolve(0, 2400, ResolutionPreset.P720)
        }
        assertFailsWith<IllegalArgumentException> {
            VideoSizeCalculator.resolve(1080, -1, ResolutionPreset.P720)
        }
    }

    @Test
    fun squareScreenScalesBothEdges() {
        assertEquals(VideoSize(720, 720), VideoSizeCalculator.resolve(1080, 1080, ResolutionPreset.P720))
        assertEquals(VideoSize(480, 480), VideoSizeCalculator.resolve(1000, 1000, ResolutionPreset.P480))
    }

    @Test
    fun exactPresetShortEdgeIsKept() {
        assertEquals(VideoSize(1080, 1920), VideoSizeCalculator.resolve(1080, 1920, ResolutionPreset.P1080))
        assertEquals(VideoSize(720, 1280), VideoSizeCalculator.resolve(720, 1280, ResolutionPreset.P720))
        assertEquals(VideoSize(480, 854), VideoSizeCalculator.resolve(480, 854, ResolutionPreset.P480))
    }

    @Test
    fun landscape480pScalesByShortEdgeAndAlignsEven() {
        assertEquals(VideoSize(1068, 480), VideoSizeCalculator.resolve(2400, 1080, ResolutionPreset.P480))
    }

    @Test
    fun ultrawideLandscapeScalesByShortEdge() {
        assertEquals(VideoSize(1600, 720), VideoSizeCalculator.resolve(3200, 1440, ResolutionPreset.P720))
    }

    @Test
    fun nativeOddSizeIsAlignedToEven() {
        assertEquals(VideoSize(1082, 2402), VideoSizeCalculator.resolve(1081, 2401, ResolutionPreset.NATIVE))
        assertEquals(VideoSize(2, 2), VideoSizeCalculator.resolve(1, 1, ResolutionPreset.NATIVE))
    }

    @Test
    fun tinyScreensNeverDropBelowTwoPixels() {
        assertEquals(VideoSize(2, 2), VideoSizeCalculator.resolve(1, 1, ResolutionPreset.P720))
        assertEquals(VideoSize(2, 4), VideoSizeCalculator.resolve(1, 3, ResolutionPreset.P480))
    }

    @Test
    fun presetShortEdgeTable() {
        assertEquals(null, ResolutionPreset.NATIVE.shortEdge)
        assertEquals(1080, ResolutionPreset.P1080.shortEdge)
        assertEquals(720, ResolutionPreset.P720.shortEdge)
        assertEquals(480, ResolutionPreset.P480.shortEdge)
    }
}
