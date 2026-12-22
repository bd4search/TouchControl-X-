package com.touchcontrolx

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }

        val title = TextView(this).apply {
            text = "TOUCHCONTROL X"
            textSize = 25f
            gravity = Gravity.CENTER
        }

        val details = TextView(this).apply {
            text = """
                Rootless Android Accessibility Controls

                What this prototype does:
                • Displays a floating control bubble.
                • Opens a small control panel.

                Privacy:
                • Does not read screen text.
                • Does not collect personal information.
                • Does not send data to a server.
                • Accessibility access is enabled only by you in Android Settings.

                Future gesture features may require additional capabilities
                and will be explained before they are introduced.
            """.trimIndent()
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 28)
        }

        val settingsButton = Button(this).apply {
            text = "Review & Enable Accessibility"
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Accessibility permission")
                    .setMessage(
                        "TouchControl X uses Android Accessibility " +
                        "to display its floating control interface. " +
                        "The current prototype does not read screen text " +
                        "or transmit your data. You must enable the service " +
                        "yourself in Android Settings."
                    )
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Continue") { _, _ ->
                        startActivity(
                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        )
                    }
                    .show()
            }
        }

        root.addView(title)
        root.addView(details)
        root.addView(settingsButton)

        setContentView(root)
    }
}
