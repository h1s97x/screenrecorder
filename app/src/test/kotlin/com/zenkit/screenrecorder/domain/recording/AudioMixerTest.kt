package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class AudioMixerTest {

    private fun stereoPcm(frames: Int, sample: (Int) -> Pair<Int, Int>): ByteArray {
        val out = ByteArray(frames * 4)
        for (i in 0 until frames) {
            val (left, right) = sample(i)
            putShort(out, i * 4, left)
            putShort(out, i * 4 + 2, right)
        }
        return out
    }

    private fun monoPcm(frames: Int, sample: (Int) -> Int): ByteArray {
        val out = ByteArray(frames * 2)
        for (i in 0 until frames) {
            putShort(out, i * 2, sample(i))
        }
        return out
    }

    private fun putShort(buffer: ByteArray, offset: Int, value: Int) {
        buffer[offset] = (value and 0xFF).toByte()
        buffer[offset + 1] = ((value shr 8) and 0xFF).toByte()
    }

    private fun getShort(buffer: ByteArray, offset: Int): Int {
        val lo = buffer[offset].toInt() and 0xFF
        val hi = buffer[offset + 1].toInt()
        return (hi shl 8) or lo
    }

    @Test
    fun mixesSystemAndMicrophoneAdditively() {
        val system = stereoPcm(2) { (1000 + it * 100) to (2000 + it * 100) }
        val mic = monoPcm(2) { 500 + it * 50 }
        val out = ByteArray(8)

        val written = AudioMixer.mixStereo(system, system.size, mic, mic.size, micMuted = false, out = out)

        assertEquals(8, written)
        assertEquals(1500, getShort(out, 0))
        assertEquals(2500, getShort(out, 2))
        assertEquals(1650, getShort(out, 4))
        assertEquals(2650, getShort(out, 6))
    }

    @Test
    fun clampsPositiveAndNegativeOverflow() {
        val system = stereoPcm(2) { 32000 to -32000 }
        val mic = monoPcm(2) { if (it == 0) 1000 else -1000 }
        val out = ByteArray(8)

        AudioMixer.mixStereo(system, system.size, mic, mic.size, micMuted = false, out = out)

        assertEquals(32767, getShort(out, 0))
        assertEquals(-31000, getShort(out, 2))
        assertEquals(31000, getShort(out, 4))
        assertEquals(-32768, getShort(out, 6))
    }

    @Test
    fun micMuteKeepsOnlySystemContribution() {
        val system = stereoPcm(1) { 1000 to 2000 }
        val mic = monoPcm(1) { 500 }
        val out = ByteArray(4)

        val written = AudioMixer.mixStereo(system, system.size, mic, mic.size, micMuted = true, out = out)

        assertEquals(4, written)
        assertEquals(1000, getShort(out, 0))
        assertEquals(2000, getShort(out, 2))
    }

    @Test
    fun systemMuteKeepsOnlyMicrophoneContribution() {
        val system = stereoPcm(1) { 1000 to 2000 }
        val mic = monoPcm(1) { 500 }
        val out = ByteArray(4)

        val written = AudioMixer.mixStereo(system, system.size, mic, mic.size, micMuted = false, out = out, systemMuted = true)

        assertEquals(4, written)
        assertEquals(500, getShort(out, 0))
        assertEquals(500, getShort(out, 2))
    }

    @Test
    fun bothMutedProducesSilenceWithSameFrameCount() {
        val system = stereoPcm(2) { 1000 to 2000 }
        val mic = monoPcm(2) { 500 }
        val out = ByteArray(8) { 9 }

        val written = AudioMixer.mixStereo(system, system.size, mic, mic.size, micMuted = true, out = out, systemMuted = true)

        assertEquals(8, written)
        assertContentEquals(ByteArray(8), out)
    }

    @Test
    fun microphoneOnlyIsDuplicatedIntoBothChannels() {
        val mic = monoPcm(2) { 700 + it * 100 }
        val out = ByteArray(8)

        AudioMixer.mixStereo(system = null, systemLength = 0, mic = mic, micLength = mic.size, micMuted = false, out = out)

        assertEquals(700, getShort(out, 0))
        assertEquals(700, getShort(out, 2))
        assertEquals(800, getShort(out, 4))
        assertEquals(800, getShort(out, 6))
    }

    @Test
    fun systemOnlyKeepsItsChannels() {
        val system = stereoPcm(1) { 1111 to 2222 }
        val out = ByteArray(4)

        AudioMixer.mixStereo(system = system, systemLength = system.size, mic = null, micLength = 0, micMuted = false, out = out)

        assertEquals(1111, getShort(out, 0))
        assertEquals(2222, getShort(out, 2))
    }

    @Test
    fun outputLengthIsLimitedByOutBuffer() {
        val system = stereoPcm(3) { 100 to 200 }
        val out = ByteArray(4)

        val written = AudioMixer.mixStereo(system, system.size, mic = null, micLength = 0, micMuted = false, out = out)

        assertEquals(4, written)
        assertEquals(100, getShort(out, 0))
        assertEquals(200, getShort(out, 2))
    }

    @Test
    fun noSourcesProducesNoBytes() {
        val out = ByteArray(8) { 5 }
        assertEquals(
            0,
            AudioMixer.mixStereo(system = null, systemLength = 0, mic = null, micLength = 0, micMuted = false, out = out),
        )
        assertEquals(0, AudioMixer.mixStereo(ByteArray(0), 0, ByteArray(0), 0, micMuted = false, out = out))
    }
}
