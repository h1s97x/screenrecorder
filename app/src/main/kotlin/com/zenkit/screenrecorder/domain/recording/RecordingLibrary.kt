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

/**
 * 把录屏记录按自然日分组：今天 / 昨天 / 日期。
 * 今天 / 昨天标签与日期格式（中文「M月d日」/ 英文「MMM d」等）随 locale 变化，可按界面语言传入。
 */
object RecordingLibraryGrouper {
    private val MONTH_DAY_ZH = DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)
    private val FULL_DATE_ZH = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.CHINA)
    private val MONTH_DAY_EN = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    private val FULL_DATE_EN = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

    fun group(
        records: List<LibraryRecording>,
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        todayLabel: String = "今天",
        yesterdayLabel: String = "昨天",
        locale: Locale = Locale.CHINA,
    ): List<RecordingSection> {
        if (records.isEmpty()) return emptyList()
        val chinese = locale.language == "zh"
        val monthDay = if (chinese) MONTH_DAY_ZH else MONTH_DAY_EN
        val fullDate = if (chinese) FULL_DATE_ZH else FULL_DATE_EN
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val sections = LinkedHashMap<String, MutableList<LibraryRecording>>()
        records.sortedByDescending { it.savedAtMs }.forEach { record ->
            val date = Instant.ofEpochMilli(record.savedAtMs).atZone(zone).toLocalDate()
            val title = when (date) {
                today -> todayLabel
                today.minusDays(1) -> yesterdayLabel
                else -> if (date.year == today.year) monthDay.format(date) else fullDate.format(date)
            }
            sections.getOrPut(title) { mutableListOf() }.add(record)
        }
        return sections.map { (title, items) -> RecordingSection(title, items) }
    }
}
