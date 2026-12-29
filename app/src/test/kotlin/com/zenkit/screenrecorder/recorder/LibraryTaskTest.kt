package com.zenkit.screenrecorder.recorder

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LibraryTaskTest {

    @Test
    fun returnsBlockResultWhenItSucceeds() {
        var fallbackCalled = false
        val value = runLibraryTask(onError = { fallbackCalled = true; -1 }) { 42 }
        assertEquals(42, value)
        assertFalse(fallbackCalled)
    }

    @Test
    fun ordinaryExceptionFallsBack() {
        var fallbackCalled = false
        val value = runLibraryTask(onError = { fallbackCalled = true; -1 }) {
            throw IllegalStateException("boom")
        }
        assertEquals(-1, value)
        assertTrue(fallbackCalled)
    }

    @Test
    fun cancellationIsRethrownWithoutFallback() {
        var fallbackCalled = false
        assertFailsWith<CancellationException> {
            runLibraryTask(onError = { fallbackCalled = true; -1 }) {
                throw CancellationException("cancelled")
            }
        }
        assertFalse(fallbackCalled)
    }

    @Test
    fun cancellableBlockCanSuspend() {
        val value = runBlocking {
            runLibraryTask(onError = { -1 }) {
                yield()
                7
            }
        }
        assertEquals(7, value)
    }
}
