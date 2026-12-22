package com.touchcontrolx

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.hypot

class TouchAccessibilityService : AccessibilityService() {
    private var windowManager: WindowManager? = null
    private var bubble: TextView? = null
    private var panel: LinearLayout? = null
    private val handler = Handler(Looper.getMainLooper())

    private var pointerX = 0f
    private var pointerY = 0f
    private var dwellRunnable: Runnable? = null
    private var dwellFired = false
    private var hasPointerPosition = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        // Android 14+: listen only to a connected mouse source.
        // Finger touchscreen input is deliberately not requested.
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                val info = serviceInfo
                info.setMotionEventSources(InputDevice.SOURCE_MOUSE)
                serviceInfo = info
            } catch (_: RuntimeException) {
                // The floating menu remains available if pointer events are unsupported.
            }
        }

        try {
            showBubble()
        } catch (_: RuntimeException) {
            disableSelf()
        }
    }

    private fun createLayoutParams(x: Int, y: Int): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
        }
    }

    private fun showBubble() {
        if (bubble != null) return
        val view = TextView(this).apply {
            text = "TC"
            textSize = 17f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(35, 90, 180))
            setPadding(20, 16, 20, 16)
            setOnClickListener { togglePanel() }
        }
        val params = createLayoutParams(20, 250)
        windowManager?.addView(view, params)
        bubble = view
    }

    private fun togglePanel() {
        if (panel != null) {
            removePanel()
            return
        }

        val menu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 16, 20, 16)
            setBackgroundColor(Color.rgb(30, 35, 48))
        }
        val heading = TextView(this).apply {
            text = "TOUCHCONTROL X"
            textSize = 18f
            setTextColor(Color.WHITE)
            setPadding(8, 8, 8, 12)
        }
        val status = TextView(this).apply {
            text = if (Build.VERSION.SDK_INT >= 34) {
                "Pointer dwell: mouse input only"
            } else {
                "Pointer dwell requires Android 14+"
            }
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(8, 8, 8, 8)
        }
        val close = Button(this).apply {
            text = "Close Menu"
            setOnClickListener { removePanel() }
        }
        menu.addView(heading)
        menu.addView(status)
        menu.addView(close)

        try {
            windowManager?.addView(menu, createLayoutParams(100, 350))
            panel = menu
        } catch (_: RuntimeException) {
            panel = null
        }
    }

    override fun onMotionEvent(event: MotionEvent) {
        if (Build.VERSION.SDK_INT < 34 || !event.isFromSource(InputDevice.SOURCE_MOUSE)) return

        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER,
            MotionEvent.ACTION_HOVER_MOVE,
            MotionEvent.ACTION_MOVE -> handlePointerMove(event.rawX, event.rawY)

            MotionEvent.ACTION_HOVER_EXIT,
            MotionEvent.ACTION_CANCEL,
            MotionEvent.ACTION_UP -> {
                cancelDwell()
                hasPointerPosition = false
            }
        }
    }

    private fun handlePointerMove(x: Float, y: Float) {
        val settings = TouchPreferences.load(this)
        if (!settings.dwellEnabled) {
            cancelDwell()
            hasPointerPosition = false
            return
        }

        if (!hasPointerPosition) {
            pointerX = x
            pointerY = y
            hasPointerPosition = true
            dwellFired = false
            scheduleDwell(settings.dwellMillis)
            return
        }

        val distance = hypot(x - pointerX, y - pointerY)
        val density = resources.displayMetrics.density
        val sensitivityFactor = 1.5f - (settings.trackingSensitivity / 100f)
        val tolerancePx = settings.movementToleranceDp * density * sensitivityFactor

        if (distance > tolerancePx) {
            pointerX = x
            pointerY = y
            if (!dwellFired || settings.autoRevert) {
                dwellFired = false
                scheduleDwell(settings.dwellMillis)
            }
        }
    }

    private fun scheduleDwell(delayMs: Int) {
        cancelDwell()
        val task = Runnable {
            val settings = TouchPreferences.load(this)
            if (!settings.dwellEnabled || !hasPointerPosition || dwellFired) return@Runnable
            dwellFired = true
            dispatchDwellClick(pointerX, pointerY)
        }
        dwellRunnable = task
        handler.postDelayed(task, delayMs.toLong())
    }

    private fun dispatchDwellClick(x: Float, y: Float) {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 80)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                // A successful dwell click remains local to this device.
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                // Android may cancel injected gestures when another gesture is active.
            }
        }, handler)
    }

    private fun cancelDwell() {
        dwellRunnable?.let { handler.removeCallbacks(it) }
        dwellRunnable = null
    }

    private fun removePanel() {
        val old = panel ?: return
        panel = null
        try {
            windowManager?.removeView(old)
        } catch (_: RuntimeException) {
            // Already removed by the system.
        }
    }

    private fun removeBubble() {
        val old = bubble ?: return
        bubble = null
        try {
            windowManager?.removeView(old)
        } catch (_: RuntimeException) {
            // Already removed by the system.
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Accessibility event contents are intentionally not inspected or stored.
    }

    override fun onInterrupt() {
        cancelDwell()
        removePanel()
        removeBubble()
    }

    override fun onDestroy() {
        cancelDwell()
        handler.removeCallbacksAndMessages(null)
        removePanel()
        removeBubble()
        windowManager = null
        super.onDestroy()
    }
}
