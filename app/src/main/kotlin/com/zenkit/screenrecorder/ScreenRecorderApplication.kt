package com.zenkit.screenrecorder

import android.app.Application
import com.zenkit.screenrecorder.recorder.ScreenRecorderController
import com.zenkit.screenrecorder.ui.ScreenRecorderWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class ScreenRecorderApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // 录制状态变化时同步刷新桌面小组件（没有小组件时内部直接跳过）
        appScope.launch {
            ScreenRecorderController.state
                .map { it.status }
                .distinctUntilChanged()
                .collect { status -> ScreenRecorderWidgets.refresh(this@ScreenRecorderApplication, status) }
        }
    }
}
