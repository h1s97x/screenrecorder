package com.zenkit.screenrecorder.data

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.zenkit.screenrecorder.domain.recording.LibraryLoadError
import com.zenkit.screenrecorder.domain.recording.LibraryLoadResult
import com.zenkit.screenrecorder.domain.recording.LibraryRecording
import com.zenkit.screenrecorder.domain.recording.RecordingLibrary
import com.zenkit.screenrecorder.domain.recording.RecordingNaming
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 从相册读取本应用保存的录屏：Android 10+ 查询 MediaStore（同名目录 + `录屏_` 前缀），
 * Android 9 及以下列出公共 Movies/ScreenRecorder 目录并经 FileProvider 生成 Uri。
 */
class MediaStoreRecordingLibrary(private val context: Context) : RecordingLibrary {

    override suspend fun load(): LibraryLoadResult = withContext(Dispatchers.IO) {
        try {
            val items = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                loadMediaStore()
            } else {
                loadLegacy()
            }
            LibraryLoadResult(items = items)
        } catch (t: Throwable) {
            LibraryLoadResult(error = LibraryLoadError.QUERY_FAILED)
        }
    }

    private fun loadMediaStore(): List<LibraryRecording> {
        val resolver = context.contentResolver
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.DATE_TAKEN,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
        )
        val selection = "${MediaStore.Video.Media.RELATIVE_PATH} = ? AND ${MediaStore.Video.Media.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf(
            AndroidMediaStoreVideoSaver.RELATIVE_PATH,
            "${RecordingNaming.FILE_PREFIX}%",
        )
        val sortOrder = "${MediaStore.Video.Media.DATE_TAKEN} DESC, ${MediaStore.Video.Media._ID} DESC"
        val items = mutableListOf<LibraryRecording>()
        resolver.query(collection, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val takenCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_TAKEN)
            val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
            val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
            val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val fileName = cursor.getString(nameCol) ?: continue
                val takenMs = if (cursor.isNull(takenCol)) 0L else cursor.getLong(takenCol)
                val addedMs = if (cursor.isNull(addedCol)) 0L else cursor.getLong(addedCol) * 1000L
                items += LibraryRecording(
                    id = ContentUris.withAppendedId(collection, id).toString(),
                    fileName = fileName,
                    sizeBytes = if (cursor.isNull(sizeCol)) 0L else cursor.getLong(sizeCol),
                    durationMs = if (cursor.isNull(durationCol)) 0L else cursor.getLong(durationCol),
                    savedAtMs = if (takenMs > 0L) takenMs else addedMs,
                    width = if (cursor.isNull(widthCol)) 0 else cursor.getInt(widthCol),
                    height = if (cursor.isNull(heightCol)) 0 else cursor.getInt(heightCol),
                )
            }
        }
        return items
    }

    @Suppress("DEPRECATION")
    private fun loadLegacy(): List<LibraryRecording> {
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            AndroidMediaStoreVideoSaver.FOLDER,
        )
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles()
            .orEmpty()
            .filter {
                it.isFile &&
                    it.name.startsWith(RecordingNaming.FILE_PREFIX) &&
                    it.name.endsWith(RecordingNaming.EXTENSION)
            }
            .map { file ->
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                LibraryRecording(
                    id = uri.toString(),
                    fileName = file.name,
                    sizeBytes = file.length(),
                    durationMs = 0L,
                    savedAtMs = file.lastModified(),
                    width = 0,
                    height = 0,
                )
            }
    }
}
