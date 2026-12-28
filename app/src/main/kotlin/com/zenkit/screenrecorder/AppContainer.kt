package com.zenkit.screenrecorder

import android.content.Context
import com.zenkit.screenrecorder.data.AndroidMediaStoreVideoSaver
import com.zenkit.screenrecorder.data.SharedPrefsRecordingSettings
import com.zenkit.screenrecorder.data.VideoSaver
import com.zenkit.screenrecorder.domain.recording.RecordingSettingsRepository

class AppContainer(context: Context) {
    val settingsRepository: RecordingSettingsRepository = SharedPrefsRecordingSettings(context)
    val videoSaver: VideoSaver = AndroidMediaStoreVideoSaver(context.applicationContext)
}
