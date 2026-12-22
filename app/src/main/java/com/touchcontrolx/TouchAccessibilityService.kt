package com.touchcontrolx

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

class TouchAccessibilityService : AccessibilityService() {

    private var windowManager: WindowManager? = null
    private var bubble: TextView? = null
    private var panel: LinearLayout? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        try {
            showBubble()
        } catch (_: SecurityException) {
            stopSelfSafely()
        } catch (_: RuntimeException) {
            stopSelfSafely()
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
        }

        val params = createLayoutParams(20, 250)
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false

        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    if (moved) {
                        params.x = (startX + dx).coerceAtLeast(0)
                        params.y = (startY + dy).coerceAtLeast(0)
                        try {
                            windowManager?.updateViewLayout(v, params)
                        } catch (_: RuntimeException) {
                            removeBubble()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) togglePanel()
                    true
                }
                MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }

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
            setPadding(8, 8, 8, 16)
        }

        val status = TextView(this).apply {
            text = "Accessibility Service: ACTIVE"
            textSize = 13f
            setTextColor(Color.GREEN)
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
        } catch (_: SecurityException) {
            removePanel()
        } catch (_: RuntimeException) {
            removePanel()
        }
    }

    private fun removePanel() {
        val oldPanel = panel ?: return
        panel = null
        try {
            windowManager?.removeView(oldPanel)
        } catch (_: RuntimeException) {
            // View may already have been removed.
        }
    }

    private fun removeBubble() {
        val oldBubble = bubble ?: return
        bubble = null
        try {
            windowManager?.removeView(oldBubble)
        } catch (_: RuntimeException) {
            // View may already have been removed.
        }
    }

    private fun stopSelfSafely() {
        removePanel()
        removeBubble()
        disableSelf()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Events are not inspected or stored.
    }

    override fun onInterrupt() {
        removePanel()
        removeBubble()
    }

    override fun onDestroy() {
        removePanel()
        removeBubble()
        windowManager = null
        super.onDestroy()
    }
}
