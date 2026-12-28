package com.zenkit.screenrecorder.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.screenrecorder.ui.theme.LocalScreenRecorderDarkTheme
import com.zenkit.screenrecorder.ui.theme.RecorderCardShape
import com.zenkit.screenrecorder.ui.theme.RecorderPillShape
import com.zenkit.screenrecorder.ui.theme.RecorderSmallShape
import com.zenkit.screenrecorder.ui.theme.RecordingRed
import com.zenkit.screenrecorder.ui.theme.RecordingRedDark

/** 计时数字等宽，避免秒数跳动时宽度变化。 */
val TabularNumbers = TextStyle(fontFeatureSettings = "tnum")

@Composable
fun recordingAccent(): Color = if (LocalScreenRecorderDarkTheme.current) RecordingRedDark else RecordingRed

@Composable
fun subtleCardBorder(alpha: Float = 0.8f): BorderStroke =
    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = alpha))

class RecorderHaptics(private val feedback: HapticFeedback) {
    fun tick() = feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    fun confirm() = feedback.performHapticFeedback(HapticFeedbackType.LongPress)
}

@Composable
fun rememberRecorderHaptics(): RecorderHaptics {
    val feedback = LocalHapticFeedback.current
    return remember(feedback) { RecorderHaptics(feedback) }
}

/** 卡片：白/深色表面 + 细描边 + 大圆角，和 recorder 一致的 ZenKit 观感。 */
@Composable
fun ZenCard(
    modifier: Modifier = Modifier,
    shape: Shape = RecorderCardShape,
    color: Color = MaterialTheme.colorScheme.surface,
    border: BorderStroke? = subtleCardBorder(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = color,
        border = border,
        shadowElevation = 0.dp,
        content = { Column(content = content) },
    )
}

@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.95f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "pressScale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** 0..1 循环脉冲相位，用于录制中停止按钮的光晕。active=false 时停止刷新。 */
@Composable
fun rememberPulsePhase(active: Boolean, periodMs: Int = 1500): Float {
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(active) {
        if (!active) {
            phase = 0f
            return@LaunchedEffect
        }
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                phase = ((now - start) / 1_000_000f % periodMs) / periodMs
            }
        }
    }
    return phase
}

@Composable
fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: AppIcon? = null,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .pressScale(interaction, 0.97f)
            .clip(RecorderPillShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        shape = RecorderPillShape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                AppIconImage(icon, Modifier.size(18.dp), contentColor)
                Spacer(Modifier.width(6.dp))
            }
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun SecondaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: AppIcon? = null,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    PrimaryActionButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        enabled = enabled,
        containerColor = scheme.surfaceContainerHigh,
        contentColor = scheme.onSurface,
    )
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    pulsing: Boolean = false,
) {
    val animatedColor by animateColorAsState(color, label = "statusPillColor")
    val phase = rememberPulsePhase(pulsing, periodMs = 1200)
    val wave = 1f - kotlin.math.abs(2f * phase - 1f)
    val dotScale = if (pulsing) 1f + 0.35f * wave else 1f
    val dotAlpha = if (pulsing) 0.55f + 0.45f * (1f - wave) else 1f
    Surface(
        modifier = modifier,
        shape = RecorderPillShape,
        color = animatedColor.copy(alpha = 0.14f),
        contentColor = animatedColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(8.dp)
                    .graphicsLayer {
                        scaleX = dotScale
                        scaleY = dotScale
                        alpha = dotAlpha
                    }
                    .clip(CircleShape)
                    .background(animatedColor),
            )
            Spacer(Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun TagPill(
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RecorderPillShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/** 主操作圆形按钮：按下缩放 + 可选脉冲光晕（录制中）。 */
@Composable
fun CircleActionButton(
    icon: AppIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 80.dp,
    iconSize: Dp = 32.dp,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    enabled: Boolean = true,
    halo: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val phase = rememberPulsePhase(halo)
    val haloScale = 1f + phase * 0.22f
    val haloAlpha = (1f - phase) * 0.28f
    val color by animateColorAsState(containerColor, label = "circleContainerColor")
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (halo) {
            Box(
                Modifier
                    .size(size)
                    .graphicsLayer {
                        scaleX = haloScale
                        scaleY = haloScale
                        alpha = haloAlpha
                    }
                    .clip(CircleShape)
                    .background(color),
            )
        }
        Surface(
            modifier = Modifier
                .size(size)
                .pressScale(interaction, 0.92f)
                .clip(CircleShape)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    role = Role.Button,
                    onClickLabel = contentDescription,
                    onClick = onClick,
                ),
            shape = CircleShape,
            color = color,
            contentColor = contentColor,
        ) {
            Box(contentAlignment = Alignment.Center) {
                AppIconImage(icon, Modifier.size(iconSize), contentColor)
            }
        }
    }
}

/** 参数档位胶囊：标题 + 可选副标题，选中时用主色填充。 */
@Composable
fun OptionChip(
    label: String,
    sublabel: String?,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val fg = when {
        selected -> scheme.onPrimary
        enabled -> scheme.onSurface
        else -> scheme.onSurface.copy(alpha = 0.38f)
    }
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .pressScale(interaction, 0.96f)
            .clip(RecorderSmallShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        shape = RecorderSmallShape,
        color = if (selected) scheme.primary else scheme.surfaceContainerHigh,
        contentColor = fg,
        border = if (selected) null else subtleCardBorder(0.5f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
            if (sublabel != null) {
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = fg.copy(alpha = 0.82f),
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** 设置项内的提示条（如录音权限未授予）。 */
@Composable
fun InfoBanner(
    text: String,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RecorderSmallShape,
        color = tint.copy(alpha = 0.12f),
        contentColor = tint,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = tint,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
        )
    }
}

/** 权限/引导卡片里的一行：图标 + 标题/说明 + 右侧动作。 */
@Composable
fun GuideRow(
    icon: AppIcon,
    title: String,
    body: String,
    actionText: String?,
    onAction: (() -> Unit)?,
    modifier: Modifier = Modifier,
    done: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = if (done) scheme.primary else scheme.primary
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = CircleShape,
            color = accent.copy(alpha = 0.12f),
            contentColor = accent,
        ) {
            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                AppIconImage(if (done) AppIcon.CHECK else icon, Modifier.size(18.dp), accent)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = scheme.onSurface,
            )
            Spacer(Modifier.padding(top = 2.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        if (actionText != null && onAction != null) {
            Spacer(Modifier.width(8.dp))
            Surface(
                modifier = Modifier
                    .clip(RecorderPillShape)
                    .clickable(role = Role.Button, onClick = onAction),
                shape = RecorderPillShape,
                color = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
            ) {
                Text(
                    text = actionText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
    }
}
