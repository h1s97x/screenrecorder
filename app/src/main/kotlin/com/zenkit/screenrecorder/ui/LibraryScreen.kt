package com.zenkit.screenrecorder.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenkit.screenrecorder.R
import com.zenkit.screenrecorder.domain.recording.LibraryRecording
import com.zenkit.screenrecorder.domain.recording.RecordingFormatter
import com.zenkit.screenrecorder.domain.recording.RecordingLibraryGrouper
import com.zenkit.screenrecorder.recorder.LibraryUiState
import com.zenkit.screenrecorder.ui.theme.RecorderCardShape
import com.zenkit.screenrecorder.ui.theme.RecorderMotion
import com.zenkit.screenrecorder.ui.theme.RecorderPillShape
import com.zenkit.screenrecorder.ui.theme.RecorderTileShape
import com.zenkit.screenrecorder.ui.theme.recorderPalette
import com.zenkit.screenrecorder.ui.theme.tonalPageBrush
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 「我的录屏」页面：按自然日分组展示相册里本应用保存的录屏，
 * 覆盖加载骨架屏、空态（还没有录屏）、错误重试与列表错峰入场。
 */
@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onStartRecording: () -> Unit,
    onPlay: (LibraryRecording) -> Unit,
    onShare: (LibraryRecording) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val palette = recorderPalette
    Box(modifier.fillMaxSize().background(tonalPageBrush())) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            LibraryTopBar(state = state, onBack = onBack, onRefresh = onRetry)
            Spacer(Modifier.height(14.dp))
            when {
                state.loading && state.items.isEmpty() -> LibrarySkeleton(Modifier.fillMaxSize())
                state.error != null && state.items.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        icon = AppIcon.WARNING,
                        title = stringResource(R.string.library_error_title),
                        body = stringResource(R.string.library_error_body),
                        actionText = stringResource(R.string.library_action_retry),
                        onAction = onRetry,
                        actionIcon = AppIcon.REFRESH,
                        accent = palette.danger,
                    )
                }
                state.items.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        icon = AppIcon.LIBRARY,
                        title = stringResource(R.string.library_empty_title),
                        body = stringResource(R.string.library_empty_body),
                        actionText = stringResource(R.string.library_action_start),
                        onAction = onStartRecording,
                        actionIcon = AppIcon.RECORD,
                    )
                }
                else -> LibraryList(
                    state = state,
                    onPlay = onPlay,
                    onShare = onShare,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun LibraryTopBar(
    state: LibraryUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
) {
    val palette = recorderPalette
    val subtitle = when {
        state.loading && state.items.isEmpty() -> stringResource(R.string.library_loading)
        state.error != null && state.items.isEmpty() -> stringResource(R.string.library_error_title)
        else -> stringResource(R.string.library_count, state.items.size)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIconButton(
            icon = AppIcon.BACK,
            contentDescription = stringResource(R.string.library_back),
            onClick = onBack,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.library_title),
                style = MaterialTheme.typography.headlineMedium,
                color = palette.text,
            )
            AnimatedContent(
                targetState = subtitle,
                transitionSpec = {
                    fadeIn(RecorderMotion.fastTween()) togetherWith fadeOut(RecorderMotion.fastTween())
                },
                label = "librarySubtitle",
            ) { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
            }
        }
        if (state.loading) {
            CircleLoadingBadge()
        } else {
            RoundIconButton(
                icon = AppIcon.REFRESH,
                contentDescription = stringResource(R.string.library_refresh),
                onClick = onRefresh,
            )
        }
    }
}

@Composable
private fun CircleLoadingBadge() {
    val palette = recorderPalette
    Surface(
        modifier = Modifier.size(44.dp),
        shape = CircleShape,
        color = palette.surface,
        border = subtleCardBorder(),
    ) {
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = palette.accent,
                strokeWidth = 2.dp,
            )
        }
    }
}

@Composable
private fun LibrarySkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(2) { section ->
            if (section > 0) Spacer(Modifier.height(6.dp))
            ShimmerBox(
                modifier = Modifier
                    .padding(top = 4.dp, bottom = 2.dp)
                    .width(68.dp)
                    .height(16.dp),
                shape = RecorderPillShape,
            )
            repeat(3) {
                ZenCard(modifier = Modifier.fillMaxWidth(), shape = RecorderCardShape) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ShimmerBox(
                            modifier = Modifier
                                .width(118.dp)
                                .height(66.dp),
                            shape = RecorderTileShape,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            ShimmerBox(
                                modifier = Modifier
                                    .fillMaxWidth(0.72f)
                                    .height(15.dp),
                                shape = RecorderPillShape,
                            )
                            Spacer(Modifier.height(8.dp))
                            ShimmerBox(
                                modifier = Modifier
                                    .fillMaxWidth(0.92f)
                                    .height(11.dp),
                                shape = RecorderPillShape,
                            )
                            Spacer(Modifier.height(10.dp))
                            ShimmerBox(
                                modifier = Modifier
                                    .width(116.dp)
                                    .height(26.dp),
                                shape = RecorderPillShape,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryList(
    state: LibraryUiState,
    onPlay: (LibraryRecording) -> Unit,
    onShare: (LibraryRecording) -> Unit,
    modifier: Modifier = Modifier,
) {
    val nowMs = remember(state.items) { System.currentTimeMillis() }
    val sections = remember(state.items, nowMs) {
        RecordingLibraryGrouper.group(state.items, nowMs)
    }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        sections.forEachIndexed { sectionIndex, section ->
            item(key = "section-$sectionIndex-${section.title}") {
                LibrarySectionHeader(
                    title = section.title,
                    count = section.items.size,
                    isFirst = sectionIndex == 0,
                )
            }
            itemsIndexed(
                items = section.items,
                key = { _, item -> item.id },
            ) { index, item ->
                StaggerReveal(index = index) {
                    LibraryRow(
                        recording = item,
                        onPlay = { onPlay(item) },
                        onShare = { onShare(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LibrarySectionHeader(title: String, count: Int, isFirst: Boolean) {
    val palette = recorderPalette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (isFirst) 4.dp else 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.text,
        )
        Text(
            text = stringResource(R.string.library_section_count, count),
            style = MaterialTheme.typography.labelMedium,
            color = palette.muted,
        )
    }
}

@Composable
private fun LibraryRow(
    recording: LibraryRecording,
    onPlay: () -> Unit,
    onShare: () -> Unit,
) {
    val palette = recorderPalette
    val interaction = remember { MutableInteractionSource() }
    val playLabel = stringResource(R.string.library_action_play)
    ZenCard(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.97f)
            .clip(RecorderCardShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = playLabel,
                onClick = onPlay,
            ),
        shape = RecorderCardShape,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RecordingThumbnail(recording)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = recording.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = recordingMeta(recording),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RowActionPill(
                        text = playLabel,
                        icon = AppIcon.PLAY,
                        primary = true,
                        onClick = onPlay,
                    )
                    RowActionPill(
                        text = stringResource(R.string.action_share),
                        icon = AppIcon.SHARE,
                        primary = false,
                        onClick = onShare,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecordingThumbnail(recording: LibraryRecording) {
    val palette = recorderPalette
    val context = LocalContext.current
    var image by remember(recording.id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(recording.id) {
        image = RecordingThumbnails.load(context, recording.id)?.asImageBitmap()
    }
    Box(
        modifier = Modifier
            .size(width = 118.dp, height = 66.dp)
            .clip(RecorderTileShape)
            .background(palette.surfaceHigh),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = image
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            AppIconImage(AppIcon.LIBRARY, Modifier.size(26.dp), palette.muted)
        }
        if (recording.durationMs > 0L) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp),
                shape = RecorderPillShape,
                color = Color.Black.copy(alpha = 0.62f),
                contentColor = Color.White,
            ) {
                Text(
                    text = RecordingFormatter.formatDuration(recording.durationMs),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun RowActionPill(
    text: String,
    icon: AppIcon,
    primary: Boolean,
    onClick: () -> Unit,
) {
    val palette = recorderPalette
    val interaction = remember { MutableInteractionSource() }
    val container = if (primary) palette.accentSoft else palette.surfaceAlt
    val content = if (primary) palette.onAccentSoft else palette.text
    Surface(
        modifier = Modifier
            .pressScale(interaction, 0.92f)
            .clip(RecorderPillShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            ),
        shape = RecorderPillShape,
        color = container,
        contentColor = content,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIconImage(icon, Modifier.size(14.dp), content)
            Spacer(Modifier.width(4.dp))
            Text(text = text, style = MaterialTheme.typography.labelMedium, color = content)
        }
    }
}

@Composable
private fun recordingMeta(recording: LibraryRecording): String {
    val parts = buildList {
        if (recording.durationMs > 0L) add(RecordingFormatter.formatDuration(recording.durationMs))
        add(RecordingFormatter.formatSize(recording.sizeBytes))
        if (recording.width > 0 && recording.height > 0) add("${recording.width}×${recording.height}")
    }
    return parts.joinToString(" · ")
}

/** 缩略图内存缓存：Android 10+ 用 ContentResolver.loadThumbnail，容量按字节数控制在 12 MB 内。 */
private object RecordingThumbnails {
    private val cache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    suspend fun load(context: Context, uri: String): Bitmap? = withContext(Dispatchers.IO) {
        cache.get(uri)?.let { return@withContext it }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext null
        runCatching {
            context.contentResolver.loadThumbnail(Uri.parse(uri), Size(THUMB_WIDTH, THUMB_HEIGHT), null)
        }.getOrNull()?.also { cache.put(uri, it) }
    }

    private const val THUMB_WIDTH = 360
    private const val THUMB_HEIGHT = 200
}
