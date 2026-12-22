package com.touchcontrolx

import android.content.Context
import android.content.Intent

data class TouchPreferences(
    val dwellEnabled: Boolean = false,
    val dwellMillis: Int = 1500,
    val movementToleranceDp: Int = 12,
    val trackingSensitivity: Int = 50,
    val autoRevert: Boolean = true
) {
    companion object {
        const val ACTION_SETTINGS_CHANGED = "com.touchcontrolx.ACTION_SETTINGS_CHANGED"
        private const val FILE = "touch_control_preferences"

        fun load(context: Context): TouchPreferences {
            val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            return TouchPreferences(
                dwellEnabled = p.getBoolean("dwell_enabled", false),
                dwellMillis = p.getInt("dwell_ms", 1500).coerceIn(500, 5000),
                movementToleranceDp = p.getInt("movement_tolerance_dp", 12).coerceIn(2, 80),
                trackingSensitivity = p.getInt("tracking_sensitivity", 50).coerceIn(1, 100),
                autoRevert = p.getBoolean("auto_revert", true)
            )
        }

        fun save(context: Context, value: TouchPreferences) {
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
                .putBoolean("dwell_enabled", value.dwellEnabled)
                .putInt("dwell_ms", value.dwellMillis.coerceIn(500, 5000))
                .putInt("movement_tolerance_dp", value.movementToleranceDp.coerceIn(2, 80))
                .putInt("tracking_sensitivity", value.trackingSensitivity.coerceIn(1, 100))
                .putBoolean("auto_revert", value.autoRevert)
                .apply()
            context.sendBroadcast(
                Intent(ACTION_SETTINGS_CHANGED).setPackage(context.packageName)
            )
        }
    }
}
