package com.zenkit.screenrecorder.domain.recording

import kotlin.math.roundToInt

/** 分辨率档位：按屏幕短边缩放，避免竖屏 1080P 被误解成横向长边。 */
enum class ResolutionPreset(val key: String, val shortEdge: Int?) {
    NATIVE("native", null),
    P1080("1080p", 1080),
    P720("720p", 720),
    P480("480p", 480);

    companion object {
        fun fromKey(key: String?): ResolutionPreset? = entries.firstOrNull { it.key == key }
    }
}

enum class FrameRatePreset(val key: String, val fps: Int) {
    F24("24", 24),
    F30("30", 30),
    F60("60", 60);

    companion object {
        fun fromKey(key: String?): FrameRatePreset? = entries.firstOrNull { it.key == key }
    }
}

enum class BitratePreset(val key: String, val bps: Int) {
    LOW("low", 4_000_000),
    STANDARD("standard", 8_000_000),
    HIGH("high", 16_000_000);

    companion object {
        fun fromKey(key: String?): BitratePreset? = entries.firstOrNull { it.key == key }
    }
}

/** 旧版本单一「声音来源」设置值，仅用于读取历史持久化数据并迁移为系统声音 / 麦克风两个独立开关。 */
enum class AudioSourceMode(val key: String) {
    SYSTEM("system"),
    MICROPHONE("microphone"),
    NONE("none");

    companion object {
        fun fromKey(key: String?): AudioSourceMode? = entries.firstOrNull { it.key == key }
    }
}

/** 开始录屏前的倒计时时长档位；[OFF] 表示投屏授权通过后立即开始录制。 */
enum class CountdownPreset(val key: String, val seconds: Int) {
    OFF("0", 0),
    THREE("3", 3),
    FIVE("5", 5),
    TEN("10", 10);

    val durationMs: Long get() = seconds * 1_000L

    /** 是否需要显示倒计时遮罩（0 秒档位直接启动录制服务）。 */
    val usesCountdown: Boolean get() = seconds > 0

    companion object {
        fun fromKey(key: String?): CountdownPreset? = entries.firstOrNull { it.key == key }
    }
}

data class VideoSize(val width: Int, val height: Int)

object VideoSizeCalculator {
    /** 按短边档位等比缩放（不放大），宽高都对齐到偶数以满足 H.264 编码器要求。 */
    fun resolve(screenWidth: Int, screenHeight: Int, preset: ResolutionPreset): VideoSize {
        require(screenWidth > 0 && screenHeight > 0) { "screen size must be positive" }
        val shortEdge = minOf(screenWidth, screenHeight)
        val target = preset.shortEdge
        val scale = if (target == null || shortEdge <= target) 1.0 else target.toDouble() / shortEdge
        return VideoSize(
            width = alignEven(screenWidth * scale),
            height = alignEven(screenHeight * scale),
        )
    }

    private fun alignEven(value: Double): Int {
        val rounded = value.roundToInt().coerceAtLeast(2)
        return if (rounded % 2 == 0) rounded else rounded + 1
    }
}

/** 系统声音与麦克风是两个独立开关，可同时开启；系统声音需要 Android 10+（AudioPlaybackCapture）。 */
data class AudioSelection(
    val system: Boolean,
    val microphone: Boolean,
) {
    val hasAudio: Boolean get() = system || microphone
}

object AudioSourcePolicy {
    const val SYSTEM_MIN_SDK = 29

    /** AudioPlaybackCapture 从 Android 10（API 29）开始提供。 */
    fun isSystemSupported(sdkInt: Int): Boolean = sdkInt >= SYSTEM_MIN_SDK

    /** 低版本系统上系统声音开关降级为关闭，麦克风开关不受影响，不会偷偷改用其他声源。 */
    fun effective(system: Boolean, microphone: Boolean, sdkInt: Int): AudioSelection =
        AudioSelection(system = system && isSystemSupported(sdkInt), microphone = microphone)

    fun needsAudioPermission(system: Boolean, microphone: Boolean, sdkInt: Int): Boolean =
        effective(system, microphone, sdkInt).hasAudio

    /** 旧版单一声音来源到双开关的迁移映射。 */
    fun fromLegacy(mode: AudioSourceMode?): AudioSelection = when (mode) {
        AudioSourceMode.SYSTEM -> AudioSelection(system = true, microphone = false)
        AudioSourceMode.MICROPHONE -> AudioSelection(system = false, microphone = true)
        AudioSourceMode.NONE, null -> AudioSelection(system = false, microphone = false)
    }
}

/** 交给编码管线的一次录制参数。 */
data class RecordingConfig(
    val width: Int,
    val height: Int,
    val frameRate: Int,
    val bitrateBps: Int,
    val systemAudio: Boolean,
    val microphone: Boolean,
    val densityDpi: Int,
    val micNoiseSuppression: Boolean = true,
) {
    val hasAudio: Boolean get() = systemAudio || microphone
}

object RecordingConfigResolver {
    fun resolve(
        settings: RecordingSettings,
        screenWidth: Int,
        screenHeight: Int,
        densityDpi: Int,
        sdkInt: Int,
    ): RecordingConfig {
        val size = VideoSizeCalculator.resolve(screenWidth, screenHeight, settings.resolution)
        val audio = AudioSourcePolicy.effective(settings.systemAudio, settings.microphone, sdkInt)
        return RecordingConfig(
            width = size.width,
            height = size.height,
            frameRate = settings.frameRate.fps,
            bitrateBps = settings.bitrate.bps,
            systemAudio = audio.system,
            microphone = audio.microphone,
            densityDpi = densityDpi,
            micNoiseSuppression = settings.micNoiseSuppression,
        )
    }
}
