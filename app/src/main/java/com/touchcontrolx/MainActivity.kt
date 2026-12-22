package com.touchcontrolx

import android.app.Activity
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("touchcontrol_settings", MODE_PRIVATE) }
    private val runtime by lazy { getSharedPreferences("touchcontrol_runtime", MODE_PRIVATE) }
    private lateinit var root: LinearLayout
    private lateinit var permissionStatus: TextView
    private lateinit var serviceStatus: TextView
    private lateinit var applyStatus: TextView
    private lateinit var diagnosticOutput: TextView
    private var appliedReceiver: BroadcastReceiver? = null
    private var receiverRegistered = false
    private lateinit var gameStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(22,28,22,32); setBackgroundColor(Color.rgb(12,17,29)) }
        setContentView(ScrollView(this).apply { addView(root) })
        render()
    }
    override fun onResume() {
        super.onResume()
        if (!receiverRegistered) {
            appliedReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: android.content.Context?, intent: Intent?) {
                    if (intent?.action == OverlayControlService.ACTION_SETTINGS_APPLIED && ::applyStatus.isInitialized) {
                        applyStatus.text = "APPLIED ✓ — the running service acknowledged the settings update."
                        applyStatus.setTextColor(Color.rgb(100,220,150))
                    }
                }
            }
            val filter = IntentFilter(OverlayControlService.ACTION_SETTINGS_APPLIED)
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(appliedReceiver, filter, RECEIVER_NOT_EXPORTED)
            else @Suppress("DEPRECATION") registerReceiver(appliedReceiver, filter)
            receiverRegistered = true
        }
        if (::root.isInitialized) refreshDiagnostics()
    }

    override fun onPause() {
        if (receiverRegistered) {
            try { unregisterReceiver(appliedReceiver) } catch (_: RuntimeException) {}
            receiverRegistered = false
            appliedReceiver = null
        }
        super.onPause()
    }

    private fun render() {
        root.removeAllViews()
        text("TOUCHCONTROL X",27f,true,Color.WHITE)
        text("ASSISTIVE CONTROL CENTER",12f,true,Color.rgb(112,170,255))
        text("Local-first controls • No analytics • No screen capture",13f,false,Color.LTGRAY)
        section("GAME MODE")
        gameStatus = text("",15f,true,Color.WHITE)
        button("Start Game Mode — hide floating control") { startGameMode() }
        button("End Game Mode — restore normal mode") { endGameMode() }
        text("Manual Game Mode stops the overlay and leaves no TouchControl background service running while you play. Launch and close your game yourself. No app-usage monitoring permission is used.",12f,false,Color.LTGRAY)
        section("QUICK CONTROL")
        permissionStatus=text("",14f,true,Color.WHITE)
        serviceStatus=text("",14f,false,Color.LTGRAY)
        button("Grant display-over-apps access") {
            if (!Settings.canDrawOverlays(this)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            else statusToast("Overlay permission is already granted")
        }
        button("Start floating control") {
            if (runtime.getBoolean("game_mode_active",false)) statusToast("End Game Mode before starting the floating control")
            else if (!Settings.canDrawOverlays(this)) statusToast("Grant display-over-apps access first")
            else { val i=Intent(this,OverlayControlService::class.java); if(Build.VERSION.SDK_INT>=26) startForegroundService(i) else startService(i); applyStatus.text="START REQUEST SENT — checking service…"; permissionStatus.postDelayed({refreshDiagnostics()},700) }
        }
        button("Stop floating control") { stopService(Intent(this,OverlayControlService::class.java)); applyStatus.text="STOP REQUEST SENT"; permissionStatus.postDelayed({refreshDiagnostics()},500) }

        section("BUBBLE APPEARANCE")
        seekSetting("Bubble size","bubble_size",36,88,56," px")
        seekSetting("Bubble opacity","bubble_opacity",20,100,96,"%")
        toggleSetting("Haptic feedback","haptic_enabled",true)
        toggleSetting("Sound feedback","sound_enabled",false)
        toggleSetting("Snap bubble to nearest edge","edge_snap",true)
        button("Apply settings now") { applySettings() }
        applyStatus=text("Settings are saved locally. Press Apply settings now to confirm service update.",13f,true,Color.rgb(255,205,110))

        section("POINTER / DWELL")
        toggleSetting("Pointer dwell on floating bubble","dwell_enabled",false)
        seekSetting("Dwell time","dwell_ms",500,4000,1500," ms")
        seekSetting("Movement tolerance","movement_tolerance",2,40,8," dp")
        seekSetting("Tracking sensitivity","tracking_sensitivity",1,100,50,"%")
        toggleSetting("Auto-revert: close menu after inactivity","auto_revert",true)
        text("Dwell works only with a mouse/trackpad pointer hovering over the TouchControl X bubble. It does not click or control other apps.",12f,false,Color.LTGRAY)
        text("Tracking sensitivity scales bubble drag distance only; it does not change Android system touch sensitivity.",12f,false,Color.LTGRAY)

        section("ACTIVE CORNERS")
        text("Global corner gestures are not available in this overlay-only build. Android does not provide a safe general-purpose way for this app to capture corner gestures across other apps without broader accessibility behavior.",13f,false,Color.LTGRAY)

        section("DIAGNOSTICS CENTER")
        button("Run local diagnostics") { runDiagnostics() }
        button("Copy diagnostics report") { copyDiagnostics() }
        diagnosticOutput=text("Diagnostics have not been run yet. Tap Run local diagnostics to see results here.",13f,false,Color.WHITE)
        text("All checks run locally. No screen content is read and no report is uploaded.",12f,false,Color.LTGRAY)
        refreshDiagnostics()
    }

    private fun startGameMode() {
        runtime.edit().putBoolean("game_mode_was_running",runtime.getBoolean("service_running",false)).putBoolean("game_mode_active",true).putLong("game_mode_started_at",System.currentTimeMillis()).apply()
        stopService(Intent(this,OverlayControlService::class.java))
        refreshDiagnostics()
        statusToast("Game Mode ON — floating service stopped")
    }
    private fun endGameMode() {
        const restore = runtime.getBoolean("game_mode_was_running",false)
        runtime.edit().putBoolean("game_mode_active",false).putBoolean("game_mode_was_running",false).apply()
        if (restore && Settings.canDrawOverlays(this)) {
            val serviceIntent = Intent(this, OverlayControlService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent) else startService(serviceIntent)
            statusToast("Game Mode OFF — restoring floating control")
        } else {
            statusToast("Game Mode OFF — floating control remains stopped")
        }
        refreshDiagnostics()
    }

    private fun thermalLabel(): String {
        if (Build.VERSION.SDK_INT < 29) return "Unavailable"
        return try {
            val pm=getSystemService(POWER_SERVICE) as PowerManager
            when(pm.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Normal"
                PowerManager.THERMAL_STATUS_LIGHT -> "Light"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
                PowerManager.THERMAL_STATUS_SEVERE -> "Severe — throttling risk"
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical — let device cool"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
                else -> "Unknown"
            }
        } catch (ex: Exception) { "Unavailable: " + ex.javaClass.simpleName }
    }

    private fun batteryLabel(): String {
        val intent=registerReceiver(null,IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return "Unavailable"
        val level=intent.getIntExtra("level",-1); val scale=intent.getIntExtra("scale",-1)
        return if(level>=0 && scale>0) ((level*100)/scale).toString()+"%" else "Unavailable"
    }

    private fun section(label:String) { root.addView(TextView(this).apply { text=label; textSize=12f; setTextColor(Color.rgb(112,170,255)); setPadding(0,22,0,8); setTypeface(typeface,android.graphics.Typeface.BOLD) }) }
    private fun text(value:String,size:Float,bold:Boolean,color:Int):TextView = TextView(this).apply { text=value; textSize=size; setTextColor(color); if(bold)setTypeface(typeface,android.graphics.Typeface.BOLD); setPadding(0,7,0,7); root.addView(this) }
    private fun button(label:String,action:()->Unit) { root.addView(Button(this).apply { text=label; isAllCaps=false; setOnClickListener { action() } }) }
    private fun statusToast(message:String) { android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_SHORT).show() }

    private fun seekSetting(label:String,key:String,min:Int,max:Int,fallback:Int,suffix:String) {
        val initial=prefs.getInt(key,fallback).coerceIn(min,max)
        val valueText=text("$label: $initial$suffix",14f,false,Color.WHITE)
        root.addView(SeekBar(this).apply {
            this.max=max-min; progress=initial-min
            setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar:SeekBar?,progress:Int,fromUser:Boolean) { val v=progress+min; valueText.text="$label: $v$suffix"; if(fromUser)prefs.edit().putInt(key,v).apply() }
                override fun onStartTrackingTouch(seekBar:SeekBar?) {}
                override fun onStopTrackingTouch(seekBar:SeekBar?) { applySettings() }
            })
        })
    }
    private fun toggleSetting(label:String,key:String,fallback:Boolean) {
        val row=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
        val labelView=TextView(this).apply { text=label; textSize=14f; setTextColor(Color.WHITE) }
        val toggle=android.widget.Switch(this).apply { isChecked=prefs.getBoolean(key,fallback); setOnCheckedChangeListener { _,checked -> prefs.edit().putBoolean(key,checked).apply(); applySettings() } }
        row.addView(labelView,LinearLayout.LayoutParams(0,-2,1f)); row.addView(toggle); root.addView(row)
    }

    private fun applySettings() {
        if (!::applyStatus.isInitialized) return
        if (runtime.getBoolean("service_running",false)) {
            sendBroadcast(Intent(OverlayControlService.ACTION_APPLY_SETTINGS).setPackage(packageName))
            applyStatus.text="WAITING… — settings saved; waiting for the running service to acknowledge the update."
            applyStatus.setTextColor(Color.rgb(100,220,150))
        } else {
            applyStatus.text="SAVED LOCALLY ✓ — floating service is stopped. Start floating control to activate these settings."
            applyStatus.setTextColor(Color.rgb(255,205,110))
        }
    }

    private fun refreshDiagnostics() {
        if(!::permissionStatus.isInitialized)return
        val allowed=Settings.canDrawOverlays(this)
        val running=runtime.getBoolean("service_running",false)
        permissionStatus.text="Overlay permission: "+if(allowed)"GRANTED" else "NOT GRANTED"
        permissionStatus.setTextColor(if(allowed)Color.rgb(100,220,150) else Color.rgb(255,190,90))
        serviceStatus.text="Service last reported: "+if(running)"RUNNING" else "NOT RUNNING"
        val game=runtime.getBoolean("game_mode_active",false)
        gameStatus.text=if(game)"GAME MODE: ON — overlay should be stopped" else "GAME MODE: OFF"
        gameStatus.setTextColor(if(game)Color.rgb(100,220,150) else Color.LTGRAY)
    }

    private fun buildDiagnostics():String {
        val allowed=Settings.canDrawOverlays(this)
        val running=runtime.getBoolean("service_running",false)
        val error=runtime.getString("last_error","")?:""
        val detail=runtime.getString("last_error_detail","")?:""
        val channelEnabled=if(Build.VERSION.SDK_INT>=26) {
            val nm=getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            val channel=nm.getNotificationChannel("touchcontrol_floating")
            channel==null || channel.importance!=NotificationManager.IMPORTANCE_NONE
        } else true
        val checks=mutableListOf<String>()
        checks += if(allowed)"PASS — Overlay permission granted" else "FAIL — Overlay permission missing. Grant display-over-apps access above."
        checks += if(running)"PASS — Service reports RUNNING" else "WARN — Service is stopped. Grant overlay permission, then press Start floating control."
        checks += if(channelEnabled)"PASS — Notification channel is not blocked" else "FAIL — Floating notification channel is blocked. Enable it in Android app notification settings."
        checks += if(error.isBlank())"PASS — No service error recorded" else "FAIL — $error: $detail"
        checks += if(prefs.getInt("bubble_size",56) in 36..88)"PASS — Bubble size value valid" else "FAIL — Bubble size outside supported range"
        checks += if(prefs.getInt("bubble_opacity",96) in 20..100)"PASS — Bubble opacity value valid" else "FAIL — Bubble opacity outside supported range"
        checks += if(prefs.getInt("dwell_ms",1500) in 500..4000)"PASS — Dwell time value valid" else "FAIL — Dwell time outside supported range"
        checks += "INFO — Dwell is mouse/trackpad hover on the bubble only."
        checks += "INFO — Active Corners and system-wide touch injection are not implemented."
        checks += "INFO — Tracking sensitivity scales bubble dragging only."
        checks += "INFO — Sound feedback is a short beep on bubble interaction, not sound-action recognition."
        val gameMode = runtime.getBoolean("game_mode_active",false)
        checks += if (gameMode && !running) "PASS — Game Mode active and floating service stopped" else if (gameMode && running) "FAIL — Game Mode is active but floating service still reports running" else "INFO — Game Mode OFF"
        checks += "INFO — Thermal status: " + thermalLabel()
        checks += "INFO — Battery level: " + batteryLabel()
        checks += "INFO — No Usage Access, Accessibility, microphone, or screen-capture permission is requested."
        return "TOUCHCONTROL X — LOCAL DIAGNOSTICS\nAndroid ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) • ${Build.MANUFACTURER} ${Build.MODEL}\n\n"+checks.joinToString("\n")+"\n\nLast error: "+if(error.isBlank())"None" else "$error — $detail"+"\nNo screen content accessed. No network upload."
    }

    private fun runDiagnostics() {
        diagnosticOutput.text=buildDiagnostics()
        refreshDiagnostics()
        statusToast("Diagnostics complete — results are shown below")
    }
    private fun copyDiagnostics() {
        val report=buildDiagnostics()
        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("TouchControl X diagnostics",report))
        if(::diagnosticOutput.isInitialized)diagnosticOutput.text=report
        statusToast("Diagnostics report copied")
    }

    companion object { const val ACTION_APPLY_SETTINGS="com.touchcontrolx.APPLY_SETTINGS" }
}
