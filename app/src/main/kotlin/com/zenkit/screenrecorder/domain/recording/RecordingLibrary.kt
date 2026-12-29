package com.zenkit.screenrecorder.domain.recording

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 一条已保存录屏的元数据（来自相册，不读取文件内容）。 */
data class LibraryRecording(
    val id: String,
    val fileName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val savedAtMs: Long,
    val width: Int = 0,
    val height: Int = 0,
)

/** 按自然日分组的录屏列表，items 已按保存时间倒序。 */
data class RecordingSection(
    val title: String,
    val items: List<LibraryRecording>,
)

/** 录屏库读取结果：成功给 items，失败给 error，二者互斥。 */
data class LibraryLoadResult(
    val items: List<LibraryRecording> = emptyList(),
    val error: LibraryLoadError? = null,
)

enum class LibraryLoadError { QUERY_FAILED }

/** 录屏库数据源：读取本应用保存到相册的录屏列表。 */
interface RecordingLibrary {
    suspend fun load(): LibraryLoadResult
}

/** 把录屏记录按自然日分组：今天 / 昨天 / M月d日（同年）/ yyyy年M月d日（跨年）。 */
object RecordingLibraryGrouper {
    private val MONTH_DAY = DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)
    private val FULL_DATE = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.CHINA)

    fun group(
        records: List<LibraryRecording>,
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<RecordingSection> {
        if (records.isEmpty()) return emptyList()
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val sections = LinkedHashMap<String, MutableList<LibraryRecording>>()
        records.sortedByDescending { it.savedAtMs }.forEach { record ->
            val date = Instant.ofEpochMilli(record.savedAtMs).atZone(zone).toLocalDate()
            val title = when (date) {
                today -> "今天"
                today.minusDays(1) -> "昨天"
                else -> if (date.year == today.year) MONTH_DAY.format(date) else FULL_DATE.format(date)
            }
            sections.getOrPut(title) { mutableListOf() }.add(record)
        }
        return sections.map { (title, items) -> RecordingSection(title, items) }
    }
}
