package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals

class ProjectionLifecyclePolicyTest {

    @Test
    fun ignoresRevokeWhileUserStopIsAlreadySaving() {
        assertEquals(
            ProjectionRevokeAction.IGNORE,
            ProjectionLifecyclePolicy.onRevoked(
                stopping = true,
                rebuilding = false,
                hasEngine = false,
                hasSession = true,
            ),
        )
        assertEquals(
            ProjectionRevokeAction.IGNORE,
            ProjectionLifecyclePolicy.onRevoked(
                stopping = true,
                rebuilding = true,
                hasEngine = false,
                hasSession = true,
            ),
        )
    }

    @Test
    fun savesRecordedContentWhenRevokedDuringRecordingOrPause() {
        assertEquals(
            ProjectionRevokeAction.STOP_AND_SAVE,
            ProjectionLifecyclePolicy.onRevoked(
                stopping = false,
                rebuilding = false,
                hasEngine = true,
                hasSession = true,
            ),
        )
    }

    @Test
    fun savesSegmentWhenRevokedDuringRotationRebuild() {
        assertEquals(
            ProjectionRevokeAction.STOP_AND_SAVE,
            ProjectionLifecyclePolicy.onRevoked(
                stopping = false,
                rebuilding = true,
                hasEngine = false,
                hasSession = true,
            ),
        )
    }

    @Test
    fun savesRemainingSessionWhenEngineAlreadyDetached() {
        assertEquals(
            ProjectionRevokeAction.STOP_AND_SAVE,
            ProjectionLifecyclePolicy.onRevoked(
                stopping = false,
                rebuilding = false,
                hasEngine = false,
                hasSession = true,
            ),
        )
    }

    @Test
    fun cleansUpWhenRevokedWithoutActiveSession() {
        assertEquals(
            ProjectionRevokeAction.CLEANUP,
            ProjectionLifecyclePolicy.onRevoked(
                stopping = false,
                rebuilding = false,
                hasEngine = false,
                hasSession = false,
            ),
        )
    }
}
