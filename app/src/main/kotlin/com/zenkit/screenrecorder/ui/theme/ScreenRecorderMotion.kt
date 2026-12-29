package com.zenkit.screenrecorder.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * 全局动效令牌：时长、缓动、弹簧与错峰步长统一在这里，页面和组件不再各写一套曲线。
 * 曲线与首批 v2 升级的 ZenKit 应用保持一致（标准减速 + 强调入场）。
 */
object RecorderMotion {
    const val FAST_MS = 160
    const val MEDIUM_MS = 260
    const val SLOW_MS = 380
    const val EMPHASIZED_MS = 520
    const val STAGGER_STEP_MS = 55
    const val STAGGER_MAX_STEPS = 7

    /** 标准减速：起步快、收尾柔。 */
    val StandardEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** 强调曲线：用于入场与转场，尾部更慢。 */
    val EmphasizedEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

    /** 按压回弹弹簧：按下略慢、松手有弹性。 */
    val PressSpring = spring<Float>(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)

    /** 选中 / 弹入弹簧：带一点过冲的活泼感。 */
    val BounceSpring = spring<Float>(dampingRatio = 0.42f, stiffness = Spring.StiffnessMedium)

    fun <T> fastTween(delayMs: Int = 0): TweenSpec<T> = tween(FAST_MS, delayMs, easing = StandardEasing)

    fun <T> mediumTween(delayMs: Int = 0): TweenSpec<T> = tween(MEDIUM_MS, delayMs, easing = StandardEasing)

    fun <T> enterTween(delayMs: Int = 0): TweenSpec<T> = tween(SLOW_MS, delayMs, easing = EmphasizedEasing)

    /** 错峰入场延迟：第 index 项延后 index * 55ms，超过 7 项后并发出现。 */
    fun staggerDelayMs(index: Int): Int = index.coerceIn(0, STAGGER_MAX_STEPS) * STAGGER_STEP_MS
}
