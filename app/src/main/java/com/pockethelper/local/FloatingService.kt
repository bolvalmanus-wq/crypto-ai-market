package com.pockethelper.local

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

class FloatingService : Service() {
    private var window: WindowManager? = null
    private var bubble: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private val refreshTask = object : Runnable {
        override fun run() { refreshBubble(); handler.postDelayed(this, 2000L) }
    }
    private val updates = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) { refreshBubble() }
    }

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        try {
            window = getSystemService(WINDOW_SERVICE) as WindowManager
            bubble = TextView(this).apply {
                textSize = 13f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
                setBackgroundColor(Color.rgb(36, 92, 170)); setPadding(16, 12, 16, 12)
                setOnClickListener {
                    val open = Intent(this@FloatingService, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    startActivity(open)
                }
            }
            val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
            val params = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT)
            params.gravity = Gravity.TOP or Gravity.END; params.x = 24; params.y = 220
            window?.addView(bubble, params)
            val filter = IntentFilter(CaptureService.ACTION_ANALYSIS)
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(updates, filter, Context.RECEIVER_NOT_EXPORTED)
            else @Suppress("DEPRECATION") registerReceiver(updates, filter)
            handler.post(refreshTask)
        } catch (_: Exception) { stopSelf() }
    }

    private fun refreshBubble() {
        val store = getSharedPreferences("capture", MODE_PRIVATE)
        val raw = store.getString("last_result", null)
        val fresh = System.currentTimeMillis() - store.getLong("last_frame_ms", 0L) < 10_000L
        val signal = if (fresh) raw?.substringBefore("|") ?: "WAIT" else "WAIT"
        bubble?.text = if (fresh) "POCKET\n$signal" else "POCKET\nWAIT\nSTALE"
        bubble?.setBackgroundColor(when (signal) {
            "CALL" -> Color.rgb(20, 125, 75)
            "PUT" -> Color.rgb(170, 45, 50)
            else -> Color.rgb(75, 83, 100)
        })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onDestroy() {
        try { unregisterReceiver(updates) } catch (_: Exception) {}
        if (bubble?.isAttachedToWindow == true) window?.removeView(bubble)
        bubble = null
        super.onDestroy()
    }
    override fun onBind(intent: Intent?) = null
}