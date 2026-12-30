package com.zenkit.screenrecorder.data

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import com.zenkit.screenrecorder.domain.recording.VideoEncoderCapability

/**
 * 读取当前 H.264 编码器的能力范围，并用 [MediaCodecInfo.VideoCapabilities.areSizeAndRateSupported]
 * 校验候选规格；任何异常或字段缺失都返回 null，退化为不做预检（保持旧行为）。
 */
class AndroidVideoEncoderCapability private constructor(
    private val capabilities: MediaCodecInfo.VideoCapabilities,
    val capability: VideoEncoderCapability,
) {
    fun isSizeAndRateSupported(width: Int, height: Int, frameRate: Int): Boolean = runCatching {
        capabilities.areSizeAndRateSupported(width, height, frameRate.toDouble())
    }.getOrDefault(true)

    companion object {
        private const val MIME_VIDEO = MediaFormat.MIMETYPE_VIDEO_AVC

        fun fromCodec(codec: MediaCodec): AndroidVideoEncoderCapability? = runCatching {
            val info = codec.codecInfo ?: return null
            val videoCaps = info.getCapabilitiesForType(MIME_VIDEO).videoCapabilities ?: return null
            val widths = videoCaps.supportedWidths ?: return null
            val heights = videoCaps.supportedHeights ?: return null
            val frameRates = videoCaps.supportedFrameRates ?: return null
            val bitrates = videoCaps.bitrateRange ?: return null
            val capability = VideoEncoderCapability(
                maxWidth = widths.upper,
                maxHeight = heights.upper,
                widthAlignment = videoCaps.widthAlignment,
                heightAlignment = videoCaps.heightAlignment,
                minFrameRate = frameRates.lower.toInt().coerceAtLeast(1),
                maxFrameRate = frameRates.upper.toInt().coerceAtLeast(1),
                minBitrateBps = bitrates.lower,
                maxBitrateBps = bitrates.upper,
            )
            AndroidVideoEncoderCapability(videoCaps, capability)
        }.getOrNull()
    }
}
