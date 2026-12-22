package com.touchcontrolx

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

class OverlayControlService : Service() {
    private var windowManager: WindowManager? = null
    private var bubble: TextView? = null
    private var panel: LinearLayout? = null
    private var settingsReceiver: BroadcastReceiver? = null
    private val prefs by lazy { getSharedPreferences("touchcontrol_settings", MODE_PRIVATE) }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        getSharedPreferences("touchcontrol_runtime", MODE_PRIVATE).edit().putBoolean("service_running", true).apply()
        settingsReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) { applyBubbleSettings() }
        }
        val filter = IntentFilter(MainActivity.ACTION_APPLY_SETTINGS)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(settingsReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(settingsReceiver, filter)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        if (!android.provider.Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY }
        try { showBubble() } catch (_: SecurityException) { stopSelf() } catch (_: RuntimeException) { stopSelf() }
        return START_NOT_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Floating control", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Shown while the user-started TouchControl X bubble is active."
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, OverlayControlService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(this, 1, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val contentPending = launchIntent?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, CHANNEL_ID) else @Suppress("DEPRECATION") Notification.Builder(this)
        builder.setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("TouchControl X is active")
            .setContentText("Floating control is running. Tap Stop to close it.")
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopPending)
        if (contentPending != null) builder.setContentIntent(contentPending)
        return builder.build()
    }

    private fun layoutParams(x: Int, y: Int): WindowManager.LayoutParams =
        WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START; this.x = x; this.y = y }

    private fun showBubble() {
        if (bubble != null) return
        val view = TextView(this).apply {
            text = "TC"; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(35, 90, 180))
        }
        val params = layoutParams(20, 260)
        applyBubbleStyle(view)
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY; startX = params.x; startY = params.y; moved = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt(); val dy = (event.rawY - downY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    if (moved) {
                        params.x = (startX + dx).coerceAtLeast(0); params.y = (startY + dy).coerceAtLeast(0)
                        try { windowManager?.updateViewLayout(v, params) } catch (_: RuntimeException) { removeBubble() }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) { provideTapFeedback(v); togglePanel() }
                    true
                }
                MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }
        windowManager?.addView(view, params); bubble = view
    }

    private fun applyBubbleStyle(view: TextView) {
        val size = prefs.getInt("bubble_size", 56).coerceIn(36, 88)
        val opacity = prefs.getInt("bubble_opacity", 96).coerceIn(20, 100) / 100f
        view.textSize = (size / 3.2f).coerceIn(12f, 27f)
        val pad = (size / 3).coerceIn(10, 30)
        view.setPadding(pad, pad / 2, pad, pad / 2)
        view.alpha = opacity
    }

    private fun applyBubbleSettings() {
        bubble?.let { applyBubbleStyle(it); it.requestLayout() }
    }

    private fun provideTapFeedback(view: View) {
        if (prefs.getBoolean("haptic_enabled", true)) view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        if (prefs.getBoolean("sound_enabled", false)) {
            try { ToneGenerator(AudioManager.STREAM_SYSTEM, 45).startTone(ToneGenerator.TONE_PROP_BEEP, 70) } catch (_: RuntimeException) { }
        }
    }

    private fun togglePanel() {
        if (panel != null) { removePanel(); return }
        val menu = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20, 16, 20, 16); setBackgroundColor(Color.rgb(30, 35, 48)) }
        menu.addView(TextView(this).apply { text = "TOUCHCONTROL X"; textSize = 18f; setTextColor(Color.WHITE); setPadding(8, 8, 8, 12) })
        menu.addView(TextView(this).apply { text = "Floating menu active"; textSize = 14f; setTextColor(Color.WHITE); setPadding(8, 8, 8, 8) })
        menu.addView(Button(this).apply { text = "Close menu"; setOnClickListener { removePanel() } })
        menu.addView(Button(this).apply { text = "Stop floating control"; setOnClickListener { stopSelf() } })
        try { windowManager?.addView(menu, layoutParams(100, 360)); panel = menu } catch (_: RuntimeException) { panel = null }
    }

    private fun removePanel() {
        val old = panel ?: return; panel = null
        try { windowManager?.removeView(old) } catch (_: RuntimeException) { }
    }
    private fun removeBubble() {
        val old = bubble ?: return; bubble = null
        try { windowManager?.removeView(old) } catch (_: RuntimeException) { }
    }

    override fun onDestroy() {
        removePanel(); removeBubble(); windowManager = null
        settingsReceiver?.let { try { unregisterReceiver(it) } catch (_: RuntimeException) { } }
        settingsReceiver = null
        getSharedPreferences("touchcontrol_runtime", MODE_PRIVATE).edit().putBoolean("service_running", false).apply()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "touchcontrol_floating"
        private const val NOTIFICATION_ID = 2401
        private const val ACTION_STOP = "com.touchcontrolx.action.STOP_OVERLAY"
    }
}
