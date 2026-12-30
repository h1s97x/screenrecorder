package com.zenkit.screenrecorder.data

import android.content.Context
import com.zenkit.screenrecorder.domain.recording.RecordingSession
import com.zenkit.screenrecorder.domain.recording.RecordingSessionCodec
import com.zenkit.screenrecorder.domain.recording.RecordingSessionStore

/** 用 SharedPreferences 同步提交录制会话标记，尽量缩小进程被杀时的丢失窗口。 */
class SharedPrefsRecordingSessionStore(context: Context) : RecordingSessionStore {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun markActive(session: RecordingSession) {
        prefs.edit().putString(KEY_ACTIVE, RecordingSessionCodec.encode(session)).commit()
    }

    override fun clear() {
        prefs.edit().remove(KEY_ACTIVE).commit()
    }

    override fun takeInterrupted(): RecordingSession? {
        val raw = prefs.getString(KEY_ACTIVE, null) ?: return null
        prefs.edit().remove(KEY_ACTIVE).commit()
        return RecordingSessionCodec.decode(raw)
    }

    companion object {
        const val PREFS_NAME = "screen_recorder_session"
        private const val KEY_ACTIVE = "active_session"
    }
}
