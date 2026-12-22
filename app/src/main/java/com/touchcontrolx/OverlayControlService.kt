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
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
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
    private var wm:WindowManager?=null
    private var bubble:TextView?=null
    private var panel:LinearLayout?=null
    private var bubbleParams:WindowManager.LayoutParams?=null
    private var receiver:BroadcastReceiver?=null
    private var toneGenerator:ToneGenerator?=null
    private val prefs by lazy { getSharedPreferences("touchcontrol_settings",MODE_PRIVATE) }
    private val runtime by lazy { getSharedPreferences("touchcontrol_runtime",MODE_PRIVATE) }
    private val handler=Handler(Looper.getMainLooper())
    private var dwellArmed=false
    private var hoverX=0f
    private var hoverY=0f
    private val dwellRunnable=Runnable { if(dwellArmed && prefs.getBoolean("dwell_enabled",false)) { dwellArmed=false; provideTapFeedback(bubble); togglePanel() } }
    private val revertRunnable=Runnable { removePanel() }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIFICATION_ID,notification())
        wm=getSystemService(WINDOW_SERVICE) as WindowManager
        runtime.edit().putBoolean("service_running",true).putString("last_error","").apply()
        receiver=object:BroadcastReceiver(){ override fun onReceive(c:Context?,i:Intent?){ applyBubbleSettings(); sendBroadcast(Intent(ACTION_SETTINGS_APPLIED).setPackage(packageName)) } }
        val f=IntentFilter(ACTION_APPLY_SETTINGS)
        if(Build.VERSION.SDK_INT>=33) registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED) else @Suppress("DEPRECATION") registerReceiver(receiver,f)
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        if(intent?.action==ACTION_STOP){stopSelf();return START_NOT_STICKY}
        if(runtime.getBoolean("game_mode_active",false)){recordError("TCX-GAME-001","Game Mode is active; floating service start was blocked.");stopSelf();return START_NOT_STICKY}
        if(!Settings.canDrawOverlays(this)){recordError("TCX-001","Overlay permission missing");stopSelf();return START_NOT_STICKY}
        try{showBubble()}catch(e:SecurityException){recordError("TCX-002","Overlay permission denied at window attach");stopSelf()}catch(e:RuntimeException){recordError("TCX-003",e.javaClass.simpleName+": "+(e.message?: "window attach failed"));stopSelf()}
        return START_NOT_STICKY
    }
    private fun recordError(code:String,detail:String){runtime.edit().putString("last_error",code).putString("last_error_detail",detail).apply()}
    private fun createChannel(){if(Build.VERSION.SDK_INT>=26){val c=NotificationChannel(CHANNEL_ID,"Floating control",NotificationManager.IMPORTANCE_LOW);c.description="Visible notification for the user-started floating control.";getSystemService(NotificationManager::class.java).createNotificationChannel(c)}}
    private fun notification():Notification {
        val stop=PendingIntent.getService(this,1,Intent(this,OverlayControlService::class.java).setAction(ACTION_STOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b=if(Build.VERSION.SDK_INT>=26)Notification.Builder(this,CHANNEL_ID) else @Suppress("DEPRECATION") Notification.Builder(this)
        return b.setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("TouchControl X is active").setContentText("Floating control is running.").setOngoing(true).addAction(android.R.drawable.ic_media_pause,"Stop",stop).build()
    }
    private fun lp(x:Int,y:Int)=WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT).apply{gravity=Gravity.TOP or Gravity.START;this.x=x;this.y=y}
    private fun showBubble(){
        if(bubble!=null)return
        val savedX=prefs.getInt("bubble_x",16);val savedY=prefs.getInt("bubble_y",260)
        val p=lp(savedX,savedY);bubbleParams=p
        val v=TextView(this).apply{text="TC";setTextColor(Color.WHITE);gravity=Gravity.CENTER;setBackgroundColor(Color.rgb(35,90,180))}
        applyStyle(v)
        var downX=0f;var downY=0f;var startX=0;var startY=0;var moved=false
        v.setOnTouchListener{view,event->
            when(event.actionMasked){
                MotionEvent.ACTION_DOWN->{handler.removeCallbacks(dwellRunnable);dwellArmed=false;downX=event.rawX;downY=event.rawY;startX=p.x;startY=p.y;moved=false;true}
                MotionEvent.ACTION_MOVE->{
                    val sensitivity=prefs.getInt("tracking_sensitivity",50).coerceIn(1,100)/100f
                    val dx=((event.rawX-downX)*sensitivity).toInt();val dy=((event.rawY-downY)*sensitivity).toInt()
                    val tolerance=dp(prefs.getInt("movement_tolerance",8).coerceIn(2,40))
                    if(abs(dx)>tolerance||abs(dy)>tolerance)moved=true
                    if(moved){p.x=(startX+dx).coerceAtLeast(0);p.y=(startY+dy).coerceAtLeast(0);try{wm?.updateViewLayout(view,p)}catch(e:RuntimeException){recordError("TCX-004","Bubble move failed: "+(e.message?:e.javaClass.simpleName))}}
                    true
                }
                MotionEvent.ACTION_UP->{if(moved)finishDrag(p) else {provideTapFeedback(view);togglePanel()};true}
                MotionEvent.ACTION_CANCEL->{handler.removeCallbacks(dwellRunnable);dwellArmed=false;true}
                else->false
            }
        }
        v.setOnHoverListener{_,e->
            when(e.actionMasked){
                MotionEvent.ACTION_HOVER_ENTER->{
                    hoverX=e.x;hoverY=e.y
                    if(prefs.getBoolean("dwell_enabled",false)){
                        handler.removeCallbacks(dwellRunnable);dwellArmed=true
                        handler.postDelayed(dwellRunnable,prefs.getInt("dwell_ms",1500).coerceIn(500,4000).toLong())
                    };true
                }
                MotionEvent.ACTION_HOVER_MOVE->{
                    val threshold=dp(prefs.getInt("movement_tolerance",8).coerceIn(2,40)).toFloat()
                    if(abs(e.x-hoverX)>threshold || abs(e.y-hoverY)>threshold){
                        hoverX=e.x;hoverY=e.y
                        if(prefs.getBoolean("dwell_enabled",false)){
                            handler.removeCallbacks(dwellRunnable);dwellArmed=true
                            handler.postDelayed(dwellRunnable,prefs.getInt("dwell_ms",1500).coerceIn(500,4000).toLong())
                        }
                    };true
                }
                MotionEvent.ACTION_HOVER_EXIT->{handler.removeCallbacks(dwellRunnable);dwellArmed=false;true}
                else->false
            }
        }
        try{wm?.addView(v,p);bubble=v;runtime.edit().putString("last_error","").putBoolean("service_running",true).apply()}
        catch(e:RuntimeException){recordError("TCX-005","Could not add floating bubble: "+(e.message?:e.javaClass.simpleName));throw e}
    }
    private fun finishDrag(p:WindowManager.LayoutParams){
        if(prefs.getBoolean("edge_snap",true)){
            val metrics=resources.displayMetrics;val maxX=(metrics.widthPixels-(bubble?.width?:dp(56))).coerceAtLeast(0)
            p.x=if(p.x+((bubble?.width?:dp(56))/2)<metrics.widthPixels/2)0 else maxX
            p.y=p.y.coerceIn(0,(metrics.heightPixels-(bubble?.height?:dp(56))).coerceAtLeast(0))
            try{bubble?.let{wm?.updateViewLayout(it,p)}}catch(_:RuntimeException){}
        }
        prefs.edit().putInt("bubble_x",p.x).putInt("bubble_y",p.y).apply()
    }
    private fun dp(v:Int)= (v*resources.displayMetrics.density).toInt()
    private fun applyStyle(v:TextView){
        val s=prefs.getInt("bubble_size",56).coerceIn(36,88);val alpha=prefs.getInt("bubble_opacity",96).coerceIn(20,100)/100f
        v.textSize=(s/3.2f).coerceIn(12f,27f);val pad=dp(s/4);v.setPadding(pad,pad/2,pad,pad/2);v.alpha=alpha
    }
    private fun applyBubbleSettings(){bubble?.let{applyStyle(it);it.requestLayout()}}
    private fun provideTapFeedback(v:View?){
        if(v!=null&&prefs.getBoolean("haptic_enabled",true))v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        if(prefs.getBoolean("sound_enabled",false))try{if(toneGenerator==null)toneGenerator=ToneGenerator(AudioManager.STREAM_SYSTEM,45);toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP,70)}catch(_:RuntimeException){recordError("TCX-AUDIO-001","Sound feedback could not start.")}
    }
    private fun togglePanel(){
        if(panel!=null){removePanel();return}
        val m=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(12),dp(16),dp(12));setBackgroundColor(Color.rgb(25,31,46))}
        m.addView(TextView(this).apply{text="TOUCHCONTROL X";textSize=18f;setTextColor(Color.WHITE);setPadding(8,8,8,12)})
        m.addView(menuButton("Home screen"){startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));removePanel()})
        m.addView(menuButton("Open Android settings"){startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));removePanel()})
        m.addView(menuButton("Close menu"){removePanel()})
        m.addView(menuButton("Stop floating control"){stopSelf()})
        try{wm?.addView(m,lp(dp(96),dp(330)));panel=m;armAutoRevert()}catch(e:RuntimeException){recordError("TCX-006","Menu could not open: "+(e.message?:e.javaClass.simpleName))}
    }
    private fun menuButton(label:String,action:()->Unit)=Button(this).apply{text=label;isAllCaps=false;setOnClickListener{handler.removeCallbacks(revertRunnable);action()}}
    private fun armAutoRevert(){handler.removeCallbacks(revertRunnable);if(prefs.getBoolean("auto_revert",true))handler.postDelayed(revertRunnable,6000L)}
    private fun removePanel(){val old=panel?:return;panel=null;handler.removeCallbacks(revertRunnable);try{wm?.removeView(old)}catch(_:RuntimeException){}}
    private fun removeBubble(){val old=bubble?:return;bubble=null;handler.removeCallbacks(dwellRunnable);try{wm?.removeView(old)}catch(_:RuntimeException){}}
    override fun onDestroy(){
        handler.removeCallbacksAndMessages(null);removePanel();removeBubble();try{toneGenerator?.release()}catch(_:RuntimeException){};toneGenerator=null;wm=null
        receiver?.let{try{unregisterReceiver(it)}catch(_:RuntimeException){}};receiver=null
        runtime.edit().putBoolean("service_running",false).apply()
        if(Build.VERSION.SDK_INT>=24)stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        super.onDestroy()
    }
    override fun onBind(intent:Intent?):IBinder?=null
    companion object{const val ACTION_APPLY_SETTINGS="com.touchcontrolx.APPLY_SETTINGS";const val ACTION_SETTINGS_APPLIED="com.touchcontrolx.SETTINGS_APPLIED";private const val CHANNEL_ID="touchcontrol_floating";private const val NOTIFICATION_ID=2401;private const val ACTION_STOP="com.touchcontrolx.action.STOP_OVERLAY"}
}
