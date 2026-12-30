package com.zenkit.screenrecorder.domain.recording

/** 录制中可即时切换的画质选择：清晰度档位、帧率与码率。 */
data class RecordingQuality(
    val resolution: ResolutionPreset,
    val frameRate: Int,
    val bitrateBps: Int,
)

/**
 * 录制中切换画质（清晰度 / 帧率 / 码率）的分段重建策略：
 * 新分段按原始被录内容尺寸（[sourceWidth] × [sourceHeight]）与新的清晰度档位重新换算输出尺寸，
 * 再叠加新的帧率与码率；声音开关、密度等其余参数保持不变。
 */
object RecordingQualityPolicy {
    /**
     * 计算切换画质后的下一分段录制参数；停止中 / 重建中、帧率或码率无效，
     * 或换算结果与当前分段完全一致时返回 null（无需重建）。
     */
    fun targetConfig(
        current: RecordingConfig,
        selection: RecordingQuality,
        sourceWidth: Int,
        sourceHeight: Int,
        rebuilding: Boolean = false,
        stopping: Boolean = false,
    ): RecordingConfig? {
        if (rebuilding || stopping) return null
        if (selection.frameRate <= 0 || selection.bitrateBps <= 0) return null
        val size = if (sourceWidth > 0 && sourceHeight > 0) {
            VideoSizeCalculator.resolve(sourceWidth, sourceHeight, selection.resolution)
        } else {
            VideoSize(current.width, current.height)
        }
        val next = current.copy(
            width = size.width,
            height = size.height,
            frameRate = selection.frameRate,
            bitrateBps = selection.bitrateBps,
        )
        return if (next == current) null else next
    }
}
