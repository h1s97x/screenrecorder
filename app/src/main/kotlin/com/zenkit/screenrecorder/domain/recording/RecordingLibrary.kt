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

/** 一次删除操作的结果：成功数量；任一条失败时 failed 为 true。 */
data class LibraryDeleteResult(
    val deletedCount: Int = 0,
    val failed: Boolean = false,
)

/** 「我的录屏」多选管理状态：是否处于管理模式与已选录屏 ID 集合。 */
data class LibrarySelection(
    val active: Boolean = false,
    val selectedIds: Set<String> = emptySet(),
) {
    val count: Int get() = selectedIds.size

    fun enter(): LibrarySelection = copy(active = true)

    fun toggle(id: String): LibrarySelection = copy(
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id,
    )

    fun selectAll(ids: List<String>): LibrarySelection = copy(selectedIds = ids.toSet())

    fun clearSelected(): LibrarySelection = copy(selectedIds = emptySet())

    fun exit(): LibrarySelection = LibrarySelection()

    /** 列表刷新后丢弃已不存在的选中项，避免删除已消失的条目。 */
    fun retainExisting(ids: Set<String>): LibrarySelection =
        copy(selectedIds = selectedIds.intersect(ids))
}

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
