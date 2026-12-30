package com.zenkit.screenrecorder.recorder

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.zenkit.screenrecorder.R
import com.zenkit.screenrecorder.domain.recording.RecordingFormatter

/**
 * 录屏控制浮窗（TYPE_APPLICATION_OVERLAY）：显示「正在录屏… + 计时」，
 * 提供系统声音、麦克风、暂停 / 继续、停止四个按钮；窗口带 FLAG_SECURE，避免自身被录进视频。
 */
class RecordingOverlayWindow(
    private val context: Context,
    private val onSystemAudio: () -> Unit,
    private val onMicrophone: () -> Unit,
    private val onPause: () -> Unit,
    private val onStop: () -> Unit,
) {
    private val windowManager: WindowManager? = context.getSystemService(WindowManager::class.java)
    private var root: LinearLayout? = null
    private var statusView: TextView? = null
    private var timerView: TextView? = null
    private var systemButton: TextView? = null
    private var micButton: TextView? = null
    private var pauseButton: TextView? = null

    fun show() {
        if (root != null) return
        if (!Settings.canDrawOverlays(context)) return
        val manager = windowManager ?: return
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = rounded(Color.parseColor("#E61B1D22"), dp(18).toFloat())
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        statusView = TextView(context).apply {
            text = context.getString(R.string.overlay_status_recording)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        }
        timerView = TextView(context).apply {
            text = RecordingFormatter.formatDuration(0L)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(10), 0, 0, 0)
        }
        header.addView(statusView)
        header.addView(timerView)
        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        systemButton = actionButton(context.getString(R.string.overlay_system_audio), onSystemAudio)
        micButton = actionButton(context.getString(R.string.overlay_microphone), onMicrophone)
        pauseButton = actionButton(context.getString(R.string.overlay_pause), onPause)
        val stop = actionButton(context.getString(R.string.overlay_stop), onStop)
        listOfNotNull(systemButton, micButton, pauseButton).forEach { actions.addView(it) }
        actions.addView(stop)
        card.addView(header)
        card.addView(actions)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(12)
        }
        runCatching { manager.addView(card, params) }.onSuccess { root = card }
    }

    fun update(
        elapsedMs: Long,
        paused: Boolean,
        systemAvailable: Boolean,
        systemMuted: Boolean,
        micAvailable: Boolean,
        micMuted: Boolean,
    ) {
        val view = root ?: return
        if (view.parent == null) return
        statusView?.text = context.getString(
            if (paused) R.string.overlay_status_paused else R.string.overlay_status_recording,
        )
        timerView?.text = RecordingFormatter.formatDuration(elapsedMs)
        applyToggle(systemButton, systemAvailable, systemMuted)
        applyToggle(micButton, micAvailable, micMuted)
        pauseButton?.text = context.getString(
            if (paused) R.string.overlay_resume else R.string.overlay_pause,
        )
    }

    fun hide() {
        val view = root ?: return
        root = null
        statusView = null
        timerView = null
        systemButton = null
        micButton = null
        pauseButton = null
        runCatching { windowManager?.removeView(view) }
    }

    private fun actionButton(label: String, onClick: () -> Unit): TextView = TextView(context).apply {
        text = label
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setPadding(dp(10), dp(6), dp(10), dp(6))
        background = rounded(Color.parseColor("#33FFFFFF"), dp(14).toFloat())
        isClickable = true
        setOnClickListener { onClick() }
        val margin = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { rightMargin = dp(6) }
        layoutParams = margin
    }

    private fun applyToggle(button: TextView?, available: Boolean, muted: Boolean) {
        if (button == null) return
        button.isEnabled = available
        button.alpha = if (available) 1f else 0.4f
        val color = if (available && !muted) Color.parseColor("#33FFFFFF") else Color.parseColor("#22FFFFFF")
        button.background = rounded(color, dp(14).toFloat())
    }

    private fun rounded(color: Int, radius: Float): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
}
