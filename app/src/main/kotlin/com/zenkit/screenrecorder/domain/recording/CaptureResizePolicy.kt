package com.zenkit.screenrecorder.domain.recording

/**
 * Android 14+ 录制中捕获内容尺寸变化（例如单个应用录制时被录应用窗口缩放或旋转）的分段重建策略。
 * 屏幕方向切换仍由 DisplayListener 处理；这里只负责按新内容尺寸与当前清晰度档位换算目标录制参数。
 */
object CaptureResizePolicy {
    /**
     * 根据新的被录内容像素尺寸计算下一分段的录制参数。
     * 重建中 / 停止中、尺寸无效，或换算后的输出尺寸与当前一致时返回 null（无需重建）。
     */
    fun targetConfig(
        current: RecordingConfig,
        contentWidth: Int,
        contentHeight: Int,
        resolution: ResolutionPreset,
        rebuilding: Boolean = false,
        stopping: Boolean = false,
    ): RecordingConfig? {
        if (rebuilding || stopping) return null
        if (contentWidth <= 0 || contentHeight <= 0) return null
        val size = VideoSizeCalculator.resolve(contentWidth, contentHeight, resolution)
        if (size.width == current.width && size.height == current.height) return null
        return current.copy(width = size.width, height = size.height)
    }
}
