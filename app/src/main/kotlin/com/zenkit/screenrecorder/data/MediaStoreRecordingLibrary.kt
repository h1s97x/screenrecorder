package com.zenkit.screenrecorder.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.zenkit.screenrecorder.domain.recording.LibraryDeleteResult
import com.zenkit.screenrecorder.domain.recording.LibraryLoadError
import com.zenkit.screenrecorder.domain.recording.LibraryLoadResult
import com.zenkit.screenrecorder.domain.recording.LibraryRecording
import com.zenkit.screenrecorder.domain.recording.RecordingLibrary
import com.zenkit.screenrecorder.domain.recording.RecordingNaming
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** 录屏库的删除能力：Android 11+ 删除相册条目需要先经系统弹窗确认。 */
interface RecordingLibraryAdmin {
    /** 需要系统确认时返回确认弹窗令牌；Android 10 及以下或仅旧版文件时返回 null，可直接 [delete]。 */
    fun deleteConfirmation(records: List<LibraryRecording>): IntentSender?

    /** 执行删除（Android 11+ 须在用户确认通过后调用）；单条失败不中断其余条目。 */
    suspend fun delete(records: List<LibraryRecording>): LibraryDeleteResult

    /** 把指定录屏重命名为 [newFileName]（不含路径的纯文件名）；目标已存在或系统拒绝时返回 false。 */
    suspend fun rename(record: LibraryRecording, newFileName: String): Boolean

    /** 裁剪指定录屏的 [startMs]–[endMs] 区间并另存为 [newFileName] 副本，返回实际保存的文件名；失败返回 null。 */
    suspend fun trim(record: LibraryRecording, startMs: Long, endMs: Long, newFileName: String): String?
}

/**
 * 从相册读取本应用保存的录屏：Android 10+ 查询 MediaStore（同名目录 + `录屏_` 前缀），
 * Android 9 及以下列出公共 Movies/ScreenRecorder 目录并经 FileProvider 生成 Uri。
 */
class MediaStoreRecordingLibrary(private val context: Context) : RecordingLibrary, RecordingLibraryAdmin {

    override suspend fun load(): LibraryLoadResult = withContext(Dispatchers.IO) {
        try {
            val items = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                loadMediaStore()
            } else {
                loadLegacy()
            }
            LibraryLoadResult(items = items)
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
            LibraryLoadResult(error = LibraryLoadError.QUERY_FAILED)
        }
    }

    override fun deleteConfirmation(records: List<LibraryRecording>): IntentSender? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val uris = records.mapNotNull { record ->
            val uri = Uri.parse(record.id)
            if (uri.authority == MediaStore.AUTHORITY) uri else null
        }
        if (uris.isEmpty()) return null
        return runCatching { MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender }
            .getOrNull()
    }

    override suspend fun delete(records: List<LibraryRecording>): LibraryDeleteResult = withContext(Dispatchers.IO) {
        if (records.isEmpty()) return@withContext LibraryDeleteResult()
        var deleted = 0
        var failed = false
        records.forEach { record ->
            val ok = runCatching { deleteOne(record) }.getOrDefault(false)
            if (ok) deleted++ else failed = true
        }
        LibraryDeleteResult(deletedCount = deleted, failed = failed)
    }

    override suspend fun rename(record: LibraryRecording, newFileName: String): Boolean = withContext(Dispatchers.IO) {
        if (newFileName.isBlank()) return@withContext false
        val uri = Uri.parse(record.id)
        if (uri.authority == MediaStore.AUTHORITY) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, newFileName)
            }
            runCatching { context.contentResolver.update(uri, values, null, null) > 0 }.getOrDefault(false)
        } else {
            val old = legacyFile(record.fileName) ?: return@withContext false
            val dir = old.parentFile ?: return@withContext false
            val target = File(dir, newFileName)
            if (!old.isFile || target.exists() || target.name != newFileName) return@withContext false
            val moved = runCatching { old.renameTo(target) }.getOrDefault(false)
            if (moved) {
                runCatching {
                    MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath, old.absolutePath), null, null)
                }
            }
            moved
        }
    }

    override suspend fun trim(record: LibraryRecording, startMs: Long, endMs: Long, newFileName: String): String? =
        AndroidVideoTrimmer(context).trim(record.id, newFileName, startMs, endMs)

    private fun deleteOne(record: LibraryRecording): Boolean {
        val uri = Uri.parse(record.id)
        return if (uri.authority == MediaStore.AUTHORITY) {
            context.contentResolver.delete(uri, null, null) > 0
        } else {
            val file = legacyFile(record.fileName) ?: return false
            if (!file.isFile || !file.delete()) return false
            runCatching { MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null) }
            true
        }
    }

    @Suppress("DEPRECATION")
    private fun legacyFile(fileName: String): File? {
        if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\')) return null
        if (!fileName.endsWith(RecordingNaming.EXTENSION, ignoreCase = true)) return null
        return File(
            File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                AndroidMediaStoreVideoSaver.FOLDER,
            ),
            fileName,
        )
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
        // 目录为本应用专用；不按文件名前缀过滤，重命名成任意名称的录屏仍可见
        val selection = "${MediaStore.Video.Media.RELATIVE_PATH} = ?"
        val selectionArgs = arrayOf(AndroidMediaStoreVideoSaver.RELATIVE_PATH)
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
                it.isFile && it.name.endsWith(RecordingNaming.EXTENSION, ignoreCase = true)
            }
            .mapNotNull { file ->
                // 单个文件生成 Uri 失败时跳过，不拖垮整个列表
                runCatching {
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
                }.getOrNull()
            }
    }
}
