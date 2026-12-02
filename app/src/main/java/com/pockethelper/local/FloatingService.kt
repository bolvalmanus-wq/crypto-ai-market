package com.pockethelper.local

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import android.graphics.Color

class FloatingService : Service() {
    private var window: WindowManager? = null
    private var bubble: TextView? = null
    override fun onCreate() {
        super.onCreate()
        window = getSystemService(WINDOW_SERVICE) as WindowManager
        bubble = TextView(this).apply {
            text = "AI\nWAIT"; textSize = 12f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(36, 92, 170)); setPadding(18, 12, 18, 12)
            setOnClickListener { text = "WAIT\nAI inactive" }
        }
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
        params.gravity = Gravity.TOP or Gravity.END; params.x = 24; params.y = 220
        window?.addView(bubble, params)
    }
    override fun onDestroy() { if (bubble?.isAttachedToWindow == true) window?.removeView(bubble); bubble = null; super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null
}
