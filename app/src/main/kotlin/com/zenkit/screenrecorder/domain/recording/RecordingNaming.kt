package com.zenkit.screenrecorder.domain.recording

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 录屏文件命名：`录屏_yyyyMMdd_HHmmss.mp4`，同名时追加 ` (2)`、` (3)`… */
object RecordingNaming {
    const val FILE_PREFIX = "录屏_"
    const val EXTENSION = ".mp4"
    private val NAME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.ROOT)

    fun defaultName(timestampMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val stamp = NAME_FORMAT.format(Instant.ofEpochMilli(timestampMillis).atZone(zone))
        return "$FILE_PREFIX$stamp$EXTENSION"
    }

    fun withSuffix(fileName: String, index: Int): String {
        if (index <= 1) return fileName
        val dot = fileName.lastIndexOf('.')
        return if (dot > 0) {
            "${fileName.substring(0, dot)} ($index)${fileName.substring(dot)}"
        } else {
            "$fileName ($index)"
        }
    }

    fun uniqueName(baseName: String, exists: (String) -> Boolean): String {
        if (!exists(baseName)) return baseName
        var index = 2
        while (true) {
            val candidate = withSuffix(baseName, index)
            if (!exists(candidate)) return candidate
            index++
        }
    }
}
