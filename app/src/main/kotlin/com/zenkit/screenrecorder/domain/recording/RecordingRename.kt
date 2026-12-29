package com.zenkit.screenrecorder.domain.recording

/** 录屏重命名的校验结果。 */
enum class RenameValidation { OK, EMPTY, TOO_LONG, INVALID_CHARACTERS }

/**
 * 录屏重命名规则：输入框里只填名称（可带 .mp4），保存时统一补全扩展名；
 * 非法字符（路径分隔符、通配符、控制字符等）与超长名称会被拒绝。
 */
object RecordingRename {
    const val MAX_BASE_LENGTH = 60
    private val ILLEGAL_CHARS = setOf('\\', '/', ':', '*', '?', '"', '<', '>', '|')

    /** 去掉扩展名，作为重命名输入框的初始内容。 */
    fun displayName(fileName: String): String =
        if (fileName.endsWith(RecordingNaming.EXTENSION, ignoreCase = true)) {
            fileName.dropLast(RecordingNaming.EXTENSION.length)
        } else {
            fileName
        }

    fun validate(input: String): RenameValidation {
        val base = baseOf(input)
        if (base.isEmpty()) return RenameValidation.EMPTY
        if (base.length > MAX_BASE_LENGTH) return RenameValidation.TOO_LONG
        if (base.any { it in ILLEGAL_CHARS || it.isISOControl() }) return RenameValidation.INVALID_CHARACTERS
        return RenameValidation.OK
    }

    /** 把输入名称规范化为带 `.mp4` 的文件名；调用前应已通过 [validate]。 */
    fun fileNameFor(input: String): String = baseOf(input) + RecordingNaming.EXTENSION

    private fun baseOf(input: String): String {
        val trimmed = input.trim()
        val withoutExtension = if (trimmed.endsWith(RecordingNaming.EXTENSION, ignoreCase = true)) {
            trimmed.dropLast(RecordingNaming.EXTENSION.length).trim()
        } else {
            trimmed
        }
        return withoutExtension
    }
}

/** 一次重命名操作的结果：成功时给出最终文件名（含去重后缀）；failed 为 true 表示失败。 */
data class LibraryRenameResult(
    val fileName: String? = null,
    val failed: Boolean = false,
)
