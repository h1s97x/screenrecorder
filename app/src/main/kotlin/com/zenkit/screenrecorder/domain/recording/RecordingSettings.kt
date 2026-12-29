package com.zenkit.screenrecorder.domain.recording

/** 用户可调的录制参数。 */
data class RecordingSettings(
    val resolution: ResolutionPreset = ResolutionPreset.P1080,
    val frameRate: FrameRatePreset = FrameRatePreset.F30,
    val bitrate: BitratePreset = BitratePreset.STANDARD,
    val audioMode: AudioSourceMode = AudioSourceMode.SYSTEM,
    val countdown: CountdownPreset = CountdownPreset.THREE,
    val projectionGuideDismissed: Boolean = false,
)

/** 偏好持久化的键值编解码，和具体的存储实现解耦以便单测。 */
object RecordingSettingsCodec {
    const val KEY_RESOLUTION = "resolution"
    const val KEY_FRAME_RATE = "frame_rate"
    const val KEY_BITRATE = "bitrate"
    const val KEY_AUDIO_MODE = "audio_mode"
    const val KEY_COUNTDOWN = "countdown_seconds"
    const val KEY_PROJECTION_GUIDE_DISMISSED = "projection_guide_dismissed"

    fun encode(settings: RecordingSettings): Map<String, String> = mapOf(
        KEY_RESOLUTION to settings.resolution.key,
        KEY_FRAME_RATE to settings.frameRate.key,
        KEY_BITRATE to settings.bitrate.key,
        KEY_AUDIO_MODE to settings.audioMode.key,
        KEY_COUNTDOWN to settings.countdown.key,
        KEY_PROJECTION_GUIDE_DISMISSED to settings.projectionGuideDismissed.toString(),
    )

    /** 缺失或非法的值回落到默认档位，避免旧版本遗留数据导致崩溃。 */
    fun decode(read: (String) -> String?): RecordingSettings {
        val defaults = RecordingSettings()
        return RecordingSettings(
            resolution = ResolutionPreset.fromKey(read(KEY_RESOLUTION)) ?: defaults.resolution,
            frameRate = FrameRatePreset.fromKey(read(KEY_FRAME_RATE)) ?: defaults.frameRate,
            bitrate = BitratePreset.fromKey(read(KEY_BITRATE)) ?: defaults.bitrate,
            audioMode = AudioSourceMode.fromKey(read(KEY_AUDIO_MODE)) ?: defaults.audioMode,
            countdown = CountdownPreset.fromKey(read(KEY_COUNTDOWN)) ?: defaults.countdown,
            projectionGuideDismissed = read(KEY_PROJECTION_GUIDE_DISMISSED)?.toBooleanStrictOrNull() ?: false,
        )
    }
}

interface RecordingSettingsRepository {
    fun load(): RecordingSettings
    fun save(settings: RecordingSettings)
}
