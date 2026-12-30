package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LibraryQueryTest {

    private fun record(
        id: String,
        fileName: String,
        sizeBytes: Long = 1_000L,
        durationMs: Long = 5_000L,
        savedAtMs: Long = 1_700_000_000_000L,
    ) = LibraryRecording(
        id = id,
        fileName = fileName,
        sizeBytes = sizeBytes,
        durationMs = durationMs,
        savedAtMs = savedAtMs,
    )

    private val records = listOf(
        record("1", "录屏_晚上.mp4", sizeBytes = 3_000L, durationMs = 8_000L, savedAtMs = 300L),
        record("2", "Demo_Alpha.MP4", sizeBytes = 1_000L, durationMs = 20_000L, savedAtMs = 100L),
        record("3", "demo_beta.mp4", sizeBytes = 5_000L, durationMs = 3_000L, savedAtMs = 200L),
    )

    @Test
    fun defaultQueryKeepsAllRecordsSortedNewestFirst() {
        val result = LibraryQueryPolicy.apply(records, LibraryQuery())
        assertEquals(listOf("1", "3", "2"), result.map { it.id })
        assertFalse(LibraryQuery().active)
    }

    @Test
    fun keywordFiltersByFileNameIgnoringCaseAndWhitespace() {
        val result = LibraryQueryPolicy.apply(records, LibraryQuery(keyword = "  DEMO "))
        assertEquals(listOf("3", "2"), result.map { it.id })
        assertTrue(LibraryQuery(keyword = "demo").active)
    }

    @Test
    fun keywordWithoutMatchReturnsEmpty() {
        assertTrue(LibraryQueryPolicy.apply(records, LibraryQuery(keyword = "missing")).isEmpty())
    }

    @Test
    fun keywordCanMatchChineseCharacters() {
        val result = LibraryQueryPolicy.apply(records, LibraryQuery(keyword = "晚上"))
        assertEquals(listOf("1"), result.map { it.id })
    }

    @Test
    fun sortsByOldestSizeDurationAndName() {
        assertEquals(listOf("2", "3", "1"), LibraryQueryPolicy.apply(records, LibraryQuery(sort = LibrarySortOrder.OLDEST)).map { it.id })
        assertEquals(listOf("3", "1", "2"), LibraryQueryPolicy.apply(records, LibraryQuery(sort = LibrarySortOrder.SIZE)).map { it.id })
        assertEquals(listOf("2", "1", "3"), LibraryQueryPolicy.apply(records, LibraryQuery(sort = LibrarySortOrder.DURATION)).map { it.id })
        assertEquals(listOf("2", "3", "1"), LibraryQueryPolicy.apply(records, LibraryQuery(sort = LibrarySortOrder.NAME)).map { it.id })
    }

    @Test
    fun nameSortIsCaseInsensitive() {
        val items = listOf(
            record("a", "b.mp4", savedAtMs = 1L),
            record("b", "A.mp4", savedAtMs = 2L),
            record("c", "B.mp4", savedAtMs = 3L),
        )
        val result = LibraryQueryPolicy.apply(items, LibraryQuery(sort = LibrarySortOrder.NAME))
        assertEquals(listOf("b", "c", "a"), result.map { it.id })
    }

    @Test
    fun filterAndSortCombine() {
        val result = LibraryQueryPolicy.apply(
            records,
            LibraryQuery(keyword = "demo", sort = LibrarySortOrder.DURATION),
        )
        assertEquals(listOf("2", "3"), result.map { it.id })
    }

    @Test
    fun sortOrderFromKeyFallsBackToNewest() {
        assertEquals(LibrarySortOrder.OLDEST, LibrarySortOrder.fromKey("oldest"))
        assertEquals(LibrarySortOrder.NAME, LibrarySortOrder.fromKey("name"))
        assertEquals(LibrarySortOrder.NEWEST, LibrarySortOrder.fromKey("unknown"))
        assertEquals(LibrarySortOrder.NEWEST, LibrarySortOrder.fromKey(null))
    }
}
