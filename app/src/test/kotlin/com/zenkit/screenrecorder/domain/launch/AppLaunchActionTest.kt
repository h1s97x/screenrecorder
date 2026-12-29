package com.zenkit.screenrecorder.domain.launch

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppLaunchActionTest {

    @Test
    fun knownActionsMapToEntries() {
        assertEquals(AppLaunchAction.START_RECORD, AppLaunchAction.fromAction(AppLaunchAction.ACTION_START_RECORD))
        assertEquals(AppLaunchAction.OPEN_LIBRARY, AppLaunchAction.fromAction(AppLaunchAction.ACTION_OPEN_LIBRARY))
    }

    @Test
    fun unknownOrNullActionReturnsNull() {
        assertNull(AppLaunchAction.fromAction(null))
        assertNull(AppLaunchAction.fromAction(""))
        assertNull(AppLaunchAction.fromAction("android.intent.action.MAIN"))
    }

    @Test
    fun actionStringsAreStable() {
        assertEquals("com.zenkit.screenrecorder.action.START_RECORD", AppLaunchAction.START_RECORD.action)
        assertEquals("com.zenkit.screenrecorder.action.OPEN_LIBRARY", AppLaunchAction.OPEN_LIBRARY.action)
    }
}
