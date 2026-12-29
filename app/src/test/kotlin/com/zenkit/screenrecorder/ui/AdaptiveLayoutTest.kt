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
}
