package com.zenkit.screenrecorder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zenkit.screenrecorder.R
import com.zenkit.screenrecorder.domain.recording.LibraryRecording
import com.zenkit.screenrecorder.domain.recording.RecordingFormatter
import com.zenkit.screenrecorder.domain.recording.TrimValidation
import com.zenkit.screenrecorder.domain.recording.VideoTrimPolicy
import com.zenkit.screenrecorder.ui.theme.RecorderLargeShape
import com.zenkit.screenrecorder.ui.theme.recorderPalette
import kotlin.math.roundToLong

/** 录屏首尾裁剪弹窗：拖动起止滑块选择保留区间，确认后另存副本。 */
@Composable
fun TrimDialog(
    recording: LibraryRecording,
    onDismiss: () -> Unit,
    onConfirm: (Long, Long) -> Unit,
) {
    val palette = recorderPalette
    val durationMs = recording.durationMs
    var range by remember(recording.id) { mutableStateOf(0f..durationMs.toFloat()) }
    val clamped = VideoTrimPolicy.clamp(durationMs, range.start.roundToLong(), range.endInclusive.roundToLong())
    val valid = VideoTrimPolicy.validate(durationMs, clamped.startMs, clamped.endMs) == TrimValidation.OK

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RecorderLargeShape,
        containerColor = palette.surface,
        titleContentColor = palette.text,
        textContentColor = palette.muted,
        title = {
            Text(
                text = stringResource(R.string.trim_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = recording.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                    maxLines = 1,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${RecordingFormatter.formatDuration(clamped.startMs)} – " +
                            RecordingFormatter.formatDuration(clamped.endMs),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.text,
                    )
                    Text(
                        text = stringResource(
                            R.string.trim_result_duration,
                            RecordingFormatter.formatDuration(clamped.durationMs),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent,
                    )
                }
                RangeSlider(
                    value = range,
                    onValueChange = { range = it },
                    valueRange = 0f..durationMs.toFloat(),
                )
                Text(
                    text = stringResource(R.string.trim_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(clamped.startMs, clamped.endMs) },
                enabled = valid,
            ) {
                Text(
                    text = stringResource(R.string.trim_confirm),
                    color = if (valid) palette.accent else palette.muted,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    color = palette.muted,
                )
            }
        },
    )
}
