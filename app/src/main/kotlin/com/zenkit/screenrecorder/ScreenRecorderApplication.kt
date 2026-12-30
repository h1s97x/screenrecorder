package com.zenkit.screenrecorder

import android.app.Application
import com.zenkit.screenrecorder.recorder.RecordingError
import com.zenkit.screenrecorder.recorder.RecordingStatus
import com.zenkit.screenrecorder.recorder.ScreenRecorderController
import com.zenkit.screenrecorder.recorder.ScreenRecordingNotifier
import com.zenkit.screenrecorder.ui.ScreenRecorderWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File

class ScreenRecorderApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        recoverInterruptedRecording()
        // 录制状态变化时同步刷新桌面小组件（没有小组件时内部直接跳过）
        appScope.launch {
            ScreenRecorderController.state
                .map { it.status }
                .distinctUntilChanged()
                .collect { status -> ScreenRecorderWidgets.refresh(this@ScreenRecorderApplication, status) }
        }
    }

    /**
     * 上次录制未正常收尾（进程被系统回收 / 崩溃，服务未执行到保存完成）时：
     * 清掉未封口的缓存视频与残留常驻通知，并提示用户重新录制，避免留下无法播放的脏文件。
     */
    private fun recoverInterruptedRecording() {
        val interrupted = container.recordingSessionStore.takeInterrupted() ?: return
        runCatching { File(interrupted.tempFile).delete() }
        ScreenRecordingNotifier.cancelOngoing(this)
        ScreenRecorderController.update {
            it.copy(
                status = RecordingStatus.IDLE,
                elapsedMs = 0L,
                error = RecordingError.INTERRUPTED,
                micMuted = false,
                systemAudioMuted = false,
                systemAudioAvailable = false,
                microphoneAvailable = false,
            )
        }
    }
}
