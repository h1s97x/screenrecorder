package com.zenkit.screenrecorder.domain.launch

/** 启动应用时由外部入口（桌面快捷方式、快捷设置磁贴等）带入的一次性动作。 */
enum class AppLaunchAction(val action: String) {
    START_RECORD("com.zenkit.screenrecorder.action.START_RECORD"),
    OPEN_LIBRARY("com.zenkit.screenrecorder.action.OPEN_LIBRARY");

    companion object {
        const val ACTION_START_RECORD = "com.zenkit.screenrecorder.action.START_RECORD"
        const val ACTION_OPEN_LIBRARY = "com.zenkit.screenrecorder.action.OPEN_LIBRARY"

        fun fromAction(action: String?): AppLaunchAction? = entries.firstOrNull { it.action == action }
    }
}
