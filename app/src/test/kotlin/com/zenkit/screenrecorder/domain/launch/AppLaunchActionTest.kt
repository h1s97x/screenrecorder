package com.zenkit.screenrecorder.domain.launch

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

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

    @Test
    fun everyEntryParsesFromItsOwnAction() {
        AppLaunchAction.entries.forEach { action ->
            assertEquals(action, AppLaunchAction.fromAction(action.action))
        }
    }

    @Test
    fun allEntriesHaveDistinctNonBlankActions() {
        val actions = AppLaunchAction.entries.map { it.action }
        assertEquals(actions.size, actions.toSet().size)
        actions.forEach { assertTrue(it.isNotBlank()) }
    }

    @Test
    fun actionLookupIsExactAndCaseSensitive() {
        assertNull(AppLaunchAction.fromAction(AppLaunchAction.ACTION_START_RECORD.lowercase()))
        assertNull(AppLaunchAction.fromAction(AppLaunchAction.ACTION_OPEN_LIBRARY + " "))
        assertNull(AppLaunchAction.fromAction(" " + AppLaunchAction.ACTION_OPEN_LIBRARY))
    }
}
