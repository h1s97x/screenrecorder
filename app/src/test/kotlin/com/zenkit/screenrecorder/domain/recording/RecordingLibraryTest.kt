package com.zenkit.screenrecorder.domain.recording

import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecordingLibraryTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = at(2026, 12, 28, 10, 0)

    @Test
    fun emptyLibraryHasNoSections() {
        assertTrue(RecordingLibraryGrouper.group(emptyList(), now, zone).isEmpty())
    }

    @Test
    fun groupsTodayAndYesterday() {
        val sections = RecordingLibraryGrouper.group(
            listOf(
                record("a", at(2026, 12, 28, 9, 5)),
                record("b", at(2026, 12, 27, 23, 59)),
            ),
            now,
            zone,
        )
        assertEquals(listOf("今天", "昨天"), sections.map { it.title })
        assertEquals(listOf("a"), sections[0].items.map { it.id })
        assertEquals(listOf("b"), sections[1].items.map { it.id })
    }

    @Test
    fun groupsSameYearByMonthDayAndEarlierYearsByFullDate() {
        val sections = RecordingLibraryGrouper.group(
            listOf(
                record("thisYear", at(2026, 12, 20, 8, 5)),
                record("lastYear", at(2025, 12, 27, 16, 30)),
            ),
            now,
            zone,
        )
        assertEquals(listOf("12月20日", "2025年12月27日"), sections.map { it.title })
    }

    @Test
    fun sortsItemsDescendingInsideSection() {
        val sections = RecordingLibraryGrouper.group(
            listOf(
                record("early", at(2026, 12, 28, 8, 0)),
                record("late", at(2026, 12, 28, 9, 30)),
                record("mid", at(2026, 12, 28, 9, 0)),
            ),
            now,
            zone,
        )
        assertEquals(1, sections.size)
        assertEquals(listOf("late", "mid", "early"), sections[0].items.map { it.id })
    }

    @Test
    fun sortsSectionsDescendingByDate() {
        val sections = RecordingLibraryGrouper.group(
            listOf(
                record("old", at(2025, 1, 1, 12, 0)),
                record("yesterday", at(2026, 12, 27, 12, 0)),
                record("today", at(2026, 12, 28, 8, 0)),
                record("weekAgo", at(2026, 12, 21, 12, 0)),
            ),
            now,
            zone,
        )
        assertEquals(listOf("今天", "昨天", "12月21日", "2025年1月1日"), sections.map { it.title })
    }

    @Test
    fun keepsAllRecordsWhenManyOnSameDay() {
        val records = (0 until 60).map { i -> record("r$i", at(2026, 12, 28, 0, 0) + i * 60_000L) }
        val sections = RecordingLibraryGrouper.group(records, now, zone)
        assertEquals(1, sections.size)
        assertEquals(60, sections[0].items.size)
        assertEquals("r59", sections[0].items.first().id)
        assertEquals("r0", sections[0].items.last().id)
    }

    @Test
    fun handlesMidnightBoundaryByLocalDay() {
        val justBeforeMidnight = at(2026, 12, 27, 23, 59)
        val justAfterMidnight = at(2026, 12, 28, 0, 0)
        val sections = RecordingLibraryGrouper.group(
            listOf(record("before", justBeforeMidnight), record("after", justAfterMidnight)),
            now,
            zone,
        )
        assertEquals(listOf("今天", "昨天"), sections.map { it.title })
    }

    @Test
    fun differentZoneCanChangeDayBucket() {
        val utc = ZoneId.of("UTC")
        // 2026-12-28 00:30 上海时间 = 2026-12-27 16:30 UTC
        val timestamp = at(2026, 12, 28, 0, 30)
        val shanghai = RecordingLibraryGrouper.group(listOf(record("r", timestamp)), now, zone)
        val utcSections = RecordingLibraryGrouper.group(listOf(record("r", timestamp)), now, utc)
        assertEquals(listOf("今天"), shanghai.map { it.title })
        assertEquals(listOf("昨天"), utcSections.map { it.title })
    }

    @Test
    fun englishLocaleUsesEnglishLabelsAndDateFormat() {
        val sections = RecordingLibraryGrouper.group(
            listOf(
                record("today", at(2026, 12, 28, 9, 0)),
                record("yesterday", at(2026, 12, 27, 9, 0)),
                record("thisYear", at(2026, 12, 20, 8, 5)),
                record("lastYear", at(2025, 12, 27, 16, 30)),
            ),
            now,
            zone,
            todayLabel = "Today",
            yesterdayLabel = "Yesterday",
            locale = Locale.US,
        )
        assertEquals(listOf("Today", "Yesterday", "Dec 20", "Dec 27, 2025"), sections.map { it.title })
    }

    private fun record(id: String, savedAtMs: Long): LibraryRecording =
        LibraryRecording(
            id = id,
            fileName = "录屏_$id.mp4",
            sizeBytes = 1024,
            durationMs = 5000,
            savedAtMs = savedAtMs,
            width = 1080,
            height = 2400,
        )

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun singleRecordProducesSingleSection() {
        val sections = RecordingLibraryGrouper.group(listOf(record("only", at(2026, 12, 28, 9, 0))), now, zone)
        assertEquals(listOf("今天"), sections.map { it.title })
        assertEquals(listOf("only"), sections.single().items.map { it.id })
    }

    @Test
    fun unsortedInputStillGroupsDescendingByDay() {
        val sections = RecordingLibraryGrouper.group(
            listOf(
                record("old", at(2025, 6, 1, 12, 0)),
                record("today", at(2026, 12, 28, 9, 0)),
                record("yesterday", at(2026, 12, 27, 12, 0)),
                record("todayEarlier", at(2026, 12, 28, 7, 0)),
            ),
            now,
            zone,
        )
        assertEquals(listOf("今天", "昨天", "2025年6月1日"), sections.map { it.title })
        assertEquals(listOf("today", "todayEarlier"), sections[0].items.map { it.id })
    }

    @Test
    fun inputListIsNotMutated() {
        val input = listOf(record("early", at(2026, 12, 28, 8, 0)), record("late", at(2026, 12, 28, 9, 0)))
        RecordingLibraryGrouper.group(input, now, zone)
        assertEquals(listOf("early", "late"), input.map { it.id })
    }

    @Test
    fun equalTimestampsKeepInputOrder() {
        val same = at(2026, 12, 28, 9, 0)
        val sections = RecordingLibraryGrouper.group(
            listOf(record("first", same), record("second", same), record("third", same)),
            now,
            zone,
        )
        assertEquals(listOf("first", "second", "third"), sections.single().items.map { it.id })
    }

    @Test
    fun yesterdayLabelWorksAcrossYearBoundary() {
        val newYearNow = at(2026, 1, 1, 0, 10)
        val sections = RecordingLibraryGrouper.group(
            listOf(
                record("lastYearEve", at(2025, 12, 31, 23, 59)),
                record("older", at(2025, 12, 30, 12, 0)),
            ),
            newYearNow,
            zone,
        )
        assertEquals(listOf("昨天", "2025年12月30日"), sections.map { it.title })
    }

    @Test
    fun customDayLabelsAreUsed() {
        val sections = RecordingLibraryGrouper.group(
            listOf(record("today", at(2026, 12, 28, 9, 0)), record("yesterday", at(2026, 12, 27, 9, 0))),
            now,
            zone,
            todayLabel = "今日",
            yesterdayLabel = "昨日",
        )
        assertEquals(listOf("今日", "昨日"), sections.map { it.title })
    }

    @Test
    fun loadResultAndRecordingDefaults() {
        val defaultResult = LibraryLoadResult()
        assertTrue(defaultResult.items.isEmpty())
        assertEquals(null, defaultResult.error)
        val failed = LibraryLoadResult(error = LibraryLoadError.QUERY_FAILED)
        assertTrue(failed.items.isEmpty())
        assertEquals(LibraryLoadError.QUERY_FAILED, failed.error)
        val minimal = LibraryRecording(id = "id", fileName = "a.mp4", sizeBytes = 0, durationMs = 0, savedAtMs = 0)
        assertEquals(0, minimal.width)
        assertEquals(0, minimal.height)
    }
}
