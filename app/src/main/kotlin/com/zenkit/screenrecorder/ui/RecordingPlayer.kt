package com.zenkit.screenrecorder.ui

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zenkit.screenrecorder.R
import com.zenkit.screenrecorder.domain.recording.LibraryRecording
import com.zenkit.screenrecorder.domain.recording.RecordingFormatter
import com.zenkit.screenrecorder.ui.theme.RecorderLargeShape
import com.zenkit.screenrecorder.ui.theme.RecorderSmallShape
import com.zenkit.screenrecorder.ui.theme.recorderPalette

/**
 * 应用内视频播放弹窗：用系统 VideoView + MediaController 播放录屏，
 * 支持拖动进度条、暂停 / 继续；播放失败时给出提示并可转交系统播放器。
 */
@Composable
internal fun RecordingPlayerDialog(
    recording: LibraryRecording,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
) {
    val palette = recorderPalette
    var failed by remember(recording.id) { mutableStateOf(false) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RecorderLargeShape,
            color = palette.surface,
            tonalElevation = 0.dp,
            modifier = Modifier
                .widthIn(max = AdaptiveLayout.PLAYER_MAX_WIDTH_DP.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            // 横屏 / 平板下限制弹窗最大宽度，可用高度不足时可上下滚动查看
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = recording.fileName,
                            color = palette.text,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${RecordingFormatter.formatDuration(recording.durationMs)} · ${
                                RecordingFormatter.formatSize(recording.sizeBytes)
                            }",
                            color = palette.muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    RoundIconButton(
                        icon = AppIcon.CLOSE,
                        contentDescription = stringResource(R.string.player_close),
                        onClick = onDismiss,
                        size = 36.dp,
                        iconSize = 16.dp,
                        containerColor = palette.surfaceAlt,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RecorderSmallShape)
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setOnPreparedListener { player ->
                                    player.isLooping = false
                                    start()
                                }
                                setOnErrorListener { _, _, _ ->
                                    failed = true
                                    true
                                }
                                setVideoURI(Uri.parse(recording.id))
                            }
                        },
                        onRelease = { view -> view.stopPlayback() },
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (failed) {
                        Text(
                            text = stringResource(R.string.player_error),
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onOpenExternal) {
                        Text(
                            text = stringResource(R.string.player_open_external),
                            color = palette.accent,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = stringResource(R.string.action_close),
                            color = palette.muted,
                        )
                    }
                }
            }
        }
    }
}
