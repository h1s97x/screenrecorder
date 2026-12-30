package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecordingSessionCodecTest {

    @Test
    fun roundTripsSession() {
        val session = RecordingSession(startedAtMs = 1_700_000_000_000L, tempFile = "/data/cache/screenrecording_1.mp4")
        val encoded = RecordingSessionCodec.encode(session)
        assertEquals("v1|1700000000000|/data/cache/screenrecording_1.mp4", encoded)
        assertEquals(session, RecordingSessionCodec.decode(encoded))
    }

    @Test
    fun keepsSeparatorsInsideTempFilePath() {
        val session = RecordingSession(startedAtMs = 42L, tempFile = "/cache/a|b|c.mp4")
        assertEquals(session, RecordingSessionCodec.decode(RecordingSessionCodec.encode(session)))
    }

    @Test
    fun rejectsMissingOrMalformedValues() {
        assertNull(RecordingSessionCodec.decode(null))
        assertNull(RecordingSessionCodec.decode(""))
        assertNull(RecordingSessionCodec.decode("v1|42"))
        assertNull(RecordingSessionCodec.decode("v2|42|/cache/a.mp4"))
        assertNull(RecordingSessionCodec.decode("v1|abc|/cache/a.mp4"))
        assertNull(RecordingSessionCodec.decode("v1||/cache/a.mp4"))
    }

    @Test
    fun rejectsNonPositiveTimestampAndBlankPath() {
        assertNull(RecordingSessionCodec.decode("v1|0|/cache/a.mp4"))
        assertNull(RecordingSessionCodec.decode("v1|-1|/cache/a.mp4"))
        assertNull(RecordingSessionCodec.decode("v1|42|"))
        assertNull(RecordingSessionCodec.decode("v1|42|   "))
    }

    @Test
    fun trimsNothingFromValidPath() {
        val session = RecordingSession(startedAtMs = Long.MAX_VALUE, tempFile = " /cache/a.mp4 ")
        assertEquals(session, RecordingSessionCodec.decode(RecordingSessionCodec.encode(session)))
    }
}
