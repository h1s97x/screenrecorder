package com.zenkit.screenrecorder.ui

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.zenkit.screenrecorder.R
import com.zenkit.screenrecorder.domain.recording.LibraryRecording
import com.zenkit.screenrecorder.recorder.SavedRecording

/** 通过系统分享面板分享录屏，或交给系统视频播放器播放（video/mp4 + 读权限）。 */
object RecordingSharer {

    fun share(context: Context, saved: SavedRecording): Boolean =
        share(context, saved.uri, saved.fileName)

    fun share(context: Context, uri: String, fileName: String): Boolean = runCatching {
        val videoUri = Uri.parse(uri)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, videoUri)
            putExtra(Intent.EXTRA_TITLE, fileName)
            clipData = ClipData.newUri(context.contentResolver, fileName, videoUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, context.getString(R.string.share_title)).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }.isSuccess

    /** 用系统默认视频播放器打开一条录屏；没有可用播放器时返回 false。 */
    fun play(context: Context, recording: LibraryRecording): Boolean = runCatching {
        val videoUri = Uri.parse(recording.id)
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(videoUri, "video/mp4")
            clipData = ClipData.newUri(context.contentResolver, recording.fileName, videoUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(view)
    }.isSuccess
}
