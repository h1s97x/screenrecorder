package com.zenkit.screenrecorder.domain.recording

/** 用户可调的录制参数。 */
data class RecordingSettings(
    val resolution: ResolutionPreset = ResolutionPreset.P1080,
    val frameRate: FrameRatePreset = FrameRatePreset.F30,
    val bitrate: BitratePreset = BitratePreset.STANDARD,
    val systemAudio: Boolean = true,
    val microphone: Boolean = false,
    val countdown: CountdownPreset = CountdownPreset.THREE,
    val projectionGuideDismissed: Boolean = false,
    val screenOffPause: Boolean = true,
    val floatingControls: Boolean = true,
    val micNoiseSuppression: Boolean = true,
    val interruptionPause: Boolean = true,
)

/** 偏好持久化的键值编解码，和具体的存储实现解耦以便单测。 */
object RecordingSettingsCodec {
    const val KEY_RESOLUTION = "resolution"
    const val KEY_FRAME_RATE = "frame_rate"
    const val KEY_BITRATE = "bitrate"
    const val KEY_SYSTEM_AUDIO = "system_audio"
    const val KEY_MICROPHONE = "microphone_audio"
    const val KEY_AUDIO_MODE = "audio_mode"
    const val KEY_COUNTDOWN = "countdown_seconds"
    const val KEY_PROJECTION_GUIDE_DISMISSED = "projection_guide_dismissed"
    const val KEY_SCREEN_OFF_PAUSE = "screen_off_pause"
    const val KEY_FLOATING_CONTROLS = "floating_controls"
    const val KEY_MIC_NOISE_SUPPRESSION = "mic_noise_suppression"
    const val KEY_INTERRUPTION_PAUSE = "interruption_pause"

    fun encode(settings: RecordingSettings): Map<String, String> = mapOf(
        KEY_RESOLUTION to settings.resolution.key,
        KEY_FRAME_RATE to settings.frameRate.key,
        KEY_BITRATE to settings.bitrate.key,
        KEY_SYSTEM_AUDIO to settings.systemAudio.toString(),
        KEY_MICROPHONE to settings.microphone.toString(),
        KEY_COUNTDOWN to settings.countdown.key,
        KEY_PROJECTION_GUIDE_DISMISSED to settings.projectionGuideDismissed.toString(),
        KEY_SCREEN_OFF_PAUSE to settings.screenOffPause.toString(),
        KEY_FLOATING_CONTROLS to settings.floatingControls.toString(),
        KEY_MIC_NOISE_SUPPRESSION to settings.micNoiseSuppression.toString(),
        KEY_INTERRUPTION_PAUSE to settings.interruptionPause.toString(),
    )

    /** 缺失或非法的值回落到默认档位；旧版只有单一 audio_mode 时迁移为两个独立开关。 */
    fun decode(read: (String) -> String?): RecordingSettings {
        val defaults = RecordingSettings()
        val legacyMode = AudioSourceMode.fromKey(read(KEY_AUDIO_MODE))
        val fallbackAudio = if (legacyMode != null) {
            AudioSourcePolicy.fromLegacy(legacyMode)
        } else {
            AudioSelection(system = defaults.systemAudio, microphone = defaults.microphone)
        }
        return RecordingSettings(
            resolution = ResolutionPreset.fromKey(read(KEY_RESOLUTION)) ?: defaults.resolution,
            frameRate = FrameRatePreset.fromKey(read(KEY_FRAME_RATE)) ?: defaults.frameRate,
            bitrate = BitratePreset.fromKey(read(KEY_BITRATE)) ?: defaults.bitrate,
            systemAudio = read(KEY_SYSTEM_AUDIO)?.toBooleanStrictOrNull() ?: fallbackAudio.system,
            microphone = read(KEY_MICROPHONE)?.toBooleanStrictOrNull() ?: fallbackAudio.microphone,
            countdown = CountdownPreset.fromKey(read(KEY_COUNTDOWN)) ?: defaults.countdown,
            projectionGuideDismissed = read(KEY_PROJECTION_GUIDE_DISMISSED)?.toBooleanStrictOrNull() ?: false,
            screenOffPause = read(KEY_SCREEN_OFF_PAUSE)?.toBooleanStrictOrNull() ?: defaults.screenOffPause,
            floatingControls = read(KEY_FLOATING_CONTROLS)?.toBooleanStrictOrNull() ?: defaults.floatingControls,
            micNoiseSuppression = read(KEY_MIC_NOISE_SUPPRESSION)?.toBooleanStrictOrNull() ?: defaults.micNoiseSuppression,
            interruptionPause = read(KEY_INTERRUPTION_PAUSE)?.toBooleanStrictOrNull() ?: defaults.interruptionPause,
        )
    }
}

interface RecordingSettingsRepository {
    fun load(): RecordingSettings
    fun save(settings: RecordingSettings)
}
