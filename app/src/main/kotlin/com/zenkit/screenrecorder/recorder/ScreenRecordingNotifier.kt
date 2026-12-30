package com.zenkit.screenrecorder.recorder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.zenkit.screenrecorder.MainActivity
import com.zenkit.screenrecorder.R
import com.zenkit.screenrecorder.data.AndroidMediaStoreVideoSaver
import com.zenkit.screenrecorder.domain.recording.NotificationAudioToggle
import com.zenkit.screenrecorder.domain.recording.NotificationAudioTogglePolicy
import com.zenkit.screenrecorder.domain.recording.RecordingFormatter

/** 录屏进行中的常驻通知（含「停止并保存」）与保存完成后的可分享通知。 */
object ScreenRecordingNotifier {
    const val CHANNEL_ONGOING = "screen_recording"
    const val CHANNEL_RESULT = "recording_result"
    const val ONGOING_ID = 2001
    const val RESULT_ID = 2002

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ONGOING) == null) {
            val channel = NotificationChannel(
                CHANNEL_ONGOING,
                context.getString(R.string.recording_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.recording_channel_description)
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            manager.createNotificationChannel(channel)
        }
        if (manager.getNotificationChannel(CHANNEL_RESULT) == null) {
            val channel = NotificationChannel(
                CHANNEL_RESULT,
                context.getString(R.string.notification_result_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notification_result_channel_description)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun buildOngoing(
        context: Context,
        elapsedMs: Long,
        paused: Boolean = false,
        systemAudioAvailable: Boolean = false,
        systemAudioMuted: Boolean = false,
        micMuteAvailable: Boolean = false,
        micMuted: Boolean = false,
    ): Notification {
        ensureChannels(context)
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, ScreenRecordingService::class.java).setAction(ScreenRecordingService.ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val toggleIntent = PendingIntent.getService(
            context,
            3,
            Intent(context, ScreenRecordingService::class.java).setAction(ScreenRecordingService.ACTION_TOGGLE_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // 系统通知操作区最多 3 个按钮：暂停/继续 + 单个声音静音按钮 + 停止并保存
        val audioToggle = NotificationAudioTogglePolicy.select(systemAudioAvailable, micMuteAvailable)
        val audioAction = when (audioToggle) {
            NotificationAudioToggle.SYSTEM -> ScreenRecordingService.ACTION_TOGGLE_SYSTEM_AUDIO
            NotificationAudioToggle.MICROPHONE -> ScreenRecordingService.ACTION_TOGGLE_MIC_MUTE
            NotificationAudioToggle.NONE -> null
        }
        val audioMuted = when (audioToggle) {
            NotificationAudioToggle.SYSTEM -> systemAudioMuted
            NotificationAudioToggle.MICROPHONE -> micMuted
            NotificationAudioToggle.NONE -> false
        }
        val audioLabelRes = when (audioToggle) {
            NotificationAudioToggle.SYSTEM -> if (audioMuted) {
                R.string.notification_action_unmute_system
            } else {
                R.string.notification_action_mute_system
            }

            NotificationAudioToggle.MICROPHONE -> if (audioMuted) {
                R.string.notification_action_unmute_mic
            } else {
                R.string.notification_action_mute_mic
            }

            NotificationAudioToggle.NONE -> 0
        }
        val audioIntent = audioAction?.let { action ->
            PendingIntent.getService(
                context,
                4,
                Intent(context, ScreenRecordingService::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val titleRes = if (paused) R.string.notification_paused else R.string.notification_recording
        val textRes = if (paused) R.string.notification_paused_text else R.string.notification_recording_text
        val toggleLabelRes = if (paused) R.string.notification_action_resume else R.string.notification_action_pause
        return NotificationCompat.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(titleRes))
            .setContentText(
                context.getString(textRes, RecordingFormatter.formatDuration(elapsedMs)),
            )
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, context.getString(toggleLabelRes), toggleIntent)
            .apply {
                if (audioIntent != null) {
                    addAction(0, context.getString(audioLabelRes), audioIntent)
                }
            }
            .addAction(0, context.getString(R.string.notification_action_stop), stopIntent)
            .build()
    }

    fun updateOngoing(
        context: Context,
        elapsedMs: Long,
        paused: Boolean = false,
        systemAudioAvailable: Boolean = false,
        systemAudioMuted: Boolean = false,
        micMuteAvailable: Boolean = false,
        micMuted: Boolean = false,
    ) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        runCatching {
            manager.notify(
                ONGOING_ID,
                buildOngoing(
                    context,
                    elapsedMs,
                    paused,
                    systemAudioAvailable,
                    systemAudioMuted,
                    micMuteAvailable,
                    micMuted,
                ),
            )
        }
    }

    /** 清理残留的录屏常驻通知（例如上次进程被回收后重新启动时的恢复流程）。 */
    fun cancelOngoing(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(ONGOING_ID) }
    }

    fun showSaved(context: Context, saved: SavedRecording) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        ensureChannels(context)
        val contentIntent = PendingIntent.getActivity(
            context,
            2,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_RESULT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notification_saved_title))
            .setContentText(
                context.getString(
                    R.string.notification_saved_text,
                    saved.fileName,
                    RecordingFormatter.formatDuration(saved.durationMs),
                ),
            )
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setShowWhen(false)
        buildSharePendingIntent(context, saved)?.let { shareIntent ->
            builder.addAction(0, context.getString(R.string.action_share), shareIntent)
        }
        runCatching { manager.notify(RESULT_ID, builder.build()) }
    }

    private fun buildSharePendingIntent(context: Context, saved: SavedRecording): PendingIntent? = runCatching {
        val uri = Uri.parse(saved.uri)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = AndroidMediaStoreVideoSaver.MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, saved.fileName)
            clipData = ClipData.newUri(context.contentResolver, saved.fileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, context.getString(R.string.share_title)).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        PendingIntent.getActivity(
            context,
            RESULT_ID,
            chooser,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }.getOrNull()
}
