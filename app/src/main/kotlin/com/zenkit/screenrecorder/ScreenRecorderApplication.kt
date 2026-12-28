package com.zenkit.screenrecorder

import android.app.Application

class ScreenRecorderApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
