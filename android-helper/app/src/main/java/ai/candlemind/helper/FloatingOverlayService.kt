package ai.candlemind.helper

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import kotlin.math.abs

/** Draggable status overlay. Timer OCR shown; trade direction withheld until OHLC pipeline validates. */
class FloatingOverlayService : Service() {
    private var windowManager: WindowManager? = null
    private var badge: TextView? = null
    private var receiverRegistered = false
    private var downX=0; private var downY=0; private var initX=0; private var initY=0; private var moved=false
    private val timerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val seconds = intent?.getIntExtra(CaptureService.EXTRA_TIMER_SECONDS, -1) ?: -1
            badge?.text = if (seconds in 0..60) "CANDLEMIND\nTIMER ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}\nANALYZING" else "CANDLEMIND\nTIMER NOT READ\nANALYZING"
            badge?.contentDescription = "Timer OCR value: $seconds seconds; no directional signal available."
        }
    }
    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        badge = TextView(this).apply { text="CANDLEMIND\nANALYZING"; textSize=13f; setTextColor(0xFFFFFFFF.toInt()); setPadding(18,12,18,12); setBackgroundColor(0xE622344A.toInt()) }
        val lp=WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT).apply{gravity=Gravity.TOP or Gravity.END;x=18;y=180}
        badge?.setOnTouchListener { view,event -> when(event.action) {
            MotionEvent.ACTION_DOWN->{downX=event.rawX.toInt();downY=event.rawY.toInt();initX=lp.x;initY=lp.y;moved=false;true}
            MotionEvent.ACTION_MOVE->{val dx=event.rawX.toInt()-downX;val dy=event.rawY.toInt()-downY;if(abs(dx)>8||abs(dy)>8)moved=true;if(moved){lp.x=(initX-dx).coerceAtLeast(0);lp.y=(initY+dy).coerceAtLeast(0);windowManager?.updateViewLayout(view,lp)};true}
            MotionEvent.ACTION_UP->{if(!moved)startActivity(Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP));true}
            else->true
        } }
        val filter=IntentFilter(CaptureService.ACTION_TIMER_UPDATE)
        if(Build.VERSION.SDK_INT>=33)registerReceiver(timerReceiver,filter,RECEIVER_NOT_EXPORTED) else @Suppress("DEPRECATION") registerReceiver(timerReceiver,filter)
        receiverRegistered=true
        windowManager?.addView(badge,lp)
    }
    override fun onDestroy(){if(receiverRegistered)unregisterReceiver(timerReceiver);badge?.let{windowManager?.removeView(it)};badge=null;windowManager=null;super.onDestroy()}
    override fun onBind(intent:Intent?):IBinder?=null
}
