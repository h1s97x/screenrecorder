package com.zenkit.screenrecorder.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveLayoutTest {
    @Test
    fun phoneWidthsUseSingleColumn() {
        assertFalse(AdaptiveLayout.isWide(360))
        assertFalse(AdaptiveLayout.isWide(599))
        assertEquals(1, AdaptiveLayout.libraryColumns(360))
    }

    @Test
    fun wideWidthsUseTwoPaneLayout() {
        assertTrue(AdaptiveLayout.isWide(600))
        assertTrue(AdaptiveLayout.isWide(1280))
    }

    @Test
    fun libraryColumnsScaleWithWidth() {
        assertEquals(2, AdaptiveLayout.libraryColumns(600))
        assertEquals(2, AdaptiveLayout.libraryColumns(959))
        assertEquals(3, AdaptiveLayout.libraryColumns(960))
        assertEquals(3, AdaptiveLayout.libraryColumns(1280))
    }

    @Test
    fun breakpointEdgesAreExact() {
        assertFalse(AdaptiveLayout.isWide(0))
        assertFalse(AdaptiveLayout.isWide(599))
        assertTrue(AdaptiveLayout.isWide(600))
        assertTrue(AdaptiveLayout.isWide(601))
    }

    @Test
    fun columnCountHandlesBoundaries() {
        assertEquals(1, AdaptiveLayout.libraryColumns(0))
        assertEquals(1, AdaptiveLayout.libraryColumns(599))
        assertEquals(2, AdaptiveLayout.libraryColumns(600))
        assertEquals(2, AdaptiveLayout.libraryColumns(959))
        assertEquals(3, AdaptiveLayout.libraryColumns(960))
        assertEquals(3, AdaptiveLayout.libraryColumns(1440))
        assertEquals(3, AdaptiveLayout.libraryColumns(2560))
    }

    @Test
    fun designConstantsAreStable() {
        assertEquals(600, AdaptiveLayout.WIDE_SCREEN_MIN_WIDTH_DP)
        assertEquals(1000, AdaptiveLayout.WIDE_CONTENT_MAX_WIDTH_DP)
        assertEquals(1100, AdaptiveLayout.LIBRARY_CONTENT_MAX_WIDTH_DP)
        assertEquals(720, AdaptiveLayout.PLAYER_MAX_WIDTH_DP)
        assertTrue(AdaptiveLayout.WIDE_CONTENT_MAX_WIDTH_DP < AdaptiveLayout.LIBRARY_CONTENT_MAX_WIDTH_DP)
        assertTrue(AdaptiveLayout.PLAYER_MAX_WIDTH_DP <= AdaptiveLayout.WIDE_CONTENT_MAX_WIDTH_DP)
    }

    @Test
    fun columnCountIsMonotonicAcrossWidths() {
        var previous = AdaptiveLayout.libraryColumns(0)
        for (width in 0..1500 step 50) {
            val columns = AdaptiveLayout.libraryColumns(width)
            assertTrue(columns in 1..3)
            assertTrue(columns >= previous)
            previous = columns
        }
    }
}
