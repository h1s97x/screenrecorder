package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VideoEncoderCapabilityTest {

    private val generous = VideoEncoderCapability(
        maxWidth = 3840,
        maxHeight = 3840,
        widthAlignment = 2,
        heightAlignment = 2,
        minFrameRate = 15,
        maxFrameRate = 60,
        minBitrateBps = 1_000_000,
        maxBitrateBps = 100_000_000,
    )

    private val spec = VideoEncoderSpec(
        width = 1080,
        height = 2400,
        frameRate = 30,
        bitrateBps = 8_000_000,
        iFrameIntervalSeconds = 1,
    )

    @Test
    fun missingCapabilityKeepsRequestedSpecUnchanged() {
        val result = EncoderCapabilityPolicy.fit(spec, null)
        assertEquals(spec, result.spec)
        assertFalse(result.adjusted)
        assertTrue(result.adjustments.isEmpty())
    }

    @Test
    fun supportedSpecIsKeptUnchanged() {
        val result = EncoderCapabilityPolicy.fit(spec, generous)
        assertEquals(spec, result.spec)
        assertFalse(result.adjusted)
    }

    @Test
    fun excessiveFrameRateIsClampedAndFlagged() {
        val result = EncoderCapabilityPolicy.fit(spec.copy(frameRate = 90), generous)
        assertEquals(60, result.spec.frameRate)
        assertEquals(setOf(VideoAdjustment.FRAME_RATE), result.adjustments)
    }

    @Test
    fun bitrateIsClampedIntoSupportedRangeAndFlagged() {
        val high = EncoderCapabilityPolicy.fit(spec.copy(bitrateBps = 200_000_000), generous)
        assertEquals(100_000_000, high.spec.bitrateBps)
        assertEquals(setOf(VideoAdjustment.BITRATE), high.adjustments)

        val low = EncoderCapabilityPolicy.fit(spec.copy(bitrateBps = 100_000), generous)
        assertEquals(1_000_000, low.spec.bitrateBps)
        assertEquals(setOf(VideoAdjustment.BITRATE), low.adjustments)
    }

    @Test
    fun oversizedRequestIsScaledDownProportionallyWithAlignment() {
        val capability = generous.copy(maxWidth = 1920, maxHeight = 1080, widthAlignment = 16, heightAlignment = 16)
        val result = EncoderCapabilityPolicy.fit(spec, capability)
        // 缩放系数 = min(1920/1080, 1080/2400) = 0.45 → 486x1080 → 对齐到 16 → 480x1072
        assertEquals(480, result.spec.width)
        assertEquals(1072, result.spec.height)
        assertEquals(setOf(VideoAdjustment.SIZE), result.adjustments)
        assertEquals(spec.frameRate, result.spec.frameRate)
        assertEquals(spec.bitrateBps, result.spec.bitrateBps)
    }

    @Test
    fun unsupportedRateAtHighResolutionLowersFrameRateFirst() {
        val requested = VideoEncoderSpec(3840, 2160, 60, 16_000_000, 1)
        val result = EncoderCapabilityPolicy.fit(requested, generous) { _, _, fps -> fps <= 30 }
        assertEquals(3840, result.spec.width)
        assertEquals(2160, result.spec.height)
        assertEquals(30, result.spec.frameRate)
        assertEquals(setOf(VideoAdjustment.FRAME_RATE), result.adjustments)
    }

    @Test
    fun unsupportedSizeShrinksUntilAccepted() {
        val requested = VideoEncoderSpec(3840, 2160, 30, 8_000_000, 1)
        val result = EncoderCapabilityPolicy.fit(requested, generous) { width, height, _ ->
            (width.toLong() * height) <= 2_400_000L
        }
        assertTrue(result.spec.width.toLong() * result.spec.height <= 2_400_000L)
        assertEquals(1620, result.spec.width)
        assertEquals(910, result.spec.height)
        assertEquals(30, result.spec.frameRate)
        assertEquals(setOf(VideoAdjustment.SIZE), result.adjustments)
    }

    @Test
    fun alreadySupportedRequestSkipsPredicateAdjustments() {
        val result = EncoderCapabilityPolicy.fit(spec, generous) { _, _, _ -> true }
        assertEquals(spec, result.spec)
        assertTrue(result.adjustments.isEmpty())
    }
}
