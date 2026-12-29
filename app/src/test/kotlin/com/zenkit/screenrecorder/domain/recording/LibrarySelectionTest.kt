package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LibrarySelectionTest {

    @Test
    fun enterAndExitToggleActiveFlag() {
        val idle = LibrarySelection()
        assertFalse(idle.active)
        assertEquals(0, idle.count)

        val active = idle.enter()
        assertTrue(active.active)
        assertEquals(0, active.count)

        val exited = active.toggle("a").exit()
        assertFalse(exited.active)
        assertEquals(emptySet(), exited.selectedIds)
    }

    @Test
    fun toggleAddsAndRemovesIds() {
        val selection = LibrarySelection().enter().toggle("a").toggle("b")
        assertEquals(setOf("a", "b"), selection.selectedIds)
        assertEquals(2, selection.count)

        val removed = selection.toggle("a")
        assertEquals(setOf("b"), removed.selectedIds)
        assertEquals(1, removed.count)
    }

    @Test
    fun selectAllAndClearSelected() {
        val ids = listOf("a", "b", "c")
        val all = LibrarySelection().enter().selectAll(ids)
        assertEquals(ids.toSet(), all.selectedIds)
        assertEquals(3, all.count)

        val cleared = all.clearSelected()
        assertTrue(cleared.active)
        assertEquals(emptySet(), cleared.selectedIds)
    }

    @Test
    fun retainExistingDropsVanishedItemsOnly() {
        val selection = LibrarySelection().enter().toggle("a").toggle("b").toggle("c")
        val pruned = selection.retainExisting(setOf("a", "c", "z"))
        assertEquals(setOf("a", "c"), pruned.selectedIds)
        assertTrue(pruned.active)

        val allGone = selection.retainExisting(emptySet())
        assertEquals(0, allGone.count)
    }

    @Test
    fun deleteResultDefaultsToEmptyAndSuccess() {
        val result = LibraryDeleteResult()
        assertEquals(0, result.deletedCount)
        assertFalse(result.failed)
        assertEquals(LibraryDeleteResult(2, true), LibraryDeleteResult(deletedCount = 2, failed = true))
    }
}
