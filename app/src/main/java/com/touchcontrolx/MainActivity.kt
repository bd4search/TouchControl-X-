package com.touchcontrolx

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var root: LinearLayout
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 32, 28, 32)
        }
        setContentView(root)
        render()
    }

    override fun onResume() {
        super.onResume()
        if (::root.isInitialized) render()
    }

    private fun render() {
        root.removeAllViews()
        addText("TOUCHCONTROL X", 26f, true)
        addText("Floating Assistive Controls", 17f, true)
        addText(
            "The floating bubble uses Android's special 'Display over other apps' permission. " +
                "It does not need Accessibility access for the basic bubble and menu.",
            15f
        )

        status = TextView(this).apply {
            textSize = 14f
            text = if (Settings.canDrawOverlays(this@MainActivity)) {
                "Overlay permission: allowed"
            } else {
                "Overlay permission: not granted"
            }
            setPadding(0, 20, 0, 16)
        }
        root.addView(status)

        root.addView(Button(this).apply {
            text = if (Settings.canDrawOverlays(this@MainActivity)) {
                "Start floating control"
            } else {
                "Grant display-over-apps permission"
            }
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                } else {
                    val service = Intent(this@MainActivity, OverlayControlService::class.java)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(service)
                    } else {
                        startService(service)
                    }
                    status.text = "Floating control requested. Look for the TC bubble."
                }
            }
        })

        root.addView(Button(this).apply {
            text = "Stop floating control"
            setOnClickListener {
                stopService(Intent(this@MainActivity, OverlayControlService::class.java))
                status.text = "Stop requested."
            }
        })

        addText(
            "Privacy and control\n" +
                "• No internet permission or analytics.\n" +
                "• No screen text or screen contents are read.\n" +
                "• The overlay starts only after your action.\n" +
                "• An ongoing Android notification is shown while it runs.\n" +
                "• Stop it from the app or from its notification.",
            14f
        )
        addText(
            "Not included yet: pointer dwell, hot corners, sound actions, and iPhone-only system features. " +
                "Android does not expose every iPhone AssistiveTouch function to third-party apps.",
            13f
        )
    }

    private fun addText(value: String, size: Float, bold: Boolean = false) {
        root.addView(TextView(this).apply {
            text = value
            textSize = size
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, 10, 0, 10)
        })
    }
}
