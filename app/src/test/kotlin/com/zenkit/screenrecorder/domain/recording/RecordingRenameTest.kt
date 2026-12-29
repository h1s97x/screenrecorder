package com.zenkit.screenrecorder.domain.recording

import kotlin.test.Test
import kotlin.test.assertEquals

class RecordingRenameTest {

    @Test
    fun validNamesPass() {
        assertEquals(RenameValidation.OK, RecordingRename.validate("周末出游"))
        assertEquals(RenameValidation.OK, RecordingRename.validate("Demo 2026"))
        assertEquals(RenameValidation.OK, RecordingRename.validate("已有后缀.mp4"))
        assertEquals(RenameValidation.OK, RecordingRename.validate("  前后空格  "))
    }

    @Test
    fun blankOrExtensionOnlyIsEmpty() {
        assertEquals(RenameValidation.EMPTY, RecordingRename.validate(""))
        assertEquals(RenameValidation.EMPTY, RecordingRename.validate("   "))
        assertEquals(RenameValidation.EMPTY, RecordingRename.validate(".mp4"))
        assertEquals(RenameValidation.EMPTY, RecordingRename.validate(" .MP4 "))
    }

    @Test
    fun overlongNameIsRejected() {
        val limit = RecordingRename.MAX_BASE_LENGTH
        assertEquals(RenameValidation.OK, RecordingRename.validate("a".repeat(limit)))
        assertEquals(RenameValidation.TOO_LONG, RecordingRename.validate("a".repeat(limit + 1)))
        // 扩展名不计入名称长度
        assertEquals(RenameValidation.OK, RecordingRename.validate("a".repeat(limit) + ".mp4"))
    }

    @Test
    fun illegalCharactersAreRejected() {
        listOf("a/b", "a\\b", "a:b", "a*b", "a?b", "a\"b", "a<b", "a>b", "a|b", "a\nb").forEach { input ->
            assertEquals(RenameValidation.INVALID_CHARACTERS, RecordingRename.validate(input), "input=$input")
        }
    }

    @Test
    fun fileNameForAlwaysEndsWithSingleMp4() {
        assertEquals("周末出游.mp4", RecordingRename.fileNameFor("周末出游"))
        assertEquals("周末出游.mp4", RecordingRename.fileNameFor("  周末出游  "))
        assertEquals("周末出游.mp4", RecordingRename.fileNameFor("周末出游.mp4"))
        assertEquals("周末出游.mp4", RecordingRename.fileNameFor("周末出游.MP4"))
        assertEquals("v1.2 演示.mp4", RecordingRename.fileNameFor("v1.2 演示"))
    }

    @Test
    fun displayNameStripsExtensionCaseInsensitively() {
        assertEquals("录屏_20261228_100000", RecordingRename.displayName("录屏_20261228_100000.mp4"))
        assertEquals("自定义", RecordingRename.displayName("自定义.mp4"))
        assertEquals("自定义", RecordingRename.displayName("自定义.MP4"))
        assertEquals("noext", RecordingRename.displayName("noext"))
    }

    @Test
    fun otherControlCharactersAreRejected() {
        listOf("a\tb", "a\rb", "a\u0000b", "a\u0001b", "a\u001Fb", "a\u007Fb").forEach { input ->
            assertEquals(RenameValidation.INVALID_CHARACTERS, RecordingRename.validate(input), "input=$input")
        }
    }

    @Test
    fun trimmedLengthIsWhatCounts() {
        val limit = RecordingRename.MAX_BASE_LENGTH
        assertEquals(RenameValidation.OK, RecordingRename.validate("  " + "a".repeat(limit) + "  "))
        assertEquals(RenameValidation.TOO_LONG, RecordingRename.validate("  " + "a".repeat(limit + 1) + "  "))
        assertEquals(RenameValidation.OK, RecordingRename.validate("😀".repeat(30)))
        assertEquals(RenameValidation.TOO_LONG, RecordingRename.validate("😀".repeat(31)))
    }

    @Test
    fun repeatedExtensionKeepsInnerSuffix() {
        assertEquals("a.mp4", RecordingRename.displayName("a.mp4.mp4"))
        assertEquals("a.mp4.mp4", RecordingRename.fileNameFor("a.mp4.mp4"))
        assertEquals(RenameValidation.OK, RecordingRename.validate("a.mp4.mp4"))
    }

    @Test
    fun extensionCasingAndPaddingAreNormalized() {
        assertEquals("a.mp4", RecordingRename.fileNameFor("  a.MP4  "))
        assertEquals("a.b.mp4", RecordingRename.fileNameFor("a.b"))
        assertEquals("", RecordingRename.displayName(".mp4"))
        assertEquals("", RecordingRename.displayName(""))
        assertEquals("a.mp4.bak", RecordingRename.displayName("a.mp4.bak"))
    }

    @Test
    fun whitespaceOnlyOrBlankExtensionIsEmpty() {
        assertEquals(RenameValidation.EMPTY, RecordingRename.validate("\t\n"))
        assertEquals(RenameValidation.EMPTY, RecordingRename.validate("   .mp4   "))
        assertEquals(RenameValidation.EMPTY, RecordingRename.validate(".MP4"))
    }
}
