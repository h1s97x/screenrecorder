package com.zenkit.screenrecorder.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionRequestMemoTest {

    private val mic = "android.permission.RECORD_AUDIO"
    private val notification = "android.permission.POST_NOTIFICATIONS"

    @Test
    fun mergeAddsNewlyHandledPermissions() {
        assertEquals(
            setOf(mic, notification),
            PermissionRequestMemo.merge(setOf(mic), listOf(notification, mic)),
        )
    }

    @Test
    fun mergeWithEmptyInputsKeepsOtherSide() {
        assertEquals(setOf(mic), PermissionRequestMemo.merge(setOf(mic), emptyList()))
        assertEquals(setOf(notification), PermissionRequestMemo.merge(emptySet(), listOf(notification)))
        assertEquals(emptySet<String>(), PermissionRequestMemo.merge(emptySet(), emptyList()))
    }

    @Test
    fun mergeIsIdempotent() {
        val once = PermissionRequestMemo.merge(setOf(mic), listOf(notification))
        val twice = PermissionRequestMemo.merge(once, listOf(notification))
        assertEquals(once, twice)
    }

    @Test
    fun permanentlyDeniedNeedsRequestedDeniedAndNoRationale() {
        assertTrue(
            PermissionRequestMemo.isPermanentlyDenied(
                requested = setOf(mic),
                permission = mic,
                granted = false,
                shouldShowRationale = false,
            ),
        )
    }

    @Test
    fun firstRequestWithoutHistoryIsNotPermanentlyDenied() {
        assertFalse(
            PermissionRequestMemo.isPermanentlyDenied(
                requested = emptySet(),
                permission = mic,
                granted = false,
                shouldShowRationale = false,
            ),
        )
    }

    @Test
    fun deniedWithRationaleIsNotPermanentlyDenied() {
        assertFalse(
            PermissionRequestMemo.isPermanentlyDenied(
                requested = setOf(mic),
                permission = mic,
                granted = false,
                shouldShowRationale = true,
            ),
        )
    }

    @Test
    fun grantedPermissionIsNeverPermanentlyDenied() {
        assertFalse(
            PermissionRequestMemo.isPermanentlyDenied(
                requested = setOf(mic),
                permission = mic,
                granted = true,
                shouldShowRationale = false,
            ),
        )
    }

    @Test
    fun otherRequestedPermissionsDoNotMarkThisPermission() {
        assertFalse(
            PermissionRequestMemo.isPermanentlyDenied(
                requested = setOf(notification),
                permission = mic,
                granted = false,
                shouldShowRationale = false,
            ),
        )
    }
}
