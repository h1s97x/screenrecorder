package com.zenkit.screenrecorder.domain.recording

/** 系统撤销 MediaProjection（用户从系统状态栏 / 系统界面停止投屏）后服务应执行的动作。 */
enum class ProjectionRevokeAction { IGNORE, STOP_AND_SAVE, CLEANUP }

/**
 * Android 14+ 要求注册 [android.media.projection.MediaProjection.Callback] 并在系统停止投屏时释放资源；
 * 这里把回调分支抽成纯逻辑，覆盖录制中、暂停中、旋转重建中、手动停止保存中与空闲残留五种情况。
 */
object ProjectionLifecyclePolicy {
    fun onRevoked(
        stopping: Boolean,
        rebuilding: Boolean,
        hasEngine: Boolean,
        hasSession: Boolean,
    ): ProjectionRevokeAction = when {
        stopping -> ProjectionRevokeAction.IGNORE
        rebuilding || hasEngine || hasSession -> ProjectionRevokeAction.STOP_AND_SAVE
        else -> ProjectionRevokeAction.CLEANUP
    }
}
