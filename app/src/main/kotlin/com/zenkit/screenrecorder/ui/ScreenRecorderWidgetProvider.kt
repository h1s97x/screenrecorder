package com.zenkit.screenrecorder.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.zenkit.screenrecorder.MainActivity
import com.zenkit.screenrecorder.R
import com.zenkit.screenrecorder.domain.launch.AppLaunchAction
import com.zenkit.screenrecorder.recorder.RecordingStatus
import com.zenkit.screenrecorder.recorder.ScreenRecorderController
import com.zenkit.screenrecorder.recorder.ScreenRecordingService
import com.zenkit.screenrecorder.recorder.isActiveRecording

/** 桌面小组件：显示当前录制状态，点击按钮在「开始录屏」（打开应用进入录屏流程）与「停止录屏」之间切换。 */
class ScreenRecorderWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val status = ScreenRecorderController.state.value.status
        val views = ScreenRecorderWidgets.buildViews(context, status)
        appWidgetIds.forEach { id -> appWidgetManager.updateAppWidget(id, views) }
    }
}

/** 构建与刷新桌面小组件的 RemoteViews。 */
object ScreenRecorderWidgets {
    private const val REQ_OPEN_APP = 1001
    private const val REQ_STOP_RECORDING = 1002

    fun buildViews(context: Context, status: RecordingStatus): RemoteViews {
        val recording = isActiveRecording(status)
        val views = RemoteViews(context.packageName, R.layout.widget_screen_recorder)
        val statusRes = when (status) {
            RecordingStatus.RECORDING -> R.string.widget_status_recording
            RecordingStatus.PAUSED -> R.string.widget_status_paused
            RecordingStatus.IDLE, RecordingStatus.SAVING -> R.string.widget_status_idle
        }
        views.setTextViewText(R.id.widget_status, context.getString(statusRes))
        views.setTextViewText(
            R.id.widget_action,
            context.getString(if (recording) R.string.tile_label_stop else R.string.tile_label_start),
        )
        views.setInt(
            R.id.widget_action,
            "setBackgroundResource",
            if (recording) R.drawable.widget_button_stop_background else R.drawable.widget_button_background,
        )
        val pending = if (recording) stopPendingIntent(context) else openPendingIntent(context)
        views.setOnClickPendingIntent(R.id.widget_action, pending)
        views.setOnClickPendingIntent(R.id.widget_root, pending)
        return views
    }

    /** 录制状态变化时刷新桌面上的全部小组件；没有小组件时直接跳过。 */
    fun refresh(context: Context, status: RecordingStatus) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val ids = manager.getAppWidgetIds(ComponentName(context, ScreenRecorderWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val views = buildViews(context, status)
        ids.forEach { id -> manager.updateAppWidget(id, views) }
    }

    private fun openPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = AppLaunchAction.ACTION_START_RECORD
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        return PendingIntent.getActivity(
            context,
            REQ_OPEN_APP,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun stopPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ScreenRecordingService::class.java).apply {
            action = ScreenRecordingService.ACTION_STOP
        }
        return PendingIntent.getService(
            context,
            REQ_STOP_RECORDING,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
