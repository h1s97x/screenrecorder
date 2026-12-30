package com.zenkit.screenrecorder.data

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import com.zenkit.screenrecorder.domain.recording.VideoTrimPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

/** 录屏首尾裁剪：不转码，只把指定区间内的视频 / 音频样本重新封装为新的 MP4 副本。 */
interface VideoTrimmer {
    /**
     * 把 [sourceUri] 对应录屏的 [startMs]–[endMs] 区间裁剪为 [outputFileName] 副本并写入相册，
     * 返回实际保存的文件名；失败返回 null。原文件保持不变。
     */
    suspend fun trim(sourceUri: String, outputFileName: String, startMs: Long, endMs: Long): String?
}

/** 基于 MediaExtractor + MediaMuxer 的裁剪实现；起点会对齐到请求位置之前最近的关键帧。 */
class AndroidVideoTrimmer(private val context: Context) : VideoTrimmer {

    override suspend fun trim(
        sourceUri: String,
        outputFileName: String,
        startMs: Long,
        endMs: Long,
    ): String? = withContext(Dispatchers.IO) {
        if (outputFileName.isBlank()) return@withContext null
        if (startMs < 0L || endMs - startMs < VideoTrimPolicy.MIN_DURATION_MS) return@withContext null
        val temp = File(context.cacheDir, "trim-${System.nanoTime()}.mp4")
        try {
            val durationMs = remux(Uri.parse(sourceUri), temp, startMs, endMs) ?: return@withContext null
            val saved = AndroidMediaStoreVideoSaver(context).save(
                sourceFile = temp,
                fileName = outputFileName,
                durationMs = durationMs,
                width = 0,
                height = 0,
            )
            saved?.fileName
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { temp.delete() }
        }
    }

    private fun remux(uri: Uri, target: File, startMs: Long, endMs: Long): Long? {
        val baseUs = findSyncTimeUs(uri, startMs) ?: return null
        val endUs = endMs * 1_000L
        if (endUs <= baseUs) return null

        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
            pfd.use { fd ->
                extractor.setDataSource(fd.fileDescriptor)
                val videoTrack = findTrack(extractor, "video/")
                if (videoTrack < 0) return null
                val audioTrack = findTrack(extractor, "audio/")
                val videoFormat = extractor.getTrackFormat(videoTrack)
                val audioFormat = if (audioTrack >= 0) extractor.getTrackFormat(audioTrack) else null

                extractor.selectTrack(videoTrack)
                if (audioTrack >= 0) extractor.selectTrack(audioTrack)

                val output = MediaMuxer(target.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                muxer = output
                val outVideo = output.addTrack(videoFormat)
                val outAudio = if (audioFormat != null) output.addTrack(audioFormat) else -1
                output.start()

                val maxInput = runCatching { videoFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) }
                    .getOrDefault(0)
                val buffer = ByteBuffer.allocateDirect(maxOf(maxInput, DEFAULT_BUFFER_BYTES))
                val info = MediaCodec.BufferInfo()
                var written = 0
                var lastVideoUs = -1L
                var lastUs = baseUs
                while (true) {
                    val track = extractor.sampleTrackIndex
                    if (track < 0) break
                    val timeUs = extractor.sampleTime
                    if (timeUs < 0L || timeUs >= endUs) break
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    if (timeUs >= baseUs) {
                        val outTrack = when (track) {
                            videoTrack -> outVideo
                            audioTrack -> outAudio
                            else -> -1
                        }
                        if (outTrack >= 0) {
                            info.offset = 0
                            info.size = size
                            info.presentationTimeUs = timeUs - baseUs
                            info.flags = extractor.sampleFlags
                            output.writeSampleData(outTrack, buffer, info)
                            written++
                            if (track == videoTrack) lastVideoUs = timeUs - baseUs
                            lastUs = timeUs
                        }
                    }
                    if (!extractor.advance()) break
                }
                if (written == 0 || lastVideoUs < 0L) return null
                output.stop()
                return ((lastUs - baseUs) / 1_000L).coerceAtLeast(1L)
            }
        } finally {
            runCatching { muxer?.release() }
            extractor.release()
        }
    }

    /** 找到 [startMs] 之前最近的关键帧时间戳（微秒）；找不到可用的视频轨或关键帧时返回 null。 */
    private fun findSyncTimeUs(uri: Uri, startMs: Long): Long? {
        val extractor = MediaExtractor()
        try {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
            pfd.use { fd ->
                extractor.setDataSource(fd.fileDescriptor)
                val videoTrack = findTrack(extractor, "video/")
                if (videoTrack < 0) return null
                extractor.selectTrack(videoTrack)
                extractor.seekTo(startMs * 1_000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                if (extractor.sampleTrackIndex < 0) return null
                val sampleTime = extractor.sampleTime
                return if (sampleTime < 0L) null else sampleTime
            }
        } finally {
            extractor.release()
        }
    }

    private fun findTrack(extractor: MediaExtractor, mimePrefix: String): Int {
        for (index in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)
            if (mime != null && mime.startsWith(mimePrefix)) return index
        }
        return -1
    }

    private companion object {
        const val DEFAULT_BUFFER_BYTES = 4 * 1024 * 1024
    }
}
