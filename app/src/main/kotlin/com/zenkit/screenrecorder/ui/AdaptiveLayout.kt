package com.zenkit.screenrecorder.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration

/**
 * 横屏 / 平板自适应布局判定：可用宽度 ≥ 600dp（Material 3 medium 断点）视为宽屏，
 * 首页改为左右双栏、录屏库改为多列网格、播放弹窗限制最大宽度。纯函数便于单测。
 */
object AdaptiveLayout {
    const val WIDE_SCREEN_MIN_WIDTH_DP = 600
    const val WIDE_CONTENT_MAX_WIDTH_DP = 1000
    const val LIBRARY_CONTENT_MAX_WIDTH_DP = 1100
    const val PLAYER_MAX_WIDTH_DP = 720

    fun isWide(widthDp: Int): Boolean = widthDp >= WIDE_SCREEN_MIN_WIDTH_DP

    /** 录屏库网格列数：手机单列，宽屏 2 列，超宽（≥ 960dp）3 列。 */
    fun libraryColumns(widthDp: Int): Int = when {
        !isWide(widthDp) -> 1
        widthDp >= 960 -> 3
        else -> 2
    }
}

/** 当前窗口是否为宽屏（横屏 / 平板）；屏幕宽度变化时自动重组。 */
@Composable
internal fun rememberWideLayout(): Boolean {
    val widthDp = LocalConfiguration.current.screenWidthDp
    return remember(widthDp) { AdaptiveLayout.isWide(widthDp) }
}
