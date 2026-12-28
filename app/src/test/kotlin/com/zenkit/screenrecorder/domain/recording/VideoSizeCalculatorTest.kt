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
}
