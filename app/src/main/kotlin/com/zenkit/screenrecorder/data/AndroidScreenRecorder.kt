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
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.NoiseSuppressor
import android.media.projection.MediaProjection
import android.os.Build
import android.view.Surface
import com.zenkit.screenrecorder.domain.recording.AudioMixer
import com.zenkit.screenrecorder.domain.recording.EncoderCapabilityPolicy
import com.zenkit.screenrecorder.domain.recording.EncoderSpecs
import com.zenkit.screenrecorder.domain.recording.MicMutePolicy
import com.zenkit.screenrecorder.domain.recording.MicrophoneEffectPolicy
import com.zenkit.screenrecorder.domain.recording.PauseTimeline
import com.zenkit.screenrecorder.domain.recording.RecordingConfig
import com.zenkit.screenrecorder.domain.recording.SystemAudioTogglePolicy
import com.zenkit.screenrecorder.domain.recording.VideoAdjustment
import java.io.File
import java.nio.ByteBuffer

/** 本次录制的音轨结果：未请求、正常、启动失败（降级为无声）、缺少录音权限、录制中途中断。 */
enum class AudioCaptureOutcome { DISABLED, OK, FAILED_START, FAILED_PERMISSION, ENDED_EARLY }

interface ScreenRecorderEngine {
    /** 启动编码管线并开始采集；失败时抛出异常且自清理。 */
    fun start(projection: MediaProjection, outputFile: File)

    /** 结束采集并封口 MP4；返回输出文件是否有效。 */
    fun stop(): Boolean

    /** 暂停录制：暂停期间不写入画面与声音，恢复后成片时间线连续、不含暂停时段。 */
    fun pause() {}

    /** 恢复录制：与 [pause] 成对调用，未暂停时忽略。 */
    fun resume() {}

    /** 录制中切换麦克风静音；仅开启麦克风时生效，静音时将该路 PCM 置零而不中断录制。 */
    fun setMicMuted(muted: Boolean) {}

    /** 录制中切换系统声音静音；仅开启系统声音时生效，静音时将该路 PCM 置零而不中断录制。 */
    fun setSystemAudioMuted(muted: Boolean) {}

    /** 音轨采集结果，供上层在保存结果里提示无声降级；stop 之后仍可读取。 */
    val audioOutcome: AudioCaptureOutcome get() = AudioCaptureOutcome.DISABLED

    /** 启动时因编码器能力不足对画质做过的降档项（分辨率 / 帧率 / 码率）；未降档为空。stop 之后仍可读取。 */
    val videoAdjustments: Set<VideoAdjustment> get() = emptySet()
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
    private var systemRecord: AudioRecord? = null
    private var micRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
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

    @Volatile
    private var systemMuted = false

    private val pauseLock = Any()
    private val timeline = PauseTimeline()

    @Volatile
    override var audioOutcome: AudioCaptureOutcome = AudioCaptureOutcome.DISABLED
        private set

    @Volatile
    override var videoAdjustments: Set<VideoAdjustment> = emptySet()
        private set

    private var audioEnabled = false
    private var audioSampleRate = 48_000
    private var audioChannels = 2
    private var audioStartFailure: AudioCaptureOutcome = AudioCaptureOutcome.FAILED_START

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
        videoAdjustments = emptySet()
        try {
            outputFile.parentFile?.mkdirs()
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            setupVideoEncoder()
            val audioReady = runCatching { setupAudio(projection) }.getOrElse { false }
            audioEnabled = audioReady
            audioOutcome = when {
                !config.hasAudio -> AudioCaptureOutcome.DISABLED
                audioReady -> AudioCaptureOutcome.OK
                else -> audioStartFailure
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
        runCatching { systemRecord?.stop() }
        runCatching { micRecord?.stop() }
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
        micMuted = MicMutePolicy.effective(muted, config.microphone)
    }

    override fun setSystemAudioMuted(muted: Boolean) {
        systemMuted = SystemAudioTogglePolicy.effective(muted, config.systemAudio)
    }

    private fun setupVideoEncoder() {
        val requested = EncoderSpecs.video(config)
        val encoder = MediaCodec.createEncoderByType(MIME_VIDEO)
        // 配置前先按设备编码器能力预检并自动降档，避免不支持的画质组合直接启动失败
        val probe = AndroidVideoEncoderCapability.fromCodec(encoder)
        val fit = EncoderCapabilityPolicy.fit(requested, probe?.capability) { width, height, frameRate ->
            probe?.isSizeAndRateSupported(width, height, frameRate) ?: true
        }
        val spec = fit.spec
        val format = MediaFormat.createVideoFormat(MIME_VIDEO, spec.width, spec.height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, spec.bitrateBps)
            setInteger(MediaFormat.KEY_FRAME_RATE, spec.frameRate)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, spec.iFrameIntervalSeconds)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
            }
        }
        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()
        } catch (t: Throwable) {
            runCatching { encoder.release() }
            throw t
        }
        videoAdjustments = fit.adjustments
        videoEncoder = encoder
    }

    private fun setupAudio(projection: MediaProjection): Boolean {
        audioStartFailure = AudioCaptureOutcome.FAILED_START
        val systemWanted = config.systemAudio && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        if (!systemWanted && !config.microphone) return false
        val audioSpec = EncoderSpecs.audio(systemWanted, config.microphone) ?: return false

        val sampleRate = audioSpec.sampleRate
        val stereoMask = AudioFormat.CHANNEL_IN_STEREO
        val monoMask = AudioFormat.CHANNEL_IN_MONO

        var sys: AudioRecord? = null
        var mic: AudioRecord? = null
        var encoder: MediaCodec? = null
        try {
            if (systemWanted) {
                val minBuffer = AudioRecord.getMinBufferSize(sampleRate, stereoMask, AudioFormat.ENCODING_PCM_16BIT)
                if (minBuffer > 0) {
                    val format = AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(stereoMask)
                        .build()
                    val captureConfig = AudioPlaybackCaptureConfiguration.Builder(projection)
                        .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                        .addMatchingUsage(AudioAttributes.USAGE_GAME)
                        .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                        .build()
                    val built = AudioRecord.Builder()
                        .setAudioFormat(format)
                        .setBufferSizeInBytes(maxOf(minBuffer * 2, audioSpec.maxInputSizeBytes * 2))
                        .setAudioPlaybackCaptureConfig(captureConfig)
                        .build()
                    if (built.state == AudioRecord.STATE_INITIALIZED) {
                        sys = built
                    } else {
                        runCatching { built.release() }
                    }
                }
            }
            if (config.microphone) {
                val minBuffer = AudioRecord.getMinBufferSize(sampleRate, monoMask, AudioFormat.ENCODING_PCM_16BIT)
                if (minBuffer > 0) {
                    val format = AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(monoMask)
                        .build()
                    val built = AudioRecord.Builder()
                        .setAudioSource(MediaRecorder.AudioSource.MIC)
                        .setAudioFormat(format)
                        .setBufferSizeInBytes(maxOf(minBuffer * 2, audioSpec.maxInputSizeBytes))
                        .build()
                    if (built.state == AudioRecord.STATE_INITIALIZED) {
                        mic = built
                    } else {
                        runCatching { built.release() }
                    }
                }
            }
            if (sys == null && mic == null) return false

            if (mic != null) enableMicrophoneEffects(mic.audioSessionId)

            val created = MediaCodec.createEncoderByType(MIME_AUDIO)
            encoder = created
            val encoderFormat = MediaFormat.createAudioFormat(MIME_AUDIO, audioSpec.sampleRate, audioSpec.channels).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, audioSpec.bitrateBps)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, audioSpec.maxInputSizeBytes)
            }
            created.configure(encoderFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            created.start()

            val records = listOfNotNull(sys, mic)
            records.forEach { it.startRecording() }
            if (records.any { it.recordingState != AudioRecord.RECORDSTATE_RECORDING }) {
                runCatching { created.release() }
                records.forEach { runCatching { it.release() } }
                releaseMicrophoneEffects()
                return false
            }
        } catch (_: SecurityException) {
            // 缺少 RECORD_AUDIO 权限：单独标记，保存结果里提示用户去授权
            releaseMicrophoneEffects()
            runCatching { encoder?.release() }
            runCatching { sys?.release() }
            runCatching { mic?.release() }
            audioStartFailure = AudioCaptureOutcome.FAILED_PERMISSION
            return false
        } catch (_: Throwable) {
            // 音频初始化中途失败：释放已创建的录音与编码器，避免麦克风被长期占用
            releaseMicrophoneEffects()
            runCatching { encoder?.release() }
            runCatching { sys?.release() }
            runCatching { mic?.release() }
            return false
        }
        audioSampleRate = sampleRate
        audioChannels = audioSpec.channels
        systemRecord = sys
        micRecord = mic
        audioEncoder = encoder
        return true
    }

    /** 按设置与设备能力为麦克风启用回声消除 / 噪声抑制；任一音效创建或启用失败都静默忽略，不影响录音。 */
    private fun enableMicrophoneEffects(audioSessionId: Int) {
        val plan = MicrophoneEffectPolicy.plan(
            enabled = config.microphone && config.micNoiseSuppression,
            sessionValid = audioSessionId > 0,
            echoCancelerAvailable = runCatching { AcousticEchoCanceler.isAvailable() }.getOrDefault(false),
            noiseSuppressorAvailable = runCatching { NoiseSuppressor.isAvailable() }.getOrDefault(false),
        )
        if (plan.echoCanceler) {
            echoCanceler = runCatching { createEnabledEffect(AcousticEchoCanceler.create(audioSessionId)) }.getOrNull()
        }
        if (plan.noiseSuppressor) {
            noiseSuppressor = runCatching { createEnabledEffect(NoiseSuppressor.create(audioSessionId)) }.getOrNull()
        }
    }

    private fun <T : AudioEffect> createEnabledEffect(effect: T?): T? {
        if (effect == null) return null
        val enabled = runCatching { effect.enabled = true }.isSuccess
        if (!enabled) {
            runCatching { effect.release() }
            return null
        }
        return effect
    }

    private fun releaseMicrophoneEffects() {
        runCatching { echoCanceler?.release() }
        echoCanceler = null
        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null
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
        val encoder = audioEncoder ?: return
        val sysRec = systemRecord
        val micRec = micRecord
        var systemActive = sysRec != null
        var micActive = micRec != null
        val bytesPerFrame = BYTES_PER_SAMPLE * audioChannels
        val chunkFrames = EncoderSpecs.PCM_CHUNK_BYTES / bytesPerFrame
        val stereoBytes = chunkFrames * bytesPerFrame
        val monoBytes = chunkFrames * BYTES_PER_SAMPLE
        val systemPcm = ByteArray(stereoBytes)
        val micPcm = ByteArray(monoBytes)
        val mixed = ByteArray(stereoBytes)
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
                    if (systemActive) {
                        systemActive = readFully(sysRec!!, systemPcm)
                    }
                    if (micActive) {
                        micActive = readFully(micRec!!, micPcm)
                    }
                    if (stopRequested) {
                        queueAudioEos(encoder, totalFrames)
                        inputEos = true
                    } else if (!systemActive && !micActive) {
                        // 所有声源被系统断开或录音设备失效：收尾音轨，保留已录画面
                        if (audioOutcome == AudioCaptureOutcome.OK) {
                            audioOutcome = AudioCaptureOutcome.ENDED_EARLY
                        }
                        queueAudioEos(encoder, totalFrames)
                        inputEos = true
                    } else {
                        val aligned = AudioMixer.mixStereo(
                            system = if (systemActive) systemPcm else null,
                            systemLength = stereoBytes,
                            mic = if (micActive) micPcm else null,
                            micLength = monoBytes,
                            micMuted = micMuted,
                            out = mixed,
                            systemMuted = systemMuted,
                        )
                        val effective = aligned
                        // 暂停期间读出的 PCM 直接丢弃：不送入编码器，音频帧计数不前进
                        var offset = if (paused) effective else 0
                        while (offset < effective && !stopRequested && !paused) {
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
                                    val size = minOf(effective - offset, input.capacity())
                                    input.put(mixed, offset, size)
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
                    }
                }
            }
            if (drainAudioOutput(encoder, info)) outputEos = true
        }
    }

    /** 阻塞读满整块 PCM；返回 false 表示该声源已结束或读取失败。 */
    private fun readFully(record: AudioRecord, buffer: ByteArray): Boolean {
        var offset = 0
        while (offset < buffer.size) {
            if (stopRequested) return false
            val read = try {
                record.read(buffer, offset, buffer.size - offset, AudioRecord.READ_BLOCKING)
            } catch (_: Throwable) {
                -1
            }
            if (read <= 0) return false
            offset += read
        }
        return true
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
        releaseMicrophoneEffects()
        runCatching { systemRecord?.stop() }
        runCatching { systemRecord?.release() }
        systemRecord = null
        runCatching { micRecord?.stop() }
        runCatching { micRecord?.release() }
        micRecord = null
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
