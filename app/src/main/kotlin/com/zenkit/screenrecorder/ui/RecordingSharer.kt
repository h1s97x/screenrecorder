package com.zenkit.screenrecorder.ui

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.zenkit.screenrecorder.R
import com.zenkit.screenrecorder.recorder.SavedRecording

/** 通过系统分享面板分享刚保存的录屏（video/mp4 + 读权限）。 */
object RecordingSharer {

    fun share(context: Context, saved: SavedRecording): Boolean = runCatching {
        val uri = Uri.parse(saved.uri)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, saved.fileName)
            clipData = ClipData.newUri(context.contentResolver, saved.fileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, context.getString(R.string.share_title)).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }.isSuccess
}
