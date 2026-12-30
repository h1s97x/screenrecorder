package com.zenkit.screenrecorder.data

import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.os.Build
import android.view.Surface
import com.zenkit.screenrecorder.domain.recording.AudioSourceMode
import com.zenkit.screenrecorder.domain.recording.EncoderSpecs
import com.zenkit.screenrecorder.domain.recording.MicMutePolicy
import com.zenkit.screenrecorder.domain.recording.PauseTimeline
import com.zenkit.screenrecorder.domain.recording.RecordingConfig
import java.io.File
import java.nio.ByteBuffer

/** 本次录制的音轨结果：未请求、正常、启动失败（降级为无声）、录制中途中断。 */
enum class AudioCaptureOutcome { DISABLED, OK, FAILED_START, ENDED_EARLY }

interface ScreenRecorderEngine {
    /** 启动编码管线并开始采集；失败时抛出异常且自清理。 */
    fun start(projection: MediaProjection, outputFile: File)

    /** 结束采集并封口 MP4；返回输出文件是否有效。 */
    fun stop(): Boolean

    /** 暂停录制：暂停期间不写入画面与声音，恢复后成片时间线连续、不含暂停时段。 */
    fun pause() {}

    /** 恢复录制：与 [pause] 成对调用，未暂停时忽略。 */
    fun resume() {}

    /** 录制中切换麦克风静音；仅麦克风声源生效，静音时将 PCM 置零而不中断录制。 */
    fun setMicMuted(muted: Boolean) {}

    /** 音轨采集结果，供上层在保存结果里提示无声降级；stop 之后仍可读取。 */
    val audioOutcome: AudioCaptureOutcome get() = AudioCaptureOutcome.DISABLED
}

/**
 * MediaProjection → VirtualDisplay(Surface) → H.264 编码器 → MediaMuxer，
 * 声音走 AudioRecord（Android 10+ 用 AudioPlaybackCapture 内录，或麦克风）→ AAC → 同一 MediaMuxer。
 * 音轨初始化失败时自动降级为纯视频，不拖垮整次录制。
 */
class AndroidScreenRecorder(
    private val context: Context,
    private val config: RecordingConfig,
) : ScreenRecorderEngine {

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var videoEncoder: MediaCodec? = null
    private var audioEncoder: MediaCodec? = null
    private var audioRecord: AudioRecord? = null
    private var inputSurface: Surface? = null
    private var muxer: MediaMuxer? = null
    private var videoThread: Thread? = null
    private var audioThread: Thread? = null

    @Volatile
    private var stopRequested = false

    @Volatile
    private var started = false

    @Volatile
    private var paused = false

    @Volatile
    private var micMuted = false

    private val pauseLock = Any()
    private val timeline = PauseTimeline()

    @Volatile
    override var audioOutcome: AudioCaptureOutcome = AudioCaptureOutcome.DISABLED
        private set

    private var audioEnabled = false
    private var audioSampleRate = 48_000
    private var audioChannels = 2

    private val muxerLock = Any()
    private var videoFormat: MediaFormat? = null
    private var audioFormat: MediaFormat? = null
    private var videoTrackIndex = -1
    private var audioTrackIndex = -1
    private var muxerStarted = false
    private var videoPtsBaseUs = -1L
    private var audioPtsBaseUs = -1L
    private val pendingSamples = ArrayDeque<PendingSample>()

    private data class PendingSample(
        val video: Boolean,
        val bytes: ByteArray,
        val presentationTimeUs: Long,
        val flags: Int,
    )

    override fun start(projection: MediaProjection, outputFile: File) {
        check(!started) { "already started" }
        this.projection = projection
        try {
            outputFile.parentFile?.mkdirs()
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            setupVideoEncoder()
            val audioReady = runCatching { setupAudio(projection) }.getOrElse { false }
            audioEnabled = audioReady
            audioOutcome = when {
                config.audioMode == AudioSourceMode.NONE -> AudioCaptureOutcome.DISABLED
                audioReady -> AudioCaptureOutcome.OK
                else -> AudioCaptureOutcome.FAILED_START
            }
            createVirtualDisplay(projection)
            started = true
            startThreads()
        } catch (t: Throwable) {
            cleanup()
            throw t
        }
    }

    override fun stop(): Boolean {
        if (!started) {
            cleanup()
            return false
        }
        stopRequested = true
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        // 结束音频阻塞 read，让音轨线程尽快收尾
        runCatching { audioRecord?.stop() }
        // 通知视频编码器送 EOS
        runCatching { videoEncoder?.signalEndOfInputStream() }

        val vThread = videoThread
        val aThread = audioThread
        runCatching { vThread?.join(THREAD_JOIN_TIMEOUT_MS) }
        runCatching { aThread?.join(THREAD_JOIN_TIMEOUT_MS) }
        videoThread = null
        audioThread = null

        var muxerStopped = false
        synchronized(muxerLock) {
            if (muxerStarted) {
                muxerStopped = runCatching { muxer?.stop() }.isSuccess
            }
        }
        cleanup()
        started = false
        return muxerStopped
    }

    override fun pause() {
        synchronized(pauseLock) {
            if (!started || stopRequested) return
            timeline.pause(System.nanoTime())
        }
        paused = true
    }

    override fun resume() {
        synchronized(pauseLock) {
            timeline.resume(System.nanoTime())
        }
        paused = false
    }

    override fun setMicMuted(muted: Boolean) {
        micMuted = MicMutePolicy.effective(muted, config.audioMode)
    }

    private fun setupVideoEncoder() {
        val spec = EncoderSpecs.video(config)
        val format = MediaFormat.createVideoFormat(MIME_VIDEO, spec.width, spec.height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, spec.bitrateBps)
            setInteger(MediaFormat.KEY_FRAME_RATE, spec.frameRate)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, spec.iFrameIntervalSeconds)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
            }
        }
        val encoder = MediaCodec.createEncoderByType(MIME_VIDEO)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        inputSurface = encoder.createInputSurface()
        encoder.start()
        videoEncoder = encoder
    }

    private fun setupAudio(projection: MediaProjection): Boolean {
        val mode = config.audioMode
        if (mode == AudioSourceMode.NONE) return false
        if (mode == AudioSourceMode.SYSTEM && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false

        val audioSpec = EncoderSpecs.audio(mode) ?: return false
        val sampleRate = audioSpec.sampleRate
        val channels = audioSpec.channels
        val channelMask = if (channels == 2) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
        val minBuffer = AudioRecord.getMinBufferSize(sampleRate, channelMask, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) return false
        val recordBufferBytes = maxOf(minBuffer * 2, audioSpec.maxInputSizeBytes * 2)

        val audioFormat = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(channelMask)
            .build()

        var record: AudioRecord? = null
        var encoder: MediaCodec? = null
        try {
            val built = if (mode == AudioSourceMode.SYSTEM) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
                val captureConfig = AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build()
                AudioRecord.Builder()
                    .setAudioFormat(audioFormat)
                    .setBufferSizeInBytes(recordBufferBytes)
                    .setAudioPlaybackCaptureConfig(captureConfig)
                    .build()
            } else {
                AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.MIC)
                    .setAudioFormat(audioFormat)
                    .setBufferSizeInBytes(recordBufferBytes)
                    .build()
            }
            record = built

            if (built.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { built.release() }
                record = null
                return false
            }

            val created = MediaCodec.createEncoderByType(MIME_AUDIO)
            encoder = created
            val encoderFormat = MediaFormat.createAudioFormat(MIME_AUDIO, audioSpec.sampleRate, audioSpec.channels).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, audioSpec.bitrateBps)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, audioSpec.maxInputSizeBytes)
            }
            created.configure(encoderFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            created.start()

            built.startRecording()
            if (built.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                runCatching { created.release() }
                runCatching { built.release() }
                encoder = null
                record = null
                return false
            }
        } catch (_: Throwable) {
            // 音频初始化中途失败（编码器配置 / 启动录音抛异常）：释放已创建的录音与编码器，避免麦克风被长期占用
            runCatching { encoder?.release() }
            runCatching { record?.release() }
            return false
        }
        audioSampleRate = sampleRate
        audioChannels = channels
        audioRecord = record
        audioEncoder = encoder
        return true
    }

    private fun createVirtualDisplay(projection: MediaProjection) {
        val surface = inputSurface ?: error("input surface missing")
        val displayManager = context.getSystemService(DisplayManager::class.java)
            ?: error("DisplayManager unavailable")
        val display = projection.createVirtualDisplay(
            DISPLAY_NAME,
            config.width,
            config.height,
            config.densityDpi.coerceAtLeast(120),
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            surface,
            null,
            null,
        ) ?: error("createVirtualDisplay failed")
        virtualDisplay = display
        // displayManager 仅用于确认系统服务可用
        checkNotNull(displayManager)
    }

    private fun startThreads() {
        videoThread = Thread({ videoLoop() }, "ScreenRecorderVideo").also { it.start() }
        if (audioEnabled) {
            audioThread = Thread({ audioLoop() }, "ScreenRecorderAudio").also { it.start() }
        }
    }

    private fun videoLoop() {
        val encoder = videoEncoder ?: return
        val info = MediaCodec.BufferInfo()
        var sawEos = false
        while (!sawEos) {
            val index = try {
                encoder.dequeueOutputBuffer(info, DEQUEUE_TIMEOUT_US)
            } catch (_: Throwable) {
                break
            }
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    synchronized(muxerLock) {
                        videoFormat = encoder.outputFormat
                        startMuxerIfReadyLocked()
                    }
                }
                index >= 0 -> {
                    var isEos = false
                    try {
                        val buffer = encoder.getOutputBuffer(index)
                        if (buffer != null && info.size > 0 && !isConfigFlag(info.flags)) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val bytes = ByteArray(info.size)
                            buffer.get(bytes)
                            // 暂停期间（及暂停恢复前的边界）按时间线丢弃，恢复后的帧扣除暂停时长
                            val mappedTsNs = synchronized(pauseLock) { timeline.mapFrameTs(info.presentationTimeUs * 1_000L) }
                            if (mappedTsNs != null) {
                                synchronized(muxerLock) {
                                    enqueueSampleLocked(true, bytes, mappedTsNs / 1_000L, info.flags)
                                }
                            }
                        }
                        isEos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    } finally {
                        runCatching { encoder.releaseOutputBuffer(index, false) }
                    }
                    if (isEos) sawEos = true
                }
            }
        }
    }

    private fun audioLoop() {
        val record = audioRecord ?: return
        val encoder = audioEncoder ?: return
        val bytesPerFrame = BYTES_PER_SAMPLE * audioChannels
        val chunkBytes = (EncoderSpecs.PCM_CHUNK_BYTES / bytesPerFrame) * bytesPerFrame
        val pcm = ByteArray(chunkBytes)
        var totalFrames = 0L
        var inputEos = false
        var outputEos = false
        val info = MediaCodec.BufferInfo()

        while (!outputEos) {
            if (!inputEos) {
                if (stopRequested) {
                    queueAudioEos(encoder, totalFrames)
                    inputEos = true
                } else {
                    val read = try {
                        record.read(pcm, 0, pcm.size, AudioRecord.READ_BLOCKING)
                    } catch (_: Throwable) {
                        -1
                    }
                    if (stopRequested) {
                        queueAudioEos(encoder, totalFrames)
                        inputEos = true
                    } else if (read > 0) {
                        val aligned = read - (read % bytesPerFrame)
                        // 麦克风静音期间把 PCM 原地置零后再编码：音频时间戳连续、音画同步
                        MicMutePolicy.silencePcm(pcm, aligned, micMuted)
                        // 暂停期间读出的 PCM 直接丢弃：不送入编码器，音频帧计数不前进
                        var offset = if (paused) aligned else 0
                        while (offset < aligned && !stopRequested && !paused) {
                            val inIndex = try {
                                encoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                            } catch (_: Throwable) {
                                -1
                            }
                            if (inIndex >= 0) {
                                val input = encoder.getInputBuffer(inIndex)
                                if (input == null) {
                                    runCatching { encoder.queueInputBuffer(inIndex, 0, 0, 0, 0) }
                                } else {
                                    input.clear()
                                    val size = minOf(aligned - offset, input.capacity())
                                    input.put(pcm, offset, size)
                                    val ptsUs = totalFrames * 1_000_000L / audioSampleRate
                                    try {
                                        encoder.queueInputBuffer(inIndex, 0, size, ptsUs, 0)
                                    } catch (_: Throwable) {
                                        break
                                    }
                                    offset += size
                                    totalFrames += (size / bytesPerFrame).toLong()
                                }
                            }
                        }
                    } else if (read < 0 && read != AudioRecord.ERROR_INVALID_OPERATION) {
                        // 内录源被系统断开或录音设备失效：收尾音轨，保留已录画面
                        if (audioOutcome == AudioCaptureOutcome.OK) {
                            audioOutcome = AudioCaptureOutcome.ENDED_EARLY
                        }
                        queueAudioEos(encoder, totalFrames)
                        inputEos = true
                    }
                }
            }
            if (drainAudioOutput(encoder, info)) outputEos = true
        }
    }

    private fun queueAudioEos(encoder: MediaCodec, totalFrames: Long) {
        val ptsUs = totalFrames * 1_000_000L / audioSampleRate
        repeat(50) {
            val inIndex = try {
                encoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
            } catch (_: Throwable) {
                return
            }
            if (inIndex >= 0) {
                runCatching {
                    encoder.queueInputBuffer(inIndex, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                }
                return
            }
        }
    }

    /** 返回是否读到了 EOS。 */
    private fun drainAudioOutput(encoder: MediaCodec, info: MediaCodec.BufferInfo): Boolean {
        var sawEos = false
        while (true) {
            val index = try {
                encoder.dequeueOutputBuffer(info, 0L)
            } catch (_: Throwable) {
                if (!stopRequested && audioOutcome == AudioCaptureOutcome.OK) {
                    audioOutcome = AudioCaptureOutcome.ENDED_EARLY
                }
                return true
            }
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> return sawEos
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    synchronized(muxerLock) {
                        audioFormat = encoder.outputFormat
                        startMuxerIfReadyLocked()
                    }
                }
                index >= 0 -> {
                    try {
                        val outBuffer = encoder.getOutputBuffer(index)
                        if (outBuffer != null && info.size > 0 && !isConfigFlag(info.flags)) {
                            outBuffer.position(info.offset)
                            outBuffer.limit(info.offset + info.size)
                            val bytes = ByteArray(info.size)
                            outBuffer.get(bytes)
                            synchronized(muxerLock) {
                                enqueueSampleLocked(false, bytes, info.presentationTimeUs, info.flags)
                            }
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) sawEos = true
                    } finally {
                        runCatching { encoder.releaseOutputBuffer(index, false) }
                    }
                }
            }
        }
    }

    private fun isConfigFlag(flags: Int): Boolean = flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0

    private fun startMuxerIfReadyLocked() {
        val mux = muxer ?: return
        if (muxerStarted) return
        val vFormat = videoFormat ?: return
        if (audioEnabled && audioFormat == null) return
        videoTrackIndex = mux.addTrack(vFormat)
        val aFormat = audioFormat
        if (audioEnabled && aFormat != null) {
            audioTrackIndex = mux.addTrack(aFormat)
        }
        mux.start()
        muxerStarted = true
        while (pendingSamples.isNotEmpty()) {
            val sample = pendingSamples.removeFirst()
            writeSampleLocked(mux, sample.video, sample.bytes, sample.presentationTimeUs, sample.flags)
        }
    }

    private fun enqueueSampleLocked(video: Boolean, bytes: ByteArray, ptsUs: Long, flags: Int) {
        // VirtualDisplay 送来的首帧时间戳可能是开机时长而非 0，直接写入会让 MP4 头部时长变成几小时；
        // 每条轨以各自首帧为基准归零，保证从 0 秒开始。
        val normalizedPtsUs = if (video) {
            if (videoPtsBaseUs < 0L) {
                videoPtsBaseUs = ptsUs
                0L
            } else {
                (ptsUs - videoPtsBaseUs).coerceAtLeast(0L)
            }
        } else {
            if (audioPtsBaseUs < 0L) {
                audioPtsBaseUs = ptsUs
                0L
            } else {
                (ptsUs - audioPtsBaseUs).coerceAtLeast(0L)
            }
        }
        if (muxerStarted) {
            val mux = muxer ?: return
            writeSampleLocked(mux, video, bytes, normalizedPtsUs, flags)
        } else if (pendingSamples.size < MAX_PENDING_SAMPLES) {
            pendingSamples.addLast(PendingSample(video, bytes, normalizedPtsUs, flags))
        }
    }

    private fun writeSampleLocked(mux: MediaMuxer, video: Boolean, bytes: ByteArray, ptsUs: Long, flags: Int) {
        val track = if (video) videoTrackIndex else audioTrackIndex
        if (track < 0) return
        val sampleFlags = if (video && (flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0)) {
            MediaCodec.BUFFER_FLAG_KEY_FRAME
        } else {
            0
        }
        val bufferInfo = MediaCodec.BufferInfo().apply {
            set(0, bytes.size, ptsUs, sampleFlags)
        }
        runCatching { mux.writeSampleData(track, ByteBuffer.wrap(bytes), bufferInfo) }
    }

    private fun cleanup() {
        stopRequested = true
        videoThread?.let { if (it !== Thread.currentThread()) runCatching { it.join(500) } }
        audioThread?.let { if (it !== Thread.currentThread()) runCatching { it.join(500) } }
        videoThread = null
        audioThread = null
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { videoEncoder?.stop() }
        runCatching { videoEncoder?.release() }
        videoEncoder = null
        runCatching { audioEncoder?.stop() }
        runCatching { audioEncoder?.release() }
        audioEncoder = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        runCatching { inputSurface?.release() }
        inputSurface = null
        synchronized(muxerLock) {
            runCatching { muxer?.release() }
            muxer = null
            muxerStarted = false
            videoFormat = null
            audioFormat = null
            videoTrackIndex = -1
            audioTrackIndex = -1
            videoPtsBaseUs = -1L
            audioPtsBaseUs = -1L
            pendingSamples.clear()
        }
        projection = null
    }

    companion object {
        private const val MIME_VIDEO = MediaFormat.MIMETYPE_VIDEO_AVC
        private const val MIME_AUDIO = MediaFormat.MIMETYPE_AUDIO_AAC
        private const val DISPLAY_NAME = "ZenKitScreenRecorder"
        private const val BYTES_PER_SAMPLE = 2
        private const val DEQUEUE_TIMEOUT_US = 10_000L
        private const val THREAD_JOIN_TIMEOUT_MS = 3_000L
        private const val MAX_PENDING_SAMPLES = 180
    }
}
