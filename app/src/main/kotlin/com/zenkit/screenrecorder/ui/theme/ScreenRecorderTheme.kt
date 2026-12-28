package com.zenkit.screenrecorder.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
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
val RecorderPillShape = RoundedCornerShape(percent = 50)

/** 录制中的强调红（独立于主色，用于「正在录屏」状态与停止按钮）。 */
val RecordingRed = Color(0xFFE5484D)
val RecordingRedDark = Color(0xFFFF6B6F)

val LocalScreenRecorderDarkTheme = staticCompositionLocalOf { false }

private val LightColors = lightColorScheme(
    primary = Color(0xFF3D6BFF),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0E9FF),
    onPrimaryContainer = Color(0xFF0B2A6F),
    secondary = Color(0xFF5B7CFA),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0E9FF),
    onSecondaryContainer = Color(0xFF0B2A6F),
    background = Color(0xFFF2F4F8),
    onBackground = Color(0xFF12141A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF12141A),
    surfaceVariant = Color(0xFFF4F6FA),
    onSurfaceVariant = Color(0xFF667085),
    surfaceTint = Color(0xFF3D6BFF),
    surfaceDim = Color(0xFFDDE1E9),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F9FC),
    surfaceContainer = Color(0xFFF1F3F7),
    surfaceContainerHigh = Color(0xFFE9ECF2),
    surfaceContainerHighest = Color(0xFFE1E5ED),
    inverseSurface = Color(0xFF2B2E36),
    inverseOnSurface = Color(0xFFF4F5F7),
    inversePrimary = Color(0xFFB3C5FF),
    outline = Color(0xFFD5DAE3),
    outlineVariant = Color(0xFFE6E9F0),
    error = Color(0xFFE5484D),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FA0FF),
    onPrimary = Color(0xFF0B1B47),
    primaryContainer = Color(0xFF1C2F66),
    onPrimaryContainer = Color(0xFFD9E3FF),
    secondary = Color(0xFF8FA9FF),
    onSecondary = Color(0xFF0B1B47),
    secondaryContainer = Color(0xFF1C2F66),
    onSecondaryContainer = Color(0xFFD9E3FF),
    background = Color(0xFF0E1014),
    onBackground = Color(0xFFF1F3F6),
    surface = Color(0xFF191C22),
    onSurface = Color(0xFFF1F3F6),
    surfaceVariant = Color(0xFF232730),
    onSurfaceVariant = Color(0xFF9AA1AE),
    surfaceTint = Color(0xFF7FA0FF),
    surfaceDim = Color(0xFF0E1014),
    surfaceBright = Color(0xFF343841),
    surfaceContainerLowest = Color(0xFF0A0B0E),
    surfaceContainerLow = Color(0xFF14161B),
    surfaceContainer = Color(0xFF191C22),
    surfaceContainerHigh = Color(0xFF232730),
    surfaceContainerHighest = Color(0xFF2D313A),
    inverseSurface = Color(0xFFE9EBEF),
    inverseOnSurface = Color(0xFF17191D),
    inversePrimary = Color(0xFF3D6BFF),
    outline = Color(0xFF3A3F4A),
    outlineVariant = Color(0xFF2A2E36),
    error = Color(0xFFFF6B6F),
    onError = Color(0xFF2A0505),
    errorContainer = Color(0xFF4E1718),
    onErrorContainer = Color(0xFFFFDAD6),
)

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

/** 页面背景：顶部一层柔和主色渐变过渡到中性画布。 */
@Composable
fun tonalPageBrush(): Brush {
    val scheme = MaterialTheme.colorScheme
    val dark = LocalScreenRecorderDarkTheme.current
    val top = scheme.primaryContainer.copy(alpha = if (dark) 0.55f else 0.85f)
    return Brush.verticalGradient(
        0f to top,
        0.36f to scheme.background,
        1f to scheme.background,
    )
}

@Composable
fun ScreenRecorderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalScreenRecorderDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            shapes = RecorderShapes,
            typography = RecorderTypography,
            content = content,
        )
    }
}
