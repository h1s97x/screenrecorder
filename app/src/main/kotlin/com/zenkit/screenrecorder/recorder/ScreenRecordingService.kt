package com.zenkit.screenrecorder.recorder

import android.app.Activity
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Display
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.zenkit.screenrecorder.ScreenRecorderApplication
import com.zenkit.screenrecorder.data.AndroidScreenRecorder
import com.zenkit.screenrecorder.data.ScreenRecorderEngine
import com.zenkit.screenrecorder.domain.recording.ActiveTimeTracker
import com.zenkit.screenrecorder.domain.recording.AudioInterruptionPolicy
import com.zenkit.screenrecorder.domain.recording.AudioInterruptionReason
import com.zenkit.screenrecorder.domain.recording.CaptureResizePolicy
import com.zenkit.screenrecorder.domain.recording.MicMutePolicy
import com.zenkit.screenrecorder.domain.recording.ProjectionLifecyclePolicy
import com.zenkit.screenrecorder.domain.recording.ProjectionRevokeAction
import com.zenkit.screenrecorder.domain.recording.RecordingConfig
import com.zenkit.screenrecorder.domain.recording.RecordingNaming
import com.zenkit.screenrecorder.domain.recording.RecordingQuality
import com.zenkit.screenrecorder.domain.recording.RecordingQualityPolicy
import com.zenkit.screenrecorder.domain.recording.RecordingRotation
import com.zenkit.screenrecorder.domain.recording.RecordingSession
import com.zenkit.screenrecorder.domain.recording.RecordingSessionStore
import com.zenkit.screenrecorder.domain.recording.ResolutionPreset
import com.zenkit.screenrecorder.domain.recording.ScreenOffPolicy
import com.zenkit.screenrecorder.domain.recording.SystemAudioTogglePolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 持有 MediaProjection 与编码管线的前台服务（foregroundServiceType=mediaProjection[|microphone]）。
 * 录制期间保持托盘通知与计时，停止后把 MP4 写入相册 Movies/ScreenRecorder 并发出可分享通知。
 */
class ScreenRecordingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var engine: ScreenRecorderEngine? = null
    private var projection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var tempFile: File? = null
    private var fileName: String? = null
    private var width = 0
    private var height = 0
    private val activeTime = ActiveTimeTracker()

    @Volatile
    private var paused = false
    private var stopping = false
    private var destroyed = false
    private var projectionRevoked = false
    private var tickerJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastNotifiedSecond = -1L
    private var recordingConfig: RecordingConfig? = null
    private var segmentStartActiveMs = 0L
    private var displayManager: DisplayManager? = null
    private var displayListener: DisplayManager.DisplayListener? = null
    private var rebuilding = false
    private var pendingStopAfterRebuild = false
    private var pendingResizeWidth = 0
    private var pendingResizeHeight = 0
    private var pendingQuality: RecordingQuality? = null
    private var resolutionPreset: ResolutionPreset = ResolutionPreset.NATIVE
    private var sourceWidth = 0
    private var sourceHeight = 0
    private var micMuted = false
    private var systemMuted = false
    private var screenOffPauseEnabled = true
    private var floatingControlsEnabled = true
    private var screenOffPaused = false
    private var screenOffSinceMs = 0L
    private var screenReceiver: BroadcastReceiver? = null
    private var interruptionPauseEnabled = true
    private var pausedByInterruption: AudioInterruptionReason? = null
    private var micSilenced = false
    private var noisyReceiver: BroadcastReceiver? = null
    private var audioRecordingCallback: AudioManager.AudioRecordingCallback? = null
    private var overlay: RecordingOverlayWindow? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> handleStart(intent)
            ACTION_STOP -> stopAndSave()
            ACTION_TOGGLE_PAUSE -> togglePause()
            ACTION_TOGGLE_MIC_MUTE -> toggleMicMute()
            ACTION_TOGGLE_SYSTEM_AUDIO -> toggleSystemAudio()
            ACTION_UPDATE_QUALITY -> handleQualityChange(intent)
            else -> if (engine == null && !stopping) stopSelf()
        }
        // 不自动重建：MediaProjection 授权令牌不可复用，进程重建后无法恢复投屏；
        // 遗留的未封口文件通过录制会话标记在下次启动时清理并提示（见 App 恢复流程）。
        return START_NOT_STICKY
    }

    private fun handleStart(intent: Intent) {
        if (destroyed || engine != null || stopping || rebuilding) return
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        val config = RecordingConfig(
            width = intent.getIntExtra(EXTRA_WIDTH, 0),
            height = intent.getIntExtra(EXTRA_HEIGHT, 0),
            frameRate = intent.getIntExtra(EXTRA_FRAME_RATE, 30),
            bitrateBps = intent.getIntExtra(EXTRA_BITRATE, 8_000_000),
            systemAudio = intent.getBooleanExtra(EXTRA_SYSTEM_AUDIO, false),
            microphone = intent.getBooleanExtra(EXTRA_MICROPHONE, false),
            densityDpi = intent.getIntExtra(EXTRA_DENSITY_DPI, 320),
            micNoiseSuppression = intent.getBooleanExtra(EXTRA_MIC_NOISE_SUPPRESSION, true),
        )
        if (resultCode != Activity.RESULT_OK || resultData == null || config.width <= 0 || config.height <= 0) {
            failStart()
            return
        }
        width = config.width
        height = config.height
        recordingConfig = config
        segmentStartActiveMs = 0L
        rebuilding = false
        pendingStopAfterRebuild = false
        pendingResizeWidth = 0
        pendingResizeHeight = 0
        pendingQuality = null
        resolutionPreset = ResolutionPreset.fromKey(intent.getStringExtra(EXTRA_RESOLUTION)) ?: ResolutionPreset.NATIVE
        sourceWidth = intent.getIntExtra(EXTRA_SOURCE_WIDTH, 0).takeIf { it > 0 } ?: config.width
        sourceHeight = intent.getIntExtra(EXTRA_SOURCE_HEIGHT, 0).takeIf { it > 0 } ?: config.height
        micMuted = false
        systemMuted = false
        screenOffPaused = false
        screenOffSinceMs = 0L
        screenOffPauseEnabled = intent.getBooleanExtra(EXTRA_SCREEN_OFF_PAUSE, true)
        floatingControlsEnabled = intent.getBooleanExtra(EXTRA_FLOATING_CONTROLS, true)
        interruptionPauseEnabled = intent.getBooleanExtra(EXTRA_INTERRUPTION_PAUSE, true)
        pausedByInterruption = null
        micSilenced = false

        val fgsType = if (config.microphone) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        }
        projectionRevoked = false
        try {
            ScreenRecordingNotifier.ensureChannels(this)
            // Android 14+ 合规顺序：先以 mediaProjection（及 microphone）类型进入前台并展示通知，
            // 再调用 getMediaProjection 获取投影令牌；失败则立即退出前台。
            ServiceCompat.startForeground(
                this,
                ScreenRecordingNotifier.ONGOING_ID,
                ScreenRecordingNotifier.buildOngoing(
                    this,
                    0L,
                    paused = false,
                    systemAudioAvailable = config.systemAudio,
                    systemAudioMuted = false,
                    micMuteAvailable = MicMutePolicy.supports(config.microphone),
                    micMuted = false,
                ),
                fgsType,
            )
        } catch (_: Throwable) {
            failStart()
            return
        }

        // Android 14+ 要求先以 mediaProjection 类型进入前台，再获取 MediaProjection 并注册回调
        val manager = getSystemService(MediaProjectionManager::class.java)
        val mediaProjection = try {
            manager?.getMediaProjection(resultCode, resultData)
        } catch (_: Throwable) {
            null
        }
        if (mediaProjection == null) {
            failStart()
            return
        }
        projection = mediaProjection
        // Android 14+ 要求在使用投影创建虚拟屏之前注册 Callback，系统停止投屏时立即收到 onStop
        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                // 仅处理当前投影的回调，避免上一次投影的滞后回调误触发新录制收尾
                if (projection !== mediaProjection) return
                onProjectionStoppedBySystem()
            }

            override fun onCapturedContentResize(width: Int, height: Int) {
                // Android 14+：单个应用录制时被录内容尺寸变化，按新尺寸重建分段
                if (projection !== mediaProjection) return
                handleCapturedContentResize(width, height)
            }
        }
        mediaProjection.registerCallback(callback, Handler(Looper.getMainLooper()))
        projectionCallback = callback

        val output = File(cacheDir, "screenrecording_${System.currentTimeMillis()}.mp4")
        val recorder = AndroidScreenRecorder(applicationContext, config)
        try {
            recorder.start(mediaProjection, output)
        } catch (_: Throwable) {
            runCatching { output.delete() }
            releaseProjection()
            clearSession()
            micMuted = false
            systemMuted = false
            ScreenRecorderController.update {
                it.copy(
                    status = RecordingStatus.IDLE,
                    elapsedMs = 0L,
                    error = RecordingError.START_FAILED,
                    micMuted = false,
                    systemAudioMuted = false,
                    systemAudioAvailable = false,
                    microphoneAvailable = false,
                )
            }
            stopForegroundCompat()
            stopSelf()
            return
        }

        engine = recorder
        tempFile = output
        fileName = RecordingNaming.defaultName(System.currentTimeMillis())
        markSessionActive(output)
        paused = false
        micMuted = false
        systemMuted = false
        screenOffPaused = false
        screenOffSinceMs = 0L
        activeTime.start(SystemClock.elapsedRealtime())
        lastNotifiedSecond = -1L
        acquireWakeLock()
        ScreenRecorderController.update {
            it.copy(
                status = RecordingStatus.RECORDING,
                elapsedMs = 0L,
                saved = null,
                error = null,
                micMuted = false,
                systemAudioMuted = false,
                systemAudioAvailable = config.systemAudio,
                microphoneAvailable = config.microphone,
            )
        }
        startTicker()
        registerDisplayListener()
        registerScreenReceiver()
        registerInterruptionListeners()
        if (floatingControlsEnabled) {
            val window = RecordingOverlayWindow(
                context = this,
                onSystemAudio = { toggleSystemAudio() },
                onMicrophone = { toggleMicMute() },
                onPause = { togglePause() },
                onStop = { stopAndSave() },
            )
            window.show()
            overlay = window
            updateOverlay(0L)
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive && !stopping && engine != null) {
                val now = SystemClock.elapsedRealtime()
                if (ScreenOffPolicy.shouldAutoStop(screenOffPaused, screenOffSinceMs, now)) {
                    stopAndSave()
                    return@launch
                }
                val elapsed = activeTime.elapsedMs(now)
                ScreenRecorderController.update { state ->
                    if (isActiveRecording(state.status)) state.copy(elapsedMs = elapsed) else state
                }
                val second = elapsed / 1000L
                // 暂停期间计时冻结，不重复刷新通知（避免把暂停文案刷回录制文案）
                if (!paused && second != lastNotifiedSecond) {
                    lastNotifiedSecond = second
                    updateOngoingNotification(elapsed, paused = false)
                }
                if (!paused) updateOverlay(elapsed)
                delay(TICK_INTERVAL_MS)
            }
        }
    }

    private fun togglePause() {
        if (stopping || rebuilding) return
        val currentEngine = engine ?: return
        val now = SystemClock.elapsedRealtime()
        if (paused) {
            activeTime.resume(now)
            currentEngine.resume()
            paused = false
            pausedByInterruption = null
            screenOffPaused = false
            screenOffSinceMs = 0L
            lastNotifiedSecond = -1L
            ScreenRecorderController.update { it.copy(status = RecordingStatus.RECORDING) }
        } else {
            activeTime.pause(now)
            currentEngine.pause()
            paused = true
            pausedByInterruption = null
            screenOffPaused = false
            screenOffSinceMs = 0L
            ScreenRecorderController.update { it.copy(status = RecordingStatus.PAUSED) }
        }
        refreshNotificationAndOverlay(now)
    }

    private fun refreshNotificationAndOverlay(now: Long) {
        val elapsed = activeTime.elapsedMs(now)
        updateOngoingNotification(elapsed, paused)
        updateOverlay(elapsed)
    }

    /** 通知与浮窗共用同一份音源可用 / 静音状态，保证录制、暂停与音轨切换后两处显示一致。 */
    private fun updateOngoingNotification(elapsedMs: Long, paused: Boolean) {
        val config = recordingConfig
        ScreenRecordingNotifier.updateOngoing(
            this,
            elapsedMs,
            paused = paused,
            systemAudioAvailable = config?.systemAudio ?: false,
            systemAudioMuted = systemMuted,
            micMuteAvailable = micMuteAvailable(),
            micMuted = micMuted,
        )
    }

    private fun updateOverlay(elapsed: Long) {
        val config = recordingConfig ?: return
        overlay?.update(
            elapsedMs = elapsed,
            paused = paused,
            systemAvailable = config.systemAudio,
            systemMuted = systemMuted,
            micAvailable = config.microphone,
            micMuted = micMuted,
        )
    }

    private fun micMuteAvailable(): Boolean =
        MicMutePolicy.supports(recordingConfig?.microphone ?: false)

    private fun sessionStore(): RecordingSessionStore =
        (application as ScreenRecorderApplication).container.recordingSessionStore

    private fun markSessionActive(file: File) {
        sessionStore().markActive(
            RecordingSession(startedAtMs = System.currentTimeMillis(), tempFile = file.absolutePath),
        )
    }

    private fun clearSession() {
        sessionStore().clear()
    }

    /** MediaProjection.Callback.onStop：系统撤销投影（用户从系统界面停止投屏等）时的分支处理。 */
    private fun onProjectionStoppedBySystem() {
        if (projectionRevoked || destroyed) return
        projectionRevoked = true
        val action = ProjectionLifecyclePolicy.onRevoked(
            stopping = stopping,
            rebuilding = rebuilding,
            hasEngine = engine != null,
            hasSession = tempFile != null,
        )
        when (action) {
            ProjectionRevokeAction.IGNORE -> Unit
            ProjectionRevokeAction.STOP_AND_SAVE -> {
                // 系统已撤销投屏：录制无法继续，把已录内容尽量保存并收尾（重建中则等分段保存后收尾）
                stopAndSave()
            }

            ProjectionRevokeAction.CLEANUP -> cleanupAfterRevoke()
        }
    }

    /** 系统撤销投影但没有进行中的录制会话：仅清理前台状态、浮窗与通知。 */
    private fun cleanupAfterRevoke() {
        tickerJob?.cancel()
        tickerJob = null
        unregisterDisplayListener()
        endActivePresentation()
        recordingConfig = null
        micMuted = false
        systemMuted = false
        screenOffPaused = false
        screenOffSinceMs = 0L
        clearSession()
        releaseProjection()
        releaseWakeLock()
        if (ScreenRecorderController.state.value.status != RecordingStatus.IDLE) {
            ScreenRecorderController.update {
                it.copy(
                    status = RecordingStatus.IDLE,
                    elapsedMs = 0L,
                    micMuted = false,
                    systemAudioMuted = false,
                    systemAudioAvailable = false,
                    microphoneAvailable = false,
                )
            }
        }
        stopForegroundCompat()
        stopSelf()
    }

    private fun toggleMicMute() {
        if (stopping) return
        val config = recordingConfig ?: return
        if (!MicMutePolicy.supports(config.microphone)) return
        val next = MicMutePolicy.toggled(micMuted, config.microphone)
        micMuted = next
        engine?.setMicMuted(next)
        ScreenRecorderController.update { state ->
            if (isActiveRecording(state.status)) state.copy(micMuted = next) else state
        }
        refreshNotificationAndOverlay(SystemClock.elapsedRealtime())
    }

    private fun toggleSystemAudio() {
        if (stopping) return
        val config = recordingConfig ?: return
        if (!SystemAudioTogglePolicy.supports(config.systemAudio)) return
        val next = SystemAudioTogglePolicy.toggled(systemMuted, config.systemAudio)
        systemMuted = next
        engine?.setSystemAudioMuted(next)
        ScreenRecorderController.update { state ->
            if (isActiveRecording(state.status)) state.copy(systemAudioMuted = next) else state
        }
        refreshNotificationAndOverlay(SystemClock.elapsedRealtime())
    }

    private fun registerScreenReceiver() {
        if (screenReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> handleScreenOff()
                    Intent.ACTION_SCREEN_ON -> handleScreenOn()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        runCatching {
            ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }.onSuccess { screenReceiver = receiver }
    }

    private fun unregisterScreenReceiver() {
        val receiver = screenReceiver ?: return
        screenReceiver = null
        runCatching { unregisterReceiver(receiver) }
    }

    private fun handleScreenOff() {
        if (stopping || rebuilding || engine == null) return
        if (!ScreenOffPolicy.shouldPauseOnScreenOff(screenOffPauseEnabled, recording = true, alreadyPaused = paused)) {
            return
        }
        val now = SystemClock.elapsedRealtime()
        activeTime.pause(now)
        engine?.pause()
        paused = true
        pausedByInterruption = null
        screenOffPaused = true
        screenOffSinceMs = now
        ScreenRecorderController.update { it.copy(status = RecordingStatus.PAUSED) }
        refreshNotificationAndOverlay(now)
    }

    private fun handleScreenOn() {
        if (stopping || engine == null) return
        if (!ScreenOffPolicy.shouldResumeOnScreenOn(screenOffPaused)) return
        val now = SystemClock.elapsedRealtime()
        activeTime.resume(now)
        engine?.resume()
        paused = false
        pausedByInterruption = null
        screenOffPaused = false
        screenOffSinceMs = 0L
        lastNotifiedSecond = -1L
        ScreenRecorderController.update { it.copy(status = RecordingStatus.RECORDING) }
        refreshNotificationAndOverlay(now)
    }

    private fun registerInterruptionListeners() {
        if (noisyReceiver == null) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                        handleInterruption(AudioInterruptionReason.AUDIO_BECOMING_NOISY)
                    }
                }
            }
            val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            runCatching {
                ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            }.onSuccess { noisyReceiver = receiver }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && audioRecordingCallback == null) {
            val manager = getSystemService(AudioManager::class.java) ?: return
            val callback = object : AudioManager.AudioRecordingCallback() {
                override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>) {
                    handleRecordingConfigurations(configs)
                }
            }
            runCatching {
                manager.registerAudioRecordingCallback(callback, Handler(Looper.getMainLooper()))
            }.onSuccess { audioRecordingCallback = callback }
        }
    }

    private fun unregisterInterruptionListeners() {
        val receiver = noisyReceiver
        noisyReceiver = null
        if (receiver != null) runCatching { unregisterReceiver(receiver) }
        val callback = audioRecordingCallback
        audioRecordingCallback = null
        if (callback != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { getSystemService(AudioManager::class.java)?.unregisterAudioRecordingCallback(callback) }
        }
        micSilenced = false
        pausedByInterruption = null
    }

    /** Android 10+ 录音配置回调：本应用录音被系统静音（来电 / 其他应用占用麦克风）时自动暂停，解除后自动继续。 */
    private fun handleRecordingConfigurations(configs: List<AudioRecordingConfiguration>) {
        if (stopping || rebuilding || engine == null) return
        val silenced = configs.any {
            it.isClientSilenced && it.clientAudioSource == android.media.MediaRecorder.AudioSource.MIC
        }
        if (silenced == micSilenced) return
        micSilenced = silenced
        if (silenced) {
            handleInterruption(AudioInterruptionReason.MICROPHONE_SILENCED)
        } else {
            handleMicUnsilenced()
        }
    }

    private fun handleInterruption(reason: AudioInterruptionReason) {
        if (stopping || rebuilding || engine == null) return
        val config = recordingConfig ?: return
        val allowed = AudioInterruptionPolicy.shouldPause(
            reason = reason,
            enabled = interruptionPauseEnabled,
            recording = true,
            alreadyPaused = paused,
            hasAudio = config.hasAudio,
            microphone = config.microphone,
        )
        if (!allowed) return
        val now = SystemClock.elapsedRealtime()
        activeTime.pause(now)
        engine?.pause()
        paused = true
        pausedByInterruption = reason
        screenOffPaused = false
        screenOffSinceMs = 0L
        ScreenRecorderController.update { it.copy(status = RecordingStatus.PAUSED) }
        refreshNotificationAndOverlay(now)
    }

    private fun handleMicUnsilenced() {
        if (stopping || rebuilding || engine == null) return
        val allowed = AudioInterruptionPolicy.shouldResumeOnMicUnsilenced(
            enabled = interruptionPauseEnabled,
            paused = paused,
            pausedBy = pausedByInterruption,
        )
        if (!allowed) return
        val now = SystemClock.elapsedRealtime()
        activeTime.resume(now)
        engine?.resume()
        paused = false
        pausedByInterruption = null
        screenOffPaused = false
        screenOffSinceMs = 0L
        lastNotifiedSecond = -1L
        ScreenRecorderController.update { it.copy(status = RecordingStatus.RECORDING) }
        refreshNotificationAndOverlay(now)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        handleDisplayChanged()
    }

    private fun registerDisplayListener() {
        if (displayListener != null) return
        val manager = getSystemService(DisplayManager::class.java) ?: return
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit

            override fun onDisplayRemoved(displayId: Int) = Unit

            override fun onDisplayChanged(displayId: Int) {
                if (displayId == Display.DEFAULT_DISPLAY) handleDisplayChanged()
            }
        }
        runCatching { manager.registerDisplayListener(listener, Handler(Looper.getMainLooper())) }.onSuccess {
            displayManager = manager
            displayListener = listener
        }
    }

    private fun unregisterDisplayListener() {
        val manager = displayManager
        val listener = displayListener
        displayManager = null
        displayListener = null
        if (manager != null && listener != null) runCatching { manager.unregisterDisplayListener(listener) }
    }

    private fun handleDisplayChanged() {
        if (stopping || rebuilding) return
        val currentConfig = recordingConfig ?: return
        if (engine == null) return
        val (screenWidth, screenHeight) = currentScreenSize()
        val flipped = RecordingRotation.isOrientationFlip(
            currentConfig.width,
            currentConfig.height,
            screenWidth,
            screenHeight,
        )
        if (!flipped) return
        val previousSourceWidth = sourceWidth
        sourceWidth = sourceHeight
        sourceHeight = previousSourceWidth
        startSegmentRebuild(RecordingRotation.rotate(currentConfig))
    }

    /** 录制中切换清晰度 / 帧率 / 码率：封口当前分段并按新参数重建编码器。 */
    private fun handleQualityChange(intent: Intent) {
        if (destroyed || projectionRevoked || stopping) return
        val currentConfig = recordingConfig ?: return
        val selection = RecordingQuality(
            resolution = ResolutionPreset.fromKey(intent.getStringExtra(EXTRA_RESOLUTION)) ?: resolutionPreset,
            frameRate = intent.getIntExtra(EXTRA_FRAME_RATE, currentConfig.frameRate),
            bitrateBps = intent.getIntExtra(EXTRA_BITRATE, currentConfig.bitrateBps),
        )
        resolutionPreset = selection.resolution
        if (engine == null) {
            // 重建期间收到新的画质选择：记录最新选择，新分段启动后补做一次切换
            if (rebuilding && !pendingStopAfterRebuild) pendingQuality = selection
            return
        }
        val nextConfig = RecordingQualityPolicy.targetConfig(
            current = currentConfig,
            selection = selection,
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
        ) ?: return
        startSegmentRebuild(nextConfig)
    }

    /** MediaProjection.Callback.onCapturedContentResize（Android 14+）：被录内容尺寸变化时按新内容尺寸重建分段。 */
    private fun handleCapturedContentResize(contentWidth: Int, contentHeight: Int) {
        if (destroyed || projectionRevoked) return
        if (contentWidth <= 0 || contentHeight <= 0) return
        sourceWidth = contentWidth
        sourceHeight = contentHeight
        if (engine == null) {
            // 重建期间收到新尺寸：记录并在新分段启动后补做一次尺寸校正
            if (rebuilding && !stopping && !pendingStopAfterRebuild) {
                pendingResizeWidth = contentWidth
                pendingResizeHeight = contentHeight
            }
            return
        }
        val currentConfig = recordingConfig ?: return
        val nextConfig = CaptureResizePolicy.targetConfig(
            current = currentConfig,
            contentWidth = contentWidth,
            contentHeight = contentHeight,
            resolution = resolutionPreset,
            rebuilding = rebuilding,
            stopping = stopping,
        ) ?: return
        startSegmentRebuild(nextConfig)
    }

    @Suppress("DEPRECATION")
    private fun currentScreenSize(): Pair<Int, Int> {
        val manager = displayManager ?: getSystemService(DisplayManager::class.java)
        val display = runCatching { manager?.getDisplay(Display.DEFAULT_DISPLAY) }.getOrNull()
        if (display != null) {
            val metrics = DisplayMetrics()
            runCatching { display.getRealMetrics(metrics) }
            if (metrics.widthPixels > 0 && metrics.heightPixels > 0) {
                return metrics.widthPixels to metrics.heightPixels
            }
        }
        val fallback = resources.displayMetrics
        return fallback.widthPixels to fallback.heightPixels
    }

    private fun startSegmentRebuild(nextConfig: RecordingConfig) {
        val currentEngine = engine ?: return
        val mediaProjection = projection ?: return
        val currentFile = tempFile ?: return
        val now = SystemClock.elapsedRealtime()
        val segmentDurationMs = (activeTime.elapsedMs(now) - segmentStartActiveMs).coerceAtLeast(0L)
        val segmentName = fileName
        val segmentWidth = width
        val segmentHeight = height
        rebuilding = true
        pendingStopAfterRebuild = false
        pendingResizeWidth = 0
        pendingResizeHeight = 0
        pendingQuality = null
        engine = null
        tempFile = null
        fileName = null
        recordingConfig = nextConfig
        width = nextConfig.width
        height = nextConfig.height
        val nextFile = File(cacheDir, "screenrecording_${System.currentTimeMillis()}.mp4")
        val nextEngine = AndroidScreenRecorder(applicationContext, nextConfig)

        scope.launch {
            // 1. 封口并保存旋转前的分段（静默：仅发已保存通知，不打断当前录制状态）
            val savedSegment = withContext(Dispatchers.IO) {
                finalizeSegment(currentEngine, currentFile, segmentName, segmentDurationMs, segmentWidth, segmentHeight)
            }
            if (destroyed) {
                pendingStopAfterRebuild = false
                rebuilding = false
                return@launch
            }
            if (savedSegment != null) {
                ScreenRecordingNotifier.showSaved(this@ScreenRecordingService, savedSegment)
            }
            if (pendingStopAfterRebuild) {
                pendingStopAfterRebuild = false
                rebuilding = false
                finishStopAfterRebuild(savedSegment)
                return@launch
            }
            // 2. 用同一 MediaProjection 按旋转后的尺寸启动新分段
            val started = withContext(Dispatchers.IO) {
                try {
                    nextEngine.start(mediaProjection, nextFile)
                    true
                } catch (_: Throwable) {
                    runCatching { nextFile.delete() }
                    false
                }
            }
            if (destroyed) {
                // 服务已在重建期间销毁：不再把新引擎挂回服务，释放已创建的资源
                rebuilding = false
                if (started) {
                    runCatching { nextEngine.stop() }
                    runCatching { nextFile.delete() }
                }
                return@launch
            }
            rebuilding = false
            if (!started) {
                finishRebuildFailure()
                return@launch
            }
            engine = nextEngine
            tempFile = nextFile
            fileName = RecordingNaming.defaultName(System.currentTimeMillis())
            markSessionActive(nextFile)
            segmentStartActiveMs = activeTime.elapsedMs(SystemClock.elapsedRealtime())
            if (paused) nextEngine.pause()
            nextEngine.setMicMuted(micMuted)
            nextEngine.setSystemAudioMuted(systemMuted)
            startTicker()
            if (pendingStopAfterRebuild) {
                // 重建期间又收到停止指令：丢弃刚开始的新分段，按已保存的旧分段收尾
                pendingStopAfterRebuild = false
                withContext(Dispatchers.IO) {
                    runCatching { nextEngine.stop() }
                    runCatching { nextFile.delete() }
                }
                engine = null
                tempFile = null
                fileName = null
                finishStopAfterRebuild(savedSegment)
                return@launch
            }
            // 3. 重建期间收到的画质选择 / 新内容尺寸：合并换算后若与当前分段不同，再补一次重建
            val quality = pendingQuality
            val resizeWidth = pendingResizeWidth
            val resizeHeight = pendingResizeHeight
            pendingQuality = null
            pendingResizeWidth = 0
            pendingResizeHeight = 0
            if (resizeWidth > 0 && resizeHeight > 0) {
                sourceWidth = resizeWidth
                sourceHeight = resizeHeight
            }
            val attached = recordingConfig
            val nextTarget = when {
                attached == null -> null
                quality != null -> RecordingQualityPolicy.targetConfig(
                    current = attached,
                    selection = quality,
                    sourceWidth = sourceWidth,
                    sourceHeight = sourceHeight,
                )
                resizeWidth > 0 && resizeHeight > 0 -> CaptureResizePolicy.targetConfig(
                    attached,
                    resizeWidth,
                    resizeHeight,
                    resolutionPreset,
                )
                else -> null
            }
            if (nextTarget != null) startSegmentRebuild(nextTarget)
        }
    }

    private fun finalizeSegment(
        currentEngine: ScreenRecorderEngine,
        file: File,
        name: String?,
        durationMs: Long,
        segmentWidth: Int,
        segmentHeight: Int,
    ): SavedRecording? {
        val stopped = runCatching { currentEngine.stop() == true }.getOrDefault(false)
        val outcome = currentEngine.audioOutcome
        val adjustments = currentEngine.videoAdjustments
        val warnings = if (stopped) savedWarningsFor(outcome, adjustments) else emptyList()
        val valid = stopped && file.isFile && file.length() > 0L && durationMs >= MIN_VALID_DURATION_MS
        val saved = if (valid) {
            val saver = (application as ScreenRecorderApplication).container.videoSaver
            runCatching {
                saver.save(
                    sourceFile = file,
                    fileName = name ?: RecordingNaming.defaultName(System.currentTimeMillis()),
                    durationMs = durationMs,
                    width = segmentWidth,
                    height = segmentHeight,
                )
            }.getOrNull()
        } else {
            null
        }
        runCatching { file.delete() }
        return saved?.let {
            SavedRecording(
                fileName = it.fileName,
                uri = it.uri,
                sizeBytes = it.sizeBytes,
                durationMs = it.durationMs,
                savedAtMs = it.savedAtMs,
                warnings = warnings,
            )
        }
    }

    private fun finishStopAfterRebuild(saved: SavedRecording?) {
        val elapsed = activeTime.elapsedMs(SystemClock.elapsedRealtime())
        activeTime.reset()
        paused = false
        micMuted = false
        systemMuted = false
        screenOffPaused = false
        screenOffSinceMs = 0L
        recordingConfig = null
        segmentStartActiveMs = 0L
        pendingResizeWidth = 0
        pendingResizeHeight = 0
        pendingQuality = null
        clearSession()
        unregisterDisplayListener()
        endActivePresentation()
        releaseProjection()
        releaseWakeLock()
        val error = when {
            saved != null -> null
            elapsed < MIN_VALID_DURATION_MS -> RecordingError.TOO_SHORT
            else -> RecordingError.SAVE_FAILED
        }
        ScreenRecorderController.update {
            it.copy(
                status = RecordingStatus.IDLE,
                elapsedMs = 0L,
                saved = saved,
                error = error,
                micMuted = false,
                systemAudioMuted = false,
                systemAudioAvailable = false,
                microphoneAvailable = false,
            )
        }
        stopForegroundCompat()
        stopSelf()
    }

    private fun finishRebuildFailure() {
        activeTime.reset()
        paused = false
        micMuted = false
        systemMuted = false
        screenOffPaused = false
        screenOffSinceMs = 0L
        recordingConfig = null
        segmentStartActiveMs = 0L
        pendingResizeWidth = 0
        pendingResizeHeight = 0
        pendingQuality = null
        engine = null
        tempFile = null
        fileName = null
        clearSession()
        unregisterDisplayListener()
        endActivePresentation()
        releaseProjection()
        releaseWakeLock()
        ScreenRecorderController.update {
            it.copy(
                status = RecordingStatus.IDLE,
                elapsedMs = 0L,
                error = RecordingError.RESTART_FAILED,
                micMuted = false,
                systemAudioMuted = false,
                systemAudioAvailable = false,
                microphoneAvailable = false,
            )
        }
        stopForegroundCompat()
        stopSelf()
    }

    private fun stopAndSave() {
        if (stopping) return
        if (rebuilding) {
            // 旋转重建期间收到停止指令：等当前分段保存完再收尾，避免丢掉已录内容
            pendingStopAfterRebuild = true
            return
        }
        val currentEngine = engine
        if (currentEngine == null) {
            // 没有进行中的录制（重复的停止指令或系统重新投递）：不提示「录制过短 / 保存失败」，仅清理进行中状态
            unregisterDisplayListener()
            recordingConfig = null
            pendingQuality = null
            micMuted = false
            systemMuted = false
            screenOffPaused = false
            screenOffSinceMs = 0L
            clearSession()
            endActivePresentation()
            if (ScreenRecorderController.state.value.status != RecordingStatus.IDLE) {
                ScreenRecorderController.update {
                    it.copy(
                        status = RecordingStatus.IDLE,
                        elapsedMs = 0L,
                        micMuted = false,
                        systemAudioMuted = false,
                        systemAudioAvailable = false,
                        microphoneAvailable = false,
                    )
                }
            }
            stopForegroundCompat()
            stopSelf()
            return
        }
        stopping = true
        unregisterDisplayListener()
        endActivePresentation()
        tickerJob?.cancel()
        tickerJob = null
        engine = null
        val currentFile = tempFile
        tempFile = null
        val currentName = fileName
        fileName = null
        val elapsed = activeTime.elapsedMs(SystemClock.elapsedRealtime())
        activeTime.reset()
        paused = false
        micMuted = false
        systemMuted = false
        screenOffPaused = false
        screenOffSinceMs = 0L
        ScreenRecorderController.update {
            it.copy(
                status = RecordingStatus.SAVING,
                elapsedMs = elapsed,
                micMuted = false,
                systemAudioMuted = false,
                systemAudioAvailable = false,
                microphoneAvailable = false,
            )
        }

        scope.launch {
            val (saved, warnings) = withContext(Dispatchers.IO) {
                val stopped = runCatching { currentEngine?.stop() == true }.getOrDefault(false)
                val outcome = currentEngine?.audioOutcome
                val adjustments = currentEngine?.videoAdjustments
                val savedWarnings = if (stopped) savedWarningsFor(outcome, adjustments) else emptyList()
                val file = currentFile
                val valid = stopped && file != null && file.isFile && file.length() > 0L &&
                    elapsed >= MIN_VALID_DURATION_MS
                val result = if (valid) {
                    val saver = (application as ScreenRecorderApplication).container.videoSaver
                    runCatching {
                        saver.save(
                            sourceFile = file,
                            fileName = currentName ?: RecordingNaming.defaultName(System.currentTimeMillis()),
                            durationMs = elapsed,
                            width = width,
                            height = height,
                        )
                    }.getOrNull()
                } else {
                    null
                }
                runCatching { file?.delete() }
                result to savedWarnings
            }
            releaseProjection()
            releaseWakeLock()
            clearSession()
            if (saved != null) {
                val recording = SavedRecording(
                    fileName = saved.fileName,
                    uri = saved.uri,
                    sizeBytes = saved.sizeBytes,
                    durationMs = saved.durationMs,
                    savedAtMs = saved.savedAtMs,
                    warnings = warnings,
                )
                ScreenRecorderController.update {
                    it.copy(
                        status = RecordingStatus.IDLE,
                        elapsedMs = 0L,
                        saved = recording,
                        error = null,
                        micMuted = false,
                        systemAudioMuted = false,
                        systemAudioAvailable = false,
                        microphoneAvailable = false,
                    )
                }
                ScreenRecordingNotifier.showSaved(this@ScreenRecordingService, recording)
            } else {
                val error = if (elapsed < MIN_VALID_DURATION_MS) RecordingError.TOO_SHORT else RecordingError.SAVE_FAILED
                ScreenRecorderController.update {
                    it.copy(
                        status = RecordingStatus.IDLE,
                        elapsedMs = 0L,
                        error = error,
                        micMuted = false,
                        systemAudioMuted = false,
                        systemAudioAvailable = false,
                        microphoneAvailable = false,
                    )
                }
            }
            stopForegroundCompat()
            stopSelf()
        }
    }

    private fun failStart() {
        unregisterDisplayListener()
        endActivePresentation()
        clearSession()
        micMuted = false
        systemMuted = false
        ScreenRecorderController.update {
            it.copy(
                status = RecordingStatus.IDLE,
                elapsedMs = 0L,
                error = RecordingError.START_FAILED,
                micMuted = false,
                systemAudioMuted = false,
                systemAudioAvailable = false,
                microphoneAvailable = false,
            )
        }
        stopForegroundCompat()
        stopSelf()
    }

    override fun onDestroy() {
        destroyed = true
        tickerJob?.cancel()
        tickerJob = null
        unregisterDisplayListener()
        endActivePresentation()
        recordingConfig = null
        pendingResizeWidth = 0
        pendingResizeHeight = 0
        pendingQuality = null
        clearSession()
        val currentEngine = engine
        engine = null
        if (currentEngine != null) {
            // 服务被系统销毁（正常停止不会走到这里）：尽量封口并保存已录内容
            val file = tempFile
            val name = fileName
            val elapsed = activeTime.elapsedMs(SystemClock.elapsedRealtime())
            tempFile = null
            fileName = null
            val stopped = runCatching { currentEngine.stop() }.getOrDefault(false)
            if (stopped && file != null && file.isFile && file.length() > 0L && elapsed >= MIN_VALID_DURATION_MS) {
                runCatching {
                    (application as ScreenRecorderApplication).container.videoSaver.save(
                        sourceFile = file,
                        fileName = name ?: RecordingNaming.defaultName(System.currentTimeMillis()),
                        durationMs = elapsed,
                        width = width,
                        height = height,
                    )
                }
            }
            runCatching { file?.delete() }
            ScreenRecorderController.update {
                it.copy(
                    status = RecordingStatus.IDLE,
                    elapsedMs = 0L,
                    micMuted = false,
                    systemAudioMuted = false,
                    systemAudioAvailable = false,
                    microphoneAvailable = false,
                )
            }
        }
        activeTime.reset()
        paused = false
        micMuted = false
        systemMuted = false
        screenOffPaused = false
        screenOffSinceMs = 0L
        releaseProjection()
        releaseWakeLock()
        // Android 14/15：服务销毁时确保退出前台并移除常驻通知，避免残留录屏状态提示
        stopForegroundCompat()
        scope.cancel()
        super.onDestroy()
    }

    /** 隐藏浮窗并注销息屏 / 音频打断监听：录制结束 / 保存 / 启动失败 / 服务销毁时统一调用。 */
    private fun endActivePresentation() {
        unregisterScreenReceiver()
        unregisterInterruptionListeners()
        val window = overlay
        overlay = null
        window?.hide()
    }

    private fun releaseProjection() {
        val callback = projectionCallback
        val mediaProjection = projection
        projectionCallback = null
        projection = null
        if (callback != null) runCatching { mediaProjection?.unregisterCallback(callback) }
        if (mediaProjection != null) {
            val alreadyRevoked = projectionRevoked
            // 我们主动停止投影时也会收到 onStop；保持置位避免被误判为系统撤销而重复收尾，
            // 该标记在下一次 handleStart 获取新投影时复位
            projectionRevoked = true
            if (!alreadyRevoked) runCatching { mediaProjection.stop() }
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        val lock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "zenkit:screenrecording")
        lock.setReferenceCounted(false)
        runCatching {
            lock.acquire(MAX_WAKE_LOCK_MS)
            wakeLock = lock
        }
    }

    private fun releaseWakeLock() {
        val lock = wakeLock
        wakeLock = null
        runCatching { if (lock?.isHeld == true) lock.release() }
    }

    private fun stopForegroundCompat() {
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
    }

    companion object {
        const val ACTION_START = "com.zenkit.screenrecorder.action.START"
        const val ACTION_STOP = "com.zenkit.screenrecorder.action.STOP"
        const val ACTION_TOGGLE_PAUSE = "com.zenkit.screenrecorder.action.TOGGLE_PAUSE"
        const val ACTION_TOGGLE_MIC_MUTE = "com.zenkit.screenrecorder.action.TOGGLE_MIC_MUTE"
        const val ACTION_TOGGLE_SYSTEM_AUDIO = "com.zenkit.screenrecorder.action.TOGGLE_SYSTEM_AUDIO"
        const val ACTION_UPDATE_QUALITY = "com.zenkit.screenrecorder.action.UPDATE_QUALITY"
        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_RESULT_DATA = "extra_result_data"
        private const val EXTRA_WIDTH = "extra_width"
        private const val EXTRA_HEIGHT = "extra_height"
        private const val EXTRA_SOURCE_WIDTH = "extra_source_width"
        private const val EXTRA_SOURCE_HEIGHT = "extra_source_height"
        private const val EXTRA_FRAME_RATE = "extra_frame_rate"
        private const val EXTRA_BITRATE = "extra_bitrate"
        private const val EXTRA_SYSTEM_AUDIO = "extra_system_audio"
        private const val EXTRA_MICROPHONE = "extra_microphone"
        private const val EXTRA_MIC_NOISE_SUPPRESSION = "extra_mic_noise_suppression"
        private const val EXTRA_SCREEN_OFF_PAUSE = "extra_screen_off_pause"
        private const val EXTRA_INTERRUPTION_PAUSE = "extra_interruption_pause"
        private const val EXTRA_FLOATING_CONTROLS = "extra_floating_controls"
        private const val EXTRA_DENSITY_DPI = "extra_density_dpi"
        private const val EXTRA_RESOLUTION = "extra_resolution"

        private const val TICK_INTERVAL_MS = 250L
        private const val MIN_VALID_DURATION_MS = 1_000L
        private const val MAX_WAKE_LOCK_MS = 6 * 60 * 60 * 1000L

        fun start(
            context: Context,
            resultCode: Int,
            resultData: Intent,
            config: RecordingConfig,
            screenOffPause: Boolean = true,
            floatingControls: Boolean = true,
            interruptionPause: Boolean = true,
            resolution: ResolutionPreset = ResolutionPreset.NATIVE,
            sourceWidth: Int = 0,
            sourceHeight: Int = 0,
        ) {
            val intent = Intent(context, ScreenRecordingService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_RESULT_DATA, resultData)
                .putExtra(EXTRA_WIDTH, config.width)
                .putExtra(EXTRA_HEIGHT, config.height)
                .putExtra(EXTRA_SOURCE_WIDTH, sourceWidth)
                .putExtra(EXTRA_SOURCE_HEIGHT, sourceHeight)
                .putExtra(EXTRA_FRAME_RATE, config.frameRate)
                .putExtra(EXTRA_BITRATE, config.bitrateBps)
                .putExtra(EXTRA_SYSTEM_AUDIO, config.systemAudio)
                .putExtra(EXTRA_MICROPHONE, config.microphone)
                .putExtra(EXTRA_MIC_NOISE_SUPPRESSION, config.micNoiseSuppression)
                .putExtra(EXTRA_SCREEN_OFF_PAUSE, screenOffPause)
                .putExtra(EXTRA_FLOATING_CONTROLS, floatingControls)
                .putExtra(EXTRA_INTERRUPTION_PAUSE, interruptionPause)
                .putExtra(EXTRA_DENSITY_DPI, config.densityDpi)
                .putExtra(EXTRA_RESOLUTION, resolution.key)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Throwable) {
                ScreenRecorderController.update {
                    it.copy(status = RecordingStatus.IDLE, elapsedMs = 0L, error = RecordingError.START_FAILED)
                }
            }
        }

        /** 录制中切换画质：服务按新参数封口当前分段并重建编码器。 */
        fun updateQuality(
            context: Context,
            resolution: ResolutionPreset,
            frameRate: Int,
            bitrateBps: Int,
        ) {
            runCatching {
                context.startService(
                    Intent(context, ScreenRecordingService::class.java)
                        .setAction(ACTION_UPDATE_QUALITY)
                        .putExtra(EXTRA_RESOLUTION, resolution.key)
                        .putExtra(EXTRA_FRAME_RATE, frameRate)
                        .putExtra(EXTRA_BITRATE, bitrateBps),
                )
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, ScreenRecordingService::class.java).setAction(ACTION_STOP),
                )
            }
        }

        fun togglePause(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, ScreenRecordingService::class.java).setAction(ACTION_TOGGLE_PAUSE),
                )
            }
        }

        fun toggleMicMute(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, ScreenRecordingService::class.java).setAction(ACTION_TOGGLE_MIC_MUTE),
                )
            }
        }

        fun toggleSystemAudio(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, ScreenRecordingService::class.java).setAction(ACTION_TOGGLE_SYSTEM_AUDIO),
                )
            }
        }
    }
}
