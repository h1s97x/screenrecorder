package com.zenkit.screenrecorder.data

import android.content.Context
import com.zenkit.screenrecorder.domain.recording.RecordingSettings
import com.zenkit.screenrecorder.domain.recording.RecordingSettingsCodec
import com.zenkit.screenrecorder.domain.recording.RecordingSettingsRepository

class SharedPrefsRecordingSettings(context: Context) : RecordingSettingsRepository {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(): RecordingSettings = RecordingSettingsCodec.decode { key ->
        if (prefs.contains(key)) prefs.getString(key, null) else null
    }

    override fun save(settings: RecordingSettings) {
        val values = RecordingSettingsCodec.encode(settings)
        val editor = prefs.edit()
        values.forEach { (key, value) -> editor.putString(key, value) }
        editor.apply()
    }

    companion object {
        const val PREFS_NAME = "screen_recorder_prefs"
    }
}
