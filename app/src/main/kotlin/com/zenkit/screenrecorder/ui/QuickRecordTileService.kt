package com.zenkit.screenrecorder.ui

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.zenkit.screenrecorder.MainActivity
import com.zenkit.screenrecorder.R
import com.zenkit.screenrecorder.domain.launch.AppLaunchAction
import com.zenkit.screenrecorder.recorder.RecordingStatus
import com.zenkit.screenrecorder.recorder.ScreenRecorderController
import com.zenkit.screenrecorder.recorder.ScreenRecordingService
import com.zenkit.screenrecorder.recorder.isActiveRecording
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * 快捷设置磁贴：未录制时点击打开应用并直接进入「开始录屏」流程（系统投屏授权 → 倒计时 → 录制），
 * 录制中点击则立即停止并保存；磁贴状态随 [ScreenRecorderController.state] 实时刷新。
 */
class QuickRecordTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observeJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        observeJob?.cancel()
        observeJob = scope.launch {
            ScreenRecorderController.state.collectLatest { state -> render(state.status) }
        }
    }

    override fun onStopListening() {
        observeJob?.cancel()
        observeJob = null
        super.onStopListening()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        when (ScreenRecorderController.state.value.status) {
            RecordingStatus.RECORDING, RecordingStatus.PAUSED -> ScreenRecordingService.stop(this)
            RecordingStatus.IDLE, RecordingStatus.SAVING -> openApp()
        }
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = AppLaunchAction.ACTION_START_RECORD
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun render(status: RecordingStatus) {
        val tile = qsTile ?: return
        val active = isActiveRecording(status)
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(if (active) R.string.tile_label_stop else R.string.tile_label_start)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val subtitleRes = when (status) {
                RecordingStatus.RECORDING -> R.string.tile_subtitle_recording
                RecordingStatus.PAUSED -> R.string.tile_subtitle_paused
                RecordingStatus.IDLE, RecordingStatus.SAVING -> R.string.tile_subtitle_idle
            }
            tile.subtitle = getString(subtitleRes)
        }
        tile.updateTile()
    }
}
