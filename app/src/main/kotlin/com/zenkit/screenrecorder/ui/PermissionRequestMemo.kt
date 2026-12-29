package com.zenkit.screenrecorder.ui

/**
 * 已申请权限的记录与「永久拒绝」判定：
 * 系统不再弹出授权说明（shouldShowRequestPermissionRationale 为 false）且权限仍被拒绝时视为永久拒绝。
 * 申请记录需要持久化，否则应用重启后会把永久拒绝误判为首次申请，点击授权按钮没有任何反应。
 */
object PermissionRequestMemo {

    /** 把本次系统回调处理的权限并入已申请记录。 */
    fun merge(stored: Set<String>, handled: Collection<String>): Set<String> = stored + handled

    /** 仅当该权限申请过、当前仍被拒绝且系统不再给出授权说明时，才判定为永久拒绝。 */
    fun isPermanentlyDenied(
        requested: Set<String>,
        permission: String,
        granted: Boolean,
        shouldShowRationale: Boolean,
    ): Boolean = !granted && permission in requested && !shouldShowRationale
}
