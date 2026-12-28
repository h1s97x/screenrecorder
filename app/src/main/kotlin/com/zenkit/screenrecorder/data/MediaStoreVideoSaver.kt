package com.zenkit.screenrecorder.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.zenkit.screenrecorder.domain.recording.RecordingNaming
import java.io.File

data class SavedVideo(
    val uri: String,
    val fileName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val savedAtMs: Long,
)

interface VideoSaver {
    fun save(
        sourceFile: File,
        fileName: String,
        durationMs: Long,
        width: Int,
        height: Int,
    ): SavedVideo?
}

/** 把录制完成的临时 MP4 写入公共 Movies/ScreenRecorder 目录（Android 10+ 走 MediaStore，旧版直写 + 媒体扫描）。 */
class AndroidMediaStoreVideoSaver(private val context: Context) : VideoSaver {

    override fun save(
        sourceFile: File,
        fileName: String,
        durationMs: Long,
        width: Int,
        height: Int,
    ): SavedVideo? {
        if (!sourceFile.isFile || sourceFile.length() <= 0L) return null
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveViaMediaStore(sourceFile, fileName, durationMs)
            } else {
                saveLegacy(sourceFile, fileName, durationMs)
            }
        }.getOrNull()
    }

    private fun saveViaMediaStore(sourceFile: File, fileName: String, durationMs: Long): SavedVideo? {
        val resolver = context.contentResolver
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val now = System.currentTimeMillis()
        val uniqueName = RecordingNaming.uniqueName(fileName) { candidate -> displayNameExists(collection, candidate) }
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, uniqueName)
            put(MediaStore.Video.Media.MIME_TYPE, MIME_TYPE)
            put(MediaStore.Video.Media.RELATIVE_PATH, RELATIVE_PATH)
            put(MediaStore.Video.Media.DATE_ADDED, now / 1000L)
            put(MediaStore.Video.Media.DATE_TAKEN, now)
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { output ->
                sourceFile.inputStream().use { input -> input.copyTo(output) }
            } ?: error("openOutputStream returned null")
            val done = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            SavedVideo(
                uri = uri.toString(),
                fileName = uniqueName,
                sizeBytes = sourceFile.length(),
                durationMs = durationMs,
                savedAtMs = now,
            )
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    private fun displayNameExists(collection: Uri, displayName: String): Boolean {
        val projection = arrayOf(MediaStore.Video.Media._ID)
        val selection = "${MediaStore.Video.Media.DISPLAY_NAME} = ? AND ${MediaStore.Video.Media.RELATIVE_PATH} = ?"
        return runCatching {
            context.contentResolver.query(collection, projection, selection, arrayOf(displayName, RELATIVE_PATH), null)
                ?.use { it.moveToFirst() }
                ?: false
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    private fun saveLegacy(sourceFile: File, fileName: String, durationMs: Long): SavedVideo? {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), FOLDER)
        if (!dir.isDirectory && !dir.mkdirs()) return null
        val uniqueName = RecordingNaming.uniqueName(fileName) { File(dir, it).exists() }
        val target = File(dir, uniqueName)
        sourceFile.copyTo(target, overwrite = true)
        MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf(MIME_TYPE), null)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
        return SavedVideo(
            uri = uri.toString(),
            fileName = uniqueName,
            sizeBytes = target.length(),
            durationMs = durationMs,
            savedAtMs = System.currentTimeMillis(),
        )
    }

    companion object {
        const val MIME_TYPE = "video/mp4"
        const val FOLDER = "ScreenRecorder"
        const val RELATIVE_PATH = "Movies/ScreenRecorder/"
    }
}
