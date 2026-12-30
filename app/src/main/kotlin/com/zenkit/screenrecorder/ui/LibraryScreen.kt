package com.zenkit.screenrecorder.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenkit.screenrecorder.R
import com.zenkit.screenrecorder.domain.recording.LibraryQueryPolicy
import com.zenkit.screenrecorder.domain.recording.LibraryRecording
import com.zenkit.screenrecorder.domain.recording.LibrarySelection
import com.zenkit.screenrecorder.domain.recording.LibrarySortOrder
import com.zenkit.screenrecorder.domain.recording.RecordingFormatter
import com.zenkit.screenrecorder.domain.recording.RecordingLibraryGrouper
import com.zenkit.screenrecorder.domain.recording.RecordingRename
import com.zenkit.screenrecorder.domain.recording.RecordingSection
import com.zenkit.screenrecorder.domain.recording.RenameValidation
import com.zenkit.screenrecorder.domain.recording.VideoTrimPolicy
import com.zenkit.screenrecorder.recorder.LibraryUiState
import com.zenkit.screenrecorder.ui.theme.RecorderCardShape
import com.zenkit.screenrecorder.ui.theme.RecorderLargeShape
import com.zenkit.screenrecorder.ui.theme.RecorderMotion
import com.zenkit.screenrecorder.ui.theme.RecorderPillShape
import com.zenkit.screenrecorder.ui.theme.RecorderTileShape
import com.zenkit.screenrecorder.ui.theme.recorderPalette
import com.zenkit.screenrecorder.ui.theme.tonalPageBrush
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 「我的录屏」页面：按自然日分组展示相册里本应用保存的录屏，
 * 覆盖加载骨架屏、空态（还没有录屏）、错误重试、列表错峰入场与多选批量删除。
 */
@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onStartRecording: () -> Unit,
    onPlay: (LibraryRecording) -> Unit,
    onShare: (LibraryRecording) -> Unit,
    onRename: (LibraryRecording, String) -> Unit,
    onDelete: (List<LibraryRecording>) -> Unit,
    onTrim: (LibraryRecording, Long, Long) -> Unit,
    onKeywordChange: (String) -> Unit,
    onSortChange: (LibrarySortOrder) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = recorderPalette
    val widthDp = LocalConfiguration.current.screenWidthDp
    val columns = remember(widthDp) { AdaptiveLayout.libraryColumns(widthDp) }
    var selection by remember { mutableStateOf(LibrarySelection()) }
    var pendingConfirm by remember { mutableStateOf<List<LibraryRecording>?>(null) }
    var renameTarget by remember { mutableStateOf<LibraryRecording?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var playerTarget by remember { mutableStateOf<LibraryRecording?>(null) }
    var trimTarget by remember { mutableStateOf<LibraryRecording?>(null) }
    val query = state.query
    val visibleItems = remember(state.items, query) { LibraryQueryPolicy.apply(state.items, query) }

    // 列表刷新后丢弃已不存在的选中项；列表清空时退出管理模式
    LaunchedEffect(state.items) {
        val existing = state.items.map { it.id }.toSet()
        selection = selection.retainExisting(existing)
        if (selection.active && existing.isEmpty()) selection = selection.exit()
    }

    BackHandler {
        if (selection.active) selection = selection.exit() else onBack()
    }

    Box(modifier.fillMaxSize().background(tonalPageBrush())) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .widthIn(max = AdaptiveLayout.LIBRARY_CONTENT_MAX_WIDTH_DP.dp)
                    .fillMaxWidth(),
            ) {
                if (selection.active) {
                    SelectionTopBar(
                        selection = selection,
                        allSelected = visibleItems.isNotEmpty() && visibleItems.all { it.id in selection.selectedIds },
                        onClose = { selection = selection.exit() },
                        onToggleAll = {
                            val allSelected = visibleItems.isNotEmpty() &&
                                visibleItems.all { it.id in selection.selectedIds }
                            selection = if (allSelected) {
                                selection.clearSelected()
                            } else {
                                selection.selectAll(visibleItems.map { it.id })
                            }
                        },
                    )
                } else {
                    LibraryTopBar(
                        state = state,
                        visibleCount = visibleItems.size,
                        onBack = onBack,
                        onRefresh = onRetry,
                        onManage = { if (state.items.isNotEmpty()) selection = selection.enter() },
                    )
                }
            }
            if (!selection.active && state.items.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .widthIn(max = AdaptiveLayout.LIBRARY_CONTENT_MAX_WIDTH_DP.dp)
                        .fillMaxWidth(),
                ) {
                    LibraryQueryBar(
                        keyword = state.queryKeyword,
                        sortOrder = state.sortOrder,
                        onKeywordChange = onKeywordChange,
                        onSortChange = onSortChange,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .widthIn(max = AdaptiveLayout.LIBRARY_CONTENT_MAX_WIDTH_DP.dp)
                    .fillMaxWidth()
                    .weight(1f),
            ) {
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
                    visibleItems.isEmpty() -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            icon = AppIcon.SEARCH,
                            title = stringResource(R.string.library_search_empty_title),
                            body = stringResource(R.string.library_search_empty_body, state.queryKeyword.trim()),
                            actionText = stringResource(R.string.library_search_clear),
                            onAction = { onKeywordChange("") },
                            actionIcon = AppIcon.CLOSE,
                        )
                    }
                    else -> LibraryList(
                        state = state,
                        visibleItems = visibleItems,
                        selection = selection,
                        columns = columns,
                        onPlay = { recording -> playerTarget = recording },
                        onShare = onShare,
                        onRename = { recording ->
                            renameInput = RecordingRename.displayName(recording.fileName)
                            renameTarget = recording
                        },
                        onDelete = { recording -> pendingConfirm = listOf(recording) },
                        onTrim = { recording -> trimTarget = recording },
                        onToggle = { id -> selection = selection.toggle(id) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = selection.active && state.items.isNotEmpty(),
            enter = fadeIn(RecorderMotion.mediumTween()) + slideInVertically(RecorderMotion.enterTween()) { it },
            exit = fadeOut(RecorderMotion.fastTween()) + slideOutVertically(RecorderMotion.mediumTween()) { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            DeleteBar(
                count = selection.count,
                onDelete = {
                    pendingConfirm = visibleItems.filter { it.id in selection.selectedIds }
                },
            )
        }
    }

    val playing = playerTarget
    if (playing != null) {
        RecordingPlayerDialog(
            recording = playing,
            onDismiss = { playerTarget = null },
            onOpenExternal = {
                playerTarget = null
                onPlay(playing)
            },
        )
    }

    val confirmTargets = pendingConfirm
    if (confirmTargets != null) {
        AlertDialog(
            onDismissRequest = { pendingConfirm = null },
            shape = RecorderLargeShape,
            containerColor = palette.surface,
            titleContentColor = palette.text,
            textContentColor = palette.muted,
            title = {
                Text(
                    text = stringResource(
                        if (confirmTargets.size == 1) {
                            R.string.library_delete_single_title
                        } else {
                            R.string.library_delete_dialog_title
                        },
                    ),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(
                    text = if (confirmTargets.size == 1) {
                        stringResource(R.string.library_delete_single_body, confirmTargets.first().fileName)
                    } else {
                        stringResource(R.string.library_delete_dialog_body, confirmTargets.size)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingConfirm = null
                        selection = selection.exit()
                        onDelete(confirmTargets)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.library_delete_confirm),
                        color = palette.danger,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirm = null }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = palette.muted,
                    )
                }
            },
        )
    }

    val editing = renameTarget
    if (editing != null) {
        val validation = RecordingRename.validate(renameInput)
        val unchanged = validation == RenameValidation.OK &&
            RecordingRename.fileNameFor(renameInput) == editing.fileName
        val canConfirm = validation == RenameValidation.OK && !unchanged
        val errorText = when (validation) {
            RenameValidation.EMPTY -> stringResource(R.string.rename_error_empty)
            RenameValidation.TOO_LONG -> stringResource(R.string.rename_error_too_long, RecordingRename.MAX_BASE_LENGTH)
            RenameValidation.INVALID_CHARACTERS -> stringResource(R.string.rename_error_invalid)
            RenameValidation.OK -> null
        }
        val submit = {
            if (canConfirm) {
                val input = renameInput
                renameTarget = null
                onRename(editing, input)
            }
        }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            shape = RecorderLargeShape,
            containerColor = palette.surface,
            titleContentColor = palette.text,
            textContentColor = palette.muted,
            title = {
                Text(
                    text = stringResource(R.string.rename_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.rename_label)) },
                    isError = errorText != null,
                    supportingText = {
                        Text(text = errorText ?: stringResource(R.string.rename_support))
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.text,
                        unfocusedTextColor = palette.text,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.hairline,
                        cursorColor = palette.accent,
                        focusedLabelColor = palette.accent,
                        unfocusedLabelColor = palette.muted,
                        focusedSupportingTextColor = palette.muted,
                        unfocusedSupportingTextColor = palette.muted,
                        errorBorderColor = palette.danger,
                        errorLabelColor = palette.danger,
                        errorSupportingTextColor = palette.danger,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = { submit() }, enabled = canConfirm) {
                    Text(
                        text = stringResource(R.string.rename_confirm),
                        color = if (canConfirm) palette.accent else palette.muted,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = palette.muted,
                    )
                }
            },
        )
    }

    val trimming = trimTarget
    if (trimming != null) {
        TrimDialog(
            recording = trimming,
            onDismiss = { trimTarget = null },
            onConfirm = { startMs, endMs ->
                trimTarget = null
                onTrim(trimming, startMs, endMs)
            },
        )
    }
}

@Composable
private fun LibraryTopBar(
    state: LibraryUiState,
    visibleCount: Int,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onManage: () -> Unit,
) {
    val palette = recorderPalette
    val subtitle = when {
        state.loading && state.items.isEmpty() -> stringResource(R.string.library_loading)
        state.error != null && state.items.isEmpty() -> stringResource(R.string.library_error_title)
        state.query.active -> stringResource(R.string.library_search_count, visibleCount, state.items.size)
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
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.items.isNotEmpty() && !state.loading) {
                TextPillButton(
                    text = stringResource(R.string.library_manage),
                    primary = false,
                    onClick = onManage,
                )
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryQueryBar(
    keyword: String,
    sortOrder: LibrarySortOrder,
    onKeywordChange: (String) -> Unit,
    onSortChange: (LibrarySortOrder) -> Unit,
) {
    val palette = recorderPalette
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = keyword,
            onValueChange = onKeywordChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RecorderPillShape,
            placeholder = {
                Text(
                    text = stringResource(R.string.library_search_hint),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            leadingIcon = {
                AppIconImage(AppIcon.SEARCH, Modifier.size(18.dp), palette.muted)
            },
            trailingIcon = if (keyword.isNotEmpty()) {
                {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = { onKeywordChange("") }),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIconImage(AppIcon.CLOSE, Modifier.size(14.dp), palette.muted)
                    }
                }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = palette.text,
                unfocusedTextColor = palette.text,
                focusedContainerColor = palette.surface,
                unfocusedContainerColor = palette.surface,
                focusedBorderColor = palette.accent,
                unfocusedBorderColor = palette.hairline,
                cursorColor = palette.accent,
                focusedPlaceholderColor = palette.muted,
                unfocusedPlaceholderColor = palette.muted,
            ),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LibrarySortOrder.entries.forEach { order ->
                TextPillButton(
                    text = sortLabel(order),
                    primary = order == sortOrder,
                    onClick = { onSortChange(order) },
                )
            }
        }
    }
}

@Composable
private fun sortLabel(order: LibrarySortOrder): String = when (order) {
    LibrarySortOrder.NEWEST -> stringResource(R.string.library_sort_newest)
    LibrarySortOrder.OLDEST -> stringResource(R.string.library_sort_oldest)
    LibrarySortOrder.NAME -> stringResource(R.string.library_sort_name)
    LibrarySortOrder.SIZE -> stringResource(R.string.library_sort_size)
    LibrarySortOrder.DURATION -> stringResource(R.string.library_sort_duration)
}

@Composable
private fun SelectionTopBar(
    selection: LibrarySelection,
    allSelected: Boolean,
    onClose: () -> Unit,
    onToggleAll: () -> Unit,
) {
    val palette = recorderPalette
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIconButton(
            icon = AppIcon.CLOSE,
            contentDescription = stringResource(R.string.action_cancel),
            onClick = onClose,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.library_selected_count, selection.count),
                style = MaterialTheme.typography.titleLarge,
                color = palette.text,
            )
            Text(
                text = stringResource(R.string.library_manage_hint),
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
            )
        }
        TextPillButton(
            text = if (allSelected) {
                stringResource(R.string.library_clear_selection)
            } else {
                stringResource(R.string.library_select_all)
            },
            primary = true,
            onClick = onToggleAll,
        )
    }
}

@Composable
private fun TextPillButton(
    text: String,
    primary: Boolean,
    onClick: () -> Unit,
) {
    val palette = recorderPalette
    val interaction = remember { MutableInteractionSource() }
    val container = if (primary) palette.accentSoft else palette.surface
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
        border = subtleCardBorder(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = content,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun DeleteBar(
    count: Int,
    onDelete: () -> Unit,
) {
    val palette = recorderPalette
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        shape = RecorderLargeShape,
        color = palette.surface,
        border = subtleCardBorder(),
        shadowElevation = 0.dp,
    ) {
        PrimaryActionButton(
            text = stringResource(R.string.library_delete_selected, count),
            onClick = onDelete,
            icon = AppIcon.CLOSE,
            enabled = count > 0,
            containerColor = palette.danger,
            contentColor = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
        )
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
    visibleItems: List<LibraryRecording>,
    selection: LibrarySelection,
    columns: Int,
    onPlay: (LibraryRecording) -> Unit,
    onShare: (LibraryRecording) -> Unit,
    onRename: (LibraryRecording) -> Unit,
    onDelete: (LibraryRecording) -> Unit,
    onTrim: (LibraryRecording) -> Unit,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val nowMs = remember(visibleItems) { System.currentTimeMillis() }
    val todayLabel = stringResource(R.string.library_today)
    val yesterdayLabel = stringResource(R.string.library_yesterday)
    val allLabel = stringResource(R.string.library_section_all)
    val locale = LocalConfiguration.current.locales[0]
    val sortOrder = state.sortOrder
    val sections = remember(visibleItems, sortOrder, nowMs, todayLabel, yesterdayLabel, allLabel, locale) {
        if (sortOrder == LibrarySortOrder.NEWEST) {
            RecordingLibraryGrouper.group(
                records = visibleItems,
                nowMs = nowMs,
                todayLabel = todayLabel,
                yesterdayLabel = yesterdayLabel,
                locale = locale,
            )
        } else {
            listOf(RecordingSection(title = allLabel, items = visibleItems))
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = modifier,
        contentPadding = PaddingValues(bottom = if (selection.active) 116.dp else 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        sections.forEachIndexed { sectionIndex, section ->
            item(
                key = "section-$sectionIndex-${section.title}",
                span = { GridItemSpan(maxLineSpan) },
            ) {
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
                        selectionActive = selection.active,
                        selected = item.id in selection.selectedIds,
                        onPlay = { onPlay(item) },
                        onToggle = { onToggle(item.id) },
                        onShare = { onShare(item) },
                        onRename = { onRename(item) },
                        onDelete = { onDelete(item) },
                        onTrim = { onTrim(item) },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryRow(
    recording: LibraryRecording,
    selectionActive: Boolean,
    selected: Boolean,
    onPlay: () -> Unit,
    onToggle: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onTrim: () -> Unit,
) {
    val palette = recorderPalette
    val interaction = remember { MutableInteractionSource() }
    val playLabel = stringResource(R.string.library_action_play)
    val selectLabel = stringResource(R.string.library_select_item)
    ZenCard(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.97f)
            .clip(RecorderCardShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = if (selectionActive) selectLabel else playLabel,
                onClick = if (selectionActive) onToggle else onPlay,
            ),
        shape = RecorderCardShape,
        border = if (selected) BorderStroke(1.5.dp, palette.accent) else subtleCardBorder(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RecordingThumbnail(
                    recording = recording,
                    selectionActive = selectionActive,
                    selected = selected,
                )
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
                }
            }
            if (!selectionActive) {
                Spacer(Modifier.height(10.dp))
                // 四个操作胶囊在窄屏 / 多列网格下放不下时自动换行
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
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
                    RowActionPill(
                        text = stringResource(R.string.library_action_rename),
                        icon = AppIcon.EDIT,
                        primary = false,
                        onClick = onRename,
                    )
                    if (recording.durationMs >= VideoTrimPolicy.MIN_DURATION_MS) {
                        RowActionPill(
                            text = stringResource(R.string.library_action_trim),
                            icon = AppIcon.TRIM,
                            primary = false,
                            onClick = onTrim,
                        )
                    }
                    RowActionPill(
                        text = stringResource(R.string.library_action_delete),
                        icon = AppIcon.DELETE,
                        primary = false,
                        danger = true,
                        onClick = onDelete,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecordingThumbnail(
    recording: LibraryRecording,
    selectionActive: Boolean,
    selected: Boolean,
) {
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
        if (selectionActive) {
            SelectionBadge(
                selected = selected,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp),
            )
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
private fun SelectionBadge(selected: Boolean, modifier: Modifier = Modifier) {
    val palette = recorderPalette
    if (selected) {
        Box(
            modifier = modifier
                .size(22.dp)
                .background(palette.accent, CircleShape)
                .border(1.5.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            AppIconImage(AppIcon.CHECK, Modifier.size(12.dp), palette.onAccent)
        }
    } else {
        Box(
            modifier = modifier
                .size(22.dp)
                .background(Color.Black.copy(alpha = 0.35f), CircleShape)
                .border(1.5.dp, Color.White, CircleShape),
        )
    }
}

@Composable
private fun RowActionPill(
    text: String,
    icon: AppIcon,
    primary: Boolean,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    val palette = recorderPalette
    val interaction = remember { MutableInteractionSource() }
    val container = when {
        danger -> palette.danger.copy(alpha = 0.12f)
        primary -> palette.accentSoft
        else -> palette.surfaceAlt
    }
    val content = when {
        danger -> palette.danger
        primary -> palette.onAccentSoft
        else -> palette.text
    }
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

    const val THUMB_WIDTH = 360
    const val THUMB_HEIGHT = 200
}
