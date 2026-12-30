package com.zenkit.screenrecorder.domain.recording

/**
 * 把系统声音（立体声 PCM）与麦克风（单声道 PCM）混合成一路立体声 PCM，
 * 两个声源均为 48kHz / 16bit little-endian；麦克风副本同时写入左右声道，静音时只丢弃麦克风那一路。
 * 纯 Kotlin 实现以便用 JVM 单测验证混音与限幅。
 */
object AudioMixer {
    fun mixStereo(
        system: ByteArray?,
        systemLength: Int,
        mic: ByteArray?,
        micLength: Int,
        micMuted: Boolean,
        out: ByteArray,
        systemMuted: Boolean = false,
    ): Int {
        val systemFrames = if (system != null) (systemLength.coerceIn(0, system.size)) / 4 else 0
        val micFrames = if (mic != null) (micLength.coerceIn(0, mic.size)) / 2 else 0
        val frames = minOf(maxOf(systemFrames, micFrames), out.size / 4)
        for (i in 0 until frames) {
            val left = if (systemMuted) 0 else readShort(system, systemFrames * 4, i * 4)
            val right = if (systemMuted) 0 else readShort(system, systemFrames * 4, i * 4 + 2)
            val micSample = if (micMuted) 0 else readShort(mic, micFrames * 2, i * 2)
            writeShort(out, i * 4, clamp(left + micSample))
            writeShort(out, i * 4 + 2, clamp(right + micSample))
        }
        return frames * 4
    }

    private fun readShort(buffer: ByteArray?, maxBytes: Int, byteOffset: Int): Int {
        if (buffer == null || byteOffset < 0 || byteOffset + 1 >= maxBytes || byteOffset + 1 >= buffer.size) return 0
        val lo = buffer[byteOffset].toInt() and 0xFF
        val hi = buffer[byteOffset + 1].toInt()
        return (hi shl 8) or lo
    }

    private fun writeShort(out: ByteArray, offset: Int, value: Int) {
        out[offset] = (value and 0xFF).toByte()
        out[offset + 1] = ((value shr 8) and 0xFF).toByte()
    }

    private fun clamp(value: Int): Int = value.coerceIn(-32768, 32767)
}
