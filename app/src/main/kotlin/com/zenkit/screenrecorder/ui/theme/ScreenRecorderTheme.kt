package com.zenkit.screenrecorder.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** ColorOS 17 风格的大圆角形状，与 ZenKit 其他应用保持一致。 */
val RecorderCardShape = RoundedCornerShape(24.dp)
val RecorderLargeShape = RoundedCornerShape(28.dp)
val RecorderHeroShape = RoundedCornerShape(32.dp)
val RecorderSmallShape = RoundedCornerShape(16.dp)
val RecorderTileShape = RoundedCornerShape(14.dp)
val RecorderPillShape = RoundedCornerShape(percent = 50)

/** 录制中的强调红（独立于主色，用于「正在录屏」状态与停止按钮）。 */
val RecordingRed = Color(0xFFE5484D)
val RecordingRedDark = Color(0xFFFF6B6F)

/**
 * 录屏自己的调色板：在 Material 3 色板之上补齐 tonal 层次（卡片 / 次级面 / 强调底 / 危险底 / 发丝线 / 页面顶部光晕），
 * 浅色为暖灰底 + 纯白卡片，深色为近黑底 + 深灰卡片，全部去阴影、用 tonal 底色与 1dp 发丝描边分层。
 */
data class RecorderPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val surfaceHigh: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val onAccentSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val onDangerSoft: Color,
    val hairline: Color,
    val pageGlow: Color,
)

val LightRecorderPalette = RecorderPalette(
    isDark = false,
    background = Color(0xFFEEF1F6),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFF4F6FA),
    surfaceHigh = Color(0xFFE7EBF2),
    text = Color(0xFF12141A),
    muted = Color(0xFF667085),
    accent = Color(0xFF3D6BFF),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0xFFE1EAFF),
    onAccentSoft = Color(0xFF173A9E),
    danger = RecordingRed,
    dangerSoft = Color(0xFFFFEAE8),
    onDangerSoft = Color(0xFFA81E22),
    hairline = Color(0x12000000),
    pageGlow = Color(0xFFDCE6FF),
)

val DarkRecorderPalette = RecorderPalette(
    isDark = true,
    background = Color(0xFF0E1014),
    surface = Color(0xFF191C22),
    surfaceAlt = Color(0xFF20242C),
    surfaceHigh = Color(0xFF272C36),
    text = Color(0xFFF1F3F6),
    muted = Color(0xFF9AA1AE),
    accent = Color(0xFF7FA0FF),
    onAccent = Color(0xFF0B1B47),
    accentSoft = Color(0xFF1B2D63),
    onAccentSoft = Color(0xFFD3DEFF),
    danger = RecordingRedDark,
    dangerSoft = Color(0xFF3D1F21),
    onDangerSoft = Color(0xFFFFB7B9),
    hairline = Color(0x14FFFFFF),
    pageGlow = Color(0xFF16234A),
)

private fun RecorderPalette.toColorScheme(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accentSoft,
        onPrimaryContainer = onAccentSoft,
        secondary = accent,
        onSecondary = onAccent,
        secondaryContainer = accentSoft,
        onSecondaryContainer = onAccentSoft,
        background = background,
        onBackground = text,
        surface = surface,
        onSurface = text,
        surfaceVariant = surfaceAlt,
        onSurfaceVariant = muted,
        surfaceTint = accent,
        surfaceDim = background,
        surfaceBright = surface,
        surfaceContainerLowest = background,
        surfaceContainerLow = surfaceAlt,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceHigh,
        surfaceContainerHighest = surfaceHigh,
        inverseSurface = if (isDark) Color(0xFFE9EBEF) else Color(0xFF2B2E36),
        inverseOnSurface = if (isDark) Color(0xFF17191D) else Color(0xFFF4F5F7),
        inversePrimary = if (isDark) accent else Color(0xFFB3C5FF),
        outline = muted.copy(alpha = 0.55f),
        outlineVariant = hairline,
        error = danger,
        onError = Color.White,
        errorContainer = dangerSoft,
        onErrorContainer = onDangerSoft,
    )
}

val LocalRecorderPalette = staticCompositionLocalOf { LightRecorderPalette }

/** 当前深浅色下的录屏调色板。 */
val recorderPalette: RecorderPalette
    @Composable get() = LocalRecorderPalette.current

val LocalScreenRecorderDarkTheme = staticCompositionLocalOf { false }

private val RecorderTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 32.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
    ),
    headlineMedium = TextStyle(
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    ),
    headlineSmall = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleLarge = TextStyle(
        fontSize = 21.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.1.sp,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.15.sp,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.3.sp,
    ),
)

private val RecorderShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RecorderCardShape,
    extraLarge = RecorderHeroShape,
)

/** 页面背景：顶部一层柔和主色光晕过渡到中性画布。 */
@Composable
fun tonalPageBrush(): Brush {
    val palette = recorderPalette
    return Brush.verticalGradient(
        0f to palette.pageGlow,
        0.42f to palette.background,
        1f to palette.background,
    )
}

@Composable
fun ScreenRecorderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkRecorderPalette else LightRecorderPalette
    CompositionLocalProvider(
        LocalRecorderPalette provides palette,
        LocalScreenRecorderDarkTheme provides darkTheme,
    ) {
        MaterialTheme(
            colorScheme = palette.toColorScheme(),
            shapes = RecorderShapes,
            typography = RecorderTypography,
            content = content,
        )
    }
}
