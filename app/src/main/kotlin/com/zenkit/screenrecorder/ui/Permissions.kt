package com.zenkit.screenrecorder.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** 录屏需要的运行时权限状态（按系统版本裁剪）。 */
class RecorderPermissions(
    val microphoneGranted: Boolean,
    val notificationGranted: Boolean,
    val storageGranted: Boolean,
    val microphonePermanentlyDenied: Boolean,
    val notificationPermanentlyDenied: Boolean,
    val storagePermanentlyDenied: Boolean,
    val overlayGranted: Boolean,
    val requestPermissions: (List<String>) -> Unit,
    val openSettings: () -> Unit,
    val requestOverlayPermission: () -> Unit,
)

/**
 * 跟踪麦克风、通知（Android 13+）、存储（Android 9 及以下）权限。
 * 从系统设置返回时通过 ON_RESUME 重新查询；永久拒绝通过「已申请过 + 系统不再弹说明」判断。
 */
@Composable
fun rememberRecorderPermissions(): RecorderPermissions {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val sdkInt = Build.VERSION.SDK_INT
    val needsNotification = sdkInt >= Build.VERSION_CODES.TIRAMISU
    val needsStorage = sdkInt < Build.VERSION_CODES.Q

    fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    // 已申请过的权限集合持久化到 SharedPreferences，应用重启后仍能识别「永久拒绝」
    val requestPrefs = remember(context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    var microphone by remember { mutableStateOf(granted(Manifest.permission.RECORD_AUDIO)) }
    var notification by remember { mutableStateOf(!needsNotification || granted(Manifest.permission.POST_NOTIFICATIONS)) }
    var storage by remember { mutableStateOf(!needsStorage || granted(Manifest.permission.WRITE_EXTERNAL_STORAGE)) }
    fun overlayAllowed(): Boolean = Settings.canDrawOverlays(context)
    var overlay by remember { mutableStateOf(overlayAllowed()) }
    var requested by remember {
        mutableStateOf(requestPrefs.getStringSet(KEY_REQUESTED_PERMISSIONS, null)?.toSet().orEmpty())
    }

    fun refresh() {
        microphone = granted(Manifest.permission.RECORD_AUDIO)
        notification = !needsNotification || granted(Manifest.permission.POST_NOTIFICATIONS)
        storage = !needsStorage || granted(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        overlay = overlayAllowed()
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val merged = PermissionRequestMemo.merge(requested, result.keys)
        requested = merged
        requestPrefs.edit().putStringSet(KEY_REQUESTED_PERMISSIONS, merged).apply()
        refresh()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun permanentlyDenied(permission: String, isGranted: Boolean): Boolean {
        val act = activity ?: return false
        return PermissionRequestMemo.isPermanentlyDenied(
            requested = requested,
            permission = permission,
            granted = isGranted,
            shouldShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(act, permission),
        )
    }

    return RecorderPermissions(
        microphoneGranted = microphone,
        notificationGranted = notification,
        storageGranted = storage,
        microphonePermanentlyDenied = permanentlyDenied(Manifest.permission.RECORD_AUDIO, microphone),
        notificationPermanentlyDenied = permanentlyDenied(Manifest.permission.POST_NOTIFICATIONS, notification),
        storagePermanentlyDenied = permanentlyDenied(Manifest.permission.WRITE_EXTERNAL_STORAGE, storage),
        overlayGranted = overlay,
        requestPermissions = { permissions ->
            if (permissions.isNotEmpty()) launcher.launch(permissions.toTypedArray())
        },
        openSettings = {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        },
        requestOverlayPermission = {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.fromParts("package", context.packageName, null),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        },
    )
}

private const val PREFS_NAME = "screen_recorder_permission_memo"
private const val KEY_REQUESTED_PERMISSIONS = "requested"

private fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
