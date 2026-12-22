package com.touchcontrolx

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var prefs: TouchPreferences
    private lateinit var content: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = TouchPreferences.load(this)

        val scroll = ScrollView(this)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 32)
        }
        scroll.addView(content)
        setContentView(scroll)
        render()
    }

    private fun render() {
        content.removeAllViews()
        addText("TOUCHCONTROL X", 26f, true)
        addText("Assistive pointer controls", 15f, false)
        addText(
            "This build provides a floating control and pointer-based dwell settings. " +
                "Dwell listens only to a connected mouse pointer on Android 14 or newer. " +
                "It does not monitor ordinary finger touches or control other apps' touch input.",
            14f,
            false
        )

        val accessibility = Button(this).apply {
            text = if (isAccessibilityEnabled()) "Accessibility service: ENABLED" else "Review & enable Accessibility"
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Accessibility disclosure")
                    .setMessage(
                        "TouchControl X uses Android Accessibility to show its floating control. " +
                            "If you explicitly enable pointer dwell, Android routes mouse motion events " +
                            "to this service and those events are not passed on normally while capture is active. " +
                            "After the selected dwell time, the app sends a click at the pointer position. " +
                            "Turn pointer dwell off to stop requesting mouse events. The app does not read " +
                            "screen text, collect screen contents, or send data to a server. You choose " +
                            "whether to enable the service in Android Settings."
                    )
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Open Settings") { _, _ ->
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                    .show()
            }
        }
        addView(accessibility)

        addText("DWELL CONTROL", 18f, true)
        val dwellSwitch = Switch(this).apply {
            text = "Enable pointer dwell (mouse only)"
            isChecked = prefs.dwellEnabled
            setOnCheckedChangeListener { _, checked ->
                prefs = prefs.copy(dwellEnabled = checked)
                save()
            }
        }
        addView(dwellSwitch)

        addSlider(
            "Dwell Time",
            prefs.dwellMillis,
            500,
            5000,
            100,
            { String.format(Locale.US, "%d ms (%.2f s)", it, it / 1000f) }
        ) {
            prefs = prefs.copy(dwellMillis = it)
            save()
        }

        addSlider(
            "Movement Tolerance",
            prefs.movementToleranceDp,
            2,
            80,
            1,
            { "$it dp" }
        ) {
            prefs = prefs.copy(movementToleranceDp = it)
            save()
        }

        addSlider(
            "Tracking Sensitivity",
            prefs.trackingSensitivity,
            1,
            100,
            1,
            { "$it / 100" }
        ) {
            prefs = prefs.copy(trackingSensitivity = it)
            save()
        }

        val autoRevertSwitch = Switch(this).apply {
            text = "Auto-rearm dwell after pointer moves"
            isChecked = prefs.autoRevert
            setOnCheckedChangeListener { _, checked ->
                prefs = prefs.copy(autoRevert = checked)
                save()
            }
        }
        addView(autoRevertSwitch)

        addText("NOT IMPLEMENTED YET", 18f, true)
        addText(
            "Active Corners, sound actions, custom multi-step gestures, and full touchscreen " +
                "dwell are not implemented in this build. They will not be presented as working " +
                "controls until their Android APIs and safety limits are verified.",
            14f,
            false
        )
        addText(
            "Dwell Time starts at 1.50 seconds, matching the value visible in your reference video. " +
                "Other slider ranges are app-defined initial values, not Apple's exact ranges.",
            13f,
            false
        )
    }

    private fun addSlider(
        title: String,
        value: Int,
        min: Int,
        max: Int,
        step: Int,
        display: (Int) -> String,
        onChanged: (Int) -> Unit
    ) {
        addText(title, 16f, true)
        val valueText = TextView(this).apply { textSize = 14f }
        addView(valueText)

        val bar = SeekBar(this).apply {
            this.max = (max - min) / step
            progress = ((value - min) / step).coerceIn(0, this.max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val actual = min + progress * step
                    valueText.text = display(actual)
                    if (fromUser) onChanged(actual)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        valueText.text = display(value)
        addView(bar)
    }

    private fun addText(value: String, size: Float, bold: Boolean) {
        addView(TextView(this).apply {
            text = value
            textSize = size
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, 12, 0, 8)
        })
    }

    private fun addView(view: android.view.View) {
        content.addView(
            view,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
    }

    private fun save() = TouchPreferences.save(this, prefs)

    private fun isAccessibilityEnabled(): Boolean {
        val expected = ComponentName(this, TouchAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }
}
