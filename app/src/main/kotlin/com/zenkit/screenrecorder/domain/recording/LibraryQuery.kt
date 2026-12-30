package com.zenkit.screenrecorder.domain.recording

/** 「我的录屏」排序方式。 */
enum class LibrarySortOrder(val key: String) {
    /** 保存时间从新到旧（默认）。 */
    NEWEST("newest"),

    /** 保存时间从旧到新。 */
    OLDEST("oldest"),

    /** 文件名按字典序（不区分大小写）。 */
    NAME("name"),

    /** 文件体积从大到小。 */
    SIZE("size"),

    /** 录制时长从长到短。 */
    DURATION("duration"),
    ;

    companion object {
        fun fromKey(key: String?): LibrarySortOrder =
            entries.firstOrNull { it.key == key } ?: NEWEST
    }
}

/** 录屏列表查询条件：文件名关键字 + 排序方式。 */
data class LibraryQuery(
    val keyword: String = "",
    val sort: LibrarySortOrder = LibrarySortOrder.NEWEST,
) {
    val active: Boolean get() = keyword.isNotBlank() || sort != LibrarySortOrder.NEWEST
}

/** 录屏列表过滤与排序的纯逻辑。 */
object LibraryQueryPolicy {
    fun apply(records: List<LibraryRecording>, query: LibraryQuery): List<LibraryRecording> {
        val matched = records.filter { matches(it, query.keyword) }
        return when (query.sort) {
            LibrarySortOrder.NEWEST -> matched.sortedWith(
                compareByDescending<LibraryRecording> { it.savedAtMs }.thenByDescending { it.id },
            )
            LibrarySortOrder.OLDEST -> matched.sortedWith(
                compareBy<LibraryRecording> { it.savedAtMs }.thenBy { it.id },
            )
            LibrarySortOrder.NAME -> matched.sortedWith(
                compareBy<LibraryRecording> { it.fileName.lowercase() }
                    .thenByDescending { it.savedAtMs }
                    .thenByDescending { it.id },
            )
            LibrarySortOrder.SIZE -> matched.sortedWith(
                compareByDescending<LibraryRecording> { it.sizeBytes }
                    .thenByDescending { it.savedAtMs }
                    .thenByDescending { it.id },
            )
            LibrarySortOrder.DURATION -> matched.sortedWith(
                compareByDescending<LibraryRecording> { it.durationMs }
                    .thenByDescending { it.savedAtMs }
                    .thenByDescending { it.id },
            )
        }
    }

    fun matches(record: LibraryRecording, keyword: String): Boolean {
        val needle = keyword.trim()
        if (needle.isEmpty()) return true
        return record.fileName.contains(needle, ignoreCase = true)
    }
}
