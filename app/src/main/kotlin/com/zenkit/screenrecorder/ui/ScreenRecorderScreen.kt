package com.zenkit.screenrecorder.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.screenrecorder.R
import com.zenkit.screenrecorder.domain.launch.AppLaunchAction
import com.zenkit.screenrecorder.domain.recording.AudioSourcePolicy
import com.zenkit.screenrecorder.domain.recording.BitratePreset
import com.zenkit.screenrecorder.domain.recording.Countdown
import com.zenkit.screenrecorder.domain.recording.CountdownPreset
import com.zenkit.screenrecorder.domain.recording.FrameRatePreset
import com.zenkit.screenrecorder.domain.recording.LibraryRecording
import com.zenkit.screenrecorder.domain.recording.MicMutePolicy
import com.zenkit.screenrecorder.domain.recording.RecordingConfig
import com.zenkit.screenrecorder.domain.recording.RecordingConfigResolver
import com.zenkit.screenrecorder.domain.recording.RecordingFormatter
import com.zenkit.screenrecorder.domain.recording.RecordingSettings
import com.zenkit.screenrecorder.domain.recording.ResolutionPreset
import com.zenkit.screenrecorder.recorder.RecorderViewModel
import com.zenkit.screenrecorder.recorder.RecordingError
import com.zenkit.screenrecorder.recorder.RecordingStatus
import com.zenkit.screenrecorder.recorder.RecordingWarning
import com.zenkit.screenrecorder.recorder.SavedRecording
import com.zenkit.screenrecorder.recorder.ScreenRecorderUiState
import com.zenkit.screenrecorder.recorder.ScreenRecordingService
import com.zenkit.screenrecorder.recorder.isActiveRecording
import com.zenkit.screenrecorder.recorder.shouldAutoStartRecording
import com.zenkit.screenrecorder.ui.theme.RecorderCardShape
import com.zenkit.screenrecorder.ui.theme.RecorderHeroShape
import com.zenkit.screenrecorder.ui.theme.RecorderLargeShape
import com.zenkit.screenrecorder.ui.theme.RecorderMotion
import com.zenkit.screenrecorder.ui.theme.RecorderTileShape
import com.zenkit.screenrecorder.ui.theme.recorderPalette
import com.zenkit.screenrecorder.ui.theme.tonalPageBrush
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId

private enum class AppPage { HOME, LIBRARY }

private data class ScreenInfo(val width: Int, val height: Int, val densityDpi: Int)

/** 系统投屏授权结果 + 点击「开始录屏」那一刻解析好的录制参数。 */
private class ProjectionGrant(
    val resultCode: Int,
    val data: Intent,
    val config: RecordingConfig,
    val countdownMs: Long,
    val resolution: ResolutionPreset,
    val sourceWidth: Int,
    val sourceHeight: Int,
)

private enum class HeroStatus { IDLE, COUNTDOWN, RECORDING, PAUSED, SAVING }

@Composable
fun ScreenRecorderRoute(
    viewModel: RecorderViewModel,
    modifier: Modifier = Modifier,
    launchAction: AppLaunchAction? = null,
    onLaunchHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    val libraryState by viewModel.library.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val permissions = rememberRecorderPermissions()
    val haptics = rememberRecorderHaptics()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val sdkInt = Build.VERSION.SDK_INT
    val configuration = LocalConfiguration.current
    val screenInfo = remember(configuration) { currentScreenInfo(context) }
    val config = remember(settings, screenInfo, sdkInt) {
        RecordingConfigResolver.resolve(
            settings = settings,
            screenWidth = screenInfo.width,
            screenHeight = screenInfo.height,
            densityDpi = screenInfo.densityDpi,
            sdkInt = sdkInt,
        )
    }
    val audioNeedsPermission = AudioSourcePolicy.needsAudioPermission(
        settings.systemAudio,
        settings.microphone,
        sdkInt,
    )
    var pendingGrant by remember { mutableStateOf<ProjectionGrant?>(null) }
    var pendingDelete by remember { mutableStateOf<List<LibraryRecording>?>(null) }
    var pendingAutoStart by remember { mutableStateOf(false) }
    var pageName by rememberSaveable { mutableStateOf(AppPage.HOME.name) }
    val page = AppPage.valueOf(pageName)

    fun showMessage(text: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(text)
        }
    }

    fun runDelete(targets: List<LibraryRecording>) {
        viewModel.deleteRecordings(targets) { result ->
            if (result.failed) {
                showMessage(context.getString(R.string.library_delete_failed))
            } else {
                showMessage(context.getString(R.string.library_delete_done, result.deletedCount))
            }
        }
    }

    // Android 11+ 系统删除确认弹窗的回执：确认后执行删除，取消则保留
    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val targets = pendingDelete
        pendingDelete = null
        if (targets != null) {
            if (result.resultCode == Activity.RESULT_OK) {
                runDelete(targets)
            } else {
                showMessage(context.getString(R.string.library_delete_cancelled))
            }
        }
    }

    val projectionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val grant = ProjectionGrant(
                result.resultCode,
                data,
                config,
                settings.countdown.durationMs,
                settings.resolution,
                screenInfo.width,
                screenInfo.height,
            )
            if (grant.countdownMs > 0L) {
                pendingGrant = grant
            } else {
                // 0 秒倒计时段位：授权通过后不显示倒计时遮罩，直接开始录制
                ScreenRecordingService.start(
                    context.applicationContext,
                    grant.resultCode,
                    grant.data,
                    grant.config,
                    screenOffPause = settings.screenOffPause,
                    floatingControls = settings.floatingControls,
                    interruptionPause = settings.interruptionPause,
                    resolution = grant.resolution,
                    sourceWidth = grant.sourceWidth,
                    sourceHeight = grant.sourceHeight,
                )
            }
        } else {
            showMessage(context.getString(R.string.snackbar_countdown_cancelled))
        }
    }

    LaunchedEffect(state.error) {
        val error = state.error ?: return@LaunchedEffect
        val message = when (error) {
            RecordingError.START_FAILED -> R.string.error_start_failed
            RecordingError.TOO_SHORT -> R.string.error_too_short
            RecordingError.SAVE_FAILED -> R.string.error_save_failed
            RecordingError.RESTART_FAILED -> R.string.error_restart_failed
            RecordingError.INTERRUPTED -> R.string.error_recording_interrupted
        }
        showMessage(context.getString(message))
        viewModel.consumeError()
    }

    LaunchedEffect(state.saved) {
        val saved = state.saved ?: return@LaunchedEffect
        showMessage(context.getString(R.string.snackbar_saved, saved.fileName))
    }

    val onPrimaryClick: () -> Unit = primary@{
        when {
            state.status == RecordingStatus.RECORDING || state.status == RecordingStatus.PAUSED -> {
                haptics.confirm()
                ScreenRecordingService.stop(context.applicationContext)
            }

            state.status == RecordingStatus.SAVING || pendingGrant != null -> Unit

            else -> {
                val blocking = buildList {
                    if (audioNeedsPermission && !permissions.microphoneGranted) {
                        add(Manifest.permission.RECORD_AUDIO)
                    }
                    if (sdkInt < Build.VERSION_CODES.Q && !permissions.storageGranted) {
                        add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    }
                }
                val askNotification = sdkInt >= Build.VERSION_CODES.TIRAMISU &&
                    !permissions.notificationGranted &&
                    !permissions.notificationPermanentlyDenied
                if (blocking.isNotEmpty() || askNotification) {
                    val toRequest = buildList {
                        addAll(blocking)
                        if (askNotification) add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    permissions.requestPermissions(toRequest)
                    if (blocking.isNotEmpty()) {
                        showMessage(context.getString(R.string.snackbar_permission_missing))
                    }
                    return@primary
                }
                haptics.tick()
                val manager = context.getSystemService(MediaProjectionManager::class.java)
                // Android 14+ 允许在系统授权弹窗里选择「整个屏幕」或「单个应用」
                val intent = if (manager == null) {
                    null
                } else if (sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForUserChoice())
                } else {
                    manager.createScreenCaptureIntent()
                }
                if (intent == null) {
                    showMessage(context.getString(R.string.error_start_failed))
                } else {
                    runCatching { projectionLauncher.launch(intent) }
                        .onFailure { showMessage(context.getString(R.string.error_start_failed)) }
                }
            }
        }
    }

    val heroStatus = when {
        pendingGrant != null -> HeroStatus.COUNTDOWN
        state.status == RecordingStatus.RECORDING -> HeroStatus.RECORDING
        state.status == RecordingStatus.PAUSED -> HeroStatus.PAUSED
        state.status == RecordingStatus.SAVING -> HeroStatus.SAVING
        else -> HeroStatus.IDLE
    }
    val onPauseClick: () -> Unit = {
        haptics.tick()
        ScreenRecordingService.togglePause(context.applicationContext)
    }
    val onMicMuteClick: () -> Unit = {
        haptics.tick()
        ScreenRecordingService.toggleMicMute(context.applicationContext)
    }
    // 录制中修改清晰度 / 帧率 / 码率：立即通知服务按新参数分段重建；空闲时仅更新持久化设置
    val onResolutionChange: (ResolutionPreset) -> Unit = { preset ->
        viewModel.setResolution(preset)
        if (isActiveRecording(state.status)) {
            val current = viewModel.settings.value
            ScreenRecordingService.updateQuality(
                context.applicationContext,
                preset,
                current.frameRate.fps,
                current.bitrate.bps,
            )
        }
    }
    val onFrameRateChange: (FrameRatePreset) -> Unit = { preset ->
        viewModel.setFrameRate(preset)
        if (isActiveRecording(state.status)) {
            val current = viewModel.settings.value
            ScreenRecordingService.updateQuality(
                context.applicationContext,
                current.resolution,
                preset.fps,
                current.bitrate.bps,
            )
        }
    }
    val onBitrateChange: (BitratePreset) -> Unit = { preset ->
        viewModel.setBitrate(preset)
        if (isActiveRecording(state.status)) {
            val current = viewModel.settings.value
            ScreenRecordingService.updateQuality(
                context.applicationContext,
                current.resolution,
                current.frameRate.fps,
                preset.bps,
            )
        }
    }
    // 桌面快捷方式 / 磁贴入口：打开「我的录屏」或自动走一遍「开始录屏」
    LaunchedEffect(launchAction) {
        when (launchAction) {
            AppLaunchAction.OPEN_LIBRARY -> {
                pageName = AppPage.LIBRARY.name
                onLaunchHandled()
            }
            AppLaunchAction.START_RECORD -> {
                pageName = AppPage.HOME.name
                pendingAutoStart = true
                onLaunchHandled()
            }
            null -> Unit
        }
    }
    val countdownActive = pendingGrant != null
    LaunchedEffect(pendingAutoStart, page, state.status, countdownActive) {
        if (!pendingAutoStart || page != AppPage.HOME) return@LaunchedEffect
        pendingAutoStart = false
        // 录制中 / 保存中 / 倒计时进行中再次从外部入口触发时只忽略自动开始，不误操作主按钮（录制中主按钮是停止）
        if (shouldAutoStartRecording(state.status, countdownActive)) onPrimaryClick()
    }
    var lastSaved by remember { mutableStateOf<SavedRecording?>(null) }
    LaunchedEffect(state.saved) {
        state.saved?.let { lastSaved = it }
        if (state.saved != null && page == AppPage.LIBRARY) viewModel.refreshLibrary()
    }
    LaunchedEffect(page) {
        if (page == AppPage.LIBRARY) viewModel.refreshLibrary()
    }

    Box(modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                val enter = fadeIn(RecorderMotion.mediumTween()) +
                    slideInHorizontally(RecorderMotion.enterTween()) { full ->
                        if (forward) full / 5 else -full / 5
                    } +
                    scaleIn(RecorderMotion.enterTween(), initialScale = 0.97f)
                val exit = fadeOut(RecorderMotion.fastTween()) +
                    slideOutHorizontally(RecorderMotion.mediumTween()) { full ->
                        if (forward) -full / 8 else full / 8
                    }
                enter togetherWith exit
            },
            label = "pageTransition",
            modifier = Modifier.fillMaxSize(),
        ) { target ->
            when (target) {
                AppPage.HOME -> HomeContent(
                    wide = rememberWideLayout(),
                    state = state,
                    heroStatus = heroStatus,
                    config = config,
                    settings = settings,
                    permissions = permissions,
                    sdkInt = sdkInt,
                    audioNeedsPermission = audioNeedsPermission,
                    lastSaved = lastSaved,
                    onPrimaryClick = onPrimaryClick,
                    onPauseClick = onPauseClick,
                    onMicMuteClick = onMicMuteClick,
                    onOpenLibrary = {
                        haptics.tick()
                        pageName = AppPage.LIBRARY.name
                    },
                    onShareSaved = { saved ->
                        if (!RecordingSharer.share(context, saved)) {
                            showMessage(context.getString(R.string.snackbar_share_failed))
                        }
                    },
                    onDismissSaved = viewModel::consumeSaved,
                    haptics = haptics,
                    onResolution = onResolutionChange,
                    onFrameRate = onFrameRateChange,
                    onBitrate = onBitrateChange,
                    onSystemAudio = viewModel::setSystemAudio,
                    onMicrophone = viewModel::setMicrophone,
                    onMicNoiseSuppression = viewModel::setMicNoiseSuppression,
                    onScreenOffPause = viewModel::setScreenOffPause,
                    onFloatingControls = viewModel::setFloatingControls,
                    onInterruptionPause = viewModel::setInterruptionPause,
                    onRequestOverlayPermission = permissions.requestOverlayPermission,
                    overlayGranted = permissions.overlayGranted,
                    onCountdown = viewModel::setCountdown,
                    onDismissProjection = viewModel::dismissProjectionGuide,
                )

                AppPage.LIBRARY -> LibraryScreen(
                    state = libraryState,
                    onBack = { pageName = AppPage.HOME.name },
                    onRetry = viewModel::refreshLibrary,
                    onStartRecording = { pageName = AppPage.HOME.name },
                    onPlay = { recording ->
                        if (!RecordingSharer.play(context, recording)) {
                            showMessage(context.getString(R.string.snackbar_play_failed))
                        }
                    },
                    onShare = { recording ->
                        if (!RecordingSharer.share(context, recording.id, recording.fileName)) {
                            showMessage(context.getString(R.string.snackbar_share_failed))
                        }
                    },
                    onDelete = { records ->
                        val sender = viewModel.deleteConfirmation(records)
                        if (sender != null) {
                            pendingDelete = records
                            runCatching { deleteLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
                                .onFailure {
                                    pendingDelete = null
                                    showMessage(context.getString(R.string.library_delete_failed))
                                }
                        } else {
                            runDelete(records)
                        }
                    },
                    onRename = { recording, input ->
                        viewModel.renameRecording(recording, input) { result ->
                            if (result.failed) {
                                showMessage(context.getString(R.string.snackbar_rename_failed))
                            } else {
                                showMessage(context.getString(R.string.snackbar_rename_done, result.fileName.orEmpty()))
                            }
                        }
                    },
                    onTrim = { recording, startMs, endMs ->
                        viewModel.trimRecording(recording, startMs, endMs) { result ->
                            if (result.failed) {
                                showMessage(context.getString(R.string.snackbar_trim_failed))
                            } else {
                                showMessage(context.getString(R.string.snackbar_trim_done, result.fileName.orEmpty()))
                            }
                        }
                    },
                    onKeywordChange = viewModel::setLibraryKeyword,
                    onSortChange = viewModel::setLibrarySort,
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )

        val grant = pendingGrant
        if (grant != null) {
            CountdownHost(
                grant = grant,
                onComplete = {
                    if (pendingGrant === grant) {
                        pendingGrant = null
                        ScreenRecordingService.start(
                            context.applicationContext,
                            grant.resultCode,
                            grant.data,
                            grant.config,
                            screenOffPause = settings.screenOffPause,
                            floatingControls = settings.floatingControls,
                            interruptionPause = settings.interruptionPause,
                            resolution = grant.resolution,
                            sourceWidth = grant.sourceWidth,
                            sourceHeight = grant.sourceHeight,
                        )
                    }
                },
                onCancel = {
                    if (pendingGrant === grant) {
                        pendingGrant = null
                        showMessage(context.getString(R.string.snackbar_countdown_cancelled))
                    }
                },
            )
        }
    }
}

/**
 * 首页内容：窄屏（手机竖屏）单列纵向排列；宽屏（手机横屏 / 平板，可用宽度 ≥ 600dp）
 * 改为左右双栏——左栏为标题、录制主卡片、保存结果与录屏库入口，右栏为录制参数与使用引导，并限制内容区最大宽度。
 */
@Composable
private fun HomeContent(
    wide: Boolean,
    state: ScreenRecorderUiState,
    heroStatus: HeroStatus,
    config: RecordingConfig,
    settings: RecordingSettings,
    permissions: RecorderPermissions,
    sdkInt: Int,
    audioNeedsPermission: Boolean,
    lastSaved: SavedRecording?,
    onPrimaryClick: () -> Unit,
    onPauseClick: () -> Unit,
    onMicMuteClick: () -> Unit,
    onOpenLibrary: () -> Unit,
    onShareSaved: (SavedRecording) -> Unit,
    onDismissSaved: () -> Unit,
    haptics: RecorderHaptics,
    onResolution: (ResolutionPreset) -> Unit,
    onFrameRate: (FrameRatePreset) -> Unit,
    onBitrate: (BitratePreset) -> Unit,
    onSystemAudio: (Boolean) -> Unit,
    onMicrophone: (Boolean) -> Unit,
    onMicNoiseSuppression: (Boolean) -> Unit,
    onScreenOffPause: (Boolean) -> Unit,
    onFloatingControls: (Boolean) -> Unit,
    onInterruptionPause: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    overlayGranted: Boolean,
    onCountdown: (CountdownPreset) -> Unit,
    onDismissProjection: () -> Unit,
) {
    val configEditable = heroStatus == HeroStatus.IDLE
    val qualityEditable = configEditable ||
        heroStatus == HeroStatus.RECORDING ||
        heroStatus == HeroStatus.PAUSED
    val headerSection: @Composable () -> Unit = {
        StaggerReveal(index = 0, modifier = Modifier.fillMaxWidth()) { HeaderBlock() }
    }
    val heroSection: @Composable () -> Unit = {
        StaggerReveal(index = 1, modifier = Modifier.fillMaxWidth()) {
            HeroCard(
                status = heroStatus,
                elapsedMs = state.elapsedMs,
                configSummary = configSummary(config),
                onPrimaryClick = onPrimaryClick,
                onPauseClick = onPauseClick,
                micMuteAvailable = MicMutePolicy.supports(config.microphone),
                micMuted = state.micMuted,
                onMicMuteClick = onMicMuteClick,
            )
        }
    }
    val savedSection: @Composable () -> Unit = {
        AnimatedVisibility(
            visible = state.saved != null,
            enter = fadeIn(RecorderMotion.mediumTween()) +
                slideInVertically(RecorderMotion.enterTween()) { it / 3 } +
                expandVertically(RecorderMotion.enterTween()),
            exit = fadeOut(RecorderMotion.fastTween()) + shrinkVertically(RecorderMotion.mediumTween()),
        ) {
            lastSaved?.let { saved ->
                Column {
                    Spacer(Modifier.height(14.dp))
                    StaggerReveal(index = 2, modifier = Modifier.fillMaxWidth()) {
                        SavedCard(
                            saved = saved,
                            onShare = { onShareSaved(saved) },
                            onDismiss = onDismissSaved,
                        )
                    }
                }
            }
        }
    }
    val librarySection: @Composable () -> Unit = {
        StaggerReveal(index = 3, modifier = Modifier.fillMaxWidth()) {
            LibraryEntryCard(onClick = onOpenLibrary)
        }
    }
    val settingsSection: @Composable () -> Unit = {
        StaggerReveal(index = 4, modifier = Modifier.fillMaxWidth()) {
            SettingsCard(
                settings = settings,
                config = config,
                enabled = configEditable,
                qualityEnabled = qualityEditable,
                sdkInt = sdkInt,
                audioSystemSupported = AudioSourcePolicy.isSystemSupported(sdkInt),
                overlayGranted = overlayGranted,
                onRequestOverlayPermission = onRequestOverlayPermission,
                haptics = haptics,
                onResolution = onResolution,
                onFrameRate = onFrameRate,
                onBitrate = onBitrate,
                onSystemAudio = onSystemAudio,
                onMicrophone = onMicrophone,
                onMicNoiseSuppression = onMicNoiseSuppression,
                onScreenOffPause = onScreenOffPause,
                onFloatingControls = onFloatingControls,
                onInterruptionPause = onInterruptionPause,
                onCountdown = onCountdown,
            )
        }
    }
    val guideSection: @Composable () -> Unit = {
        StaggerReveal(index = 5, modifier = Modifier.fillMaxWidth()) {
            GuideCard(
                settings = settings,
                permissions = permissions,
                sdkInt = sdkInt,
                audioNeedsPermission = audioNeedsPermission,
                onDismissProjection = onDismissProjection,
            )
        }
    }
    Box(Modifier.fillMaxSize().background(tonalPageBrush())) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(12.dp))
            if (wide) {
                Row(
                    modifier = Modifier
                        .widthIn(max = AdaptiveLayout.WIDE_CONTENT_MAX_WIDTH_DP.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        headerSection()
                        Spacer(Modifier.height(18.dp))
                        heroSection()
                        savedSection()
                        Spacer(Modifier.height(14.dp))
                        librarySection()
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        settingsSection()
                        Spacer(Modifier.height(14.dp))
                        guideSection()
                    }
                }
            } else {
                headerSection()
                Spacer(Modifier.height(18.dp))
                heroSection()
                savedSection()
                Spacer(Modifier.height(14.dp))
                librarySection()
                Spacer(Modifier.height(14.dp))
                settingsSection()
                Spacer(Modifier.height(14.dp))
                guideSection()
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun CountdownHost(
    grant: ProjectionGrant,
    onComplete: () -> Unit,
    onCancel: () -> Unit,
) {
    val startMs = remember(grant) { SystemClock.elapsedRealtime() }
    val countdown = remember(grant) { Countdown.start(startMs, grant.countdownMs) }
    var nowMs by remember(grant) { mutableLongStateOf(startMs) }
    val currentOnComplete by rememberUpdatedState(onComplete)
    LaunchedEffect(grant) {
        while (true) {
            val now = SystemClock.elapsedRealtime()
            nowMs = now
            if (countdown.isFinished(now)) break
            delay(33L)
        }
        currentOnComplete()
    }
    CountdownOverlay(
        remainingSeconds = countdown.remainingSeconds(nowMs),
        progress = countdown.progress(nowMs),
        onCancel = onCancel,
    )
}

@Composable
private fun HeaderBlock() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.home_title),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        TagPill(text = stringResource(R.string.home_local_tag))
    }
}

@Composable
private fun HeroCard(
    status: HeroStatus,
    elapsedMs: Long,
    configSummary: String,
    onPrimaryClick: () -> Unit,
    onPauseClick: () -> Unit,
    micMuteAvailable: Boolean,
    micMuted: Boolean,
    onMicMuteClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = recordingAccent()
    val recording = status == HeroStatus.RECORDING
    val paused = status == HeroStatus.PAUSED
    val active = recording || paused
    val pillColor = when (status) {
        HeroStatus.IDLE -> scheme.onSurfaceVariant
        HeroStatus.COUNTDOWN -> scheme.primary
        HeroStatus.RECORDING -> accent
        HeroStatus.PAUSED -> scheme.tertiary
        HeroStatus.SAVING -> scheme.primary
    }
    val pillText = when (status) {
        HeroStatus.IDLE -> stringResource(R.string.status_idle)
        HeroStatus.COUNTDOWN -> stringResource(R.string.status_countdown)
        HeroStatus.RECORDING -> stringResource(R.string.status_recording)
        HeroStatus.PAUSED -> stringResource(R.string.status_paused)
        HeroStatus.SAVING -> stringResource(R.string.status_saving)
    }
    val hint = when (status) {
        HeroStatus.IDLE -> stringResource(R.string.hint_idle)
        HeroStatus.COUNTDOWN -> stringResource(R.string.hint_countdown)
        HeroStatus.RECORDING -> stringResource(R.string.hint_recording)
        HeroStatus.PAUSED -> stringResource(R.string.hint_paused)
        HeroStatus.SAVING -> stringResource(R.string.hint_saving)
    }
    val actionLabel = when (status) {
        HeroStatus.RECORDING, HeroStatus.PAUSED -> stringResource(R.string.action_stop)
        HeroStatus.SAVING -> stringResource(R.string.status_saving)
        else -> stringResource(R.string.action_start)
    }
    val timerColor by animateColorAsState(
        targetValue = if (active) accent else scheme.onSurface,
        animationSpec = RecorderMotion.mediumTween(),
        label = "heroTimerColor",
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) accent.copy(alpha = 0.45f) else scheme.outlineVariant.copy(alpha = 0.8f),
        animationSpec = RecorderMotion.mediumTween(),
        label = "heroBorderColor",
    )
    val cardColor by animateColorAsState(
        targetValue = if (active) lerp(scheme.surface, accent, 0.06f) else scheme.surface,
        animationSpec = RecorderMotion.mediumTween(),
        label = "heroCardColor",
    )

    ZenCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RecorderHeroShape,
        color = cardColor,
        border = BorderStroke(if (active) 1.5.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                AnimatedContent(
                    targetState = pillText,
                    transitionSpec = {
                        fadeIn(RecorderMotion.fastTween()) togetherWith fadeOut(RecorderMotion.fastTween())
                    },
                    label = "statusPillText",
                ) { text ->
                    StatusPill(
                        text = text,
                        color = pillColor,
                        pulsing = status == HeroStatus.RECORDING || status == HeroStatus.COUNTDOWN,
                    )
                }
                TagPill(text = stringResource(R.string.format_tag))
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = RecordingFormatter.formatDuration(elapsedMs),
                fontSize = 62.sp,
                fontWeight = FontWeight.Light,
                color = timerColor,
                style = TabularNumbers,
                maxLines = 1,
            )
            Spacer(Modifier.height(6.dp))
            AnimatedContent(
                targetState = hint,
                transitionSpec = {
                    fadeIn(RecorderMotion.mediumTween()) togetherWith fadeOut(RecorderMotion.fastTween())
                },
                label = "heroHint",
            ) { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            Spacer(Modifier.height(20.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (active) {
                    val pauseLabel = if (paused) {
                        stringResource(R.string.action_resume)
                    } else {
                        stringResource(R.string.action_pause)
                    }
                    CircleActionButton(
                        icon = if (paused) AppIcon.PLAY else AppIcon.PAUSE,
                        contentDescription = pauseLabel,
                        onClick = onPauseClick,
                        size = 56.dp,
                        iconSize = 22.dp,
                        containerColor = scheme.surfaceContainerHigh,
                        contentColor = scheme.onSurface,
                    )
                    Spacer(Modifier.width(20.dp))
                    if (micMuteAvailable) {
                        val micMuteLabel = if (micMuted) {
                            stringResource(R.string.action_unmute_mic)
                        } else {
                            stringResource(R.string.action_mute_mic)
                        }
                        CircleActionButton(
                            icon = if (micMuted) AppIcon.MUTE else AppIcon.MIC,
                            contentDescription = micMuteLabel,
                            onClick = onMicMuteClick,
                            size = 56.dp,
                            iconSize = 22.dp,
                            containerColor = if (micMuted) accent else scheme.surfaceContainerHigh,
                            contentColor = if (micMuted) Color.White else scheme.onSurface,
                        )
                        Spacer(Modifier.width(20.dp))
                    }
                }
                CircleActionButton(
                    icon = if (active) AppIcon.STOP else AppIcon.RECORD,
                    contentDescription = actionLabel,
                    onClick = onPrimaryClick,
                    size = 80.dp,
                    iconSize = 32.dp,
                    containerColor = if (active) accent else scheme.primary,
                    contentColor = if (active) Color.White else scheme.onPrimary,
                    enabled = status != HeroStatus.SAVING,
                    halo = recording,
                    loading = status == HeroStatus.SAVING,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = if (active) accent else scheme.primary,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = configSummary,
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SavedCard(
    saved: SavedRecording,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ZenCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RecorderLargeShape,
        color = scheme.surface,
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                ) {
                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        AppIconImage(AppIcon.CHECK, Modifier.size(20.dp), scheme.onPrimaryContainer)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.saved_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.saved_location),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = saved.fileName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(
                    R.string.saved_meta,
                    RecordingFormatter.formatDuration(saved.durationMs),
                    RecordingFormatter.formatSize(saved.sizeBytes),
                    RecordingFormatter.formatDate(saved.savedAtMs, System.currentTimeMillis(), ZoneId.systemDefault()),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            saved.warnings.forEach { warning ->
                Spacer(Modifier.height(10.dp))
                when (warning) {
                    RecordingWarning.AUDIO_FAILED -> InfoBanner(
                        text = stringResource(R.string.saved_audio_warning),
                        tint = scheme.error,
                    )

                    RecordingWarning.AUDIO_PERMISSION -> InfoBanner(
                        text = stringResource(R.string.saved_audio_permission_warning),
                        tint = scheme.error,
                    )

                    RecordingWarning.AUDIO_ENDED_EARLY -> InfoBanner(
                        text = stringResource(R.string.saved_audio_ended_warning),
                        tint = scheme.error,
                    )

                    RecordingWarning.VIDEO_ADJUSTED -> InfoBanner(
                        text = stringResource(R.string.saved_video_warning),
                        tint = scheme.error,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PrimaryActionButton(
                    text = stringResource(R.string.action_share_saved),
                    onClick = onShare,
                    icon = AppIcon.SHARE,
                    modifier = Modifier.weight(1f),
                )
                SecondaryActionButton(
                    text = stringResource(R.string.action_got_it),
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 首页入口卡片：进入「我的录屏」列表。 */
@Composable
private fun LibraryEntryCard(onClick: () -> Unit) {
    val palette = recorderPalette
    val interaction = remember { MutableInteractionSource() }
    ZenCard(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.97f)
            .clip(RecorderCardShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = stringResource(R.string.library_title),
                onClick = onClick,
            ),
        shape = RecorderCardShape,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RecorderTileShape,
                color = palette.accentSoft,
                contentColor = palette.onAccentSoft,
            ) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    AppIconImage(AppIcon.LIBRARY, Modifier.size(22.dp), palette.onAccentSoft)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.library_entry_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.text,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.library_entry_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
            }
            AppIconImage(AppIcon.CHEVRON, Modifier.size(18.dp), palette.muted)
        }
    }
}

@Composable
private fun SettingsCard(
    settings: RecordingSettings,
    config: RecordingConfig,
    enabled: Boolean,
    qualityEnabled: Boolean,
    sdkInt: Int,
    audioSystemSupported: Boolean,
    overlayGranted: Boolean,
    onRequestOverlayPermission: () -> Unit,
    haptics: RecorderHaptics,
    onResolution: (ResolutionPreset) -> Unit,
    onFrameRate: (FrameRatePreset) -> Unit,
    onBitrate: (BitratePreset) -> Unit,
    onSystemAudio: (Boolean) -> Unit,
    onMicrophone: (Boolean) -> Unit,
    onMicNoiseSuppression: (Boolean) -> Unit,
    onScreenOffPause: (Boolean) -> Unit,
    onFloatingControls: (Boolean) -> Unit,
    onInterruptionPause: (Boolean) -> Unit,
    onCountdown: (CountdownPreset) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ZenCard(modifier = Modifier.fillMaxWidth(), shape = RecorderCardShape) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = scheme.onSurface,
                )
                if (!enabled) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIconImage(AppIcon.LOCK, Modifier.size(14.dp), scheme.onSurfaceVariant)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.settings_locked_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))

            SectionLabel(stringResource(R.string.settings_section_video))
            if (!enabled && qualityEnabled) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.settings_quality_live_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            SectionLabel(stringResource(R.string.settings_resolution))
            Spacer(Modifier.height(6.dp))
            OptionRow(
                options = ResolutionPreset.entries.map {
                    ChipOption(it, resolutionLabel(it), null)
                },
                selected = settings.resolution,
                enabled = qualityEnabled,
                haptics = haptics,
                onSelect = onResolution,
            )

            Spacer(Modifier.height(14.dp))
            SectionLabel(stringResource(R.string.settings_frame_rate))
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.settings_frame_rate_hint),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            OptionRow(
                options = FrameRatePreset.entries.map {
                    ChipOption(it, stringResource(R.string.frame_rate_value, it.fps), null)
                },
                selected = settings.frameRate,
                enabled = qualityEnabled,
                haptics = haptics,
                onSelect = onFrameRate,
            )

            Spacer(Modifier.height(14.dp))
            SectionLabel(stringResource(R.string.settings_bitrate))
            Spacer(Modifier.height(8.dp))
            OptionRow(
                options = BitratePreset.entries.map {
                    ChipOption(it, bitrateLabel(it), RecordingFormatter.formatBitrate(it.bps))
                },
                selected = settings.bitrate,
                enabled = qualityEnabled,
                haptics = haptics,
                onSelect = onBitrate,
            )

            Spacer(Modifier.height(14.dp))
            SectionLabel(stringResource(R.string.settings_video_codec))
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.video_codec_h264),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
            )

            Spacer(Modifier.height(16.dp))
            SectionLabel(stringResource(R.string.settings_section_audio))
            Spacer(Modifier.height(6.dp))
            SettingSwitchRow(
                title = stringResource(R.string.audio_system_title),
                description = if (audioSystemSupported) {
                    stringResource(R.string.audio_system_desc)
                } else {
                    stringResource(R.string.audio_system_unsupported)
                },
                checked = settings.systemAudio && audioSystemSupported,
                enabled = enabled && audioSystemSupported,
                onCheckedChange = onSystemAudio,
            )
            SettingSwitchRow(
                title = stringResource(R.string.audio_microphone_title),
                description = stringResource(R.string.audio_microphone_desc),
                checked = settings.microphone,
                enabled = enabled,
                onCheckedChange = onMicrophone,
            )
            SettingSwitchRow(
                title = stringResource(R.string.mic_noise_suppression_title),
                description = stringResource(R.string.mic_noise_suppression_desc),
                checked = settings.micNoiseSuppression,
                enabled = enabled,
                onCheckedChange = onMicNoiseSuppression,
            )

            Spacer(Modifier.height(16.dp))
            SectionLabel(stringResource(R.string.settings_section_other))
            Spacer(Modifier.height(6.dp))
            SettingSwitchRow(
                title = stringResource(R.string.screen_off_pause_title),
                description = stringResource(R.string.screen_off_pause_desc),
                checked = settings.screenOffPause,
                enabled = enabled,
                onCheckedChange = onScreenOffPause,
            )
            SettingSwitchRow(
                title = stringResource(R.string.interruption_pause_title),
                description = stringResource(R.string.interruption_pause_desc),
                checked = settings.interruptionPause,
                enabled = enabled,
                onCheckedChange = onInterruptionPause,
            )
            SettingSwitchRow(
                title = stringResource(R.string.floating_controls_title),
                description = stringResource(R.string.floating_controls_desc),
                checked = settings.floatingControls,
                enabled = enabled,
                onCheckedChange = onFloatingControls,
            )
            if (settings.floatingControls && !overlayGranted) {
                Spacer(Modifier.height(8.dp))
                InfoBanner(text = stringResource(R.string.guide_overlay_body))
                Spacer(Modifier.height(8.dp))
                SecondaryActionButton(
                    text = stringResource(R.string.guide_overlay_action),
                    onClick = onRequestOverlayPermission,
                    enabled = enabled,
                )
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.settings_privacy_title),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.settings_privacy_note),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(14.dp))
            SectionLabel(stringResource(R.string.settings_countdown))
            Spacer(Modifier.height(8.dp))
            OptionRow(
                options = CountdownPreset.entries.map { preset ->
                    val label = if (preset.usesCountdown) {
                        stringResource(R.string.countdown_value, preset.seconds)
                    } else {
                        stringResource(R.string.countdown_off)
                    }
                    ChipOption(preset, label, null)
                },
                selected = settings.countdown,
                enabled = enabled,
                haptics = haptics,
                onSelect = onCountdown,
            )

            Spacer(Modifier.height(14.dp))
            val estimate = RecordingFormatter.estimateBytesPerMinute(config.bitrateBps, config.hasAudio)
            Text(
                text = if (!config.hasAudio) {
                    stringResource(
                        R.string.settings_estimate_video_only,
                        RecordingFormatter.formatSize(estimate),
                        config.width,
                        config.height,
                    )
                } else {
                    stringResource(
                        R.string.settings_estimate,
                        RecordingFormatter.formatSize(estimate),
                        config.width,
                        config.height,
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GuideCard(
    settings: RecordingSettings,
    permissions: RecorderPermissions,
    sdkInt: Int,
    audioNeedsPermission: Boolean,
    onDismissProjection: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ZenCard(modifier = Modifier.fillMaxWidth(), shape = RecorderCardShape) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconImage(AppIcon.INFO, Modifier.size(18.dp), scheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.guide_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = scheme.onSurface,
                )
            }
            Spacer(Modifier.height(14.dp))

            GuideRow(
                icon = AppIcon.LOCK,
                title = stringResource(R.string.guide_projection_title),
                body = stringResource(R.string.guide_projection_body),
                actionText = if (!settings.projectionGuideDismissed) stringResource(R.string.action_got_it) else null,
                onAction = if (!settings.projectionGuideDismissed) onDismissProjection else null,
            )

            if (audioNeedsPermission && !permissions.microphoneGranted) {
                GuideDivider()
                if (permissions.microphonePermanentlyDenied) {
                    GuideRow(
                        icon = AppIcon.MIC,
                        title = stringResource(R.string.guide_microphone_title),
                        body = stringResource(R.string.guide_permanently_denied),
                        actionText = stringResource(R.string.action_open_settings),
                        onAction = permissions.openSettings,
                    )
                } else {
                    GuideRow(
                        icon = AppIcon.MIC,
                        title = stringResource(R.string.guide_microphone_title),
                        body = stringResource(R.string.guide_microphone_body),
                        actionText = stringResource(R.string.action_allow_microphone),
                        onAction = { permissions.requestPermissions(listOf(Manifest.permission.RECORD_AUDIO)) },
                    )
                }
            }

            if (sdkInt >= Build.VERSION_CODES.TIRAMISU && !permissions.notificationGranted) {
                GuideDivider()
                if (permissions.notificationPermanentlyDenied) {
                    GuideRow(
                        icon = AppIcon.BELL,
                        title = stringResource(R.string.guide_notification_title),
                        body = stringResource(R.string.guide_permanently_denied),
                        actionText = stringResource(R.string.action_open_settings),
                        onAction = permissions.openSettings,
                    )
                } else {
                    GuideRow(
                        icon = AppIcon.BELL,
                        title = stringResource(R.string.guide_notification_title),
                        body = stringResource(R.string.guide_notification_body),
                        actionText = stringResource(R.string.action_allow_notification),
                        onAction = { permissions.requestPermissions(listOf(Manifest.permission.POST_NOTIFICATIONS)) },
                    )
                }
            }

            if (sdkInt < Build.VERSION_CODES.Q && !permissions.storageGranted) {
                GuideDivider()
                if (permissions.storagePermanentlyDenied) {
                    GuideRow(
                        icon = AppIcon.LOCK,
                        title = stringResource(R.string.guide_storage_title),
                        body = stringResource(R.string.guide_permanently_denied),
                        actionText = stringResource(R.string.action_open_settings),
                        onAction = permissions.openSettings,
                    )
                } else {
                    GuideRow(
                        icon = AppIcon.LOCK,
                        title = stringResource(R.string.guide_storage_title),
                        body = stringResource(R.string.guide_storage_body),
                        actionText = stringResource(R.string.action_allow_storage),
                        onAction = { permissions.requestPermissions(listOf(Manifest.permission.WRITE_EXTERNAL_STORAGE)) },
                    )
                }
            }

            if (permissions.microphoneGranted || !audioNeedsPermission) {
                val allGood = permissions.notificationGranted &&
                    permissions.storageGranted &&
                    (!audioNeedsPermission || permissions.microphoneGranted)
                if (allGood) {
                    GuideDivider()
                    GuideRow(
                        icon = AppIcon.CHECK,
                        title = if (!audioNeedsPermission) {
                            stringResource(R.string.guide_audio_off_hint)
                        } else {
                            stringResource(R.string.guide_all_good)
                        },
                        body = if (!audioNeedsPermission) {
                            stringResource(R.string.guide_all_good)
                        } else {
                            stringResource(R.string.guide_projection_body)
                        },
                        actionText = null,
                        onAction = null,
                        done = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun GuideDivider() {
    Box(
        Modifier
            .padding(vertical = 12.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    )
}

private data class ChipOption<T>(
    val value: T,
    val label: String,
    val sublabel: String?,
    val enabled: Boolean = true,
)

@Composable
private fun <T> OptionRow(
    options: List<ChipOption<T>>,
    selected: T,
    enabled: Boolean,
    haptics: RecorderHaptics,
    onSelect: (T) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            OptionChip(
                label = option.label,
                sublabel = option.sublabel,
                selected = option.value == selected,
                enabled = enabled && option.enabled,
                onClick = {
                    if (option.value != selected) haptics.tick()
                    onSelect(option.value)
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun resolutionLabel(preset: ResolutionPreset): String = when (preset) {
    ResolutionPreset.NATIVE -> stringResource(R.string.resolution_native)
    ResolutionPreset.P1080 -> stringResource(R.string.resolution_1080p)
    ResolutionPreset.P720 -> stringResource(R.string.resolution_720p)
    ResolutionPreset.P480 -> stringResource(R.string.resolution_480p)
}

@Composable
private fun bitrateLabel(preset: BitratePreset): String = when (preset) {
    BitratePreset.LOW -> stringResource(R.string.bitrate_low)
    BitratePreset.STANDARD -> stringResource(R.string.bitrate_standard)
    BitratePreset.HIGH -> stringResource(R.string.bitrate_high)
}

@Composable
private fun configSummary(config: RecordingConfig): String {
    val audio = when {
        config.systemAudio && config.microphone -> stringResource(R.string.audio_summary_both)
        config.systemAudio -> stringResource(R.string.audio_summary_system)
        config.microphone -> stringResource(R.string.audio_summary_microphone)
        else -> stringResource(R.string.audio_none)
    }
    return "${config.width}×${config.height} · ${stringResource(R.string.frame_rate_value, config.frameRate)} · " +
        "${RecordingFormatter.formatBitrate(config.bitrateBps)} · $audio"
}

private fun currentScreenInfo(context: Context): ScreenInfo {
    val densityDpi = context.resources.displayMetrics.densityDpi
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val wm = context.getSystemService(WindowManager::class.java)
        val bounds = wm?.maximumWindowMetrics?.bounds
        if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
            return ScreenInfo(bounds.width(), bounds.height(), densityDpi)
        }
    }
    val metrics = context.resources.displayMetrics
    return ScreenInfo(metrics.widthPixels, metrics.heightPixels, densityDpi)
}
