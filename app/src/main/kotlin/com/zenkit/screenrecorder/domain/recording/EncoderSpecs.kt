package com.zenkit.screenrecorder.domain.recording

/** 视频编码器（MediaCodec H.264）需要的参数规格，和 Android API 解耦以便单测。 */
data class VideoEncoderSpec(
    val width: Int,
    val height: Int,
    val frameRate: Int,
    val bitrateBps: Int,
    val iFrameIntervalSeconds: Int,
)

/** 音频编码器（MediaCodec AAC）与 PCM 读取需要的参数规格。 */
data class AudioEncoderSpec(
    val sampleRate: Int,
    val channels: Int,
    val bitrateBps: Int,
    val maxInputSizeBytes: Int,
)

/** 把 [RecordingConfig] 映射为编码器参数规格，保证画质档位真实传递到 MediaCodec 配置。 */
object EncoderSpecs {
    const val VIDEO_I_FRAME_INTERVAL_SECONDS = 1
    const val AUDIO_SAMPLE_RATE = 48_000
    const val PCM_CHUNK_BYTES = 4_096

    fun video(config: RecordingConfig): VideoEncoderSpec {
        require(config.width > 0 && config.height > 0) { "video size must be positive" }
        require(config.width % 2 == 0 && config.height % 2 == 0) { "video size must be even" }
        require(config.frameRate > 0) { "frame rate must be positive" }
        require(config.bitrateBps > 0) { "bitrate must be positive" }
        return VideoEncoderSpec(
            width = config.width,
            height = config.height,
            frameRate = config.frameRate,
            bitrateBps = config.bitrateBps,
            iFrameIntervalSeconds = VIDEO_I_FRAME_INTERVAL_SECONDS,
        )
    }

    /** 未请求声音时返回 null；系统内录为双声道，麦克风为单声道。 */
    fun audio(audioMode: AudioSourceMode): AudioEncoderSpec? {
        val channels = when (audioMode) {
            AudioSourceMode.SYSTEM -> 2
            AudioSourceMode.MICROPHONE -> 1
            AudioSourceMode.NONE -> return null
        }
        return AudioEncoderSpec(
            sampleRate = AUDIO_SAMPLE_RATE,
            channels = channels,
            bitrateBps = RecordingFormatter.AUDIO_BITRATE_BPS,
            maxInputSizeBytes = PCM_CHUNK_BYTES,
        )
    }
}
