package com.zenkit.screenrecorder.domain.recording

import kotlin.math.floor
import kotlin.math.min

/** 设备 H.264 编码器对外声明的能力范围（由 MediaCodec VideoCapabilities 映射，便于纯 JVM 单测）。 */
data class VideoEncoderCapability(
    val maxWidth: Int,
    val maxHeight: Int,
    val widthAlignment: Int,
    val heightAlignment: Int,
    val minFrameRate: Int,
    val maxFrameRate: Int,
    val minBitrateBps: Int,
    val maxBitrateBps: Int,
)

/** 预检时对请求画质做过的调整项，用于在保存结果里提醒用户。 */
enum class VideoAdjustment { SIZE, FRAME_RATE, BITRATE }

/** 预检结果：最终交给 MediaCodec 的规格，以及相对请求画质做过的调整。 */
data class EncoderFitResult(
    val spec: VideoEncoderSpec,
    val adjustments: Set<VideoAdjustment> = emptySet(),
) {
    val adjusted: Boolean get() = adjustments.isNotEmpty()
}

/**
 * 视频编码器能力预检：在 configure 之前把请求画质收敛到编码器支持的范围，
 * 避免高分辨率 / 高帧率 / 高码率组合直接启动失败。
 */
object EncoderCapabilityPolicy {
    private const val MAX_ATTEMPTS = 40
    private const val SHRINK_FACTOR = 0.75

    /**
     * 先按最大宽高与对齐要求等比缩小，再限制帧率与码率；
     * 若 [isSupported]（对应 VideoCapabilities.areSizeAndRateSupported）判定仍不支持，
     * 依次降低帧率、缩小尺寸，直到被支持或到达下限。
     * [capability] 为 null（设备未提供能力信息）时原样返回请求规格。
     */
    fun fit(
        requested: VideoEncoderSpec,
        capability: VideoEncoderCapability?,
        isSupported: (width: Int, height: Int, frameRate: Int) -> Boolean = { _, _, _ -> true },
    ): EncoderFitResult {
        if (capability == null) return EncoderFitResult(requested)

        val widthAlign = evenAlignment(capability.widthAlignment)
        val heightAlign = evenAlignment(capability.heightAlignment)
        val minFps = capability.minFrameRate.coerceAtLeast(1)
        val maxFps = capability.maxFrameRate.coerceAtLeast(minFps)
        val minBitrate = capability.minBitrateBps.coerceAtLeast(1)
        val maxBitrate = capability.maxBitrateBps.coerceAtLeast(minBitrate)
        val bitrate = requested.bitrateBps.coerceIn(minBitrate, maxBitrate)

        val withinLimits = requested.frameRate in minFps..maxFps &&
            requested.width <= capability.maxWidth && requested.height <= capability.maxHeight
        if (withinLimits && isSupported(requested.width, requested.height, requested.frameRate)) {
            // 请求规格本身被编码器接受：只收敛码率，不做尺寸 / 帧率调整
            val adjustments = if (bitrate != requested.bitrateBps) setOf(VideoAdjustment.BITRATE) else emptySet()
            return EncoderFitResult(requested.copy(bitrateBps = bitrate), adjustments)
        }

        var width = requested.width
        var height = requested.height
        if (capability.maxWidth > 0 && capability.maxHeight > 0) {
            val scale = min(1.0, min(capability.maxWidth.toDouble() / width, capability.maxHeight.toDouble() / height))
            width = alignDown(width * scale, widthAlign)
            height = alignDown(height * scale, heightAlign)
        }
        var frameRate = requested.frameRate.coerceIn(minFps, maxFps)

        var attempts = 0
        while (attempts < MAX_ATTEMPTS && !isSupported(width, height, frameRate)) {
            attempts++
            val lowerFps = lowerFrameRate(frameRate, minFps)
            if (lowerFps < frameRate) {
                frameRate = lowerFps
            } else {
                val nextWidth = alignDown(width * SHRINK_FACTOR, widthAlign)
                val nextHeight = alignDown(height * SHRINK_FACTOR, heightAlign)
                if (nextWidth == width && nextHeight == height) break
                width = nextWidth
                height = nextHeight
                frameRate = requested.frameRate.coerceIn(minFps, maxFps)
            }
        }

        val adjustments = buildSet {
            if (width != requested.width || height != requested.height) add(VideoAdjustment.SIZE)
            if (frameRate != requested.frameRate) add(VideoAdjustment.FRAME_RATE)
            if (bitrate != requested.bitrateBps) add(VideoAdjustment.BITRATE)
        }
        return EncoderFitResult(
            spec = requested.copy(width = width, height = height, frameRate = frameRate, bitrateBps = bitrate),
            adjustments = adjustments,
        )
    }

    /** 帧率逐档下调：60 → 30 → 24 → 15 → minFps；到下限后返回原值表示需要缩小尺寸。 */
    private fun lowerFrameRate(current: Int, minFps: Int): Int {
        val next = when {
            current > 30 -> 30
            current > 24 -> 24
            current > 15 -> 15
            else -> minFps
        }
        return if (next < current) next.coerceAtLeast(minFps) else minFps.coerceAtMost(current)
    }

    /** 对齐值至少为 2（H.264 要求偶数宽高）；非 2 倍数时取 2 倍保证偶数。 */
    private fun evenAlignment(raw: Int): Int = when {
        raw <= 0 -> 2
        raw % 2 == 0 -> raw
        else -> raw * 2
    }

    private fun alignDown(value: Double, alignment: Int): Int {
        val raw = floor(value).toInt()
        return ((raw / alignment) * alignment).coerceAtLeast(alignment)
    }
}
