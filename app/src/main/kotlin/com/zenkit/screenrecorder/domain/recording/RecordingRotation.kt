package com.zenkit.screenrecorder.domain.recording

/** 录制中屏幕方向变化的判断与参数换算。 */
object RecordingRotation {
    /**
     * 录制尺寸与当前屏幕方向是否相反（一个横向、一个纵向）。
     * 任一方为正方形或尺寸无效时不做判定，避免误触发重建。
     */
    fun isOrientationFlip(recordedWidth: Int, recordedHeight: Int, screenWidth: Int, screenHeight: Int): Boolean {
        if (recordedWidth <= 0 || recordedHeight <= 0 || screenWidth <= 0 || screenHeight <= 0) return false
        if (recordedWidth == recordedHeight || screenWidth == screenHeight) return false
        return (recordedWidth < recordedHeight) != (screenWidth < screenHeight)
    }

    /** 旋转 90° 后的录制参数：宽高互换，帧率 / 码率 / 声音 / 密度保持不变。 */
    fun rotate(config: RecordingConfig): RecordingConfig =
        config.copy(width = config.height, height = config.width)
}
