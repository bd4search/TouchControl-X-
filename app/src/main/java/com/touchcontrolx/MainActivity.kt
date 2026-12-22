package com.touchcontrolx

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.app.NotificationManager
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("touchcontrol_settings", MODE_PRIVATE) }
    private lateinit var root: LinearLayout
    private lateinit var permissionStatus: TextView
    private lateinit var serviceStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(22,28,22,32); setBackgroundColor(Color.rgb(12,17,29)) }
        setContentView(root); render()
    }
    override fun onResume() { super.onResume(); if (::root.isInitialized) refreshDiagnostics() }

    private fun render() {
        root.removeAllViews()
        text("TOUCHCONTROL X",27f,true,Color.WHITE)
        text("ASSISTIVE CONTROL CENTER",12f,true,Color.rgb(112,170,255))
        text("Local-first controls • No analytics • No screen capture",13f,false,Color.LTGRAY)
        section("QUICK CONTROL")
        permissionStatus=text("",14f,true,Color.WHITE); serviceStatus=text("",14f,false,Color.LTGRAY)
        button("Grant display-over-apps access") {
            if (!Settings.canDrawOverlays(this)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            else Toast.makeText(this,"Permission already allowed",Toast.LENGTH_SHORT).show()
        }
        button("Start floating control") {
            if (!Settings.canDrawOverlays(this)) Toast.makeText(this,"Grant overlay access first",Toast.LENGTH_LONG).show()
            else { val i=Intent(this,OverlayControlService::class.java); if(Build.VERSION.SDK_INT>=26) startForegroundService(i) else startService(i); Toast.makeText(this,"Start requested",Toast.LENGTH_SHORT).show() }
        }
        button("Stop floating control") { stopService(Intent(this,OverlayControlService::class.java)); refreshDiagnostics() }

        section("BUBBLE APPEARANCE")
        seekSetting("Bubble size","bubble_size",36,88,56," px")
        seekSetting("Bubble opacity","bubble_opacity",20,100,96,"%")
        toggleSetting("Haptic feedback","haptic_enabled",true)
        toggleSetting("Sound feedback","sound_enabled",false)
        toggleSetting("Snap bubble to nearest edge","edge_snap",true)
        button("Apply settings now") { applySettings() }

        section("POINTER / DWELL")
        toggleSetting("Pointer dwell on floating bubble","dwell_enabled",false)
        seekSetting("Dwell time","dwell_ms",500,4000,1500," ms")
        seekSetting("Movement tolerance","movement_tolerance",2,40,8," dp")
        seekSetting("Tracking sensitivity","tracking_sensitivity",1,100,50,"%")
        toggleSetting("Auto-revert: close menu after inactivity","auto_revert",true)
        text("Dwell works only when a mouse/trackpad pointer hovers over the TouchControl X bubble. It does not click or control other apps.",12f,false,Color.LTGRAY)

        section("ACTIVE CORNERS")
        text("Global corner gestures are not enabled: Android overlay windows cannot safely pass every corner touch through to the app underneath. A corner shortcut will be added only with a reliable, user-consented interaction model.",13f,false,Color.LTGRAY)

        section("DIAGNOSTICS CENTER")
        button("Run local diagnostics") { refreshDiagnostics(); Toast.makeText(this,"Local checks refreshed",Toast.LENGTH_SHORT).show() }
        button("Copy diagnostics report") { copyDiagnostics() }
        text("Checks overlay permission, foreground service state, notification permission/channel, saved settings and known platform limits. No network upload.",12f,false,Color.LTGRAY)
        refreshDiagnostics()
    }

    private fun section(label:String) { root.addView(TextView(this).apply { text=label; textSize=12f; setTextColor(Color.rgb(112,170,255)); setPadding(0,22,0,8); setTypeface(typeface,android.graphics.Typeface.BOLD) }) }
    private fun text(value:String,size:Float,bold:Boolean,color:Int):TextView = TextView(this).apply { text=value; textSize=size; setTextColor(color); if(bold)setTypeface(typeface,android.graphics.Typeface.BOLD); setPadding(0,7,0,7); root.addView(this) }
    private fun button(label:String,action:()->Unit) { root.addView(Button(this).apply { text=label; isAllCaps=false; setOnClickListener { action() } }) }
    private fun seekSetting(label:String,key:String,min:Int,max:Int,fallback:Int,suffix:String) {
        val initial=prefs.getInt(key,fallback).coerceIn(min,max)
        val valueText=text("$label: $initial$suffix",14f,false,Color.WHITE)
        root.addView(SeekBar(this).apply {
            this.max=max-min; progress=initial-min
            setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar:SeekBar?,progress:Int,fromUser:Boolean) {
                    val v=progress+min; valueText.text="$label: $v$suffix"
                    if(fromUser) prefs.edit().putInt(key,v).apply()
                }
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
    private fun applySettings() { sendBroadcast(Intent(ACTION_APPLY_SETTINGS).setPackage(packageName)) }
    private fun refreshDiagnostics() {
        if(!::permissionStatus.isInitialized)return
        val allowed=Settings.canDrawOverlays(this)
        val running=getSharedPreferences("touchcontrol_runtime",MODE_PRIVATE).getBoolean("service_running",false)
        permissionStatus.text="Overlay permission: "+if(allowed)"GRANTED" else "NOT GRANTED"
        permissionStatus.setTextColor(if(allowed)Color.rgb(100,220,150) else Color.rgb(255,190,90))
        serviceStatus.text="Service last reported: "+if(running)"RUNNING" else "NOT RUNNING / NOT CONFIRMED"
    }
    private fun copyDiagnostics() {
        val allowed=Settings.canDrawOverlays(this)
        val running=getSharedPreferences("touchcontrol_runtime",MODE_PRIVATE).getBoolean("service_running",false)
        val rt=getSharedPreferences("touchcontrol_runtime",MODE_PRIVATE)
        val lastError=rt.getString("last_error","") ?: ""
        val errorDetail=rt.getString("last_error_detail","") ?: ""
        val channelEnabled=if(Build.VERSION.SDK_INT>=26) { val nm=getSystemService(NOTIFICATION_SERVICE) as NotificationManager; nm.getNotificationChannel("touchcontrol_floating")?.importance != NotificationManager.IMPORTANCE_NONE } else true
        val report="""TouchControl X Diagnostics
Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})
Manufacturer: ${Build.MANUFACTURER}; Model: ${Build.MODEL}
Overlay permission: ${if(allowed)"GRANTED" else "NOT GRANTED"}
Service last reported: ${if(running)"RUNNING" else "NOT RUNNING / NOT CONFIRMED"}
Notification channel enabled: ${channelEnabled}
Last error code: ${if(lastError.isBlank())"NONE RECORDED" else lastError}
Last error detail: ${if(errorDetail.isBlank())"None" else errorDetail}
Bubble size: ${prefs.getInt("bubble_size",56)}; opacity: ${prefs.getInt("bubble_opacity",96)}
Edge snap: ${prefs.getBoolean("edge_snap",true)}
Dwell: ${prefs.getBoolean("dwell_enabled",false)}; dwell ms: ${prefs.getInt("dwell_ms",1500)}
Movement tolerance dp: ${prefs.getInt("movement_tolerance",8)}
Auto-revert: ${prefs.getBoolean("auto_revert",true)}
Haptics: ${prefs.getBoolean("haptic_enabled",true)}; sound: ${prefs.getBoolean("sound_enabled",false)}
Limitations: global hot-corners and system-wide touch injection are not supported by this overlay-only build.
No screen content or personal data is included."""
        val cb=getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("TouchControl X diagnostics",report))
        Toast.makeText(this,"Diagnostics copied",Toast.LENGTH_SHORT).show()
    }
    companion object { const val ACTION_APPLY_SETTINGS="com.touchcontrolx.APPLY_SETTINGS" }
}
