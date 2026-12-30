package com.zenkit.screenrecorder.domain.recording

/** 正在进行中的录制会话：用于进程被系统回收后判断上次录制异常中断（记录未封口的缓存文件与开始时间）。 */
data class RecordingSession(
    val startedAtMs: Long,
    val tempFile: String,
)

/** 录制会话持久化的编解码；格式固定为 "v1|startedAtMs|tempFile"，损坏或不完整的数据返回 null。 */
object RecordingSessionCodec {
    private const val VERSION = "v1"
    private const val SEPARATOR = "|"

    fun encode(session: RecordingSession): String =
        listOf(VERSION, session.startedAtMs.toString(), session.tempFile).joinToString(SEPARATOR)

    fun decode(raw: String?): RecordingSession? {
        if (raw.isNullOrEmpty()) return null
        val parts = raw.split(SEPARATOR, limit = 3)
        if (parts.size != 3 || parts[0] != VERSION) return null
        val startedAt = parts[1].toLongOrNull() ?: return null
        val tempFile = parts[2]
        if (startedAt <= 0L || tempFile.isBlank()) return null
        return RecordingSession(startedAtMs = startedAt, tempFile = tempFile)
    }
}

/** 录制会话标记的持久化：服务开始录制后写入，正常保存 / 启动失败 / 销毁收尾后清除。 */
interface RecordingSessionStore {
    fun markActive(session: RecordingSession)

    fun clear()

    /** 读取并清除上次遗留的进行中会话；不存在或无法解析时返回 null。 */
    fun takeInterrupted(): RecordingSession?
}
