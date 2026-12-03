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

/** Floating status only. The server must explicitly validate chart data before a direction is shown. */
class FloatingOverlayService : Service() {
    private var windowManager: WindowManager? = null
    private var badge: TextView? = null
    private var receiverRegistered = false
    private var downX=0; private var downY=0; private var initX=0; private var initY=0; private var moved=false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                CaptureService.ACTION_TIMER_UPDATE -> {
                    val seconds = intent.getIntExtra(CaptureService.EXTRA_TIMER_SECONDS, -1)
                    badge?.text = if (seconds in 0..60) "CANDLEMIND\nTIMER ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}\nCONNECTING / WAIT" else "CANDLEMIND\nTIMER NOT READ\nWAIT"
                }
                HelperApi.ACTION_RESULT -> {
                    val decision = intent.getStringExtra(HelperApi.EXTRA_DECISION) ?: "WAIT"
                    val connected = intent.getBooleanExtra(HelperApi.EXTRA_CONNECTED, false)
                    val reason = intent.getStringExtra(HelperApi.EXTRA_REASON) ?: "NO_ANALYSIS"
                    val safeDecision = if (decision == "BUY" || decision == "SELL") decision else "WAIT"
                    badge?.text = "CANDLEMIND\n${if (connected) "WEB CONNECTED" else "WEB DISCONNECTED"}\n$safeDecision"
                    badge?.contentDescription = reason
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        badge = TextView(this).apply {
            text = "CANDLEMIND\nWAITING FOR WEB"
            textSize = 13f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(18,12,18,12)
            setBackgroundColor(0xE622344A.toInt())
        }
        val lp=WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity=Gravity.TOP or Gravity.END; x=18; y=180 }
        badge?.setOnTouchListener { view,event -> when(event.action) {
            MotionEvent.ACTION_DOWN->{downX=event.rawX.toInt();downY=event.rawY.toInt();initX=lp.x;initY=lp.y;moved=false;true}
            MotionEvent.ACTION_MOVE->{val dx=event.rawX.toInt()-downX;val dy=event.rawY.toInt()-downY;if(abs(dx)>8||abs(dy)>8)moved=true;if(moved){lp.x=(initX-dx).coerceAtLeast(0);lp.y=(initY+dy).coerceAtLeast(0);windowManager?.updateViewLayout(view,lp)};true}
            MotionEvent.ACTION_UP->{if(!moved)startActivity(Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP));true}
            else->true
        } }
        val filter=IntentFilter().apply {
            addAction(CaptureService.ACTION_TIMER_UPDATE)
            addAction(HelperApi.ACTION_RESULT)
        }
        if(Build.VERSION.SDK_INT>=33) registerReceiver(receiver,filter,RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(receiver,filter)
        receiverRegistered=true
        windowManager?.addView(badge,lp)
    }
    override fun onDestroy(){if(receiverRegistered)unregisterReceiver(receiver);badge?.let{windowManager?.removeView(it)};badge=null;windowManager=null;super.onDestroy()}
    override fun onBind(intent:Intent?):IBinder?=null
}
