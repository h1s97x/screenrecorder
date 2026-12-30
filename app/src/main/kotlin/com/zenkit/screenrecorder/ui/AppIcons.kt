package com.zenkit.screenrecorder.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

enum class AppIcon {
    RECORD,
    STOP,
    PAUSE,
    SHARE,
    CHECK,
    MIC,
    SPEAKER,
    MUTE,
    BELL,
    LOCK,
    INFO,
    CLOSE,
    BACK,
    CHEVRON,
    PLAY,
    LIBRARY,
    WARNING,
    REFRESH,
    EDIT,
    DELETE,
    SEARCH,
    TRIM,
}

/** Canvas 手绘图标（24dp 网格），不引入 material-icons-extended。 */
@Composable
fun AppIconImage(
    icon: AppIcon,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier = modifier.size(24.dp)) {
        val unit = size.minDimension / 24f
        val stroke = Stroke(width = 1.9f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * unit, y * unit)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float = 1.9f) {
            drawLine(tint, p(x1, y1), p(x2, y2), width * unit, StrokeCap.Round)
        }
        fun polyline(vararg pts: Float, close: Boolean = false) {
            val path = Path()
            path.moveTo(pts[0] * unit, pts[1] * unit)
            var i = 2
            while (i + 1 < pts.size) {
                path.lineTo(pts[i] * unit, pts[i + 1] * unit)
                i += 2
            }
            if (close) path.close()
            drawPath(path, tint, style = stroke)
        }

        when (icon) {
            AppIcon.RECORD -> drawCircle(tint, radius = 7f * unit, center = p(12f, 12f))

            AppIcon.STOP -> drawRoundRect(
                color = tint,
                topLeft = p(6.5f, 6.5f),
                size = Size(11f * unit, 11f * unit),
                cornerRadius = CornerRadius(2.6f * unit, 2.6f * unit),
            )

            AppIcon.PAUSE -> {
                drawRoundRect(
                    color = tint,
                    topLeft = p(6.5f, 5.5f),
                    size = Size(4.2f * unit, 13f * unit),
                    cornerRadius = CornerRadius(1.3f * unit, 1.3f * unit),
                )
                drawRoundRect(
                    color = tint,
                    topLeft = p(13.3f, 5.5f),
                    size = Size(4.2f * unit, 13f * unit),
                    cornerRadius = CornerRadius(1.3f * unit, 1.3f * unit),
                )
            }

            AppIcon.SHARE -> {
                drawCircle(tint, radius = 2.4f * unit, center = p(6f, 12f))
                drawCircle(tint, radius = 2.4f * unit, center = p(17.5f, 5.5f))
                drawCircle(tint, radius = 2.4f * unit, center = p(17.5f, 18.5f))
                line(8.1f, 10.9f, 15.4f, 6.6f, width = 1.6f)
                line(8.1f, 13.1f, 15.4f, 17.4f, width = 1.6f)
            }

            AppIcon.CHECK -> polyline(5f, 12.5f, 10f, 17.5f, 19f, 7f)

            AppIcon.MIC -> {
                drawRoundRect(
                    color = tint,
                    topLeft = p(9f, 3f),
                    size = Size(6f * unit, 11f * unit),
                    cornerRadius = CornerRadius(3f * unit, 3f * unit),
                    style = stroke,
                )
                drawArc(
                    color = tint,
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = p(5.5f, 7.5f),
                    size = Size(13f * unit, 9.5f * unit),
                    style = stroke,
                )
                line(12f, 17.2f, 12f, 20.8f)
                line(8.6f, 20.8f, 15.4f, 20.8f)
            }

            AppIcon.SPEAKER -> {
                val path = Path().apply {
                    moveTo(4f * unit, 9.5f * unit)
                    lineTo(8f * unit, 9.5f * unit)
                    lineTo(13f * unit, 5.5f * unit)
                    lineTo(13f * unit, 18.5f * unit)
                    lineTo(8f * unit, 14.5f * unit)
                    lineTo(4f * unit, 14.5f * unit)
                    close()
                }
                drawPath(path, tint)
                drawArc(
                    color = tint,
                    startAngle = -50f,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = p(12.5f, 7.5f),
                    size = Size(6.5f * unit, 9f * unit),
                    style = stroke,
                )
            }

            AppIcon.MUTE -> {
                val path = Path().apply {
                    moveTo(4f * unit, 9.5f * unit)
                    lineTo(8f * unit, 9.5f * unit)
                    lineTo(13f * unit, 5.5f * unit)
                    lineTo(13f * unit, 18.5f * unit)
                    lineTo(8f * unit, 14.5f * unit)
                    lineTo(4f * unit, 14.5f * unit)
                    close()
                }
                drawPath(path, tint)
                line(16f, 9.5f, 20.5f, 14.5f)
                line(20.5f, 9.5f, 16f, 14.5f)
            }

            AppIcon.BELL -> {
                val path = Path().apply {
                    moveTo(12f * unit, 3.6f * unit)
                    cubicTo(8.6f * unit, 3.6f * unit, 6.5f * unit, 6.2f * unit, 6.5f * unit, 9.6f * unit)
                    lineTo(6.5f * unit, 14f * unit)
                    lineTo(4.5f * unit, 16.6f * unit)
                    lineTo(19.5f * unit, 16.6f * unit)
                    lineTo(17.5f * unit, 14f * unit)
                    lineTo(17.5f * unit, 9.6f * unit)
                    cubicTo(17.5f * unit, 6.2f * unit, 15.4f * unit, 3.6f * unit, 12f * unit, 3.6f * unit)
                    close()
                }
                drawPath(path, tint, style = stroke)
                line(10f, 19.4f, 14f, 19.4f)
            }

            AppIcon.LOCK -> {
                drawRoundRect(
                    color = tint,
                    topLeft = p(5.5f, 10.5f),
                    size = Size(13f * unit, 9.5f * unit),
                    cornerRadius = CornerRadius(2.4f * unit, 2.4f * unit),
                    style = stroke,
                )
                drawArc(
                    color = tint,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = p(8f, 4.5f),
                    size = Size(8f * unit, 12f * unit),
                    style = stroke,
                )
            }

            AppIcon.INFO -> {
                drawCircle(tint, radius = 8.6f * unit, center = p(12f, 12f), style = stroke)
                drawCircle(tint, radius = 1.1f * unit, center = p(12f, 8.2f))
                line(12f, 11.2f, 12f, 16.2f)
            }

            AppIcon.CLOSE -> {
                line(6.5f, 6.5f, 17.5f, 17.5f)
                line(17.5f, 6.5f, 6.5f, 17.5f)
            }

            AppIcon.BACK -> polyline(15f, 5f, 8f, 12f, 15f, 19f)

            AppIcon.CHEVRON -> polyline(9.5f, 5.5f, 16f, 12f, 9.5f, 18.5f)

            AppIcon.PLAY -> {
                val path = Path().apply {
                    moveTo(8f * unit, 5.2f * unit)
                    lineTo(19f * unit, 12f * unit)
                    lineTo(8f * unit, 18.8f * unit)
                    close()
                }
                drawPath(path, tint)
            }

            AppIcon.LIBRARY -> {
                drawRoundRect(
                    color = tint,
                    topLeft = p(3.5f, 5.5f),
                    size = Size(17f * unit, 13f * unit),
                    cornerRadius = CornerRadius(3.2f * unit, 3.2f * unit),
                    style = stroke,
                )
                val path = Path().apply {
                    moveTo(10.2f * unit, 9.2f * unit)
                    lineTo(15f * unit, 12f * unit)
                    lineTo(10.2f * unit, 14.8f * unit)
                    close()
                }
                drawPath(path, tint)
            }

            AppIcon.WARNING -> {
                polyline(12f, 4f, 20.4f, 19f, 3.6f, 19f, close = true)
                line(12f, 9.6f, 12f, 14.2f)
                drawCircle(tint, radius = 1.15f * unit, center = p(12f, 16.9f))
            }

            AppIcon.REFRESH -> {
                drawArc(
                    color = tint,
                    startAngle = -50f,
                    sweepAngle = 290f,
                    useCenter = false,
                    topLeft = p(5f, 5f),
                    size = Size(14f * unit, 14f * unit),
                    style = stroke,
                )
                polyline(18.4f, 5.2f, 18.9f, 9.4f, 14.7f, 9f)
            }

            AppIcon.EDIT -> {
                // 斜向铅笔笔杆 + 笔尖 + 底线
                polyline(5f, 19f, 5.8f, 15.2f, 15.4f, 5.6f, 18.4f, 8.6f, 8.8f, 18.2f, close = true)
                line(13.4f, 7.6f, 16.4f, 10.6f)
                line(6.4f, 21.2f, 17.6f, 21.2f)
            }

            AppIcon.DELETE -> {
                // 垃圾桶：桶盖、提手、桶身与两条竖线
                line(4.6f, 7f, 19.4f, 7f)
                polyline(9.2f, 7f, 9.6f, 4.4f, 14.4f, 4.4f, 14.8f, 7f)
                polyline(6.6f, 7f, 7.5f, 19.6f, 16.5f, 19.6f, 17.4f, 7f)
                line(10.2f, 10.4f, 10.6f, 16.4f)
                line(13.8f, 10.4f, 13.4f, 16.4f)
            }

            AppIcon.SEARCH -> {
                // 放大镜：镜框圆 + 斜向手柄
                drawCircle(tint, radius = 6.2f * unit, center = p(10.5f, 10.5f), style = stroke)
                line(15.2f, 15.2f, 20f, 20f)
            }

            AppIcon.TRIM -> {
                // 剪刀：两个指环 + 两条交叉刀刃
                drawCircle(tint, radius = 3f * unit, center = p(6.5f, 7f), style = stroke)
                drawCircle(tint, radius = 3f * unit, center = p(6.5f, 17f), style = stroke)
                line(9.1f, 8.4f, 20f, 16.4f)
                line(9.1f, 15.6f, 20f, 7.6f)
            }
        }
    }
}
